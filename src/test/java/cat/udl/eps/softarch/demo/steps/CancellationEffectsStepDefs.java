package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.config.RecordingMailSender;
import cat.udl.eps.softarch.demo.config.RecordingMailSender.SentEmail;
import cat.udl.eps.softarch.demo.domain.AuditLog;
import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AuditLogRepository;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.CancellationEmailService;
import cat.udl.eps.softarch.demo.service.CompanyCancellationService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cancellation effects (#94): the CANCEL audit entry, the cancellation email to the driver,
 * the vehicle freed by a cancellation and the company cancellation rules. Cancellations reuse
 * the REST step of BookingLifecycleStepDefs and the service steps of CancellationServiceStepDefs;
 * payments are seeded and counted with PaymentServiceStepDefs and availability is checked
 * with BookingPaymentFlowStepDefs. Emails are kept by the test profile's RecordingMailSender.
 */
public class CancellationEffectsStepDefs {

    /** Emails are sent asynchronously: how long to wait for one, and to be sure none comes. */
    private static final long EMAIL_TIMEOUT_MS = 5000;
    private static final long NO_EMAIL_WAIT_MS = 1000;

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final CompanyCancellationService companyCancellationService;
    private final AuditLogRepository auditLogRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final RecordingMailSender mailSender;

    public CancellationEffectsStepDefs(BookingServiceStepDefs bookingServiceStepDefs,
                                       CompanyCancellationService companyCancellationService,
                                       AuditLogRepository auditLogRepository, BookingRepository bookingRepository,
                                       UserRepository userRepository, RecordingMailSender mailSender) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.companyCancellationService = companyCancellationService;
        this.auditLogRepository = auditLogRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.mailSender = mailSender;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private List<AuditLog> auditEntries(String action, String driverEmail) {
        return auditLogRepository.findByEntityTypeAndEntityId("Booking", bookingOf(driverEmail).getId()).stream()
                .filter(entry -> action.equals(entry.getAction()))
                .toList();
    }

    private List<SentEmail> cancellationEmails(String driverEmail) {
        String subject = CancellationEmailService.subject(bookingOf(driverEmail).getId());
        return mailSender.getSent().stream()
                .filter(email -> driverEmail.equals(email.to()) && subject.equals(email.subject()))
                .toList();
    }

    @When("The company cancels the booking of driver {string} with a reason of {int} characters")
    public void theCompanyCancelsWithAReasonOfLength(String email, int length) {
        Long id = bookingOf(email).getId();
        String reason = "x".repeat(length);
        bookingServiceStepDefs.run(() -> companyCancellationService.cancelByCompany(id, reason));
    }

    @Then("There is an audit entry {string} for the booking of driver {string} by {string}")
    public void thereIsAnAuditEntryForTheBookingBy(String action, String driverEmail, String byEmail) {
        List<AuditLog> entries = auditEntries(action, driverEmail);
        assertTrue(entries.stream().anyMatch(entry -> entry.getAdmin() != null
                        && byEmail.equals(entry.getAdmin().getEmail())),
                () -> "Expected audit entry " + action + " by " + byEmail + ", found " + entries);
    }

    @And("The audit entry {string} of the booking of driver {string} has details containing {string}")
    public void theAuditEntryHasDetailsContaining(String action, String driverEmail, String text) {
        List<AuditLog> entries = auditEntries(action, driverEmail);
        assertTrue(entries.stream().anyMatch(entry -> entry.getDetails() != null && entry.getDetails().contains(text)),
                () -> "Expected audit entry " + action + " with details containing '" + text + "', found " + entries);
    }

    @And("There is no audit entry {string} for the booking of driver {string}")
    public void thereIsNoAuditEntryForTheBooking(String action, String driverEmail) {
        List<AuditLog> entries = auditEntries(action, driverEmail);
        assertTrue(entries.isEmpty(), () -> "No audit entry " + action + " expected, found " + entries);
    }

    @And("The driver {string} receives a cancellation email containing {string}")
    public void theDriverReceivesACancellationEmailContaining(String driverEmail, String text) throws InterruptedException {
        long deadline = System.currentTimeMillis() + EMAIL_TIMEOUT_MS;
        while (cancellationEmails(driverEmail).isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        List<SentEmail> emails = cancellationEmails(driverEmail);
        assertFalse(emails.isEmpty(), () -> "Expected a cancellation email to " + driverEmail
                + ", sent " + mailSender.getSent());
        assertTrue(emails.stream().anyMatch(email -> email.body().contains(text)),
                () -> "Expected a cancellation email containing '" + text + "', sent " + emails);
    }

    @And("The driver {string} receives no cancellation email")
    public void theDriverReceivesNoCancellationEmail(String driverEmail) throws InterruptedException {
        Thread.sleep(NO_EMAIL_WAIT_MS);
        List<SentEmail> emails = cancellationEmails(driverEmail);
        assertTrue(emails.isEmpty(), () -> "No cancellation email expected, sent " + emails);
    }
}
