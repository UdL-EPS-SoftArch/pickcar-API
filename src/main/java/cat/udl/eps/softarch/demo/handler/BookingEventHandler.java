package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Booking.Status;
import cat.udl.eps.softarch.demo.domain.PriceSnapshot;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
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

    private static final long SECONDS_PER_DAY = Duration.ofDays(1).getSeconds();

    @PersistenceContext
    private EntityManager entityManager;

    private final BookingRepository bookingRepository;
    private final long holdMinutes;
    private final BigDecimal taxRate;

    public BookingEventHandler(BookingRepository bookingRepository,
                               @Value("${pickcar.booking.hold-minutes:15}") long holdMinutes,
                               @Value("${pickcar.booking.tax-rate:0.21}") BigDecimal taxRate) {
        this.bookingRepository = bookingRepository;
        this.holdMinutes = holdMinutes;
        this.taxRate = taxRate.setScale(4, RoundingMode.HALF_UP);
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
        if (!ret.isAfter(pickup)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The return time must be after the pickup time");
        }
        if (bookingRepository.existsOverlapping(vehicle.getId(), pickup, ret)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The vehicle is not available for the requested period");
        }

        // Business rule: new bookings wait for payment and hold the vehicle meanwhile.
        Instant now = Instant.now();
        booking.setStatus(Status.PENDING_PAYMENT);
        booking.setHoldExpiresAt(now.plus(Duration.ofMinutes(holdMinutes)));
        booking.setConfirmedAt(null);
        booking.setPaymentIntentId(null);
        if (booking.getPickupPointId() == null) {
            booking.setPickupPointId(vehicle.getPickupPointId());
        }

        snapshotPrice(booking, vehicle);
    }

    /**
     * Freezes the price from the vehicle's current rates. Every started day is charged;
     * extras are added later by the booking flow (#70), so they start at 0.
     * To be replaced by PricingService#calculateBreakdown (#71).
     */
    private void snapshotPrice(Booking booking, Vehicle vehicle) {
        long seconds = Duration.between(booking.getPickupTime(), booking.getReturnTime()).getSeconds();
        long days = Math.max(1, (seconds + SECONDS_PER_DAY - 1) / SECONDS_PER_DAY);
        int baseCents = Math.toIntExact(days * vehicle.getDailyPriceCents());
        int extrasCents = 0;
        int taxesCents = BigDecimal.valueOf((long) baseCents + extrasCents)
                .multiply(taxRate)
                .setScale(0, RoundingMode.HALF_UP)
                .intValueExact();

        PriceSnapshot snapshot = new PriceSnapshot();
        snapshot.setDailyPriceCents(vehicle.getDailyPriceCents());
        snapshot.setExtrasCents(extrasCents);
        snapshot.setTaxesCents(taxesCents);
        booking.setPriceSnapshot(snapshot);

        booking.setTaxRate(taxRate);
        booking.setTotalAmountCents(baseCents + extrasCents + taxesCents);
        booking.setDepositAmountCents(vehicle.getDepositCents());
        booking.setCancellationPolicy(vehicle.getCancellationPolicy());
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
        if (!isValidTransition(persistedStatus, newStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid status transition: " + persistedStatus + " -> " + newStatus);
        }
        if (newStatus == Status.CONFIRMED) {
            booking.setConfirmedAt(Instant.now());
        }
    }

    /** Booking lifecycle from the README state diagram. */
    static boolean isValidTransition(Status from, Status to) {
        return switch (from) {
            case PENDING_PAYMENT -> to == Status.CONFIRMED || to == Status.EXPIRED || to == Status.CANCELLED;
            case CONFIRMED -> to == Status.CANCELLED || to == Status.ACTIVE;
            case ACTIVE -> to == Status.COMPLETED;
            case COMPLETED, CANCELLED, EXPIRED -> false;
        };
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
