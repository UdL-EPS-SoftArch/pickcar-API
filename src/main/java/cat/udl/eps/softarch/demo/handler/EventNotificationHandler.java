package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.service.EventNotificationService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.rest.core.annotation.HandleAfterCreate;
import org.springframework.data.rest.core.annotation.HandleAfterSave;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;

/**
 * Notifies the events that happen over REST (#158): a booking confirmed or a vehicle rejected
 * by an ADMIN, and an incident reported. They are notified after save, so not if the change is
 * rejected; the status before it is kept meanwhile in the request. Cancellations are notified
 * by BookingService#recordCancellation, and the status of companies and driver profiles is
 * read-only over JSON: they are reviewed with the AdminVerificationService.
 */
@Component
@RepositoryEventHandler
public class EventNotificationHandler {

    private static final String PREVIOUS_STATUS = EventNotificationHandler.class.getName() + ".previousStatus";

    @PersistenceContext
    private EntityManager entityManager;

    private final EventNotificationService eventNotificationService;
    private final HttpServletRequest request;

    public EventNotificationHandler(EventNotificationService eventNotificationService, HttpServletRequest request) {
        this.eventNotificationService = eventNotificationService;
        this.request = request;
    }

    @HandleBeforeSave
    public void handleBookingPreSave(Booking booking) {
        rememberStatus("SELECT b.status FROM Booking b WHERE b.id = :id", booking.getId());
    }

    @HandleAfterSave
    public void handleBookingPostSave(Booking booking) {
        if (booking.getStatus() == Booking.Status.CONFIRMED
                && request.getAttribute(PREVIOUS_STATUS) == Booking.Status.PENDING_PAYMENT) {
            eventNotificationService.bookingConfirmed(booking);
        }
    }

    @HandleBeforeSave
    public void handleVehiclePreSave(Vehicle vehicle) {
        rememberStatus("SELECT v.status FROM Vehicle v WHERE v.id = :id", vehicle.getId());
    }

    @HandleAfterSave
    public void handleVehiclePostSave(Vehicle vehicle) {
        if (vehicle.getStatus() == Vehicle.Status.REJECTED
                && request.getAttribute(PREVIOUS_STATUS) == Vehicle.Status.PENDING) {
            eventNotificationService.vehicleRejected(vehicle, null);
        }
    }

    @HandleAfterCreate
    public void handleIncidentPostCreate(Incident incident) {
        eventNotificationService.incidentReported(incident);
    }

    private void rememberStatus(String jpql, Long id) {
        entityManager.createQuery(jpql, Object.class)
                .setParameter("id", id)
                // Do not flush the dirty entity that is about to be validated.
                .setFlushMode(FlushModeType.COMMIT)
                .getResultStream().findFirst()
                .ifPresent(status -> request.setAttribute(PREVIOUS_STATUS, status));
    }
}
