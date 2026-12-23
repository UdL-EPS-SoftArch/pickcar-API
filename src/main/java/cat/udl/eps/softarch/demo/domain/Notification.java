package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

/**
 * A message sent to a user about an event of the platform. Notifications are created by the
 * system or an ADMIN; the recipient can only mark them as read (see NotificationEventHandler).
 */
@Entity
@EntityListeners(AuditingEntityListener.class)
@Data
@EqualsAndHashCode(callSuper = true)
public class Notification extends UriEntity<Long> {

    public enum Type {
        BOOKING_CONFIRMED, REMINDER_24H, RETURN_NOTICE, DEPOSIT_RELEASED, INCIDENT_RESOLVED,
        BOOKING_CANCELLED, DRIVER_APPROVED, DRIVER_REJECTED, COMPANY_APPROVED, VEHICLE_REJECTED,
        INCIDENT_REPORTED, BOOKING_RECEIVED
    }

    public enum Channel {
        EMAIL, PUSH
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The recipient. */
    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private User user;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Type type;

    @NotBlank
    @Length(max = 255)
    private String title;

    @NotBlank
    @Length(max = 2000)
    @Column(length = 2000)
    private String body;

    // JSON serialized as a string, like Vehicle#photos; no Hibernate JSON type dependency in the project
    @Length(max = 10000)
    @Column(length = 10000)
    private String data;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Channel channel;

    /** When the recipient read the notification; null while unread. */
    private Instant readAt;

    @CreatedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;
}
