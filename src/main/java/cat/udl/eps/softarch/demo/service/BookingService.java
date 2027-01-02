package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Booking.Status;
import cat.udl.eps.softarch.demo.domain.BookingExtra;
import cat.udl.eps.softarch.demo.domain.DriverProfile;
import cat.udl.eps.softarch.demo.domain.PriceSnapshot;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingExtraRepository;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.DriverProfileRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.util.SearchParametersValidator;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Booking flow: a driver starts a booking, which holds the vehicle in PENDING_PAYMENT
 * at a frozen price; paying confirms it, the driver (or an ADMIN) may cancel it, and
 * unpaid bookings expire when their hold passes (see BookingExpiryJob).
 * <p>
 * Callers must be authenticated; a driver can only act on their own bookings and an
 * ADMIN on any. Errors follow the other services: IllegalArgumentException for invalid
 * input, IllegalStateException for business rules, EntityNotFoundException for missing
 * (or not visible) bookings and AccessDeniedException for forbidden actions.
 */
@Service
public class BookingService {

    private static final Logger logger = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository bookingRepository;
    private final BookingExtraRepository bookingExtraRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final PricingService pricingService;
    private final RefundCalculator refundCalculator;
    private final PaymentService paymentService;
    private final AuditService auditService;
    private final CancellationEmailService cancellationEmailService;
    private final EventNotificationService eventNotificationService;
    private final long holdMinutes;

    public BookingService(BookingRepository bookingRepository,
                          BookingExtraRepository bookingExtraRepository,
                          VehicleRepository vehicleRepository,
                          UserRepository userRepository,
                          DriverProfileRepository driverProfileRepository,
                          PricingService pricingService,
                          RefundCalculator refundCalculator,
                          PaymentService paymentService,
                          AuditService auditService,
                          CancellationEmailService cancellationEmailService,
                          EventNotificationService eventNotificationService,
                          @Value("${pickcar.booking.hold-minutes:15}") long holdMinutes) {
        this.bookingRepository = bookingRepository;
        this.bookingExtraRepository = bookingExtraRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.pricingService = pricingService;
        this.refundCalculator = refundCalculator;
        this.paymentService = paymentService;
        this.auditService = auditService;
        this.cancellationEmailService = cancellationEmailService;
        this.eventNotificationService = eventNotificationService;
        this.holdMinutes = holdMinutes;
    }

    /**
     * Creates a PENDING_PAYMENT booking that holds the vehicle for {@code pickcar.booking.hold-minutes}
     * and freezes its price, including the given extras (name, unit price and quantity).
     *
     * @throws AccessDeniedException    if a non-admin books for another driver
     * @throws IllegalArgumentException if the period or an extra is not valid
     * @throws IllegalStateException    if the driver cannot book (see {@link #checkCanBook(User)}),
     *                                  or the vehicle is not ACTIVE or not available for the period
     * @throws EntityNotFoundException  if the driver or the vehicle does not exist
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Booking startBooking(Long driverId, Long vehicleId, Instant pickupTime, Instant returnTime,
                                List<BookingExtra> extras) {
        if (driverId == null || vehicleId == null) {
            throw new IllegalArgumentException("Driver and vehicle are required");
        }
        if (!isAdmin()) {
            Long currentUserId = userRepository.findByEmail(currentUsername()).map(User::getId).orElse(null);
            if (!driverId.equals(currentUserId)) {
                throw new AccessDeniedException("A driver can only book for themselves");
            }
        }
        // Visible to the driver themselves and to an ADMIN (UserRepository row filter)
        User driver = userRepository.findById(driverId)
                .orElseThrow(() -> new EntityNotFoundException("Driver not found with id: " + driverId));
        checkCanBook(driver);
        SearchParametersValidator.validatePeriod(pickupTime, returnTime);
        List<BookingExtra> selectedExtras = extras == null ? List.of() : extras;
        PricingService.validateExtras(selectedExtras);

        // Locks the vehicle until this transaction ends: a concurrent booking of the same
        // vehicle waits here and then sees this booking in the overlap check below.
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> new EntityNotFoundException("Vehicle not found with id: " + vehicleId));
        if (vehicle.getStatus() != Vehicle.Status.ACTIVE) {
            throw new IllegalStateException("Only ACTIVE vehicles can be booked");
        }
        if (bookingRepository.existsOverlapping(vehicleId, pickupTime, returnTime)) {
            throw new IllegalStateException("The vehicle is not available for the requested period");
        }

        Booking booking = new Booking();
        booking.setDriver(driver);
        booking.setVehicle(vehicle);
        booking.setPickupTime(pickupTime);
        booking.setReturnTime(returnTime);
        applyPendingPaymentDefaults(booking, vehicle, selectedExtras);
        Booking saved = bookingRepository.save(booking);

        for (BookingExtra selected : selectedExtras) {
            BookingExtra extra = new BookingExtra();
            extra.setBooking(saved);
            extra.setName(selected.getName());
            extra.setPriceCents(selected.getPriceCents());
            extra.setQuantity(selected.getQuantity());
            bookingExtraRepository.save(extra);
        }
        return saved;
    }

    /**
     * Confirms a PENDING_PAYMENT booking whose hold has not expired. Until the
     * PaymentService (#72) charges the payment method, its id is stored as the
     * booking's payment reference.
     *
     * @throws IllegalArgumentException if no payment method is given
     * @throws IllegalStateException    if the booking is not PENDING_PAYMENT or its hold expired
     * @throws EntityNotFoundException  if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Booking confirmBooking(Long bookingId, String paymentMethodId) {
        Booking booking = getOwnBooking(bookingId);
        if (paymentMethodId == null || paymentMethodId.isBlank()) {
            throw new IllegalArgumentException("A payment method is required");
        }
        if (booking.getStatus() != Status.PENDING_PAYMENT) {
            throw new IllegalStateException("Only PENDING_PAYMENT bookings can be confirmed");
        }
        Instant now = Instant.now();
        if (booking.getHoldExpiresAt() != null && !booking.getHoldExpiresAt().isAfter(now)) {
            // Left PENDING_PAYMENT: the expiry job moves it to EXPIRED
            throw new IllegalStateException("The payment hold of this booking has expired");
        }
        booking.setStatus(Status.CONFIRMED);
        booking.setConfirmedAt(now);
        booking.setPaymentIntentId(paymentMethodId);
        Booking confirmed = bookingRepository.save(booking);
        eventNotificationService.bookingConfirmed(confirmed);
        return confirmed;
    }

    /**
     * Cancels a booking on behalf of the authenticated user, without a reason.
     *
     * @see #cancelBooking(Long, User, String)
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Booking cancelBooking(Long bookingId) {
        User currentUser = userRepository.findByEmail(currentUsername()).orElse(null);
        return cancelBooking(bookingId, currentUser, null);
    }

    /**
     * Cancels a PENDING_PAYMENT or CONFIRMED booking of the driver (or any, for an ADMIN),
     * which frees the vehicle. The refund follows the booking's cancellation policy and the
     * hours left until pickup (see RefundCalculator); a PENDING_PAYMENT booking has not been
     * paid, so its refund is 0. Who, when, why and the refund amount are stored in the
     * booking, and the refund and deposit release are settled with PaymentService#settleCancellation.
     * Companies cancel through CompanyCancellationService instead.
     *
     * @param cancelledBy user who cancels; a non-admin can only cancel as themselves
     * @param reason      optional reason, at most 500 characters
     * @throws IllegalArgumentException if the reason is too long
     * @throws IllegalStateException    if the booking is not PENDING_PAYMENT or CONFIRMED
     * @throws AccessDeniedException    if a non-admin cancels on behalf of another user
     * @throws EntityNotFoundException  if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Booking cancelBooking(Long bookingId, User cancelledBy, String reason) {
        Booking booking = getOwnBooking(bookingId);
        if (!isAdmin() && (cancelledBy == null || !cancelledBy.getEmail().equals(currentUsername()))) {
            throw new AccessDeniedException("A driver can only cancel as themselves");
        }
        Status status = booking.getStatus();
        if (status != Status.PENDING_PAYMENT && status != Status.CONFIRMED) {
            throw new IllegalStateException(
                    "Invalid status transition: " + status + " -> " + Status.CANCELLED);
        }

        Instant now = Instant.now();
        applyCancellation(booking, cancelledBy, reason, policyRefundCents(booking, status, now), now);
        Booking saved = bookingRepository.save(booking);
        paymentService.settleCancellation(saved);
        recordCancellation(saved);
        return saved;
    }

    /**
     * Records a cancellation once the booking is saved as CANCELLED (#94): a CANCEL entry in
     * the audit log with who cancelled, the refund and the reason, an email telling the driver
     * and a notification to the driver and the company (#158). Shared by every way to cancel: BookingService#cancelBooking,
     * CompanyCancellationService and CancellationEventHandler (through the API).
     */
    public void recordCancellation(Booking booking) {
        int refundCents = booking.getRefundAmountCents() == null ? 0 : booking.getRefundAmountCents();
        String cancelledBy = booking.getCancelledBy() == null ? null : booking.getCancelledBy().getEmail();
        auditService.log("CANCEL", "Booking", booking.getId(),
                "by: " + cancelledBy + "; refund: " + refundCents + " cents"
                        + (booking.getCancellationReason() == null ? "" : "; reason: " + booking.getCancellationReason()));
        cancellationEmailService.sendCancellationEmail(booking.getDriver().getEmail(), booking.getId(),
                booking.getVehicle().getPlate(), cancelledByForDriver(booking), refundCents,
                booking.getCancellationReason());
        eventNotificationService.bookingCancelled(booking);
    }

    /** Who cancelled, as the driver reads it in the cancellation email. */
    private static String cancelledByForDriver(Booking booking) {
        User cancelledBy = booking.getCancelledBy();
        if (cancelledBy == null) {
            return "PickCar";
        }
        if (cancelledBy.getId() != null && cancelledBy.getId().equals(booking.getDriver().getId())) {
            return "you";
        }
        var company = booking.getVehicle().getCompany();
        boolean companyOwner = company != null && company.getOwner() != null
                && cancelledBy.getId() != null && cancelledBy.getId().equals(company.getOwner().getId());
        boolean companyStaff = company != null && cancelledBy.getCompany() != null
                && company.getId().equals(cancelledBy.getCompany().getId());
        return companyOwner || companyStaff ? "the rental company" : "PickCar";
    }

    /**
     * Refund of a driver (or ADMIN) cancellation at the given instant: by the booking's
     * cancellation policy and the hours left until pickup for a CONFIRMED booking (see
     * RefundCalculator), and 0 for a PENDING_PAYMENT one, which has not been paid.
     * Shared with CancellationEventHandler (cancellation through the API).
     *
     * @param status the status the booking is cancelled from
     */
    public int policyRefundCents(Booking booking, Status status, Instant at) {
        if (status != Status.CONFIRMED) {
            return 0;
        }
        long hoursUntilPickup = Duration.between(at, booking.getPickupTime()).toHours();
        Vehicle.CancellationPolicy policy = booking.getCancellationPolicy() != null
                ? booking.getCancellationPolicy() : booking.getVehicle().getCancellationPolicy();
        return refundCalculator.calculateRefund(policy, paidCents(booking), hoursUntilPickup);
    }

    /**
     * Moves a booking to CANCELLED and records who cancelled it, when, why and the refund.
     * Callers check who may cancel and from which status. Shared with CompanyCancellationService.
     *
     * @throws IllegalArgumentException if the reason is longer than 500 characters
     */
    public void applyCancellation(Booking booking, User cancelledBy, String reason, int refundCents, Instant at) {
        String trimmedReason = reason == null || reason.isBlank() ? null : reason.trim();
        if (trimmedReason != null && trimmedReason.length() > 500) {
            throw new IllegalArgumentException("The cancellation reason must be at most 500 characters");
        }
        booking.setStatus(Status.CANCELLED);
        booking.setCancelledAt(at);
        booking.setCancelledBy(cancelledBy);
        booking.setCancellationReason(trimmedReason);
        booking.setRefundAmountCents(refundCents);
    }

    /** What the driver paid for a confirmed booking: its frozen total. */
    public static int paidCents(Booking booking) {
        return booking.getTotalAmountCents() == null ? 0 : booking.getTotalAmountCents();
    }

    /**
     * Moves every PENDING_PAYMENT booking whose hold has passed to EXPIRED, freeing its
     * vehicle. System operation run by BookingExpiryJob; it needs no authenticated user.
     *
     * @return the number of bookings expired
     */
    @Transactional
    public int expirePendingBookings() {
        List<Booking> expired = bookingRepository
                .findAllByStatusAndHoldExpiresAtBefore(Status.PENDING_PAYMENT, Instant.now());
        for (Booking booking : expired) {
            booking.setStatus(Status.EXPIRED);
            bookingRepository.save(booking);
        }
        if (!expired.isEmpty()) {
            logger.info("Expired {} unpaid booking(s)", expired.size());
        }
        return expired.size();
    }

    /**
     * Only users with the DRIVER role whose driver profile has been APPROVED can book.
     * Shared with BookingEventHandler (REST creation by ADMIN on behalf of a driver).
     *
     * @throws IllegalStateException if the user is not a driver or is not verified
     */
    public void checkCanBook(User driver) {
        if (driver.getRole() != User.Role.DRIVER) {
            throw new IllegalStateException("Only drivers can book vehicles");
        }
        boolean verified = driverProfileRepository.findAllByUser(driver).stream()
                .anyMatch(profile -> profile.getVerificationStatus() == DriverProfile.VerificationStatus.APPROVED);
        if (!verified) {
            throw new IllegalStateException("The driver must be verified before booking");
        }
    }

    /**
     * Sets the state of a new booking: PENDING_PAYMENT with a hold on the vehicle, and a
     * price frozen from the vehicle's current rates, as calculated by PricingService with the
     * configured tax rate. Shared with BookingEventHandler (REST creation by ADMIN).
     *
     * @throws IllegalArgumentException if the price cannot be calculated (see PricingService)
     */
    public void applyPendingPaymentDefaults(Booking booking, Vehicle vehicle, List<BookingExtra> extras) {
        booking.setStatus(Status.PENDING_PAYMENT);
        booking.setHoldExpiresAt(Instant.now().plus(Duration.ofMinutes(holdMinutes)));
        booking.setConfirmedAt(null);
        booking.setPaymentIntentId(null);
        if (booking.getPickupPointId() == null) {
            booking.setPickupPointId(vehicle.getPickupPointId());
        }

        PriceBreakdown price = pricingService.calculateBreakdown(
                vehicle, booking.getPickupTime(), booking.getReturnTime(), extras);

        PriceSnapshot snapshot = new PriceSnapshot();
        snapshot.setDailyPriceCents(price.dailyRateCents());
        snapshot.setExtrasCents(price.extrasCents());
        snapshot.setTaxesCents(price.taxesCents());
        booking.setPriceSnapshot(snapshot);

        booking.setTaxRate(price.taxRate());
        booking.setTotalAmountCents(price.totalCents());
        booking.setDepositAmountCents(price.depositCents());
        booking.setCancellationPolicy(vehicle.getCancellationPolicy());
    }

    /** Another driver's booking is reported as not found, like the REST row filter does. */
    private Booking getOwnBooking(Long bookingId) {
        return bookingRepository.findOneById(bookingId)
                .filter(b -> isAdmin() || b.getDriver().getEmail().equals(currentUsername()))
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + bookingId));
    }

    private static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    private static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
