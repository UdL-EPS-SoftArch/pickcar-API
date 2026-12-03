package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.BookingExtra;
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
 * Extras follow the ownership of their booking: visible only to the booking's
 * driver or an ADMIN. Read-only over REST, like BookingRepository, until the
 * booking creation flow (#68/#70) adds them with their prices.
 */
@RepositoryRestResource
public interface BookingExtraRepository extends CrudRepository<BookingExtra, Long>, PagingAndSortingRepository<BookingExtra, Long> {

    String OWNERSHIP_CLAUSE =
        "e.booking.driver.email = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT e FROM BookingExtra e WHERE " + OWNERSHIP_CLAUSE)
    Page<BookingExtra> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT e FROM BookingExtra e WHERE " + OWNERSHIP_CLAUSE)
    List<BookingExtra> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT e FROM BookingExtra e WHERE " + OWNERSHIP_CLAUSE)
    List<BookingExtra> findAll();

    @Override
    @Query("SELECT e FROM BookingExtra e WHERE e.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<BookingExtra> findById(@Param("id") Long id);

    @Query("SELECT e FROM BookingExtra e WHERE e.booking = :booking AND (" + OWNERSHIP_CLAUSE + ")")
    Page<BookingExtra> findByBooking(@Param("booking") Booking booking, Pageable pageable);

    @Override
    @RestResource(exported = false)
    <S extends BookingExtra> S save(S extra);

    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(BookingExtra extra);

    // Internal lookup for services/tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    List<BookingExtra> findAllByBooking(Booking booking);
}
