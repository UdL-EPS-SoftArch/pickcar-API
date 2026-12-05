package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Booking.Status;
import cat.udl.eps.softarch.demo.domain.BookingExtra;
import cat.udl.eps.softarch.demo.domain.PriceSnapshot;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingExtraRepository;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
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

    private static final long SECONDS_PER_DAY = Duration.ofDays(1).getSeconds();

    private final BookingRepository bookingRepository;
    private final BookingExtraRepository bookingExtraRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final long holdMinutes;
    private final BigDecimal taxRate;

    public BookingService(BookingRepository bookingRepository,
                          BookingExtraRepository bookingExtraRepository,
                          VehicleRepository vehicleRepository,
                          UserRepository userRepository,
                          @Value("${pickcar.booking.hold-minutes:15}") long holdMinutes,
                          @Value("${pickcar.booking.tax-rate:0.21}") BigDecimal taxRate) {
        this.bookingRepository = bookingRepository;
        this.bookingExtraRepository = bookingExtraRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.holdMinutes = holdMinutes;
        this.taxRate = taxRate.setScale(4, RoundingMode.HALF_UP);
    }

    /**
     * Creates a PENDING_PAYMENT booking that holds the vehicle for {@code pickcar.booking.hold-minutes}
     * and freezes its price, including the given extras (name, unit price and quantity).
     *
     * @throws AccessDeniedException    if a non-admin books for another driver
     * @throws IllegalArgumentException if the period or an extra is not valid
     * @throws IllegalStateException    if the vehicle is not ACTIVE or not available for the period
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
        SearchParametersValidator.validatePeriod(pickupTime, returnTime);
        List<BookingExtra> selectedExtras = extras == null ? List.of() : extras;
        validateExtras(selectedExtras);

        Vehicle vehicle = vehicleRepository.findOneById(vehicleId)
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
        int extrasCents = selectedExtras.stream()
                .mapToInt(e -> Math.multiplyExact(e.getPriceCents(), e.getQuantity()))
                .sum();
        applyPendingPaymentDefaults(booking, vehicle, extrasCents);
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
        return bookingRepository.save(booking);
    }

    /**
     * Cancels a PENDING_PAYMENT or CONFIRMED booking, which frees the vehicle.
     * Refunds by cancellation policy are not handled here.
     *
     * @throws IllegalStateException   if the booking cannot be cancelled from its current status
     * @throws EntityNotFoundException if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Booking cancelBooking(Long bookingId) {
        Booking booking = getOwnBooking(bookingId);
        if (!booking.getStatus().canTransitionTo(Status.CANCELLED)) {
            throw new IllegalStateException(
                    "Invalid status transition: " + booking.getStatus() + " -> " + Status.CANCELLED);
        }
        booking.setStatus(Status.CANCELLED);
        return bookingRepository.save(booking);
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
     * Sets the state of a new booking: PENDING_PAYMENT with a hold on the vehicle, and a
     * price frozen from the vehicle's current rates. Every started day is charged and taxes
     * apply to rental plus extras. Shared with BookingEventHandler (REST creation by ADMIN).
     * To be replaced by PricingService#calculateBreakdown (#71).
     */
    public void applyPendingPaymentDefaults(Booking booking, Vehicle vehicle, int extrasCents) {
        booking.setStatus(Status.PENDING_PAYMENT);
        booking.setHoldExpiresAt(Instant.now().plus(Duration.ofMinutes(holdMinutes)));
        booking.setConfirmedAt(null);
        booking.setPaymentIntentId(null);
        if (booking.getPickupPointId() == null) {
            booking.setPickupPointId(vehicle.getPickupPointId());
        }

        long seconds = Duration.between(booking.getPickupTime(), booking.getReturnTime()).getSeconds();
        long days = Math.max(1, (seconds + SECONDS_PER_DAY - 1) / SECONDS_PER_DAY);
        int baseCents = Math.toIntExact(days * vehicle.getDailyPriceCents());
        int taxesCents = BigDecimal.valueOf((long) baseCents + extrasCents)
                .multiply(taxRate)
                .setScale(0, RoundingMode.HALF_UP)
                .intValueExact();

        PriceSnapshot snapshot = new PriceSnapshot();
        snapshot.setDailyPriceCents(vehicle.getDailyPriceCents());
        snapshot.setExtrasCents(extrasCents);
        snapshot.setTaxesCents(taxesCents);
        booking.setPriceSnapshot(snapshot);

        booking.setTaxRate(taxRate);
        booking.setTotalAmountCents(baseCents + extrasCents + taxesCents);
        booking.setDepositAmountCents(vehicle.getDepositCents());
        booking.setCancellationPolicy(vehicle.getCancellationPolicy());
    }

    private static void validateExtras(List<BookingExtra> extras) {
        for (BookingExtra extra : extras) {
            if (extra == null || extra.getName() == null || extra.getName().isBlank()
                    || extra.getPriceCents() == null || extra.getPriceCents() < 0
                    || extra.getQuantity() == null || extra.getQuantity() <= 0) {
                throw new IllegalArgumentException(
                        "Extras must have a name, a non-negative price and a positive quantity");
            }
        }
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
