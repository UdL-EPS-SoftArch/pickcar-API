package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Booking;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

/**
 * Internal repository for now: not exported over REST until #63 adds the
 * driver-ownership SpEL queries and the booking lifecycle handler.
 */
@RepositoryRestResource(exported = false)
public interface BookingRepository extends CrudRepository<Booking, Long> {
}
