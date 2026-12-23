package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.NotificationPreferenceData;
import cat.udl.eps.softarch.demo.service.NotificationService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * NotificationService (#157). Calls go through BookingServiceStepDefs#run, so their outcome is
 * checked with its "The booking operation ..." steps.
 */
public class NotificationServiceStepDefs {

    private static final Map<String, Object> DATA = Map.of("bookingId", 157);

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final ObjectMapper mapper = new ObjectMapper();

    private List<Notification> sent = List.of();
    private List<Notification> obtained = List.of();

    public NotificationServiceStepDefs(BookingServiceStepDefs bookingServiceStepDefs,
                                       NotificationService notificationService,
                                       NotificationRepository notificationRepository,
                                       UserRepository userRepository) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.notificationService = notificationService;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    private Long userId(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    private static List<Notification.Channel> channels(String channels) {
        return Arrays.stream(channels.split(", ")).filter(name -> !name.isBlank())
                .map(Notification.Channel::valueOf).toList();
    }

    @When("The system sends a {string} notification to {string} by {string}")
    public void theSystemSends(String type, String email, String channels) {
        Long userId = userId(email);
        // The system (e.g. a scheduled job) has no authenticated user
        SecurityContextHolder.clearContext();
        bookingServiceStepDefs.run(() -> sent = notificationService.send(
                userId, Notification.Type.valueOf(type), DATA, channels(channels)));
    }

    @When("The system sends a mandatory {string} notification to {string}")
    public void theSystemSendsMandatory(String type, String email) {
        Long userId = userId(email);
        SecurityContextHolder.clearContext();
        bookingServiceStepDefs.run(() -> sent = notificationService.sendMandatory(
                userId, Notification.Type.valueOf(type), DATA));
    }

    @When("I mark as read with the service the notification titled {string}")
    public void iMarkAsRead(String title) {
        Long id = notificationRepository.findAllByTitle(title).getFirst().getId();
        bookingServiceStepDefs.run(() -> notificationService.markAsRead(id));
    }

    @When("I get with the service the notifications of {string}")
    public void iGetTheNotifications(String email) {
        Long userId = userId(email);
        bookingServiceStepDefs.run(() -> obtained = notificationService.getNotifications(userId));
    }

    @When("I update the notification preferences of {string} to")
    public void iUpdateThePreferences(String email, DataTable table) {
        Long userId = userId(email);
        List<NotificationPreferenceData> preferences = table.asMaps().stream()
                .map(row -> new NotificationPreferenceData(Notification.Type.valueOf(row.get("type")),
                        Notification.Channel.valueOf(row.get("channel")), Boolean.valueOf(row.get("enabled"))))
                .toList();
        bookingServiceStepDefs.run(() -> notificationService.updatePreferences(userId, preferences));
    }

    @Then("{string} has received {string} by {string}")
    public void hasReceived(String email, String type, String channels) {
        List<Notification.Channel> received = notificationRepository
                .findAllByUserOrderByCreatedAtDescIdDesc(userRepository.findByEmail(email).orElseThrow()).stream()
                .filter(notification -> notification.getType() == Notification.Type.valueOf(type))
                .map(Notification::getChannel).sorted().toList();
        assertEquals(channels(channels), received);
    }

    @And("The last sent notifications are unread, with title, body and the data sent")
    public void theLastSentNotificationsAreComplete() {
        assertFalse(sent.isEmpty());
        for (Notification notification : sent) {
            Notification stored = notificationRepository.findOneById(notification.getId()).orElseThrow();
            assertNull(stored.getReadAt());
            assertFalse(stored.getTitle().isBlank());
            assertFalse(stored.getBody().isBlank());
            assertEquals(DATA, mapper.readValue(stored.getData(), Map.class));
        }
    }

    @And("The notifications obtained are {string}")
    public void theNotificationsObtainedAre(String titles) {
        assertEquals(List.of(titles.split(", ")), obtained.stream().map(Notification::getTitle).toList());
    }
}
