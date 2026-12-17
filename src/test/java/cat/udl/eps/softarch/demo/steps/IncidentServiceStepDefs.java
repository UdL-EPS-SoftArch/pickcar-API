package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.IncidentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.IncidentService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * IncidentService (#144, #145): reporting by the driver or the company, review and resolution
 * by an ADMIN. Calls go through BookingServiceStepDefs#run, so their outcome is checked with
 * its "The booking operation ..." steps.
 */
public class IncidentServiceStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final IncidentService incidentService;
    private final IncidentRepository incidentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ObjectMapper mapper = new ObjectMapper();

    private Incident reported;

    public IncidentServiceStepDefs(BookingServiceStepDefs bookingServiceStepDefs, IncidentService incidentService,
                                   IncidentRepository incidentRepository, BookingRepository bookingRepository,
                                   UserRepository userRepository) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.incidentService = incidentService;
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

    private Long userId(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    private Incident lastReported() {
        assertNotNull(reported, "No incident was reported");
        return incidentRepository.findOneById(reported.getId()).orElseThrow();
    }

    private static List<String> photos(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> "incidents/photo-" + i + ".jpg").toList();
    }

    @When("I report as driver a {string} incident described as {string} with {int} photos for the booking of driver {string}")
    public void iReportAsDriver(String type, String description, int photos, String email) {
        Long bookingId = bookingOf(email).getId();
        reported = null;
        bookingServiceStepDefs.run(() -> reported = incidentService.reportIncidentDriver(
                bookingId, Incident.Type.valueOf(type), description, photos(photos)));
    }

    @When("I report as company a {string} incident described as {string} with estimated cost {int} for the booking of driver {string}")
    public void iReportAsCompany(String type, String description, int cost, String email) {
        Long bookingId = bookingOf(email).getId();
        reported = null;
        bookingServiceStepDefs.run(() -> reported = incidentService.reportIncidentCompany(
                bookingId, Incident.Type.valueOf(type), description, List.of(), cost));
    }

    @Then("The last reported incident has type {string}, status {string}, reporter {string} and {int} photos")
    public void theLastReportedIncidentHas(String type, String status, String reporterEmail, int photos) {
        Incident incident = lastReported();
        assertEquals(Incident.Type.valueOf(type), incident.getType());
        assertEquals(Incident.Status.valueOf(status), incident.getStatus());
        assertEquals(reporterEmail, incident.getReporter().getEmail());
        assertNotNull(incident.getCreatedAt());
        int stored = incident.getPhotos() == null ? 0 : mapper.readValue(incident.getPhotos(), List.class).size();
        assertEquals(photos, stored);
    }

    @And("The last reported incident has no estimated cost")
    public void theLastReportedIncidentHasNoEstimatedCost() {
        assertNull(lastReported().getEstimatedCostCents());
    }

    @And("The last reported incident has estimated cost {int}")
    public void theLastReportedIncidentHasEstimatedCost(int cost) {
        assertEquals(cost, lastReported().getEstimatedCostCents());
    }

    @Given("The incident of the booking of driver {string} is under review")
    public void theIncidentIsUnderReview(String email) {
        Incident incident = incidentOf(email);
        incident.setStatus(Incident.Status.UNDER_REVIEW);
        incidentRepository.save(incident);
    }

    @When("I take for review the incident of the booking of driver {string} as admin {string}")
    public void iTakeForReview(String email, String adminEmail) {
        Long incidentId = incidentOf(email).getId();
        Long adminId = userId(adminEmail);
        bookingServiceStepDefs.run(() -> incidentService.takeForReview(incidentId, adminId));
    }

    @When("I resolve the incident of the booking of driver {string} as admin {string} with deduction {int} and resolution {string}")
    public void iResolve(String email, String adminEmail, int deduction, String resolution) {
        Long incidentId = incidentOf(email).getId();
        Long adminId = userId(adminEmail);
        bookingServiceStepDefs.run(() -> incidentService.resolveIncident(incidentId, deduction, resolution, adminId));
    }

    @Then("The incident of the booking of driver {string} has status {string}")
    public void theIncidentHasStatus(String email, String status) {
        assertEquals(Incident.Status.valueOf(status), incidentOf(email).getStatus());
    }

    @Then("The incident of the booking of driver {string} was resolved by {string} with deduction {int} and resolution {string}")
    public void theIncidentWasResolved(String email, String adminEmail, int deduction, String resolution) {
        Incident incident = incidentOf(email);
        assertEquals(Incident.Status.RESOLVED, incident.getStatus());
        assertEquals(deduction, incident.getDeductionAmountCents());
        assertEquals(resolution, incident.getResolution());
        assertEquals(adminEmail, incident.getResolvedBy().getEmail());
        assertNotNull(incident.getResolvedAt());
    }
}
