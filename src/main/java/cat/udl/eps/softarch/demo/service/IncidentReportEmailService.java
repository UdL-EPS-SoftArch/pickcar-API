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
 * Tells the driver of a booking that the company owning the vehicle (or an ADMIN on its
 * behalf) has reported an incident of their booking (#148). Sent asynchronously like
 * CancellationEmailService: failures are logged and never propagated, so a mail problem
 * never undoes a report.
 */
@Service
public class IncidentReportEmailService {

    private static final Logger logger = LoggerFactory.getLogger(IncidentReportEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;

    public IncidentReportEmailService(ObjectProvider<JavaMailSender> mailSender,
                                      @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    /**
     * @param estimatedCostCents optional estimated cost of the damage, in cents
     */
    @Async
    public void sendReportEmail(String to, Long bookingId, String plate, String type, String description,
                                Integer estimatedCostCents) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            logger.warn("No mail server configured (spring.mail.host); incident report email to {} not sent", to);
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject(bookingId));
            helper.setText(buildBody(bookingId, plate, type, description, estimatedCostCents), false);
            sender.send(message);
        } catch (Exception e) {
            logger.error("Could not send incident report email to {}", to, e);
        }
    }

    public static String subject(Long bookingId) {
        return "PickCar booking #" + bookingId + ": an incident has been reported";
    }

    String buildBody(Long bookingId, String plate, String type, String description, Integer estimatedCostCents) {
        return "The rental company has reported a " + type + " incident on your booking #" + bookingId
                + " of vehicle " + plate + ".\n\n"
                + "Description: " + description + "\n\n"
                + (estimatedCostCents != null
                        ? "Estimated cost: " + CancellationEmailService.euros(estimatedCostCents) + ".\n\n"
                        : "")
                + "PickCar will review the incident and tell you its resolution. Your deposit is kept"
                + " until every incident of the booking is resolved.";
    }
}
