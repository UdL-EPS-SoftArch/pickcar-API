package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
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
 * Inspection photos follow the ownership of their inspection's booking: visible only
 * to the booking's driver or an ADMIN. Read-only over REST, like InspectionRepository:
 * they are stored together with their inspection by the InspectionService (#104).
 */
@RepositoryRestResource
public interface InspectionPhotoRepository extends CrudRepository<InspectionPhoto, Long>, PagingAndSortingRepository<InspectionPhoto, Long> {

    String OWNERSHIP_CLAUSE =
        "p.inspection.booking.driver.email = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT p FROM InspectionPhoto p WHERE " + OWNERSHIP_CLAUSE)
    Page<InspectionPhoto> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM InspectionPhoto p WHERE " + OWNERSHIP_CLAUSE)
    List<InspectionPhoto> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM InspectionPhoto p WHERE " + OWNERSHIP_CLAUSE)
    List<InspectionPhoto> findAll();

    @Override
    @Query("SELECT p FROM InspectionPhoto p WHERE p.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<InspectionPhoto> findById(@Param("id") Long id);

    @Query("SELECT p FROM InspectionPhoto p WHERE p.inspection = :inspection AND (" + OWNERSHIP_CLAUSE + ")")
    Page<InspectionPhoto> findByInspection(@Param("inspection") Inspection inspection, Pageable pageable);

    @Override
    @RestResource(exported = false)
    <S extends InspectionPhoto> S save(S photo);

    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(InspectionPhoto photo);

    // Internal lookup for services and tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    List<InspectionPhoto> findAllByInspection(Inspection inspection);
}
