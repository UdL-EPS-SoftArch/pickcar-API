package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Whether a user wants to receive a type of notification by a channel, at most one per type
 * and channel. The user is assigned by the NotificationPreferenceEventHandler.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "type", "channel"}))
@Data
@EqualsAndHashCode(callSuper = true)
public class NotificationPreference extends UriEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JsonIdentityReference(alwaysAsId = true)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private User user;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Notification.Type type;

    // No default: MARKETING must not be enabled just because the client left it out
    @NotNull
    private Boolean enabled;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Notification.Channel channel;
}
