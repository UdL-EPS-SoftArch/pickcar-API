package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehiclePhoto;
import cat.udl.eps.softarch.demo.service.CompanyAccessService;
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
public class VehiclePhotoEventHandler {

    final Logger logger = LoggerFactory.getLogger(VehiclePhoto.class);

    @PersistenceContext
    private EntityManager entityManager;

    private final CompanyAccessService companyAccessService;

    public VehiclePhotoEventHandler(CompanyAccessService companyAccessService) {
        this.companyAccessService = companyAccessService;
    }

    @HandleBeforeCreate
    public void handleVehiclePhotoPreCreate(VehiclePhoto photo) {
        logger.info("Before creating: {}", photo);
        Vehicle vehicle = photo.getVehicle();
        if (vehicle == null || vehicle.getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle photo must have an associated vehicle");
        }
        // Spring Data REST resolves associations to stubs carrying only the id, so
        // the owner has to be read from the persisted vehicle's company.
        Company company = persistedVehicleCompany(vehicle.getId());
        if (company == null || company.getOwner() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle photo must have an associated vehicle of a company with an owner");
        }

        if (!isAdmin()) {
            if (authenticatedEmail() == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Authentication is required to create a vehicle photo");
            }
            checkCanManageFleet(company);
        }

        if (photo.getSortOrder() == null) {
            photo.setSortOrder(0);
        }
    }

    @HandleBeforeSave
    public void handleVehiclePhotoPreSave(VehiclePhoto photo) {
        logger.info("Before saving: {}", photo);
        if (photo.getVehicle() == null || photo.getVehicle().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle photo must have an associated vehicle");
        }

        if (photo.getId() != null) {
            Long persistedVehicleId = persistedVehicleId(photo.getId());
            if (persistedVehicleId != null
                    && !Objects.equals(persistedVehicleId, photo.getVehicle().getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "The vehicle of a vehicle photo cannot be changed");
            }
            checkCanManageFleet(persistedVehicleCompany(persistedVehicleId));
        }
    }

    @HandleBeforeDelete
    public void handleVehiclePhotoPreDelete(VehiclePhoto photo) {
        logger.info("Before deleting: {}", photo);
        checkCanManageFleet(photo.getVehicle().getCompany());
    }

    /** All the staff can see the company's resources, but only some roles can manage them (#171). */
    private void checkCanManageFleet(Company company) {
        if (!isAdmin() && !companyAccessService.isAllowed(company, Permission.MANAGE_FLEET)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the owner or a fleet manager of the company, or an ADMIN, can manage its fleet");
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

    private Company persistedVehicleCompany(Long vehicleId) {
        Query query = entityManager.createQuery(
                "SELECT v.company FROM Vehicle v WHERE v.id = :id");
        query.setParameter("id", vehicleId);
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            return (Company) query.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    private Long persistedVehicleId(Long id) {
        Query query = entityManager.createQuery(
                "SELECT p.vehicle.id FROM VehiclePhoto p WHERE p.id = :id");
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
