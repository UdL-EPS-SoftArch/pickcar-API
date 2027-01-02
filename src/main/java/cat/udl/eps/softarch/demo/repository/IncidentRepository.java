package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Incidents are visible to the driver of their booking, to the owner and the staff of
 * the company of the booked vehicle, and to ADMINs. POST/PUT/PATCH go through the IncidentEventHandler, which
 * assigns the reporter and checks they are the driver or the company. Over REST only the
 * driver (or an ADMIN) can reference the booking, as companies cannot resolve booking URIs:
 * companies will report through the IncidentService (#144). DELETE is not exported:
 * incidents are evidence for deposit disputes and are resolved, never deleted.
 */
@RepositoryRestResource
public interface IncidentRepository extends CrudRepository<Incident, Long>, PagingAndSortingRepository<Incident, Long> {

    String OWNERSHIP_CLAUSE =
        "i.booking.driver.email = ?#{authentication.name} " +
        "OR i.booking.vehicle.company.owner.email = ?#{authentication.name} " +
        "OR EXISTS (SELECT s FROM User s WHERE s.company = i.booking.vehicle.company AND s.email = ?#{authentication.name}) " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT i FROM Incident i WHERE " + OWNERSHIP_CLAUSE)
    Page<Incident> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT i FROM Incident i WHERE " + OWNERSHIP_CLAUSE)
    List<Incident> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT i FROM Incident i WHERE " + OWNERSHIP_CLAUSE)
    List<Incident> findAll();

    @Override
    @Query("SELECT i FROM Incident i WHERE i.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Incident> findById(@Param("id") Long id);

    /**
     * Searched by the booking id rather than its URI: a company owner cannot resolve the
     * URI of a booking of its vehicles (BookingRepository#findById is driver/ADMIN only).
     */
    @Query("SELECT i FROM Incident i WHERE i.booking.id = :bookingId AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Incident> findByBookingId(@Param("bookingId") Long bookingId, Pageable pageable);

    @Query("SELECT i FROM Incident i WHERE i.status = :status AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Incident> findByStatus(@Param("status") Incident.Status status, Pageable pageable);

    // Incidents are resolved, never deleted (see class comment)
    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(Incident incident);

    // Internal lookups for services and tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    Optional<Incident> findOneById(Long id);

    @RestResource(exported = false)
    List<Incident> findAllByBooking(Booking booking);

    @RestResource(exported = false)
    List<Incident> findAllByDescription(String description);

    /** Whether the booking has incidents in any of the statuses, e.g. still OPEN or UNDER_REVIEW (#146). */
    @RestResource(exported = false)
    boolean existsByBookingAndStatusIn(Booking booking, Collection<Incident.Status> statuses);

    /** Sum of the deductions from the deposit of the RESOLVED incidents of a booking, 0 if none (#146). */
    @RestResource(exported = false)
    @Query("SELECT COALESCE(SUM(i.deductionAmountCents), 0) FROM Incident i "
            + "WHERE i.booking = :booking AND i.status = cat.udl.eps.softarch.demo.domain.Incident.Status.RESOLVED")
    long sumResolvedDeductions(@Param("booking") Booking booking);
}
