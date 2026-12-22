package cat.udl.eps.softarch.demo.service;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Tells the driver of a booking and the company owning the vehicle that an ADMIN has resolved
 * an incident, with the resolution and the deduction from the deposit (#147). Sent
 * asynchronously like CancellationEmailService: failures are logged and never propagated, so
 * a mail problem never undoes a resolution.
 */
@Service
public class IncidentResolutionEmailService {

    private static final Logger logger = LoggerFactory.getLogger(IncidentResolutionEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;

    public IncidentResolutionEmailService(ObjectProvider<JavaMailSender> mailSender,
                                          @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Async
    public void sendResolutionEmail(String to, Long bookingId, Long incidentId, String plate, String type,
                                    String resolution, int deductionCents) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            logger.warn("No mail server configured (spring.mail.host); incident resolution email to {} not sent", to);
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject(bookingId, incidentId));
            helper.setText(buildBody(bookingId, incidentId, plate, type, resolution, deductionCents), false);
            sender.send(message);
        } catch (Exception e) {
            logger.error("Could not send incident resolution email to {}", to, e);
        }
    }

    /** Start of the subject of every resolution email of a booking. */
    public static String subjectPrefix(Long bookingId) {
        return "PickCar booking #" + bookingId + ": ";
    }

    public static String subject(Long bookingId, Long incidentId) {
        return subjectPrefix(bookingId) + "incident #" + incidentId + " has been resolved";
    }

    String buildBody(Long bookingId, Long incidentId, String plate, String type, String resolution,
                     int deductionCents) {
        return "The " + type + " incident #" + incidentId + " of booking #" + bookingId + " of vehicle " + plate
                + " has been resolved by PickCar.\n\n"
                + "Resolution: " + resolution + "\n\n"
                + (deductionCents > 0
                        ? CancellationEmailService.euros(deductionCents) + " will be deducted from the deposit."
                        : "Nothing will be deducted from the deposit.")
                + "\n\nThe deposit is settled once the vehicle has been returned and every incident"
                + " of the booking is resolved.";
    }
}
