package cat.udl.eps.softarch.demo.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically expires PENDING_PAYMENT bookings whose hold has passed, so their
 * vehicles become available again. The interval (milliseconds) is configured with
 * {@code pickcar.booking.expiry-check-ms}, every minute by default.
 */
@Component
@RequiredArgsConstructor
public class BookingExpiryJob {

    private final BookingService bookingService;

    @Scheduled(fixedDelayString = "${pickcar.booking.expiry-check-ms:60000}",
               initialDelayString = "${pickcar.booking.expiry-check-ms:60000}")
    public int expirePendingBookings() {
        return bookingService.expirePendingBookings();
    }
}
