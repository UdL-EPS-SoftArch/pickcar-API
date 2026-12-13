package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * An extra (child seat, GPS, ...) selected for a booking, with its price copied
 * at booking time. Vehicle#extras is free-form, so the name and price are stored
 * here rather than referencing a catalogue entity.
 */
@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class BookingExtra extends UriEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Booking booking;

    @NotBlank
    private String name;

    @NotNull
    @PositiveOrZero
    private Integer priceCents;

    @NotNull
    @Positive
    private Integer quantity = 1;
}
