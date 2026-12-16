package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehiclePhoto;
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
public class VehiclePhotoEventHandler {

    final Logger logger = LoggerFactory.getLogger(VehiclePhoto.class);

    @PersistenceContext
    private EntityManager entityManager;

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
        String ownerEmail = persistedVehicleOwnerEmail(vehicle.getId());
        if (ownerEmail == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vehicle photo must have an associated vehicle of a company with an owner");
        }

        if (!isAdmin()) {
            String email = authenticatedEmail();
            if (email == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Authentication is required to create a vehicle photo");
            }
            if (!email.equals(ownerEmail)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "A vehicle photo can only be created for a vehicle of a company owned by the authenticated user");
            }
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
