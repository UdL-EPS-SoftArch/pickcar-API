package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Booking.Status;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.BookingService;
import cat.udl.eps.softarch.demo.service.PaymentService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.rest.core.annotation.HandleAfterSave;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cancellation of a booking through the API (PATCH /bookings/{id} with status CANCELLED).
 * Who may cancel and which transitions are valid is checked by the BookingEventHandler and
 * the BookingRepository row filter (the driver of the booking or an ADMIN).
 * <p>
 * Before save it records who cancelled, when, and the refund by the cancellation policy
 * (BookingService#policyRefundCents). After save it refunds the charge and releases the
 * deposit hold (PaymentService#settleCancellation), which is idempotent, so saving a
 * cancelled booking again only settles what is missing. A new cancellation is also audited
 * and emailed to the driver (BookingService#recordCancellation, #94), once.
 */
@Component
@RepositoryEventHandler
public class CancellationEventHandler {

    final Logger logger = LoggerFactory.getLogger(Booking.class);

    /** Bookings cancelled by the save in progress on this thread, to record after save. */
    private static final ThreadLocal<Set<Long>> NEW_CANCELLATIONS = ThreadLocal.withInitial(HashSet::new);

    @PersistenceContext
    private EntityManager entityManager;

    private final BookingService bookingService;
    private final PaymentService paymentService;
    private final UserRepository userRepository;

    public CancellationEventHandler(BookingService bookingService, PaymentService paymentService,
                                    UserRepository userRepository) {
        this.bookingService = bookingService;
        this.paymentService = paymentService;
        this.userRepository = userRepository;
    }

    @HandleBeforeSave
    public void handleBookingPreSave(Booking booking) {
        if (booking.getId() == null || booking.getStatus() != Status.CANCELLED) {
            return;
        }
        Status persistedStatus = persistedStatus(booking.getId());
        // Not a cancellation, or an invalid one that BookingEventHandler rejects.
        if (persistedStatus == null || persistedStatus == Status.CANCELLED
                || !persistedStatus.canTransitionTo(Status.CANCELLED)) {
            return;
        }
        Instant now = Instant.now();
        User cancelledBy = userRepository.findByEmail(currentUsername()).orElse(null);
        int refundCents = bookingService.policyRefundCents(booking, persistedStatus, now);
        logger.info("Cancelling booking {} by {} with a refund of {} cents",
                booking.getId(), currentUsername(), refundCents);
        // The reason is read-only over JSON, so a cancellation through the API has none.
        bookingService.applyCancellation(booking, cancelledBy, null, refundCents, now);
        NEW_CANCELLATIONS.get().add(booking.getId());
    }

    @HandleAfterSave
    public void handleBookingPostSave(Booking booking) {
        boolean newCancellation = NEW_CANCELLATIONS.get().remove(booking.getId());
        if (NEW_CANCELLATIONS.get().isEmpty()) {
            NEW_CANCELLATIONS.remove();
        }
        if (booking.getStatus() != Status.CANCELLED) {
            return;
        }
        List<?> payments = paymentService.settleCancellation(booking);
        if (!payments.isEmpty()) {
            logger.info("Settled cancellation of booking {} with {} payment(s)", booking.getId(), payments.size());
        }
        if (newCancellation) {
            bookingService.recordCancellation(booking);
        }
    }

    private Status persistedStatus(Long id) {
        List<Status> statuses = entityManager
                .createQuery("SELECT b.status FROM Booking b WHERE b.id = :id", Status.class)
                .setParameter("id", id)
                // Do not flush the dirty entity we are about to update.
                .setFlushMode(FlushModeType.COMMIT)
                .getResultList();
        return statuses.isEmpty() ? null : statuses.get(0);
    }

    private static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}
