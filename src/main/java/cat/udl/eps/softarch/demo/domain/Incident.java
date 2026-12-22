package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

/**
 * A problem with a booking (damage, breakdown, late return...) reported by the booking's
 * driver or by the company owning the vehicle. Amounts are stored in cents, like
 * Booking#depositAmountCents. The reporter, the status and the resolution fields are
 * server-controlled (read-only over JSON): the reporter is assigned by the
 * IncidentEventHandler, and review and resolution belong to the IncidentService (#144, #146).
 */
@Entity
@EntityListeners(AuditingEntityListener.class)
@Data
@EqualsAndHashCode(callSuper = true)
public class Incident extends UriEntity<Long> {

    public enum Type {
        BREAKDOWN, ACCIDENT, OTHER, DAMAGE, LATE_RETURN
    }

    public enum Status {
        OPEN, UNDER_REVIEW, RESOLVED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Booking booking;

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private User reporter;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Type type;

    @NotBlank
    @Length(max = 2000)
    private String description;

    // JSON serialized as a string, like Vehicle#photos; no Hibernate JSON type dependency in the project
    @Column(length = 10000)
    private String photos;

    /** Cost of the damage estimated by the company or an ADMIN (#144). */
    @Positive
    private Integer estimatedCostCents;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Status status = Status.OPEN;

    /** Resolution data, filled by an ADMIN through the IncidentService (#146). */
    @Length(max = 2000)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String resolution;

    /**
     * Amount deducted from the booking's deposit when the incident is resolved; captured
     * once the booking is COMPLETED and all its incidents are RESOLVED (#146).
     */
    @PositiveOrZero
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer deductionAmountCents;

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private User resolvedBy;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant resolvedAt;

    @CreatedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;
}
