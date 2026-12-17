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
 * Tells a company owner, asynchronously, that their company has been registered and is pending
 * verification by an administrator. Failures are logged and never propagated to the caller, so
 * the registration is not affected by mail problems.
 */
@Service
public class CompanyRegistrationEmailService {

    private static final Logger logger = LoggerFactory.getLogger(CompanyRegistrationEmailService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;

    public CompanyRegistrationEmailService(ObjectProvider<JavaMailSender> mailSender,
                                           @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Async
    public void sendPendingVerificationEmail(String to, String legalName, String cif) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            logger.warn("No mail server configured (spring.mail.host); company registration email to {} not sent", to);
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject("Your PickCar company is pending verification");
            helper.setText(buildBody(legalName, cif), false);
            sender.send(message);
        } catch (Exception e) {
            logger.error("Could not send company registration email to {}", to, e);
        }
    }

    String buildBody(String legalName, String cif) {
        return "Thank you for registering your company on PickCar!\n\n"
                + "Company: " + legalName + "\n"
                + "CIF: " + cif + "\n\n"
                + "Our team will review your company data and documents. "
                + "You will be able to publish vehicles once the company has been approved.";
    }
}
