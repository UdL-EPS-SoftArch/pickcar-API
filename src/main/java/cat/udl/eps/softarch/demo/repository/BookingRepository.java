package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Bookings are visible only to the driver who made them, or to an ADMIN.
 * POST/PUT/PATCH go through the BookingEventHandler, which assigns the driver,
 * snapshots prices and validates status transitions. DELETE is not exported:
 * bookings are cancelled, never deleted.
 */
@RepositoryRestResource
public interface BookingRepository extends CrudRepository<Booking, Long>, PagingAndSortingRepository<Booking, Long> {

    String OWNERSHIP_CLAUSE =
        "b.driver.email = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT b FROM Booking b WHERE " + OWNERSHIP_CLAUSE)
    Page<Booking> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT b FROM Booking b WHERE " + OWNERSHIP_CLAUSE)
    List<Booking> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT b FROM Booking b WHERE " + OWNERSHIP_CLAUSE)
    List<Booking> findAll();

    @Override
    @Query("SELECT b FROM Booking b WHERE b.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Booking> findById(@Param("id") Long id);

    @Query("SELECT b FROM Booking b WHERE b.driver = :driver AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Booking> findByDriver(@Param("driver") User driver, Pageable pageable);

    @Query("SELECT b FROM Booking b WHERE b.status = :status AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Booking> findByStatus(@Param("status") Booking.Status status, Pageable pageable);

    @Query("SELECT b FROM Booking b WHERE b.vehicle = :vehicle AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Booking> findByVehicle(@Param("vehicle") Vehicle vehicle, Pageable pageable);

    // Bookings are cancelled, never deleted (see class comment)
    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(Booking booking);

    /**
     * True if the vehicle has a PENDING_PAYMENT, CONFIRMED or ACTIVE booking overlapping
     * [pickupTime, returnTime). Same half-open rule as VehicleRepository#findAvailable:
     * a booking ending exactly when the new pickup starts does not overlap.
     */
    @RestResource(exported = false)
    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.vehicle.id = :vehicleId "
            + "AND b.status IN (cat.udl.eps.softarch.demo.domain.Booking.Status.PENDING_PAYMENT, "
            + "  cat.udl.eps.softarch.demo.domain.Booking.Status.CONFIRMED, "
            + "  cat.udl.eps.softarch.demo.domain.Booking.Status.ACTIVE) "
            + "AND b.pickupTime < :returnTime AND b.returnTime > :pickupTime")
    boolean existsOverlapping(@Param("vehicleId") Long vehicleId,
                              @Param("pickupTime") Instant pickupTime,
                              @Param("returnTime") Instant returnTime);

    /**
     * True if the pickup point has a PENDING_PAYMENT, CONFIRMED or ACTIVE booking whose
     * return time is after {@code now}. Used by PickupPointService (#132) to prevent
     * deactivating a pickup point with future bookings.
     */
    @RestResource(exported = false)
    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.pickupPointId = :pickupPointId "
            + "AND b.status IN (cat.udl.eps.softarch.demo.domain.Booking.Status.PENDING_PAYMENT, "
            + "  cat.udl.eps.softarch.demo.domain.Booking.Status.CONFIRMED, "
            + "  cat.udl.eps.softarch.demo.domain.Booking.Status.ACTIVE) "
            + "AND b.returnTime > :now")
    boolean existsFutureAtPickupPoint(@Param("pickupPointId") Long pickupPointId,
                                      @Param("now") Instant now);

    /**
     * True if the vehicle still has to serve a booking: PENDING_PAYMENT or CONFIRMED whose
     * return time is after {@code now}, or ACTIVE (even if overdue: the driver still has the
     * vehicle). Used by FleetManagementService (#139) to prevent retiring it.
     */
    @RestResource(exported = false)
    @Query("SELECT COUNT(b) > 0 FROM Booking b WHERE b.vehicle.id = :vehicleId "
            + "AND (b.status = cat.udl.eps.softarch.demo.domain.Booking.Status.ACTIVE "
            + "OR (b.status IN (cat.udl.eps.softarch.demo.domain.Booking.Status.PENDING_PAYMENT, "
            + "  cat.udl.eps.softarch.demo.domain.Booking.Status.CONFIRMED) "
            + "AND b.returnTime > :now))")
    boolean existsOpenForVehicle(@Param("vehicleId") Long vehicleId,
                                 @Param("now") Instant now);

    // Internal lookups for services/tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    List<Booking> findAllByDriver(User driver);

    @RestResource(exported = false)
    Optional<Booking> findOneById(Long id);

    /** Used by the expiry job (#70) to find unpaid bookings whose hold has passed. */
    @RestResource(exported = false)
    List<Booking> findAllByStatusAndHoldExpiresAtBefore(Booking.Status status, Instant instant);

    /** CONFIRMED bookings with pickup in (now, until] whose driver has not been reminded yet (#158). */
    @RestResource(exported = false)
    @Query("SELECT b.id FROM Booking b WHERE b.status = cat.udl.eps.softarch.demo.domain.Booking.Status.CONFIRMED "
            + "AND b.pickupReminderSentAt IS NULL AND b.pickupTime > :now AND b.pickupTime <= :until")
    List<Long> findIdsToRemindPickup(@Param("now") Instant now, @Param("until") Instant until);

    /** ACTIVE bookings with return in (now, until] whose driver has not been notified yet (#158). */
    @RestResource(exported = false)
    @Query("SELECT b.id FROM Booking b WHERE b.status = cat.udl.eps.softarch.demo.domain.Booking.Status.ACTIVE "
            + "AND b.returnNoticeSentAt IS NULL AND b.returnTime > :now AND b.returnTime <= :until")
    List<Long> findIdsToNoticeReturn(@Param("now") Instant now, @Param("until") Instant until);

    /**
     * Marks the pickup reminder as sent, unless it already was or the booking is no longer
     * CONFIRMED. Updates only that column, so it cannot undo a concurrent cancellation.
     *
     * @return 1 if this call marked it, 0 otherwise
     */
    @Modifying
    @RestResource(exported = false)
    @Query("UPDATE Booking b SET b.pickupReminderSentAt = :at WHERE b.id = :id AND b.pickupReminderSentAt IS NULL "
            + "AND b.status = cat.udl.eps.softarch.demo.domain.Booking.Status.CONFIRMED")
    int markPickupReminderSent(@Param("id") Long id, @Param("at") Instant at);

    /** Like {@link #markPickupReminderSent}, for the return notice of an ACTIVE booking. */
    @Modifying
    @RestResource(exported = false)
    @Query("UPDATE Booking b SET b.returnNoticeSentAt = :at WHERE b.id = :id AND b.returnNoticeSentAt IS NULL "
            + "AND b.status = cat.udl.eps.softarch.demo.domain.Booking.Status.ACTIVE")
    int markReturnNoticeSent(@Param("id") Long id, @Param("at") Instant at);
}
