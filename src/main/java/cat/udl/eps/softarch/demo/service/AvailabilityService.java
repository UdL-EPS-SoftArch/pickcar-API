package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.util.SearchParametersValidator;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Checks whether a single vehicle can be booked for a period, i.e. it has no
 * overlapping PENDING_PAYMENT, CONFIRMED or ACTIVE booking.
 */
@Service
@RequiredArgsConstructor
public class AvailabilityService {

    private final VehicleRepository vehicleRepository;
    private final BookingRepository bookingRepository;

    /**
     * @return true if the vehicle has no blocking booking overlapping [pickupTime, returnTime)
     * @throws IllegalArgumentException if the period is not valid
     * @throws EntityNotFoundException  if the vehicle does not exist
     */
    @Transactional(readOnly = true)
    public boolean isAvailable(Long vehicleId, Instant pickupTime, Instant returnTime) {
        if (vehicleId == null) {
            throw new IllegalArgumentException("Vehicle is required");
        }
        SearchParametersValidator.validatePeriod(pickupTime, returnTime);
        if (!vehicleRepository.existsById(vehicleId)) {
            throw new EntityNotFoundException("Vehicle not found with id: " + vehicleId);
        }
        return !bookingRepository.existsOverlapping(vehicleId, pickupTime, returnTime);
    }
}
