package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.PickupPoint;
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

@RepositoryRestResource
public interface PickupPointRepository extends CrudRepository<PickupPoint, Long>, PagingAndSortingRepository<PickupPoint, Long> {

    String OWNERSHIP_CLAUSE =
        "p.company.owner.email = ?#{authentication.name} " +
        "OR EXISTS (SELECT s FROM User s WHERE s.company = p.company AND s.email = ?#{authentication.name}) " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT p FROM PickupPoint p WHERE " + OWNERSHIP_CLAUSE)
    Page<PickupPoint> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM PickupPoint p WHERE " + OWNERSHIP_CLAUSE)
    List<PickupPoint> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM PickupPoint p WHERE " + OWNERSHIP_CLAUSE)
    List<PickupPoint> findAll();

    @Override
    @Query("SELECT p FROM PickupPoint p WHERE p.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<PickupPoint> findById(@Param("id") Long id);

    @Query("SELECT p FROM PickupPoint p WHERE p.company = :company AND (" + OWNERSHIP_CLAUSE + ")")
    Page<PickupPoint> findByCompany(@Param("company") Company company, Pageable pageable);

    @Query("SELECT p FROM PickupPoint p WHERE p.active = :active AND (" + OWNERSHIP_CLAUSE + ")")
    Page<PickupPoint> findByActive(@Param("active") Boolean active, Pageable pageable);

    // Internal lookups for services/tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    Optional<PickupPoint> findByName(String name);

    @RestResource(exported = false)
    List<PickupPoint> findAllByCompany(Company company);

    /** Unfiltered lookup to check that a vehicle's pickup point belongs to its company (#133). */
    @RestResource(exported = false)
    Optional<PickupPoint> findOneById(Long id);
}
