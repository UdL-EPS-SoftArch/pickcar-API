package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;

/**
 * A money movement for a booking at the payment provider: the rental charge, the
 * deposit hold and its capture or release, or a refund. Amounts are stored in cents, like
 * Booking#totalAmountCents. Payments are created and updated only by the
 * PaymentService (#72) and provider webhooks (#85), never directly over REST.
 */
@Entity
@EntityListeners(AuditingEntityListener.class)
@Data
@EqualsAndHashCode(callSuper = true)
public class Payment extends UriEntity<Long> {

    public enum Type {
        CHARGE, DEPOSIT_HOLD, REFUND, DEPOSIT_RELEASE, DEPOSIT_CAPTURE
    }

    public enum Status {
        PENDING, SUCCEEDED, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Booking booking;

    @NotNull
    @PositiveOrZero
    private Integer amountCents;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Type type;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;

    /** Id of the charge, hold or refund at the payment provider (e.g. a Stripe PaymentIntent). */
    @Column(unique = true)
    private String providerTransactionId;

    /** Key sent by the client with a charge so a duplicate submission is not charged twice. */
    @Column(unique = true)
    private String idempotencyKey;

    @CreatedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;
}
