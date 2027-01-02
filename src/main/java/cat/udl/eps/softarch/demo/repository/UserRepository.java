package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.CompanyRole;
import cat.udl.eps.softarch.demo.domain.User;
import jakarta.persistence.QueryHint;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import java.util.Optional;

@RepositoryRestResource
public interface UserRepository extends CrudRepository<User, Long>, PagingAndSortingRepository<User, Long> {

  String OWNERSHIP_CLAUSE =
      "u.email = ?#{authentication.name} " +
      "OR ?#{hasRole('ADMIN')} = true";

  @Override
  @Query("SELECT u FROM User u WHERE " + OWNERSHIP_CLAUSE)
  Page<User> findAll(Pageable pageable);

  @Override
  @Query("SELECT u FROM User u WHERE u.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
  Optional<User> findById(@Param("id") Long id);

  // Internal lookup (authentication, tests); not exported to avoid leaking registered emails
  @RestResource(exported = false)
  Optional<User> findByEmail(String email);

  // Internal lookup for services (no authentication context): not exposed over REST
  @RestResource(exported = false)
  Optional<User> findOneById(Long id);

  /** Ownership check for the @PreAuthorize expressions of the services (#170). */
  @RestResource(exported = false)
  boolean existsByIdAndEmail(Long id, String email);

  // Internal lookup of the stored password hash, used to detect password changes
  @RestResource(exported = false)
  @Query("SELECT u.password FROM User u WHERE u.id = :id")
  Optional<String> findPasswordHashById(@Param("id") Long id);

  /** Role of the user in the staff of the company, if any (#171). */
  @RestResource(exported = false)
  @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
  @Query("SELECT u.companyRole FROM User u WHERE u.email = :email AND u.company.id = :companyId")
  Optional<CompanyRole> findCompanyRole(@Param("email") String email, @Param("companyId") Long companyId);

  // Internal lookups of the stored staff data, used to detect changes
  @RestResource(exported = false)
  @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
  @Query("SELECT u.company.id FROM User u WHERE u.id = :id")
  Optional<Long> findCompanyIdById(@Param("id") Long id);

  @RestResource(exported = false)
  @QueryHints(@QueryHint(name = HibernateHints.HINT_FLUSH_MODE, value = "COMMIT"))
  @Query("SELECT u.companyRole FROM User u WHERE u.id = :id")
  Optional<CompanyRole> findCompanyRoleById(@Param("id") Long id);
}
