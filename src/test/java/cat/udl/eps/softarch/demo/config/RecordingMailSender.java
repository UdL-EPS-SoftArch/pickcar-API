package cat.udl.eps.softarch.demo.config;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailParseException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Mail sender of the test profile: keeps the messages instead of sending them, so scenarios
 * can check the emails the API sends (e.g. the cancellation email, #94). Emails are sent
 * asynchronously, so the list is thread-safe.
 */
@Component
@Profile("test")
public class RecordingMailSender extends JavaMailSenderImpl {

    public record SentEmail(String to, String subject, String body) {}

    private final List<SentEmail> sent = new CopyOnWriteArrayList<>();

    @Override
    public void send(MimeMessage... mimeMessages) {
        for (MimeMessage message : mimeMessages) {
            try {
                message.saveChanges();
                sent.add(new SentEmail(message.getAllRecipients()[0].toString(), message.getSubject(),
                        String.valueOf(message.getContent())));
            } catch (MessagingException | java.io.IOException e) {
                throw new MailParseException(e);
            }
        }
    }

    public List<SentEmail> getSent() {
        return sent;
    }

    public void clear() {
        sent.clear();
    }
}
