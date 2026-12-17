package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.IncidentService;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

/**
 * Reporting an incident over REST: the reporter is the authenticated user, who must be the
 * booking's driver, the owner of the company of the booked vehicle, or an ADMIN. The status
 * and resolution are read-only over JSON; review and resolution belong to the IncidentService.
 * The validation rules of #145 are those of the IncidentService: incidents only on ACTIVE or
 * COMPLETED bookings (409 otherwise), and only the company of the vehicle or an ADMIN can set
 * or change the estimated cost (403 otherwise, so a driver cannot).
 */
@Component
@RepositoryEventHandler
public class IncidentEventHandler {

    final Logger logger = LoggerFactory.getLogger(Incident.class);

    @PersistenceContext
    private EntityManager entityManager;

    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final IncidentService incidentService;

    public IncidentEventHandler(UserRepository userRepository, BookingRepository bookingRepository,
                                IncidentService incidentService) {
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
        this.incidentService = incidentService;
    }

    @HandleBeforeCreate
    public void handleIncidentPreCreate(Incident incident) {
        logger.info("Before creating: {}", incident);
        Long bookingId = bookingIdOf(incident);
        String email = authenticatedEmail();
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Authentication is required to report an incident");
        }
        if (!isAdmin() && !isDriverOrCompanyOwner(bookingId, email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the driver of the booking or the company owning the vehicle can report an incident");
        }
        Booking booking = bookingRepository.findOneById(bookingId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "An incident must have an associated booking"));
        if (incident.getEstimatedCostCents() != null) {
            checkCanSetEstimatedCost(booking);
        }
        try {
            incidentService.checkReportable(booking);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        User reporter = userRepository.findByEmail(email).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Unknown reporter"));
        incident.setReporter(reporter);
        incident.setStatus(Incident.Status.OPEN);
    }

    @HandleBeforeSave
    public void handleIncidentPreSave(Incident incident) {
        logger.info("Before saving: {}", incident);
        Long bookingId = bookingIdOf(incident);
        if (!Objects.equals(persistedBookingId(incident.getId()), bookingId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The booking of an incident cannot be changed");
        }
        if (!isAdmin()) {
            String reporterEmail = incident.getReporter() != null ? incident.getReporter().getEmail() : null;
            if (reporterEmail == null || !reporterEmail.equals(authenticatedEmail())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only the reporter or an ADMIN can modify an incident");
            }
        }
        if (!Objects.equals(persistedEstimatedCost(incident.getId()), incident.getEstimatedCostCents())) {
            checkCanSetEstimatedCost(bookingRepository.findOneById(bookingId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "An incident must have an associated booking")));
        }
    }

    private void checkCanSetEstimatedCost(Booking booking) {
        try {
            incidentService.checkCanSetEstimatedCost(booking);
        } catch (AccessDeniedException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, e.getMessage());
        }
    }

    private Long bookingIdOf(Incident incident) {
        if (incident.getBooking() == null || incident.getBooking().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "An incident must have an associated booking");
        }
        return incident.getBooking().getId();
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

    // Read from the database: associations resolved from URIs may be stubs carrying only the id.
    private boolean isDriverOrCompanyOwner(Long bookingId, String email) {
        Query query = entityManager.createQuery(
                "SELECT COUNT(b) FROM Booking b WHERE b.id = :id "
                + "AND (b.driver.email = :email OR b.vehicle.company.owner.email = :email)");
        query.setParameter("id", bookingId);
        query.setParameter("email", email);
        query.setFlushMode(FlushModeType.COMMIT);
        return ((Number) query.getSingleResult()).longValue() > 0;
    }

    private Long persistedBookingId(Long incidentId) {
        return persistedNumber("SELECT i.booking.id FROM Incident i WHERE i.id = :id", incidentId);
    }

    private Integer persistedEstimatedCost(Long incidentId) {
        Long cost = persistedNumber("SELECT i.estimatedCostCents FROM Incident i WHERE i.id = :id", incidentId);
        return cost == null ? null : cost.intValue();
    }

    private Long persistedNumber(String jpql, Long incidentId) {
        if (incidentId == null) {
            return null;
        }
        Query query = entityManager.createQuery(jpql);
        query.setParameter("id", incidentId);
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
