package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import java.util.List;
import java.util.Optional;

/**
 * Inspections follow the ownership of their booking: visible only to the booking's
 * driver or an ADMIN. Read-only over REST: check-in and check-out are recorded by the
 * InspectionService (#104), and inspections are never deleted, as they are evidence of
 * the vehicle's condition.
 */
@RepositoryRestResource
public interface InspectionRepository extends CrudRepository<Inspection, Long>, PagingAndSortingRepository<Inspection, Long> {

    String OWNERSHIP_CLAUSE =
        "i.booking.driver.email = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT i FROM Inspection i WHERE " + OWNERSHIP_CLAUSE)
    Page<Inspection> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT i FROM Inspection i WHERE " + OWNERSHIP_CLAUSE)
    List<Inspection> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT i FROM Inspection i WHERE " + OWNERSHIP_CLAUSE)
    List<Inspection> findAll();

    @Override
    @Query("SELECT i FROM Inspection i WHERE i.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Inspection> findById(@Param("id") Long id);

    @Query("SELECT i FROM Inspection i WHERE i.booking = :booking AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Inspection> findByBooking(@Param("booking") Booking booking, Pageable pageable);

    @Override
    @RestResource(exported = false)
    <S extends Inspection> S save(S inspection);

    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(Inspection inspection);

    // Internal lookups for services and tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    Optional<Inspection> findByBookingAndType(Booking booking, Inspection.Type type);

    @RestResource(exported = false)
    List<Inspection> findAllByBooking(Booking booking);
}
