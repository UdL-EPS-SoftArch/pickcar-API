package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonIdentityReference;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.validator.constraints.Length;

/**
 * A photo taken during an inspection. REQUIRED photos cover each of the five
 * positions; DAMAGE photos document existing damage. The image itself lives in
 * storage at storagePath (like Document#storagePath), not in the database.
 */
@Entity
@Data
@EqualsAndHashCode(callSuper = true)
public class InspectionPhoto extends UriEntity<Long> {

    public enum Type {
        REQUIRED, DAMAGE
    }

    public enum Position {
        FRONT, REAR, LEFT, RIGHT, INTERIOR
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne
    @JsonIdentityReference(alwaysAsId = true)
    private Inspection inspection;

    @NotBlank
    private String storagePath;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Type type;

    @NotNull
    @Enumerated(EnumType.STRING)
    private Position position;

    @Length(max = 500)
    private String note;
}
