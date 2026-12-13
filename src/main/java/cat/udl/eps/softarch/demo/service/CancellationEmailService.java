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
import java.util.Locale;

/**
 * Tells the driver that their booking has been cancelled, by whom and how much is refunded
 * (#94). Sent asynchronously like VerificationEmailService: failures are logged and never
 * propagated, so a mail problem never undoes a cancellation.
 */
@Service
public class CancellationEmailService {

    private static final Logger logger = LoggerFactory.getLogger(CancellationEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;

    public CancellationEmailService(ObjectProvider<JavaMailSender> mailSender,
                                    @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    /**
     * @param cancelledBy who cancelled, as the driver reads it: "you", "the rental company" or "PickCar"
     * @param reason      optional reason given for the cancellation
     */
    @Async
    public void sendCancellationEmail(String to, Long bookingId, String plate, String cancelledBy,
                                      int refundCents, String reason) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            logger.warn("No mail server configured (spring.mail.host); cancellation email to {} not sent", to);
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject(bookingId));
            helper.setText(buildBody(bookingId, plate, cancelledBy, refundCents, reason), false);
            sender.send(message);
        } catch (Exception e) {
            logger.error("Could not send cancellation email to {}", to, e);
        }
    }

    public static String subject(Long bookingId) {
        return "Your PickCar booking #" + bookingId + " has been cancelled";
    }

    String buildBody(Long bookingId, String plate, String cancelledBy, int refundCents, String reason) {
        StringBuilder body = new StringBuilder()
                .append("Your booking #").append(bookingId).append(" of vehicle ").append(plate)
                .append(" has been cancelled by ").append(cancelledBy).append(".\n\n");
        if (reason != null && !reason.isBlank()) {
            body.append("Reason: ").append(reason).append("\n\n");
        }
        body.append(refundCents > 0
                ? "You will be refunded " + euros(refundCents) + "."
                : "This cancellation has no refund.");
        return body.toString();
    }

    static String euros(int cents) {
        return String.format(Locale.ROOT, "%d.%02d EUR", cents / 100, cents % 100);
    }
}
