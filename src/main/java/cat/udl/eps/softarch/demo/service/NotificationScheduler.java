package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Predicate;

/**
 * Periodically reminds the drivers of the pickup of their CONFIRMED bookings, from 24 hours
 * before it, and of the return of their ACTIVE ones, from 2 hours before it (#158). Each
 * booking gets each notice once, also if it was confirmed when less than that was left. The
 * interval (milliseconds) is configured with {@code pickcar.notifications.check-ms}, every
 * minute by default.
 */
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    private static final Logger logger = LoggerFactory.getLogger(NotificationScheduler.class);
    private static final Duration PICKUP_REMINDER = Duration.ofHours(24);
    private static final Duration RETURN_NOTICE = Duration.ofHours(2);

    private final BookingRepository bookingRepository;
    private final EventNotificationService eventNotificationService;

    @Scheduled(fixedDelayString = "${pickcar.notifications.check-ms:60000}",
               initialDelayString = "${pickcar.notifications.check-ms:60000}")
    public void sendPickupReminders() {
        Instant now = Instant.now();
        sendEach(bookingRepository.findIdsToRemindPickup(now, now.plus(PICKUP_REMINDER)),
                eventNotificationService::remindPickup, "pickup reminder");
    }

    @Scheduled(fixedDelayString = "${pickcar.notifications.check-ms:60000}",
               initialDelayString = "${pickcar.notifications.check-ms:60000}")
    public void sendReturnNotices() {
        Instant now = Instant.now();
        sendEach(bookingRepository.findIdsToNoticeReturn(now, now.plus(RETURN_NOTICE)),
                eventNotificationService::noticeReturn, "return notice");
    }

    /** Each booking in its own transaction: a failure is retried in the next run and does not stop the others. */
    private static void sendEach(List<Long> bookingIds, Predicate<Long> send, String what) {
        int sent = 0;
        for (Long bookingId : bookingIds) {
            try {
                if (send.test(bookingId)) {
                    sent++;
                }
            } catch (RuntimeException e) {
                logger.error("Could not send the {} of booking {}", what, bookingId, e);
            }
        }
        if (sent > 0) {
            logger.info("Sent the {} of {} booking(s)", what, sent);
        }
    }
}
