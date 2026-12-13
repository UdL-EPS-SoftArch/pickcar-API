package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Payment;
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
 * Payments follow the ownership of their booking: visible only to the booking's
 * driver or an ADMIN. Read-only over REST: they are written by the PaymentService
 * (#72) and provider webhooks (#85), and never deleted, to keep the money trail.
 */
@RepositoryRestResource
public interface PaymentRepository extends CrudRepository<Payment, Long>, PagingAndSortingRepository<Payment, Long> {

    String OWNERSHIP_CLAUSE =
        "p.booking.driver.email = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT p FROM Payment p WHERE " + OWNERSHIP_CLAUSE)
    Page<Payment> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM Payment p WHERE " + OWNERSHIP_CLAUSE)
    List<Payment> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM Payment p WHERE " + OWNERSHIP_CLAUSE)
    List<Payment> findAll();

    @Override
    @Query("SELECT p FROM Payment p WHERE p.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Payment> findById(@Param("id") Long id);

    @Query("SELECT p FROM Payment p WHERE p.booking = :booking AND (" + OWNERSHIP_CLAUSE + ")")
    Page<Payment> findByBooking(@Param("booking") Booking booking, Pageable pageable);

    @Override
    @RestResource(exported = false)
    <S extends Payment> S save(S payment);

    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(Payment payment);

    // Internal lookups for services, webhooks and tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    List<Payment> findAllByBooking(Booking booking);

    @RestResource(exported = false)
    Optional<Payment> findByProviderTransactionId(String providerTransactionId);

    @RestResource(exported = false)
    Optional<Payment> findOneById(Long id);

    /** Used by the PaymentService (#72) to detect duplicate payment submissions. */
    @RestResource(exported = false)
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @RestResource(exported = false)
    List<Payment> findAllByBookingAndTypeAndStatus(Booking booking, Payment.Type type, Payment.Status status);
}
