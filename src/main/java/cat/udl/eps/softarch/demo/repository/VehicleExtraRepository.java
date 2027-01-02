package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehicleExtra;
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
 * Vehicle extras follow the ownership of their vehicle's company: visible to the
 * company owner, its staff and ADMINs. The event handler checks who can edit them (#171).
 */
@RepositoryRestResource
public interface VehicleExtraRepository extends CrudRepository<VehicleExtra, Long>, PagingAndSortingRepository<VehicleExtra, Long> {

    String OWNERSHIP_CLAUSE =
        "e.vehicle.company.owner.email = ?#{authentication.name} " +
        "OR EXISTS (SELECT s FROM User s WHERE s.company = e.vehicle.company AND s.email = ?#{authentication.name}) " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT e FROM VehicleExtra e WHERE " + OWNERSHIP_CLAUSE)
    Page<VehicleExtra> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT e FROM VehicleExtra e WHERE " + OWNERSHIP_CLAUSE)
    List<VehicleExtra> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT e FROM VehicleExtra e WHERE " + OWNERSHIP_CLAUSE)
    List<VehicleExtra> findAll();

    @Override
    @Query("SELECT e FROM VehicleExtra e WHERE e.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<VehicleExtra> findById(@Param("id") Long id);

    @Query("SELECT e FROM VehicleExtra e WHERE e.vehicle = :vehicle AND (" + OWNERSHIP_CLAUSE + ")")
    Page<VehicleExtra> findByVehicle(@Param("vehicle") Vehicle vehicle, Pageable pageable);

    // Internal lookups for services/tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    Optional<VehicleExtra> findByName(String name);

    @RestResource(exported = false)
    List<VehicleExtra> findAllByVehicle(Vehicle vehicle);
}
