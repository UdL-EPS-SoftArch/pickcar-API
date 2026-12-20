package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.IncidentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.hamcrest.Matchers.hasSize;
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

/**
 * Incident entity and repository (#142): reporting over REST and row-level access for the
 * booking's driver, the company owning the vehicle and ADMINs, plus the validation rules of
 * #145 that the IncidentEventHandler also enforces over REST. The IncidentService itself is
 * tested in IncidentServiceStepDefs.
 */
public class ManageIncidentStepDefs {

    private final StepDefs stepDefs;
    private final IncidentRepository incidentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    public ManageIncidentStepDefs(StepDefs stepDefs, IncidentRepository incidentRepository,
                                  BookingRepository bookingRepository, UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.incidentRepository = incidentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private Incident incidentOf(String email) {
        return incidentRepository.findAllByBooking(bookingOf(email)).stream().findFirst().orElseThrow();
    }

    private Incident reportedIncident() {
        String location = stepDefs.result.andReturn().getResponse().getHeader("Location");
        assertNotNull(location, "The response has no Location header");
        Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
        return incidentRepository.findOneById(id).orElseThrow();
    }

    private void postIncident(String body) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/incidents")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @Given("The booking of driver {string} has a {string} incident reported by {string}")
    public void theBookingHasAnIncident(String driverEmail, String type, String reporterEmail) {
        Incident incident = new Incident();
        incident.setBooking(bookingOf(driverEmail));
        incident.setReporter(userRepository.findByEmail(reporterEmail).orElseThrow());
        incident.setType(Incident.Type.valueOf(type));
        incident.setDescription("Incident reported by " + reporterEmail);
        incidentRepository.save(incident);
    }

    @When("I report a {string} incident described as {string} for the booking of driver {string}")
    public void iReportAnIncident(String type, String description, String email) throws Throwable {
        postIncident("{\"booking\":\"" + bookingOf(email).getUri() + "\","
                + "\"type\":\"" + type + "\",\"description\":\"" + description + "\"}");
    }

    @When("I report a {string} incident for the booking of driver {string} already resolved with a deduction of {int} cents")
    public void iReportAnAlreadyResolvedIncident(String type, String email, int deduction) throws Throwable {
        postIncident("{\"booking\":\"" + bookingOf(email).getUri() + "\","
                + "\"type\":\"" + type + "\",\"description\":\"Trying to resolve it myself\","
                + "\"status\":\"RESOLVED\",\"resolution\":\"Nothing to pay\","
                + "\"deductionAmountCents\":" + deduction + ","
                + "\"resolvedAt\":\"" + Instant.now() + "\"}");
    }

    @When("I report a {string} incident described as {string} with estimated cost {int} for the booking of driver {string}")
    public void iReportAnIncidentWithEstimatedCost(String type, String description, int cost, String email) throws Throwable {
        postIncident("{\"booking\":\"" + bookingOf(email).getUri() + "\","
                + "\"type\":\"" + type + "\",\"description\":\"" + description + "\","
                + "\"estimatedCostCents\":" + cost + "}");
    }

    @And("The reported incident has type {string}, status {string} and reporter {string}")
    public void theReportedIncidentHas(String type, String status, String reporterEmail) {
        Incident incident = reportedIncident();
        assertEquals(Incident.Type.valueOf(type), incident.getType());
        assertEquals(Incident.Status.valueOf(status), incident.getStatus());
        assertEquals(reporterEmail, incident.getReporter().getEmail());
        assertNotNull(incident.getCreatedAt());
    }

    @And("The reported incident has no resolution")
    public void theReportedIncidentHasNoResolution() {
        Incident incident = reportedIncident();
        assertNull(incident.getResolution());
        assertNull(incident.getDeductionAmountCents());
        assertNull(incident.getResolvedBy());
        assertNull(incident.getResolvedAt());
    }

    @And("There is no incident described as {string}")
    public void thereIsNoIncidentDescribedAs(String description) {
        assertTrue(incidentRepository.findAllByDescription(description).isEmpty());
    }

    @When("I retrieve the incident of the booking of driver {string}")
    public void iRetrieveTheIncident(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(incidentOf(email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I list the incidents")
    public void iListTheIncidents() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/incidents")
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I search the incidents of the booking of driver {string}")
    public void iSearchTheIncidentsOfTheBooking(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/incidents/search/findByBookingId")
                    .param("bookingId", bookingOf(email).getId().toString())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The incident list has {int} incidents")
    public void theIncidentListHas(int count) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$._embedded.incidents", hasSize(count)));
    }

    @When("I change the description of the incident of the booking of driver {string} to {string}")
    public void iChangeTheDescriptionOfTheIncident(String email, String description) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(incidentOf(email).getUri())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"description\":\"" + description + "\"}")
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I change the estimated cost of the incident of the booking of driver {string} to {int}")
    public void iChangeTheEstimatedCostOfTheIncident(String email, int cost) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(incidentOf(email).getUri())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"estimatedCostCents\":" + cost + "}")
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The incident of the booking of driver {string} has estimated cost {int}")
    public void theIncidentHasEstimatedCost(String email, int cost) {
        assertEquals(cost, incidentOf(email).getEstimatedCostCents());
    }

    @And("The incident of the booking of driver {string} is described as {string}")
    public void theIncidentIsDescribedAs(String email, String description) {
        assertEquals(description, incidentOf(email).getDescription());
    }

    @When("I try to delete the incident of the booking of driver {string}")
    public void iTryToDeleteTheIncident(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(incidentOf(email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }
}
