package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * A photo of a vehicle shown to drivers, ordered by sortOrder (lowest first). The image
 * itself lives in storage at storagePath (like InspectionPhoto#storagePath), not in the database.
 */
@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class VehiclePhoto extends UriEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Vehicle vehicle;

    @NotBlank
    private String storagePath;

    @NotNull
    @PositiveOrZero
    private Integer sortOrder = 0;
}
