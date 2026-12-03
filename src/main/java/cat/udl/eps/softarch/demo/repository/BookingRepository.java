package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Booking;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.time.Instant;

/**
 * Internal repository for now: not exported over REST until #63 adds the
 * driver-ownership SpEL queries and the booking lifecycle handler.
 */
@RepositoryRestResource(exported = false)
public interface BookingRepository extends CrudRepository<Booking, Long> {

    /**
     * True if the vehicle has a PENDING_PAYMENT, CONFIRMED or ACTIVE booking overlapping
     * [pickupTime, returnTime). Same half-open rule as VehicleRepository#findAvailable:
     * a booking ending exactly when the new pickup starts does not overlap.
     */
    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.vehicle.id = :vehicleId "
            + "AND b.status IN (cat.udl.eps.softarch.demo.domain.Booking.Status.PENDING_PAYMENT, "
            + "  cat.udl.eps.softarch.demo.domain.Booking.Status.CONFIRMED, "
            + "  cat.udl.eps.softarch.demo.domain.Booking.Status.ACTIVE) "
            + "AND b.pickupTime < :returnTime AND b.returnTime > :pickupTime")
    boolean existsOverlapping(@Param("vehicleId") Long vehicleId,
                              @Param("pickupTime") Instant pickupTime,
                              @Param("returnTime") Instant returnTime);
}
