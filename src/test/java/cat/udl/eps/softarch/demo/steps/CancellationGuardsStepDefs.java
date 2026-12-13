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
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Cancellation guards (#97): cancelling PENDING_PAYMENT bookings, the statuses that cannot be
 * cancelled, who may cancel, and idempotent cancellation (no double refund, audit or email).
 * Cancellations reuse the REST step of BookingLifecycleStepDefs and the service steps of
 * CancellationServiceStepDefs; payments are seeded and counted with PaymentServiceStepDefs.
 * These steps count the effects of a cancellation, so a repeated one can be shown to add none.
 */
public class CancellationGuardsStepDefs {

    /** Emails are sent asynchronously: how long to wait for them, and for any extra one. */
    private static final long EMAIL_TIMEOUT_MS = 5000;
    private static final long EXTRA_EMAIL_WAIT_MS = 1000;

    private final AuditLogRepository auditLogRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final RecordingMailSender mailSender;

    private Instant notedCancelledAt;

    public CancellationGuardsStepDefs(AuditLogRepository auditLogRepository, BookingRepository bookingRepository,
                                      UserRepository userRepository, RecordingMailSender mailSender) {
        this.auditLogRepository = auditLogRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.mailSender = mailSender;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private List<SentEmail> cancellationEmails(String driverEmail) {
        String subject = CancellationEmailService.subject(bookingOf(driverEmail).getId());
        return mailSender.getSent().stream()
                .filter(email -> driverEmail.equals(email.to()) && subject.equals(email.subject()))
                .toList();
    }

    @Given("I note the cancellation time of the booking of driver {string}")
    public void iNoteTheCancellationTime(String email) {
        notedCancelledAt = bookingOf(email).getCancelledAt();
        assertNotNull(notedCancelledAt, "The booking of " + email + " has not been cancelled");
    }

    @And("The cancellation time of the booking of driver {string} has not changed")
    public void theCancellationTimeHasNotChanged(String email) {
        assertEquals(notedCancelledAt, bookingOf(email).getCancelledAt());
    }

    @And("The booking of driver {string} has {int} {string} audit entries")
    public void theBookingHasAuditEntries(String email, int count, String action) {
        List<AuditLog> entries = auditLogRepository.findByEntityTypeAndEntityId("Booking", bookingOf(email).getId())
                .stream()
                .filter(entry -> action.equals(entry.getAction()))
                .toList();
        assertEquals(count, entries.size(), () -> "Audit entries " + action + ": " + entries);
    }

    @And("The driver {string} receives {int} cancellation email(s)")
    public void theDriverReceivesCancellationEmails(String driverEmail, int count) throws InterruptedException {
        long deadline = System.currentTimeMillis() + EMAIL_TIMEOUT_MS;
        while (cancellationEmails(driverEmail).size() < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        // Give a repeated cancellation the time to send an extra email, if it wrongly does
        Thread.sleep(EXTRA_EMAIL_WAIT_MS);
        List<SentEmail> emails = cancellationEmails(driverEmail);
        assertEquals(count, emails.size(), () -> "Cancellation emails to " + driverEmail + ": " + emails);
    }
}
