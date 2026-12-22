package cat.udl.eps.softarch.demo.service;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Data of a new pickup point for {@link PickupPointService}. Company and active flag are
 * not here because they are managed by the service itself.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PickupPointData {
    private String name;
    private String address;
    private Double latitude;
    private Double longitude;
}
