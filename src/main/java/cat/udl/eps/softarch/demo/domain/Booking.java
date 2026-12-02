package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.Instant;

/**
 * Minimal Booking aggregate needed by the vehicle availability search (#48/#49/#51).
 * Field names follow #63, which will add pricing, payment and lifecycle fields.
 */
@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class Booking extends UriEntity<Long> {

    public enum Status {
        PENDING_PAYMENT, CONFIRMED, ACTIVE, COMPLETED, CANCELLED, EXPIRED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private User driver;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Vehicle vehicle;

    @NotNull
    private Instant pickupTime;

    @NotNull
    private Instant returnTime;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING_PAYMENT;
}
