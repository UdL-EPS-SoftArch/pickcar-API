package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.Vehicle.Status;
import cat.udl.eps.softarch.demo.service.CompanyAccessService;
import cat.udl.eps.softarch.demo.service.FleetManagementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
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
public class VehicleEventHandler {

    final Logger logger = LoggerFactory.getLogger(Vehicle.class);

    @PersistenceContext
    private EntityManager entityManager;

    private final FleetManagementService fleetManagementService;
    private final CompanyAccessService companyAccessService;

    public VehicleEventHandler(FleetManagementService fleetManagementService, CompanyAccessService companyAccessService) {
        this.fleetManagementService = fleetManagementService;
        this.companyAccessService = companyAccessService;
    }

    @HandleBeforeCreate
    public void handleVehiclePreCreate(Vehicle vehicle) {
        logger.info("Before creating: {}", vehicle);
        Company company = vehicle.getCompany();
        if (company == null || company.getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle must have an associated company");
        }
        // Spring Data REST resolves associations to stubs carrying only the id, so
        // the owner has to be read from the persisted company.
        Company persistedCompany = persistedCompany(company.getId());
        if (persistedCompany == null || persistedCompany.getOwner() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle must have an associated company with an owner");
        }

        if (!isAdmin()) {
            if (authenticatedEmail() == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Authentication is required to create a vehicle");
            }
            checkCanManageFleet(persistedCompany);
        }

        // Same fleet rules as FleetManagementService (#133): approved company (400),
        // case-insensitive unique plate (409) and pickup point of the same company (400).
        try {
            fleetManagementService.requireApprovedToAddVehicles(persistedCompany);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        vehicle.setPlate(checkPlate(vehicle.getPlate(), null));
        checkPickupPoint(persistedCompany.getId(), vehicle.getPickupPointId());

        // Business rule: new vehicles always start pending verification.
        vehicle.setStatus(Status.PENDING);
    }

    @HandleBeforeSave
    public void handleVehiclePreSave(Vehicle vehicle) {
        logger.info("Before saving: {}", vehicle);
        if (vehicle.getCompany() == null || vehicle.getCompany().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle must have an associated company");
        }

        if (vehicle.getId() != null) {
            Long persistedCompanyId = persistedCompanyId(vehicle.getId());
            if (persistedCompanyId != null
                    && !Objects.equals(persistedCompanyId, vehicle.getCompany().getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "The company of a Vehicle cannot be changed");
            }
            checkCanManageFleet(persistedCompany(persistedCompanyId));

            // Only re-check the plate and pickup point when they change (#133).
            if (vehicle.getPlate() != null
                    && !vehicle.getPlate().equals(persistedValue("plate", vehicle.getId()))) {
                vehicle.setPlate(checkPlate(vehicle.getPlate(), vehicle.getId()));
            }
            if (!Objects.equals(persistedPickupPointId(vehicle.getId()), vehicle.getPickupPointId())) {
                checkPickupPoint(vehicle.getCompany().getId(), vehicle.getPickupPointId());
            }

            Status persistedStatus = persistedStatus(vehicle.getId());
            Status newStatus = vehicle.getStatus();
            boolean statusChanged = persistedStatus != null && persistedStatus != newStatus;

            if (statusChanged && !isAdmin()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only an ADMIN can change the status of a vehicle");
            }
            if (statusChanged && !isValidTransition(persistedStatus, newStatus)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Invalid status transition: " + persistedStatus + " -> " + newStatus);
            }
            // Same rule as FleetManagementService#retireVehicle (#139)
            if (statusChanged && newStatus == Status.RETIRED) {
                checkNoOpenBookings(vehicle.getId());
            }
        }

        // A vehicle can only be available when the company itself has been approved.
        if (vehicle.getStatus() == Status.ACTIVE
                && persistedCompanyStatus(vehicle.getCompany().getId()) != Company.Status.APPROVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A vehicle can only be ACTIVE when its company is APPROVED");
        }
    }

    private static boolean isValidTransition(Status from, Status to) {
        return switch (from) {
            case PENDING -> to == Status.ACTIVE || to == Status.REJECTED;
            case ACTIVE -> to == Status.PAUSED || to == Status.RETIRED;
            case PAUSED -> to == Status.ACTIVE || to == Status.RETIRED;
            case REJECTED, RETIRED -> false;
        };
    }

    private String checkPlate(String plate, Long vehicleId) {
        try {
            return fleetManagementService.validatePlate(plate, vehicleId);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    private void checkPickupPoint(Long companyId, Long pickupPointId) {
        try {
            fleetManagementService.validatePickupPoint(companyId, pickupPointId);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    private void checkNoOpenBookings(Long vehicleId) {
        try {
            fleetManagementService.requireNoOpenBookings(vehicleId);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    @HandleBeforeDelete
    public void handleVehiclePreDelete(Vehicle vehicle) {
        logger.info("Before deleting: {}", vehicle);
        checkCanManageFleet(vehicle.getCompany());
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
        // Works for both the domain User and Spring Security's UserDetails principal.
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

    private Object persistedValue(String field, Long id) {
        Query query = entityManager.createQuery(
                "SELECT v." + field + " FROM Vehicle v WHERE v.id = :id");
        query.setParameter("id", id);
        // Do not flush the dirty entity we are about to validate.
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            return query.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    private Long persistedCompanyId(Long id) {
        Object value = persistedValue("company.id", id);
        return value instanceof Number n ? n.longValue() : null;
    }

    private Long persistedPickupPointId(Long id) {
        Object value = persistedValue("pickupPointId", id);
        return value instanceof Number n ? n.longValue() : null;
    }

    private Status persistedStatus(Long id) {
        Object value = persistedValue("status", id);
        if (value instanceof Status status) {
            return status;
        }
        return value instanceof String s ? Status.valueOf(s) : null;
    }

    private Company.Status persistedCompanyStatus(Long companyId) {
        if (companyId == null) {
            return null;
        }
        Query query = entityManager.createQuery(
                "SELECT c.status FROM Company c WHERE c.id = :id");
        query.setParameter("id", companyId);
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            Object value = query.getSingleResult();
            if (value instanceof Company.Status status) {
                return status;
            }
            return value instanceof String s ? Company.Status.valueOf(s) : null;
        } catch (NoResultException e) {
            return null;
        }
    }
}
