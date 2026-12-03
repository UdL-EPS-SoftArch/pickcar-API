package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.util.SearchParametersValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Driver-facing vehicle search: validates the search parameters and delegates to
 * {@link VehicleRepository#findAvailable}, which returns only ACTIVE vehicles of
 * APPROVED companies without an overlapping blocking booking.
 */
@Service
@RequiredArgsConstructor
public class VehicleSearchService {

    private final VehicleRepository vehicleRepository;

    /**
     * Optional search filters; any null field is not applied.
     * Transmission and category are case-insensitive and the max price is inclusive.
     */
    public record Filters(String transmission, String category, Integer maxDailyPriceCents) {
        public static final Filters NONE = new Filters(null, null, null);
    }

    /**
     * Searches the vehicles available at a pickup point for the given period.
     *
     * @param pickupPointId the location to pick the vehicle up at (required)
     * @param pickupTime    start of the rental (required, not in the past)
     * @param returnTime    end of the rental (required, after the pickup)
     * @param filters       optional filters; null means no filters
     * @param pageable      page request
     * @throws IllegalArgumentException if the parameters are not valid
     */
    @Transactional(readOnly = true)
    public Page<Vehicle> search(Long pickupPointId, Instant pickupTime, Instant returnTime,
                                Filters filters, Pageable pageable) {
        SearchParametersValidator.validateSearch(pickupPointId, pickupTime, returnTime);
        Filters f = filters != null ? filters : Filters.NONE;
        return vehicleRepository.findAvailable(pickupTime, returnTime, pickupPointId,
                f.transmission(), f.category(), f.maxDailyPriceCents(), pageable);
    }
}
