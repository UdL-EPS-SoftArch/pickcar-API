package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.audit.Audited;
import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.domain.Payment.Status;
import cat.udl.eps.softarch.demo.domain.Payment.Type;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.IncidentRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Money movements of a booking at the payment provider (PaymentGateway): the rental
 * charge, the deposit hold and its capture or release, and refunds. Every attempt is
 * stored as a Payment, SUCCEEDED or FAILED; a declined payment is returned, not thrown.
 * <p>
 * Duplicate submissions are idempotent: a charge repeated with the same idempotency key
 * returns the first attempt, and a booking is never charged, held, captured or released
 * twice; the existing successful payment is returned instead.
 * <p>
 * Callers must be authenticated; a driver can only act on their own bookings and an ADMIN
 * on any. Capturing a deposit is ADMIN-only.
 * <p>
 * The deposit of a returned booking is kept while any of its incidents is OPEN or
 * UNDER_REVIEW, and settled once all are RESOLVED (#146): the deductions decided by an ADMIN
 * are captured from the hold and the rest is released. Errors follow the other services:
 * IllegalArgumentException for invalid input, IllegalStateException for business rules,
 * EntityNotFoundException for missing (or not visible) bookings and payments, and
 * AccessDeniedException for forbidden actions.
 */
@Service
public class PaymentService {

    /** Incidents that keep the deposit of their booking held (#146). */
    private static final Set<Incident.Status> UNRESOLVED = EnumSet.of(Incident.Status.OPEN, Incident.Status.UNDER_REVIEW);

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final IncidentRepository incidentRepository;
    private final PaymentGateway paymentGateway;
    private final EventNotificationService eventNotificationService;

    public PaymentService(PaymentRepository paymentRepository, BookingRepository bookingRepository,
                          IncidentRepository incidentRepository, PaymentGateway paymentGateway,
                          EventNotificationService eventNotificationService) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.incidentRepository = incidentRepository;
        this.paymentGateway = paymentGateway;
        this.eventNotificationService = eventNotificationService;
    }

    /**
     * Charges the rental of a PENDING_PAYMENT booking. Repeating the call with the same
     * idempotency key returns the first payment (succeeded or failed) without charging
     * again, and a booking that was already charged returns its successful charge.
     *
     * @param idempotencyKey optional key chosen by the client for this submission
     * @throws IllegalArgumentException if the amount is not positive or no payment method is given
     * @throws IllegalStateException    if the key was used for another payment, the booking is not PENDING_PAYMENT
     *                                  or its payment hold has expired
     * @throws EntityNotFoundException  if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Payment processPayment(Long bookingId, int amountCents, String paymentMethodId, String idempotencyKey) {
        Booking booking = getOwnBooking(bookingId);
        validateAmount(amountCents);
        validatePaymentMethod(paymentMethodId);
        String key = idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey;

        if (key != null) {
            Optional<Payment> sameKey = paymentRepository.findByIdempotencyKey(key);
            if (sameKey.isPresent()) {
                Payment existing = sameKey.get();
                if (existing.getType() != Type.CHARGE
                        || !Objects.equals(existing.getBooking().getId(), booking.getId())
                        || existing.getAmountCents() != amountCents) {
                    throw new IllegalStateException(
                            "The idempotency key has already been used for a different payment");
                }
                return existing;
            }
        }
        Optional<Payment> charged = findSucceeded(booking, Type.CHARGE);
        if (charged.isPresent()) {
            return charged.get();
        }
        if (booking.getStatus() != Booking.Status.PENDING_PAYMENT) {
            throw new IllegalStateException("Only PENDING_PAYMENT bookings can be paid");
        }
        checkHoldNotExpired(booking);

        PaymentGateway.Result result = paymentGateway.charge(amountCents, paymentMethodId, key);
        Payment payment = record(booking, Type.CHARGE, amountCents, result);
        payment.setIdempotencyKey(key);
        return paymentRepository.save(payment);
    }

    /**
     * Holds the deposit of a PENDING_PAYMENT or CONFIRMED booking on the payment method.
     * A booking whose deposit is already held returns the existing hold.
     *
     * @throws IllegalArgumentException if the amount is not positive or no payment method is given
     * @throws IllegalStateException    if the booking is not PENDING_PAYMENT or CONFIRMED, or its payment hold has expired
     * @throws EntityNotFoundException  if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Payment authorizeDeposit(Long bookingId, int amountCents, String paymentMethodId) {
        Booking booking = getOwnBooking(bookingId);
        validateAmount(amountCents);
        validatePaymentMethod(paymentMethodId);

        Optional<Payment> held = findSucceeded(booking, Type.DEPOSIT_HOLD);
        if (held.isPresent()) {
            return held.get();
        }
        if (booking.getStatus() != Booking.Status.PENDING_PAYMENT
                && booking.getStatus() != Booking.Status.CONFIRMED) {
            throw new IllegalStateException("Only PENDING_PAYMENT or CONFIRMED bookings can hold a deposit");
        }
        checkHoldNotExpired(booking);

        PaymentGateway.Result result = paymentGateway.authorize(amountCents, paymentMethodId);
        return paymentRepository.save(record(booking, Type.DEPOSIT_HOLD, amountCents, result));
    }

    /**
     * Charges the whole deposit hold of a booking, e.g. after an incident. ADMIN only.
     * A deposit already captured returns the existing capture.
     *
     * @throws IllegalStateException   if the booking has no deposit hold or it was released
     * @throws EntityNotFoundException if the booking does not exist
     */
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    @Audited(action = "CAPTURE_DEPOSIT", entityType = "Payment")
    public Payment captureDepositHold(Long bookingId) {
        Booking booking = getOwnBooking(bookingId);
        Payment hold = getDepositHold(booking);
        Optional<Payment> captured = findSucceeded(booking, Type.DEPOSIT_CAPTURE);
        if (captured.isPresent()) {
            return captured.get();
        }
        if (findSucceeded(booking, Type.DEPOSIT_RELEASE).isPresent()) {
            throw new IllegalStateException("The deposit hold has already been released");
        }

        PaymentGateway.Result result = paymentGateway.capture(hold.getProviderTransactionId(), hold.getAmountCents());
        return paymentRepository.save(record(booking, Type.DEPOSIT_CAPTURE, hold.getAmountCents(), result));
    }

    /**
     * Cancels the deposit hold of a booking so nothing is charged, e.g. after check-out or
     * a cancellation. A deposit already released returns the existing release.
     *
     * @throws IllegalStateException   if the booking has no deposit hold or it was captured
     * @throws EntityNotFoundException if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Payment releaseDepositHold(Long bookingId) {
        Booking booking = getOwnBooking(bookingId);
        Payment hold = getDepositHold(booking);
        Optional<Payment> released = findSucceeded(booking, Type.DEPOSIT_RELEASE);
        if (released.isPresent()) {
            return released.get();
        }
        if (findSucceeded(booking, Type.DEPOSIT_CAPTURE).isPresent()) {
            throw new IllegalStateException("The deposit hold has already been captured");
        }

        PaymentGateway.Result result = paymentGateway.release(hold.getProviderTransactionId());
        return recordRelease(booking, hold.getAmountCents(), result);
    }

    /**
     * Refunds part or all of a successful charge. The refunds of a booking can never add
     * up to more than its charge.
     *
     * @throws IllegalArgumentException if the amount is not positive
     * @throws IllegalStateException    if the payment is not a successful charge or the refund exceeds what is left
     * @throws EntityNotFoundException  if the payment does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Payment refund(int amountCents, Long paymentId) {
        Payment charge = paymentRepository.findOneById(paymentId)
                .filter(p -> isOwnBooking(p.getBooking()))
                .orElseThrow(() -> new EntityNotFoundException("Payment not found with id: " + paymentId));
        validateAmount(amountCents);
        if (charge.getType() != Type.CHARGE || charge.getStatus() != Status.SUCCEEDED) {
            throw new IllegalStateException("Only successful charges can be refunded");
        }
        Booking booking = charge.getBooking();
        int refunded = paymentRepository.findAllByBookingAndTypeAndStatus(booking, Type.REFUND, Status.SUCCEEDED)
                .stream().mapToInt(Payment::getAmountCents).sum();
        if (refunded + amountCents > charge.getAmountCents()) {
            throw new IllegalStateException("The refund exceeds the amount left to refund");
        }

        PaymentGateway.Result result = paymentGateway.refund(charge.getProviderTransactionId(), amountCents);
        return paymentRepository.save(record(booking, Type.REFUND, amountCents, result));
    }

    /**
     * Settles the money of a CANCELLED booking (#90): refunds its {@code refundAmountCents}
     * against its successful charge and releases its deposit hold. Internal operation: the
     * callers (BookingService, CompanyCancellationService and CancellationEventHandler) have
     * already checked who may cancel, so it does not check the caller's ownership.
     * <p>
     * It is idempotent, so settling again (e.g. after a provider error) only moves what is
     * missing: refunds already made count towards the refund, and the refunds never exceed
     * the charge. A booking that was never charged gets no REFUND payment, and a deposit that
     * was never held, or was already captured or released, is not released.
     *
     * @return the payments created, SUCCEEDED or FAILED; empty if nothing had to be settled
     * @throws IllegalStateException if the booking is not CANCELLED
     */
    @Transactional
    public List<Payment> settleCancellation(Booking booking) {
        if (booking.getStatus() != Booking.Status.CANCELLED) {
            throw new IllegalStateException("Only CANCELLED bookings can be settled");
        }
        List<Payment> created = new ArrayList<>();

        int refundCents = booking.getRefundAmountCents() == null ? 0 : booking.getRefundAmountCents();
        Optional<Payment> charge = findSucceeded(booking, Type.CHARGE);
        if (refundCents > 0 && charge.isPresent()) {
            int refunded = paymentRepository.findAllByBookingAndTypeAndStatus(booking, Type.REFUND, Status.SUCCEEDED)
                    .stream().mapToInt(Payment::getAmountCents).sum();
            int amountCents = Math.min(refundCents, charge.get().getAmountCents()) - refunded;
            if (amountCents > 0) {
                PaymentGateway.Result result = paymentGateway.refund(charge.get().getProviderTransactionId(), amountCents);
                created.add(paymentRepository.save(record(booking, Type.REFUND, amountCents, result)));
            }
        }

        releaseHeldDeposit(booking).ifPresent(created::add);
        return created;
    }

    /**
     * Settles the deposit of a COMPLETED booking (#106, #146), after its check-out or the
     * resolution of its last incident. Internal operation, like {@link #settleCancellation}:
     * the callers (InspectionService#checkOut and IncidentService#resolveIncident) have
     * already checked who may act.
     * <p>
     * While any incident of the booking is OPEN or UNDER_REVIEW the deposit stays held and
     * nothing is settled. Otherwise the deductions of its RESOLVED incidents are captured
     * from the hold and the rest is released; without deductions the whole hold is released.
     * <p>
     * It is idempotent: a deposit that was never held, or was already captured or released,
     * is not settled again.
     *
     * @return the payments created, SUCCEEDED or FAILED; empty if nothing had to be settled
     * @throws IllegalStateException if the booking is not COMPLETED
     */
    @Transactional
    public List<Payment> settleReturn(Booking booking) {
        if (booking.getStatus() != Booking.Status.COMPLETED) {
            throw new IllegalStateException("Only COMPLETED bookings can be settled on return");
        }
        if (incidentRepository.existsByBookingAndStatusIn(booking, UNRESOLVED)) {
            return List.of();
        }
        long deductionCents = incidentRepository.sumResolvedDeductions(booking);
        if (deductionCents == 0) {
            return releaseHeldDeposit(booking).map(List::of).orElse(List.of());
        }
        return captureDeduction(booking, deductionCents);
    }

    /**
     * The deposit hold that {@link #settleReturn} keeps because an incident of the booking is
     * OPEN or UNDER_REVIEW; empty if there is none, or no deposit is held.
     */
    public Optional<Payment> findRetainedDeposit(Booking booking) {
        if (!incidentRepository.existsByBookingAndStatusIn(booking, UNRESOLVED) || isDepositSettled(booking)) {
            return Optional.empty();
        }
        return findSucceeded(booking, Type.DEPOSIT_HOLD);
    }

    /**
     * Checks that a deduction can be taken from the deposit of a booking (#146): it needs a
     * deposit still held, and the deductions of its RESOLVED incidents plus this one cannot
     * exceed the hold. A deduction of 0 is always accepted.
     *
     * @throws IllegalStateException if there is no deposit held or the deductions exceed it
     */
    public void checkDeduction(Booking booking, int deductionCents) {
        if (deductionCents == 0) {
            return;
        }
        Optional<Payment> hold = findSucceeded(booking, Type.DEPOSIT_HOLD);
        if (hold.isEmpty() || isDepositSettled(booking)) {
            throw new IllegalStateException("The booking has no deposit held to deduct from");
        }
        if (incidentRepository.sumResolvedDeductions(booking) + deductionCents > hold.get().getAmountCents()) {
            throw new IllegalStateException("The deductions exceed the deposit held");
        }
    }

    /**
     * Captures the deduction from the deposit hold and records the release of the rest. A
     * partial capture makes the provider release what is not captured (Stripe cancels the
     * remainder of the PaymentIntent), so the release is recorded without another call.
     */
    private List<Payment> captureDeduction(Booking booking, long deductionCents) {
        Optional<Payment> hold = findSucceeded(booking, Type.DEPOSIT_HOLD);
        if (hold.isEmpty() || isDepositSettled(booking)) {
            return List.of();
        }
        int heldCents = hold.get().getAmountCents();
        int captureCents = (int) Math.min(deductionCents, heldCents);
        PaymentGateway.Result result = paymentGateway.capture(hold.get().getProviderTransactionId(), captureCents);
        List<Payment> created = new ArrayList<>();
        created.add(paymentRepository.save(record(booking, Type.DEPOSIT_CAPTURE, captureCents, result)));
        if (result.succeeded() && captureCents < heldCents) {
            String holdId = hold.get().getProviderTransactionId();
            PaymentGateway.Result remainder = new PaymentGateway.Result(true, holdId == null ? null : holdId + ":remainder");
            created.add(recordRelease(booking, heldCents - captureCents, remainder));
        }
        return created;
    }

    private boolean isDepositSettled(Booking booking) {
        return findSucceeded(booking, Type.DEPOSIT_RELEASE).isPresent()
                || findSucceeded(booking, Type.DEPOSIT_CAPTURE).isPresent();
    }

    /** Releases the deposit hold of a booking if it is held and was neither captured nor released. */
    private Optional<Payment> releaseHeldDeposit(Booking booking) {
        Optional<Payment> hold = findSucceeded(booking, Type.DEPOSIT_HOLD);
        if (hold.isEmpty() || isDepositSettled(booking)) {
            return Optional.empty();
        }
        PaymentGateway.Result result = paymentGateway.release(hold.get().getProviderTransactionId());
        return Optional.of(recordRelease(booking, hold.get().getAmountCents(), result));
    }

    /** Stores a release of the deposit and, if it succeeded, notifies the driver (#158). */
    private Payment recordRelease(Booking booking, int amountCents, PaymentGateway.Result result) {
        Payment release = paymentRepository.save(record(booking, Type.DEPOSIT_RELEASE, amountCents, result));
        if (release.getStatus() == Status.SUCCEEDED) {
            eventNotificationService.depositReleased(booking, amountCents);
        }
        return release;
    }

    private static Payment record(Booking booking, Type type, int amountCents, PaymentGateway.Result result) {
        Payment payment = new Payment();
        payment.setBooking(booking);
        payment.setType(type);
        payment.setAmountCents(amountCents);
        payment.setStatus(result.succeeded() ? Status.SUCCEEDED : Status.FAILED);
        payment.setProviderTransactionId(result.transactionId());
        return payment;
    }

    private Optional<Payment> findSucceeded(Booking booking, Type type) {
        return paymentRepository.findAllByBookingAndTypeAndStatus(booking, type, Status.SUCCEEDED)
                .stream().findFirst();
    }

    private Payment getDepositHold(Booking booking) {
        return findSucceeded(booking, Type.DEPOSIT_HOLD)
                .orElseThrow(() -> new IllegalStateException("The booking has no authorized deposit hold"));
    }

    /**
     * A PENDING_PAYMENT booking whose hold has passed can no longer be paid, even before
     * BookingExpiryJob moves it to EXPIRED (same rule as BookingService#confirmBooking).
     */
    private static void checkHoldNotExpired(Booking booking) {
        if (booking.getStatus() == Booking.Status.PENDING_PAYMENT && booking.getHoldExpiresAt() != null
                && !booking.getHoldExpiresAt().isAfter(Instant.now())) {
            throw new IllegalStateException("The payment hold of this booking has expired");
        }
    }

    private static void validateAmount(int amountCents) {
        if (amountCents <= 0) {
            throw new IllegalArgumentException("The amount must be positive");
        }
    }

    private static void validatePaymentMethod(String paymentMethodId) {
        if (paymentMethodId == null || paymentMethodId.isBlank()) {
            throw new IllegalArgumentException("A payment method is required");
        }
    }

    /** Another driver's booking is reported as not found, like the REST row filter does. */
    private Booking getOwnBooking(Long bookingId) {
        return bookingRepository.findOneById(bookingId)
                .filter(this::isOwnBooking)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + bookingId));
    }

    private boolean isOwnBooking(Booking booking) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        return admin || booking.getDriver().getEmail().equals(authentication.getName());
    }
}
