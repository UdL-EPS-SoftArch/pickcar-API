package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A driver's reservation of a vehicle for [pickupTime, returnTime).
 * Amounts are stored in cents, like Vehicle#dailyPriceCents. Pricing, payment and
 * lifecycle fields are server-controlled (read-only over JSON): they are filled by
 * the BookingEventHandler (#68), PricingService (#71) and BookingService (#70).
 */
@Entity
@EntityListeners({AuditingEntityListener.class, RefundPreviewListener.class})
@Data
@EqualsAndHashCode(callSuper = true)
public class Booking extends UriEntity<Long> {

    public enum Status {
        PENDING_PAYMENT, CONFIRMED, ACTIVE, COMPLETED, CANCELLED, EXPIRED;

        /** Booking lifecycle from the README state diagram. */
        public boolean canTransitionTo(Status to) {
            return switch (this) {
                case PENDING_PAYMENT -> to == CONFIRMED || to == EXPIRED || to == CANCELLED;
                case CONFIRMED -> to == CANCELLED || to == ACTIVE;
                case ACTIVE -> to == COMPLETED;
                case COMPLETED, CANCELLED, EXPIRED -> false;
            };
        }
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

    // Placeholder FK until the PickupPoint aggregate is implemented (same as Vehicle#pickupPointId)
    private Long pickupPointId;

    @NotNull
    private Instant pickupTime;

    @NotNull
    private Instant returnTime;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING_PAYMENT;

    @PositiveOrZero
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer totalAmountCents;

    @PositiveOrZero
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer depositAmountCents;

    /** Tax rate applied at booking time as a fraction, e.g. 0.2100 for 21%. */
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    @Column(precision = 5, scale = 4)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private BigDecimal taxRate;

    /** Copied from the vehicle at booking time so later vehicle changes do not affect it. */
    @Enumerated(EnumType.STRING)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Vehicle.CancellationPolicy cancellationPolicy;

    @Valid
    @Embedded
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private PriceSnapshot priceSnapshot;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String paymentIntentId;

    /** While PENDING_PAYMENT, the vehicle is held until this instant; then the booking expires. */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant holdExpiresAt;

    @CreatedDate
    @DateTimeFormat
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant confirmedAt;

    /** Cancellation data, filled by BookingService and CompanyCancellationService (#86). */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant cancelledAt;

    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private User cancelledBy;

    @Length(max = 500)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String cancellationReason;

    @PositiveOrZero
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer refundAmountCents;

    /** When the NotificationScheduler sent the REMINDER_24H and the RETURN_NOTICE, so each is sent once (#158). */
    @JsonIgnore
    private Instant pickupReminderSentAt;

    @JsonIgnore
    private Instant returnNoticeSentAt;

    /**
     * Refund the driver would get if they cancelled now, so they can decide before
     * confirming the cancellation (#91); null when the booking can no longer be cancelled.
     * Not stored: filled by RefundPreviewListener whenever the booking is loaded or saved.
     */
    @Transient
    @EqualsAndHashCode.Exclude
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer refundPreviewCents;
}
