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
        BOOKING_CONFIRMED(true), REMINDER_24H(false), RETURN_NOTICE(false), DEPOSIT_RELEASED(true),
        INCIDENT_RESOLVED(true), BOOKING_CANCELLED(true), DRIVER_APPROVED(true), DRIVER_REJECTED(true),
        COMPANY_APPROVED(true), VEHICLE_REJECTED(true), INCIDENT_REPORTED(true), BOOKING_RECEIVED(false),
        MARKETING(false), DEPOSIT_RETAINED(true);

        private final boolean mandatory;

        Type(boolean mandatory) {
            this.mandatory = mandatory;
        }

        /** Mandatory notifications are always sent: users cannot disable them. */
        public boolean isMandatory() {
            return mandatory;
        }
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
