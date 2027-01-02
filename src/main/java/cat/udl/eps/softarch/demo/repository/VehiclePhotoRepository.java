package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehiclePhoto;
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
 * Vehicle photos follow the ownership of their vehicle's company: visible to the
 * company owner, its staff and ADMINs. The event handler checks who can edit them (#171).
 */
@RepositoryRestResource
public interface VehiclePhotoRepository extends CrudRepository<VehiclePhoto, Long>, PagingAndSortingRepository<VehiclePhoto, Long> {

    String OWNERSHIP_CLAUSE =
        "p.vehicle.company.owner.email = ?#{authentication.name} " +
        "OR EXISTS (SELECT s FROM User s WHERE s.company = p.vehicle.company AND s.email = ?#{authentication.name}) " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT p FROM VehiclePhoto p WHERE " + OWNERSHIP_CLAUSE)
    Page<VehiclePhoto> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM VehiclePhoto p WHERE " + OWNERSHIP_CLAUSE)
    List<VehiclePhoto> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM VehiclePhoto p WHERE " + OWNERSHIP_CLAUSE)
    List<VehiclePhoto> findAll();

    @Override
    @Query("SELECT p FROM VehiclePhoto p WHERE p.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<VehiclePhoto> findById(@Param("id") Long id);

    /** Photos of a vehicle in display order. */
    @Query("SELECT p FROM VehiclePhoto p WHERE p.vehicle = :vehicle AND (" + OWNERSHIP_CLAUSE + ") ORDER BY p.sortOrder ASC")
    Page<VehiclePhoto> findByVehicle(@Param("vehicle") Vehicle vehicle, Pageable pageable);

    // Internal lookups for services/tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    Optional<VehiclePhoto> findByStoragePath(String storagePath);

    @RestResource(exported = false)
    List<VehiclePhoto> findAllByVehicleOrderBySortOrderAsc(Vehicle vehicle);
}
