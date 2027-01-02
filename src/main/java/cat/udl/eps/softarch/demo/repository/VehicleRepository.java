package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@RepositoryRestResource
public interface VehicleRepository extends CrudRepository<Vehicle, Long>, PagingAndSortingRepository<Vehicle, Long> {

    String OWNERSHIP_CLAUSE =
        "v.company.owner.email = ?#{authentication.name} " +
        "OR EXISTS (SELECT s FROM User s WHERE s.company = v.company AND s.email = ?#{authentication.name}) " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT v FROM Vehicle v WHERE " + OWNERSHIP_CLAUSE)
    Page<Vehicle> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT v FROM Vehicle v WHERE " + OWNERSHIP_CLAUSE)
    List<Vehicle> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT v FROM Vehicle v WHERE " + OWNERSHIP_CLAUSE)
    List<Vehicle> findAll();

    @Override
    @Query("SELECT v FROM Vehicle v WHERE v.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Vehicle> findById(@Param("id") Long id);

    @Query("SELECT v FROM Vehicle v WHERE v.company = :company AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Vehicle> findByCompany(@Param("company") Company company, Pageable pageable);

    @Query("SELECT v FROM Vehicle v WHERE v.status = :status AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Vehicle> findByStatus(@Param("status") Vehicle.Status status, Pageable pageable);

    @Query("SELECT v FROM Vehicle v WHERE v.pickupPointId = :pickupPointId AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Vehicle> findByPickupPointId(@Param("pickupPointId") Long pickupPointId, Pageable pageable);

    /**
     * Public catalogue search for drivers: only ACTIVE vehicles of APPROVED companies,
     * so no ownership clause applies. Every filter is optional (null = not applied);
     * transmission and category are case-insensitive and the max price is inclusive.
     * When both pickupTime and returnTime are given, vehicles with an overlapping
     * PENDING_PAYMENT, CONFIRMED or ACTIVE booking are excluded. Intervals are half-open
     * [pickup, return): a booking ending exactly when the new pickup starts does not block.
     * Exposed as GET /vehicles/search/findAvailable.
     */
    @Query("SELECT v FROM Vehicle v WHERE v.status = cat.udl.eps.softarch.demo.domain.Vehicle.Status.ACTIVE "
            + "AND v.company.status = cat.udl.eps.softarch.demo.domain.Company.Status.APPROVED "
            + "AND (:pickupPointId IS NULL OR v.pickupPointId = :pickupPointId) "
            + "AND (:transmission IS NULL OR UPPER(v.transmission) = UPPER(:transmission)) "
            + "AND (:category IS NULL OR UPPER(v.category) = UPPER(:category)) "
            + "AND (:maxDailyPriceCents IS NULL OR v.dailyPriceCents <= :maxDailyPriceCents) "
            + "AND (:pickupTime IS NULL OR :returnTime IS NULL OR NOT EXISTS ("
            + "  SELECT b FROM Booking b WHERE b.vehicle = v "
            + "  AND b.status IN (cat.udl.eps.softarch.demo.domain.Booking.Status.PENDING_PAYMENT, "
            + "    cat.udl.eps.softarch.demo.domain.Booking.Status.CONFIRMED, "
            + "    cat.udl.eps.softarch.demo.domain.Booking.Status.ACTIVE) "
            + "  AND b.pickupTime < :returnTime AND b.returnTime > :pickupTime))")
    Page<Vehicle> findAvailable(@Param("pickupTime") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant pickupTime,
                                @Param("returnTime") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant returnTime,
                                @Param("pickupPointId") Long pickupPointId,
                                @Param("transmission") String transmission,
                                @Param("category") String category,
                                @Param("maxDailyPriceCents") Integer maxDailyPriceCents,
                                Pageable pageable);

    // Internal lookups for services/tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    Optional<Vehicle> findByPlate(String plate);

    /** Unfiltered lookup so BookingService (#70) can book a vehicle the driver does not own. */
    @RestResource(exported = false)
    Optional<Vehicle> findOneById(Long id);

    /**
     * Unfiltered lookup that locks the vehicle row until the transaction ends, so that
     * concurrent bookings of the same vehicle check availability one after the other (#80).
     */
    @RestResource(exported = false)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Vehicle v WHERE v.id = :id")
    Optional<Vehicle> findByIdForUpdate(@Param("id") Long id);

    @RestResource(exported = false)
    List<Vehicle> findAllByCompany(Company company);

    /**
     * Case-insensitive plate uniqueness checks for FleetManagementService (#133). The COMMIT
     * flush mode keeps the vehicle being validated from being flushed before the check.
     */
    @RestResource(exported = false)
    @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
    boolean existsByPlateIgnoreCase(String plate);

    @RestResource(exported = false)
    @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
    boolean existsByPlateIgnoreCaseAndIdNot(String plate, Long id);
}
