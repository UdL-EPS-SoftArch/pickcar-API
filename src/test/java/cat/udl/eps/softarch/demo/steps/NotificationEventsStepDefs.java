package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.NotificationScheduler;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Notifications sent by the scheduler and by the events of the platform (#158, #161). What each user
 * has received is checked with the steps of NotificationServiceStepDefs.
 */
public class NotificationEventsStepDefs {

    private final NotificationScheduler notificationScheduler;
    private final BookingRepository bookingRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final ObjectMapper mapper = new ObjectMapper();

    public NotificationEventsStepDefs(NotificationScheduler notificationScheduler, BookingRepository bookingRepository,
                                      NotificationRepository notificationRepository, UserRepository userRepository) {
        this.notificationScheduler = notificationScheduler;
        this.bookingRepository = bookingRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Given("The booking of driver {string} is {string} with return in {int} minutes")
    public void theBookingReturnsIn(String email, String status, int minutes) {
        Booking booking = bookingRepository.findAllByDriver(userRepository.findByEmail(email).orElseThrow()).getFirst();
        Instant returnTime = Instant.now().plus(minutes, ChronoUnit.MINUTES);
        booking.setPickupTime(returnTime.minus(2, ChronoUnit.DAYS));
        booking.setReturnTime(returnTime);
        booking.setStatus(Booking.Status.valueOf(status));
        bookingRepository.save(booking);
    }

    /** Changes only the period, so a booking can be confirmed afterwards with little time left. */
    @Given("The pickup of the booking of driver {string} is in {int} hours")
    public void thePickupIsIn(String email, int hours) {
        Booking booking = bookingRepository.findAllByDriver(userRepository.findByEmail(email).orElseThrow()).getFirst();
        Instant pickup = Instant.now().plus(hours, ChronoUnit.HOURS);
        booking.setPickupTime(pickup);
        booking.setReturnTime(pickup.plus(2, ChronoUnit.DAYS));
        bookingRepository.save(booking);
    }

    @When("The notification scheduler runs")
    public void theNotificationSchedulerRuns() {
        // The scheduler has no authenticated user
        SecurityContextHolder.clearContext();
        notificationScheduler.sendPickupReminders();
        notificationScheduler.sendReturnNotices();
    }

    @And("The {string} notifications of {string} have {string} {string}")
    public void theNotificationsHave(String type, String email, String key, String value) {
        notificationRepository.findAllByUserOrderByCreatedAtDescIdDesc(userRepository.findByEmail(email).orElseThrow())
                .stream().filter(notification -> notification.getType() == Notification.Type.valueOf(type))
                .forEach(notification ->
                        assertEquals(value, mapper.readTree(notification.getData()).path(key).asString()));
    }

    @And("The {string} notifications of {string} have the current date as {string}")
    public void theNotificationsHaveTheCurrentDate(String type, String email, String key) {
        Instant now = Instant.now();
        notificationRepository.findAllByUserOrderByCreatedAtDescIdDesc(userRepository.findByEmail(email).orElseThrow())
                .stream().filter(notification -> notification.getType() == Notification.Type.valueOf(type))
                .forEach(notification -> {
                    Instant date = Instant.parse(mapper.readTree(notification.getData()).path(key).asString());
                    assertFalse(date.isAfter(now));
                    assertTrue(date.isAfter(now.minus(1, ChronoUnit.MINUTES)));
                });
    }
}
