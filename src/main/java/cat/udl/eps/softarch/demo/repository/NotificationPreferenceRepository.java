package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.NotificationPreference;
import cat.udl.eps.softarch.demo.domain.User;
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

/** Preferences are visible to, and managed by, the user they belong to and ADMINs. */
@RepositoryRestResource
public interface NotificationPreferenceRepository extends CrudRepository<NotificationPreference, Long>, PagingAndSortingRepository<NotificationPreference, Long> {

    String OWNERSHIP_CLAUSE =
        "p.user.email = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    @Override
    @Query("SELECT p FROM NotificationPreference p WHERE " + OWNERSHIP_CLAUSE)
    Page<NotificationPreference> findAll(Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM NotificationPreference p WHERE " + OWNERSHIP_CLAUSE)
    List<NotificationPreference> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT p FROM NotificationPreference p WHERE " + OWNERSHIP_CLAUSE)
    List<NotificationPreference> findAll();

    @Override
    @Query("SELECT p FROM NotificationPreference p WHERE p.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<NotificationPreference> findById(@Param("id") Long id);

    // Internal lookup for services and tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    List<NotificationPreference> findAllByUser(User user);
}
