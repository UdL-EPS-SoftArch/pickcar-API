package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Editable data of a vehicle for {@link FleetManagementService}. Every field is optional:
 * when updating, only the non-null fields are applied. Company and status are not here
 * because they are managed by the service itself.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VehicleData {
    private String plate;
    private String brand;
    private String model;
    private Integer year;
    private String category;
    private String transmission;
    private String fuelType;
    private Integer seats;
    private Integer dailyPriceCents;
    private Integer depositCents;
    private Vehicle.CancellationPolicy cancellationPolicy;
    private String photos;
    private String extras;
    private Long pickupPointId;
}
