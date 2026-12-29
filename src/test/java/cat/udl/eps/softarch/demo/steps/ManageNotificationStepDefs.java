package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ManageNotificationStepDefs {

    private static final String BODY = "Notification body";
    private static final String DATA = "{\"bookingId\":1}";

    private final StepDefs stepDefs;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public ManageNotificationStepDefs(StepDefs stepDefs, NotificationRepository notificationRepository,
                                      UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    private Notification notificationTitled(String title) {
        return notificationRepository.findAllByTitle(title).stream().findFirst().orElseThrow();
    }

    private void patchNotification(String title, Map<String, String> changes) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(notificationTitled(title).getUri())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(stepDefs.mapper.writeValueAsString(changes))
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @Given("There is a {string} notification titled {string} for {string}")
    public void thereIsANotification(String type, String title, String email) {
        Notification notification = new Notification();
        notification.setUser(userRepository.findByEmail(email).orElseThrow());
        notification.setType(Notification.Type.valueOf(type));
        notification.setTitle(title);
        notification.setBody(BODY);
        notification.setData(DATA);
        notification.setChannel(Notification.Channel.EMAIL);
        notificationRepository.save(notification);
    }

    @When("I create a {string} notification titled {string} by {string} for {string}")
    public void iCreateANotification(String type, String title, String channel, String email) throws Throwable {
        Map<String, String> notification = Map.of(
                "user", userRepository.findByEmail(email).orElseThrow().getUri(),
                "type", type,
                "title", title,
                "body", BODY,
                "data", DATA,
                "channel", channel);
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/notifications")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(stepDefs.mapper.writeValueAsString(notification))
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I list the notifications")
    public void iListTheNotifications() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/notifications")
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I list my unread notifications by {string}")
    public void iListMyUnreadNotifications(String channel) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/notifications/search/findUnread")
                    .param("channel", channel)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I retrieve the notification titled {string}")
    public void iRetrieveTheNotification(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(notificationTitled(title).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I mark as read the notification titled {string}")
    public void iMarkAsReadTheNotification(String title) throws Throwable {
        patchNotification(title, Map.of("readAt", Instant.now().toString()));
    }

    @When("I change the {string} of the notification titled {string} to {string}")
    public void iChangeTheNotification(String field, String title, String value) throws Throwable {
        patchNotification(title, Map.of(field, value));
    }

    @When("I try to delete the notification titled {string}")
    public void iTryToDeleteTheNotification(String title) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(notificationTitled(title).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The new notification is an unread {string} by {string} for {string}")
    public void theNewNotificationIs(String type, String channel, String email) {
        String location = stepDefs.result.andReturn().getResponse().getHeader("Location");
        assertNotNull(location);
        Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
        Notification notification = notificationRepository.findOneById(id).orElseThrow();
        assertEquals(Notification.Type.valueOf(type), notification.getType());
        assertEquals(Notification.Channel.valueOf(channel), notification.getChannel());
        assertEquals(email, notification.getUser().getEmail());
        assertEquals(DATA, notification.getData());
        assertNotNull(notification.getCreatedAt());
        assertNull(notification.getReadAt());
    }

    @And("There is no notification titled {string}")
    public void thereIsNoNotification(String title) {
        assertTrue(notificationRepository.findAllByTitle(title).isEmpty());
    }

    @And("The notification list has only the titles {string}")
    public void theNotificationListHasOnly(String titles) throws Throwable {
        stepDefs.result.andExpect(
                jsonPath("$._embedded.notifications[*].title", containsInAnyOrder(titles.split(", "))));
    }

    @And("The notification list has in this order the titles {string}")
    public void theNotificationListHasInOrder(String titles) throws Throwable {
        stepDefs.result.andExpect(
                jsonPath("$._embedded.notifications[*].title", contains(titles.split(", "))));
    }

    @And("The unread count is {int}")
    public void theUnreadCountIs(int count) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$.page.totalElements").value(count));
    }

    @And("The notification titled {string} is read")
    public void theNotificationIsRead(String title) {
        assertNotNull(notificationTitled(title).getReadAt());
    }

    @And("The notification titled {string} is unread")
    public void theNotificationIsUnread(String title) {
        assertNull(notificationTitled(title).getReadAt());
    }

    @And("The notification titled {string} is unchanged")
    public void theNotificationIsUnchanged(String title) {
        Notification notification = notificationTitled(title);
        assertEquals(Notification.Type.BOOKING_CONFIRMED, notification.getType());
        assertEquals(Notification.Channel.EMAIL, notification.getChannel());
        assertEquals(BODY, notification.getBody());
        assertEquals(DATA, notification.getData());
    }
}
