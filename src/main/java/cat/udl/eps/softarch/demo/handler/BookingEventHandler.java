package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Booking.Status;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.service.BookingService;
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

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Before create (ADMIN only for now): the booking starts PENDING_PAYMENT,
 * holds the vehicle for a limited time and freezes its price. Before save: only valid
 * status transitions are accepted, and a driver can only cancel their own booking.
 */
@Component
@RepositoryEventHandler
public class BookingEventHandler {

    final Logger logger = LoggerFactory.getLogger(Booking.class);

    @PersistenceContext
    private EntityManager entityManager;

    private final BookingRepository bookingRepository;
    private final BookingService bookingService;

    public BookingEventHandler(BookingRepository bookingRepository, BookingService bookingService) {
        this.bookingRepository = bookingRepository;
        this.bookingService = bookingService;
    }

    @HandleBeforeCreate
    public void handleBookingPreCreate(Booking booking) {
        logger.info("Before creating: {}", booking);
        // Drivers cannot resolve vehicle URIs (VehicleRepository#findById is owner/ADMIN only),
        // so for now only an ADMIN creates bookings over REST, on behalf of a driver.
        // Drivers will book through BookingService (#70).
        if (!isAdmin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only an ADMIN can create bookings through the API");
        }
        if (booking.getDriver() == null || booking.getDriver().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking must have an associated driver");
        }
        User driver = entityManager.find(User.class, booking.getDriver().getId());
        if (driver == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking must have an associated driver");
        }
        // Business rule (#80): only verified drivers can book, also when an ADMIN books for them.
        try {
            bookingService.checkCanBook(driver);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }

        if (booking.getVehicle() == null || booking.getVehicle().getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking must have an associated vehicle");
        }
        Vehicle vehicle = entityManager.find(Vehicle.class, booking.getVehicle().getId());
        if (vehicle == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking must have an associated vehicle");
        }
        if (vehicle.getStatus() != Vehicle.Status.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only ACTIVE vehicles can be booked");
        }

        Instant pickup = booking.getPickupTime();
        Instant ret = booking.getReturnTime();
        if (pickup == null || ret == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The pickup and return times are required");
        }
        if (pickup.isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Pickup time cannot be in the past");
        }
        if (!ret.isAfter(pickup)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The return time must be after the pickup time");
        }
        if (bookingRepository.existsOverlapping(vehicle.getId(), pickup, ret)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The vehicle is not available for the requested period");
        }

        // Business rule: new bookings wait for payment, hold the vehicle meanwhile and
        // freeze their price. Extras are only added through BookingService#startBooking.
        bookingService.applyPendingPaymentDefaults(booking, vehicle, List.of());
    }

    @HandleBeforeSave
    public void handleBookingPreSave(Booking booking) {
        logger.info("Before saving: {}", booking);
        if (booking.getId() == null) {
            return;
        }
        Object[] persisted = persistedState(booking.getId());
        if (persisted == null) {
            return;
        }
        Status persistedStatus = (Status) persisted[0];
        Long persistedDriverId = (Long) persisted[1];
        Long persistedVehicleId = (Long) persisted[2];
        Instant persistedPickup = (Instant) persisted[3];
        Instant persistedReturn = (Instant) persisted[4];

        // The price snapshot depends on these, so they are fixed once the booking exists.
        if (!Objects.equals(persistedDriverId, idOf(booking.getDriver()))
                || !Objects.equals(persistedVehicleId, idOf(booking.getVehicle()))
                || !Objects.equals(persistedPickup, booking.getPickupTime())
                || !Objects.equals(persistedReturn, booking.getReturnTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The driver, vehicle and dates of a booking cannot be changed");
        }

        Status newStatus = booking.getStatus();
        if (newStatus == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A booking must have a status");
        }
        if (persistedStatus == newStatus) {
            return;
        }
        // Business rule: a driver may only cancel; any other change is an ADMIN/system action.
        if (newStatus != Status.CANCELLED && !isAdmin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only an ADMIN can change the status of a booking to " + newStatus);
        }
        if (!persistedStatus.canTransitionTo(newStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid status transition: " + persistedStatus + " -> " + newStatus);
        }
        if (newStatus == Status.CONFIRMED) {
            booking.setConfirmedAt(Instant.now());
        }
    }

    private static Long idOf(Object entity) {
        if (entity instanceof User user) {
            return user.getId();
        }
        return entity instanceof Vehicle vehicle ? vehicle.getId() : null;
    }

    private Object[] persistedState(Long id) {
        Query query = entityManager.createQuery(
                "SELECT b.status, b.driver.id, b.vehicle.id, b.pickupTime, b.returnTime "
                        + "FROM Booking b WHERE b.id = :id");
        query.setParameter("id", id);
        // Do not flush the dirty entity we are about to validate.
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            return (Object[]) query.getSingleResult();
        } catch (NoResultException e) {
            return null;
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
}
