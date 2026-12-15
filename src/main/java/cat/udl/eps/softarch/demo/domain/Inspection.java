package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

/**
 * Vehicle inspection done by the driver at pickup (CHECK_IN) or return (CHECK_OUT).
 * A booking has at most one inspection of each type, enforced by the unique
 * constraint on (booking, type). Its photos reference it through InspectionPhoto#inspection
 * and are found with InspectionPhotoRepository#findByInspection. Inspections are written
 * by the InspectionService (#104), never directly over REST.
 */
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"booking_id", "type"}))
@Data
@EqualsAndHashCode(callSuper = true)
public class Inspection extends UriEntity<Long> {

    public enum Type {
        CHECK_IN, CHECK_OUT
    }

    public enum FuelLevel {
        FULL, THREE_QUARTERS, HALF, EMPTY
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Booking booking;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Type type;

    /** Odometer reading in km. */
    @NotNull
    @PositiveOrZero
    private Integer mileage;

    @NotNull
    @Enumerated(EnumType.STRING)
    private FuelLevel fuelLevel;

    @Length(max = 1000)
    private String damageNotes;

    /** Where the inspection was done, e.g. an address or "lat,lng" coordinates. */
    @Length(max = 255)
    private String location;

    /** When the driver performed the inspection. */
    @NotNull
    private Instant timestamp;

    @CreatedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;
}
