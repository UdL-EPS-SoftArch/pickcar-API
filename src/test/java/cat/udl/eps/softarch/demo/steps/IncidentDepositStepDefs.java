package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.config.RecordingMailSender;
import cat.udl.eps.softarch.demo.config.RecordingMailSender.SentEmail;
import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.IncidentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.IncidentResolutionEmailService;
import cat.udl.eps.softarch.demo.service.IncidentService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Deposit retention while incidents are open and their resolution by an ADMIN (#146, #147).
 * Bookings with several incidents address each by its type. Service calls go through
 * BookingServiceStepDefs#run, so their outcome is checked with its "The booking operation ..."
 * steps; emails are kept by the test profile's RecordingMailSender.
 */
public class IncidentDepositStepDefs {

    /** Emails are sent asynchronously: how long to wait for one. */
    private static final long EMAIL_TIMEOUT_MS = 5000;

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final IncidentService incidentService;
    private final IncidentRepository incidentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final RecordingMailSender mailSender;

    public IncidentDepositStepDefs(BookingServiceStepDefs bookingServiceStepDefs, IncidentService incidentService,
                                   IncidentRepository incidentRepository, BookingRepository bookingRepository,
                                   UserRepository userRepository, RecordingMailSender mailSender) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.incidentService = incidentService;
        this.incidentRepository = incidentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.mailSender = mailSender;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private Incident incidentOf(String type, String email) {
        return incidentRepository.findAllByBooking(bookingOf(email)).stream()
                .filter(incident -> incident.getType() == Incident.Type.valueOf(type))
                .findFirst().orElseThrow();
    }

    @Given("The {string} incident of the booking of driver {string} is under review")
    public void theIncidentIsUnderReview(String type, String email) {
        Incident incident = incidentOf(type, email);
        incident.setStatus(Incident.Status.UNDER_REVIEW);
        incidentRepository.save(incident);
    }

    @When("I resolve the {string} incident of the booking of driver {string} as admin {string} with deduction {int} and resolution {string}")
    public void iResolve(String type, String email, String adminEmail, int deduction, String resolution) {
        Long incidentId = incidentOf(type, email).getId();
        Long adminId = userRepository.findByEmail(adminEmail).orElseThrow().getId();
        bookingServiceStepDefs.run(() -> incidentService.resolveIncident(incidentId, deduction, resolution, adminId));
    }

    @Then("The {string} incident of the booking of driver {string} has status {string}")
    public void theIncidentHasStatus(String type, String email, String status) {
        assertEquals(Incident.Status.valueOf(status), incidentOf(type, email).getStatus());
    }

    @And("{string} receives an incident resolution email for the booking of driver {string} containing {string}")
    public void receivesAResolutionEmail(String to, String driverEmail, String text) throws InterruptedException {
        String prefix = IncidentResolutionEmailService.subjectPrefix(bookingOf(driverEmail).getId());
        long deadline = System.currentTimeMillis() + EMAIL_TIMEOUT_MS;
        while (resolutionEmails(to, prefix).isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        List<SentEmail> emails = resolutionEmails(to, prefix);
        assertFalse(emails.isEmpty(), () -> "Expected an incident resolution email to " + to
                + ", sent " + mailSender.getSent());
        assertTrue(emails.stream().anyMatch(email -> email.body().contains(text)),
                () -> "Expected an incident resolution email containing '" + text + "', sent " + emails);
    }

    private List<SentEmail> resolutionEmails(String to, String subjectPrefix) {
        return mailSender.getSent().stream()
                .filter(email -> to.equals(email.to()) && email.subject().startsWith(subjectPrefix))
                .toList();
    }
}
