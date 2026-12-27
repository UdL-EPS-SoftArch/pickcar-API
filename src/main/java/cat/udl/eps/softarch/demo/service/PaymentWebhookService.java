package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.domain.Payment.Status;
import cat.udl.eps.softarch.demo.domain.Payment.Type;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Applies the payment status updates that a payment provider reports by webhook (see
 * StripeWebhookService) to the Payment with that provider transaction id. Only the
 * Payment changes: confirming or cancelling its Booking stays with the BookingService.
 * <p>
 * Providers may deliver an event more than once and in any order, so an update is
 * ignored when the payment already has a final status: a succeeded charge, hold, capture
 * or release cannot fail afterwards, and a failed refund cannot succeed. A refund recorded
 * as SUCCEEDED while still pending at the provider can still fail. Every change is audited,
 * and the driver is notified when the release of their deposit succeeds (#158).
 * <p>
 * Webhooks are system operations: they run without an authenticated user, authenticated
 * by the provider's signature instead.
 */
@Service
public class PaymentWebhookService {

    /** What a status update did to the payment it refers to. */
    public enum Outcome {
        /** The payment status changed. */
        UPDATED,
        /** The payment already had that status, e.g. a repeated event. */
        UNCHANGED,
        /** No payment has that transaction id, or its status is already final. */
        IGNORED
    }

    private static final Logger logger = LoggerFactory.getLogger(PaymentWebhookService.class);

    private final PaymentRepository paymentRepository;
    private final AuditService auditService;
    private final EventNotificationService eventNotificationService;

    public PaymentWebhookService(PaymentRepository paymentRepository, AuditService auditService,
                                 EventNotificationService eventNotificationService) {
        this.paymentRepository = paymentRepository;
        this.auditService = auditService;
        this.eventNotificationService = eventNotificationService;
    }

    /**
     * Sets the status reported by the provider on the payment with the given transaction id.
     *
     * @throws IllegalArgumentException if the transaction id or the status is missing, or the status is PENDING
     */
    @Transactional
    public Outcome updateStatus(String providerTransactionId, Status status) {
        if (providerTransactionId == null || providerTransactionId.isBlank() || status == null) {
            throw new IllegalArgumentException("A provider transaction id and a status are required");
        }
        if (status == Status.PENDING) {
            throw new IllegalArgumentException("A payment cannot go back to PENDING");
        }
        Optional<Payment> found = paymentRepository.findByProviderTransactionId(providerTransactionId);
        if (found.isEmpty()) {
            logger.info("Ignoring a status update for unknown payment transaction {}", providerTransactionId);
            return Outcome.IGNORED;
        }
        Payment payment = found.get();
        Status previous = payment.getStatus();
        if (previous == status) {
            return Outcome.UNCHANGED;
        }
        if (isFinal(payment)) {
            logger.info("Ignoring status {} for payment {}: it is already {}", status, payment.getId(), previous);
            return Outcome.IGNORED;
        }
        payment.setStatus(status);
        paymentRepository.save(payment);
        auditService.logStatusChange("Payment", payment.getId(), previous, status);
        if (payment.getType() == Type.DEPOSIT_RELEASE && status == Status.SUCCEEDED) {
            eventNotificationService.depositReleased(payment.getBooking(), payment.getAmountCents());
        }
        return Outcome.UPDATED;
    }

    private static boolean isFinal(Payment payment) {
        return payment.getType() == Type.REFUND
                ? payment.getStatus() == Status.FAILED
                : payment.getStatus() == Status.SUCCEEDED;
    }
}
