package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.config.RecordingMailSender;
import cat.udl.eps.softarch.demo.config.RecordingMailSender.SentEmail;
import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.IncidentReportEmailService;
import cat.udl.eps.softarch.demo.service.IncidentService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reporting incidents (#148): invalid photos and descriptions, and the email the driver gets
 * when the company reports an incident of their booking. Service calls go through
 * BookingServiceStepDefs#run, so their outcome is checked with its "The booking operation ..."
 * steps; the other reporting steps are those of IncidentServiceStepDefs and
 * ManageIncidentStepDefs. Emails are kept by the test profile's RecordingMailSender.
 */
public class ReportIncidentStepDefs {

    /** Emails are sent asynchronously: how long to wait for one, and to be sure none comes. */
    private static final long EMAIL_TIMEOUT_MS = 5000;
    private static final long NO_EMAIL_WAIT_MS = 1000;

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final IncidentService incidentService;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final RecordingMailSender mailSender;

    public ReportIncidentStepDefs(BookingServiceStepDefs bookingServiceStepDefs, IncidentService incidentService,
                                  BookingRepository bookingRepository, UserRepository userRepository,
                                  RecordingMailSender mailSender) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.incidentService = incidentService;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.mailSender = mailSender;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    /** Photos given as a comma-separated list; a trailing comma adds a blank photo. */
    @When("I report as driver a {string} incident with a {int} characters description and the photos {string} for the booking of driver {string}")
    public void iReportAsDriverWithPhotos(String type, int length, String photos, String email) {
        Long bookingId = bookingOf(email).getId();
        String description = "x".repeat(length);
        List<String> photoList = Arrays.asList(photos.split(",", -1));
        bookingServiceStepDefs.run(() -> incidentService.reportIncidentDriver(
                bookingId, Incident.Type.valueOf(type), description, photoList));
    }

    private List<SentEmail> reportEmails(String driverEmail) {
        String subject = IncidentReportEmailService.subject(bookingOf(driverEmail).getId());
        return mailSender.getSent().stream()
                .filter(email -> driverEmail.equals(email.to()) && subject.equals(email.subject()))
                .toList();
    }

    @And("The driver {string} receives an incident report email containing {string}")
    public void theDriverReceivesAnIncidentReportEmail(String driverEmail, String text) throws InterruptedException {
        long deadline = System.currentTimeMillis() + EMAIL_TIMEOUT_MS;
        while (reportEmails(driverEmail).stream().noneMatch(email -> email.body().contains(text))
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        List<SentEmail> emails = reportEmails(driverEmail);
        assertFalse(emails.isEmpty(), () -> "Expected an incident report email to " + driverEmail
                + ", sent " + mailSender.getSent());
        assertTrue(emails.stream().anyMatch(email -> email.body().contains(text)),
                () -> "Expected an incident report email containing '" + text + "', sent " + emails);
    }

    @And("The driver {string} receives no incident report email")
    public void theDriverReceivesNoIncidentReportEmail(String driverEmail) throws InterruptedException {
        Thread.sleep(NO_EMAIL_WAIT_MS);
        List<SentEmail> emails = reportEmails(driverEmail);
        assertTrue(emails.isEmpty(), () -> "No incident report email expected, sent " + emails);
    }
}
