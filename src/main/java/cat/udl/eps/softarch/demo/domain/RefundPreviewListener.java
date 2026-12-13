package cat.udl.eps.softarch.demo.domain;

import cat.udl.eps.softarch.demo.domain.Booking.Status;
import cat.udl.eps.softarch.demo.service.BookingService;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Instant;

/**
 * Fills Booking#refundPreviewCents (#91): the refund a driver cancellation would get right
 * now, by the same rule as the cancellation itself (BookingService#policyRefundCents), so the
 * driver sees what they would get back before confirming. Bookings that can no longer be
 * cancelled (ACTIVE, COMPLETED, CANCELLED, EXPIRED) have no preview.
 * <p>
 * Created by Hibernate through Spring, like AuditingEntityListener; BookingService is looked
 * up lazily because it depends on the repositories that load bookings.
 */
public class RefundPreviewListener {

    private final ObjectProvider<BookingService> bookingService;

    public RefundPreviewListener(ObjectProvider<BookingService> bookingService) {
        this.bookingService = bookingService;
    }

    @PostLoad
    @PostPersist
    @PostUpdate
    public void fillRefundPreview(Booking booking) {
        Status status = booking.getStatus();
        boolean cancellable = status == Status.PENDING_PAYMENT || status == Status.CONFIRMED;
        booking.setRefundPreviewCents(cancellable
                ? bookingService.getObject().policyRefundCents(booking, status, Instant.now())
                : null);
    }
}
