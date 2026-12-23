package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.config.RecordingMailSender;
import cat.udl.eps.softarch.demo.domain.AuditLog;
import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AuditLogRepository;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.IncidentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.IncidentResolutionEmailService;
import cat.udl.eps.softarch.demo.service.IncidentService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Resolution of incidents by an ADMIN (#151): invalid data, and checks that a rejected or
 * repeated resolution leaves no trace. Service calls go through BookingServiceStepDefs#run, so
 * their outcome is checked with its "The booking operation ..." steps; the other review and
 * resolution steps are those of IncidentServiceStepDefs and IncidentDepositStepDefs. Emails
 * are kept by the test profile's RecordingMailSender.
 */
public class ResolveIncidentStepDefs {

    /** Emails are sent asynchronously: how long to wait for them, and to be sure no more come. */
    private static final long EMAIL_TIMEOUT_MS = 5000;
    private static final long NO_EMAIL_WAIT_MS = 1000;

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final IncidentService incidentService;
    private final IncidentRepository incidentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final RecordingMailSender mailSender;

    public ResolveIncidentStepDefs(BookingServiceStepDefs bookingServiceStepDefs, IncidentService incidentService,
                                   IncidentRepository incidentRepository, BookingRepository bookingRepository,
                                   UserRepository userRepository, AuditLogRepository auditLogRepository,
                                   RecordingMailSender mailSender) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.incidentService = incidentService;
        this.incidentRepository = incidentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.mailSender = mailSender;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private Incident incidentOf(String email) {
        return incidentRepository.findAllByBooking(bookingOf(email)).stream().findFirst().orElseThrow();
    }

    private void resolve(String email, String adminEmail, Integer deduction, String resolution) {
        Long incidentId = incidentOf(email).getId();
        Long adminId = userRepository.findByEmail(adminEmail).orElseThrow().getId();
        bookingServiceStepDefs.run(() -> incidentService.resolveIncident(incidentId, deduction, resolution, adminId));
    }

    @When("I resolve the incident of the booking of driver {string} as admin {string} without a deduction amount")
    public void iResolveWithoutADeductionAmount(String email, String adminEmail) {
        resolve(email, adminEmail, null, "Repair of the door");
    }

    @When("I resolve the incident of the booking of driver {string} as admin {string} with a resolution of {int} characters")
    public void iResolveWithAResolutionOfLength(String email, String adminEmail, int length) {
        resolve(email, adminEmail, 0, "x".repeat(length));
    }

    @And("The incident of the booking of driver {string} has not been resolved")
    public void theIncidentHasNotBeenResolved(String email) {
        Incident incident = incidentOf(email);
        assertNotEquals(Incident.Status.RESOLVED, incident.getStatus());
        assertNull(incident.getDeductionAmountCents());
        assertNull(incident.getResolution());
        assertNull(incident.getResolvedBy());
        assertNull(incident.getResolvedAt());
    }

    @And("The incident of the booking of driver {string} has {int} {string} audit entries")
    public void theIncidentHasAuditEntries(String email, int count, String action) {
        List<AuditLog> entries = auditLogRepository.findByEntityTypeAndEntityId("Incident", incidentOf(email).getId())
                .stream().filter(entry -> action.equals(entry.getAction())).toList();
        assertEquals(count, entries.size(), () -> "Unexpected " + action + " audit entries: " + entries);
    }

    @And("{string} has received {int} incident resolution emails for the booking of driver {string}")
    public void hasReceivedResolutionEmails(String to, int count, String driverEmail) throws InterruptedException {
        String subject = IncidentResolutionEmailService.subject(
                bookingOf(driverEmail).getId(), incidentOf(driverEmail).getId());
        long deadline = System.currentTimeMillis() + EMAIL_TIMEOUT_MS;
        while (resolutionEmails(to, subject) < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        Thread.sleep(NO_EMAIL_WAIT_MS);
        assertEquals(count, resolutionEmails(to, subject), () -> "Unexpected resolution emails, sent "
                + mailSender.getSent());
    }

    private long resolutionEmails(String to, String subject) {
        return mailSender.getSent().stream()
                .filter(email -> to.equals(email.to()) && subject.equals(email.subject()))
                .count();
    }
}
