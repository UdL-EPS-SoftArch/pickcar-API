package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehicleExtra;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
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
public class VehicleExtraEventHandler {

    final Logger logger = LoggerFactory.getLogger(VehicleExtra.class);

    @PersistenceContext
    private EntityManager entityManager;

    @HandleBeforeCreate
    public void handleVehicleExtraPreCreate(VehicleExtra extra) {
        logger.info("Before creating: {}", extra);
        Vehicle vehicle = extra.getVehicle();
        if (vehicle == null || vehicle.getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle extra must have an associated vehicle");
        }
        // Spring Data REST resolves associations to stubs carrying only the id, so
        // the owner has to be read from the persisted vehicle's company.
        String ownerEmail = persistedVehicleOwnerEmail(vehicle.getId());
        if (ownerEmail == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle extra must have an associated vehicle of a company with an owner");
        }

        if (!isAdmin()) {
            String email = authenticatedEmail();
            if (email == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Authentication is required to create a vehicle extra");
            }
            if (!email.equals(ownerEmail)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "A vehicle extra can only be created for a vehicle of a company owned by the authenticated user");
            }
        }
    }

    @HandleBeforeSave
    public void handleVehicleExtraPreSave(VehicleExtra extra) {
        logger.info("Before saving: {}", extra);
        if (extra.getVehicle() == null || extra.getVehicle().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle extra must have an associated vehicle");
        }

        if (extra.getId() != null) {
            Long persistedVehicleId = persistedVehicleId(extra.getId());
            if (persistedVehicleId != null
                    && !Objects.equals(persistedVehicleId, extra.getVehicle().getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "The vehicle of a vehicle extra cannot be changed");
            }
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

    private String persistedVehicleOwnerEmail(Long vehicleId) {
        Query query = entityManager.createQuery(
                "SELECT v.company.owner.email FROM Vehicle v WHERE v.id = :id");
        query.setParameter("id", vehicleId);
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            return (String) query.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }

    private Long persistedVehicleId(Long id) {
        Query query = entityManager.createQuery(
                "SELECT e.vehicle.id FROM VehicleExtra e WHERE e.id = :id");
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
