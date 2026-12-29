package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.NotificationPreference;
import cat.udl.eps.softarch.demo.repository.NotificationPreferenceRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ManageNotificationPreferenceStepDefs {

    private final StepDefs stepDefs;
    private final NotificationPreferenceRepository preferenceRepository;
    private final UserRepository userRepository;

    public ManageNotificationPreferenceStepDefs(StepDefs stepDefs,
                                                NotificationPreferenceRepository preferenceRepository,
                                                UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.preferenceRepository = preferenceRepository;
        this.userRepository = userRepository;
    }

    private List<NotificationPreference> preferencesOf(String email) {
        return preferenceRepository.findAllByUser(userRepository.findByEmail(email).orElseThrow());
    }

    private String uriOfPreferenceOf(String email) {
        return preferencesOf(email).stream().findFirst().orElseThrow().getUri();
    }

    private void createPreference(Map<String, Object> preference) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/notificationPreferences")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(stepDefs.mapper.writeValueAsString(preference))
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @Given("{string} has the {string} notifications by {string} enabled")
    public void hasTheNotificationsEnabled(String email, String type, String channel) {
        savePreference(email, type, channel, true);
    }

    // Saved directly, so it can also disable a mandatory type
    @Given("{string} has the {string} notifications by {string} disabled")
    public void hasTheNotificationsDisabled(String email, String type, String channel) {
        savePreference(email, type, channel, false);
    }

    private void savePreference(String email, String type, String channel, boolean enabled) {
        NotificationPreference preference = new NotificationPreference();
        preference.setUser(userRepository.findByEmail(email).orElseThrow());
        preference.setType(Notification.Type.valueOf(type));
        preference.setChannel(Notification.Channel.valueOf(channel));
        preference.setEnabled(enabled);
        preferenceRepository.save(preference);
    }

    @When("I set a preference to disable the {string} notifications by {string}")
    public void iSetAPreference(String type, String channel) throws Throwable {
        createPreference(Map.of("type", type, "channel", channel, "enabled", false));
    }

    @When("I set a preference to enable the {string} notifications by {string}")
    public void iSetAPreferenceToEnable(String type, String channel) throws Throwable {
        createPreference(Map.of("type", type, "channel", channel, "enabled", true));
    }

    @When("I set a preference to disable the {string} notifications by {string} for {string}")
    public void iSetAPreferenceFor(String type, String channel, String email) throws Throwable {
        Map<String, Object> preference = new HashMap<>(Map.of("type", type, "channel", channel, "enabled", false));
        preference.put("user", userRepository.findByEmail(email).orElseThrow().getUri());
        createPreference(preference);
    }

    @When("I set a preference for the {string} notifications by {string} without stating whether it is enabled")
    public void iSetAPreferenceWithoutEnabled(String type, String channel) throws Throwable {
        createPreference(Map.of("type", type, "channel", channel));
    }

    @When("I list the notification preferences")
    public void iListTheNotificationPreferences() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/notificationPreferences")
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I retrieve the notification preference of {string}")
    public void iRetrieveTheNotificationPreference(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(uriOfPreferenceOf(email))
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I disable the notification preference of {string}")
    public void iDisableTheNotificationPreference(String email) throws Throwable {
        patchPreference(email, false);
    }

    @When("I enable the notification preference of {string}")
    public void iEnableTheNotificationPreference(String email) throws Throwable {
        patchPreference(email, true);
    }

    private void patchPreference(String email, boolean enabled) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(uriOfPreferenceOf(email))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(stepDefs.mapper.writeValueAsString(Map.of("enabled", enabled)))
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I delete the notification preference of {string}")
    public void iDeleteTheNotificationPreference(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(uriOfPreferenceOf(email))
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("{string} has a preference with {string} by {string} disabled")
    public void hasAPreferenceDisabled(String email, String type, String channel) {
        assertTrue(hasPreference(email, type, channel, false));
    }

    @And("{string} has a preference with {string} by {string} enabled")
    public void hasAPreferenceEnabled(String email, String type, String channel) {
        assertTrue(hasPreference(email, type, channel, true));
    }

    private boolean hasPreference(String email, String type, String channel, boolean enabled) {
        return preferencesOf(email).stream().anyMatch(preference ->
                preference.getType() == Notification.Type.valueOf(type)
                && preference.getChannel() == Notification.Channel.valueOf(channel)
                && preference.getEnabled() == enabled);
    }

    @And("{string} has {int} notification preferences")
    public void hasNotificationPreferences(String email, int count) {
        assertEquals(count, preferencesOf(email).size());
    }

    @And("The notification preference list has {int} preferences")
    public void theNotificationPreferenceListHas(int count) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$._embedded.notificationPreferences", hasSize(count)));
    }
}
