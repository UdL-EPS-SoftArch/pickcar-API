package cat.udl.eps.softarch.demo.config;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Mail sender of the test profile: keeps the messages instead of sending them, so scenarios
 * can check the emails the API sends (e.g. the cancellation email, #94). Each scenario only
 * sees its own emails.
 */
@Component
@Profile("test")
public class RecordingMailSender extends JavaMailSenderImpl {

    public record SentEmail(String to, String subject, String body) {}

    @Override
    public void send(MimeMessage... mimeMessages) {
        ScenarioContext scenario = ScenarioContext.current();
        if (scenario == null) {
            return;
        }
        for (MimeMessage message : mimeMessages) {
            try {
                message.saveChanges();
                scenario.sentEmails().add(new SentEmail(message.getAllRecipients()[0].toString(), message.getSubject(),
                        String.valueOf(message.getContent())));
            } catch (MessagingException | java.io.IOException e) {
                throw new MailParseException(e);
            }
        }
    }

    /**
     * Emails sent by the current scenario. They are sent asynchronously, so this first waits for
     * the ones on their way: an email missing from the list will not come later.
     */
    public List<SentEmail> getSent() {
        ScenarioContext scenario = ScenarioContext.current();
        scenario.awaitAsyncTasks();
        return List.copyOf(scenario.sentEmails());
    }
}
