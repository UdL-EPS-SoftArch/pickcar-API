package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.domain.PickupPoint;
import cat.udl.eps.softarch.demo.service.CompanyAccessService;
import cat.udl.eps.softarch.demo.service.PickupPointService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.HandleBeforeDelete;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@Component
@RepositoryEventHandler
public class PickupPointEventHandler {

    final Logger logger = LoggerFactory.getLogger(PickupPoint.class);

    @PersistenceContext
    private EntityManager entityManager;

    private final PickupPointService pickupPointService;
    private final CompanyAccessService companyAccessService;

    public PickupPointEventHandler(PickupPointService pickupPointService, CompanyAccessService companyAccessService) {
        this.pickupPointService = pickupPointService;
        this.companyAccessService = companyAccessService;
    }

    @HandleBeforeCreate
    public void handlePickupPointPreCreate(PickupPoint pickupPoint) {
        logger.info("Before creating: {}", pickupPoint);
        Company company = pickupPoint.getCompany();
        if (company == null || company.getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Pickup point must have an associated company");
        }
        // Spring Data REST resolves associations to stubs carrying only the id, so
        // the owner has to be read from the persisted company.
        Company persistedCompany = persistedCompany(company.getId());
        if (persistedCompany == null || persistedCompany.getOwner() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Pickup point must have an associated company with an owner");
        }

        if (!isAdmin()) {
            if (authenticatedEmail() == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Authentication is required to create a pickup point");
            }
            checkCanManageFleet(persistedCompany);
        }

        if (pickupPoint.getActive() == null) {
            pickupPoint.setActive(true);
        }
    }

    @HandleBeforeSave
    public void handlePickupPointPreSave(PickupPoint pickupPoint) {
        logger.info("Before saving: {}", pickupPoint);
        if (pickupPoint.getCompany() == null || pickupPoint.getCompany().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Pickup point must have an associated company");
        }

        if (pickupPoint.getId() != null) {
            Long persistedCompanyId = persistedCompanyId(pickupPoint.getId());
            if (persistedCompanyId != null
                    && !Objects.equals(persistedCompanyId, pickupPoint.getCompany().getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "The company of a pickup point cannot be changed");
            }
            checkCanManageFleet(persistedCompany(persistedCompanyId));

            // Same rule as PickupPointService#deactivatePickupPoint (#132): no deactivation
            // while the pickup point has future bookings (409).
            if (Boolean.TRUE.equals(persistedActive(pickupPoint.getId()))
                    && Boolean.FALSE.equals(pickupPoint.getActive())) {
                try {
                    pickupPointService.requireNoFutureBookings(pickupPoint.getId());
                } catch (IllegalStateException e) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
                }
            }
        }
    }

    @HandleBeforeDelete
    public void handlePickupPointPreDelete(PickupPoint pickupPoint) {
        logger.info("Before deleting: {}", pickupPoint);
        checkCanManageFleet(pickupPoint.getCompany());
    }

    /** All the staff can see the company's resources, but only some roles can manage them (#171). */
    private void checkCanManageFleet(Company company) {
        if (!isAdmin() && !companyAccessService.isAllowed(company, Permission.MANAGE_FLEET)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the owner or a fleet manager of the company, or an ADMIN, can manage its pickup points");
        }
    }

    private Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private boolean isAuthenticated() {
        Authentication authentication = authentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() != null
                && !(authentication.getPrincipal() instanceof String);
    }

    private boolean isAdmin() {
        return isAuthenticated() && authentication().getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private String authenticatedEmail() {
        return isAuthenticated() ? authentication().getName() : null;
    }

    private Company persistedCompany(Long companyId) {
        Query query = entityManager.createQuery(
                "SELECT c FROM Company c WHERE c.id = :id");
        query.setParameter("id", companyId);
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            return (Company) query.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    private Boolean persistedActive(Long id) {
        Query query = entityManager.createQuery(
                "SELECT p.active FROM PickupPoint p WHERE p.id = :id");
        query.setParameter("id", id);
        // Do not flush the dirty entity we are about to validate.
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            return (Boolean) query.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    private Long persistedCompanyId(Long id) {
        Query query = entityManager.createQuery(
                "SELECT p.company.id FROM PickupPoint p WHERE p.id = :id");
        query.setParameter("id", id);
        // Do not flush the dirty entity we are about to validate.
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            Object value = query.getSingleResult();
            return value instanceof Number n ? n.longValue() : null;
        } catch (NoResultException e) {
            return null;
        }
    }
}
