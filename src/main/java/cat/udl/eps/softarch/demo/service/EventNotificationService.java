package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.DriverProfile;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.Notification.Type;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Tells the users about the events of the platform (#158): who receives each type of
 * notification, and with which data. The preferences are applied by the NotificationService.
 * <p>
 * The services call it within the transaction of the event, so a notification is stored only
 * if the event is; the changes made over REST come from the EventNotificationHandler. It is
 * internal: the callers have already checked who may act.
 */
@Service
@Transactional
public class EventNotificationService {

    private final NotificationService notificationService;
    private final BookingRepository bookingRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public EventNotificationService(NotificationService notificationService, BookingRepository bookingRepository) {
        this.notificationService = notificationService;
        this.bookingRepository = bookingRepository;
    }

    /** BOOKING_CONFIRMED to the driver and BOOKING_RECEIVED to the company of the vehicle. */
    public void bookingConfirmed(Booking booking) {
        Map<String, Object> data = dataOf(booking);
        send(driverOf(booking), Type.BOOKING_CONFIRMED, data);
        send(ownerOf(booking.getVehicle()), Type.BOOKING_RECEIVED, data);
    }

    /** BOOKING_CANCELLED to the driver, and to the company if it had received the booking. */
    public void bookingCancelled(Booking booking) {
        Map<String, Object> data = dataOf(booking);
        put(data, "refundAmountCents", booking.getRefundAmountCents());
        put(data, "reason", booking.getCancellationReason());
        Long ownerId = booking.getConfirmedAt() == null ? null : ownerOf(booking.getVehicle());
        sendAll(Type.BOOKING_CANCELLED, data, driverOf(booking), ownerId);
    }

    /** DEPOSIT_RELEASED to the driver, with the amount released: less than the deposit after a deduction. */
    public void depositReleased(Booking booking, int amountCents) {
        Map<String, Object> data = dataOf(booking);
        data.put("amountCents", amountCents);
        send(driverOf(booking), Type.DEPOSIT_RELEASED, data);
    }

    /** DEPOSIT_RETAINED to the driver, with the amount and since when it is retained (#161). */
    public void depositRetained(Booking booking, int amountCents) {
        Map<String, Object> data = dataOf(booking);
        data.put("amountCents", amountCents);
        data.put("retainedAt", Instant.now().toString());
        send(driverOf(booking), Type.DEPOSIT_RETAINED, data);
    }

    /** INCIDENT_REPORTED to the driver and the company, except whoever reported it. */
    public void incidentReported(Incident incident) {
        Booking booking = stored(Booking.class, incident.getBooking().getId());
        Long reporterId = incident.getReporter().getId();
        sendAll(Type.INCIDENT_REPORTED, dataOf(incident, booking),
                exceptFor(reporterId, driverOf(booking)), exceptFor(reporterId, ownerOf(booking.getVehicle())));
    }

    /** INCIDENT_RESOLVED to the driver and the company. */
    public void incidentResolved(Incident incident) {
        Booking booking = incident.getBooking();
        Map<String, Object> data = dataOf(incident, booking);
        put(data, "deductionAmountCents", incident.getDeductionAmountCents());
        put(data, "resolution", incident.getResolution());
        sendAll(Type.INCIDENT_RESOLVED, data, driverOf(booking), ownerOf(booking.getVehicle()));
    }

    /** DRIVER_APPROVED to the driver. */
    public void driverApproved(DriverProfile profile) {
        send(profile.getUser().getId(), Type.DRIVER_APPROVED, data("driverProfileId", profile.getId()));
    }

    /** DRIVER_REJECTED to the driver, with the reason. */
    public void driverRejected(DriverProfile profile) {
        Map<String, Object> data = data("driverProfileId", profile.getId());
        put(data, "reason", profile.getRejectionReason());
        send(profile.getUser().getId(), Type.DRIVER_REJECTED, data);
    }

    /** COMPANY_APPROVED to the owner of the company. */
    public void companyApproved(Company company) {
        Map<String, Object> data = data("companyId", company.getId());
        put(data, "legalName", company.getLegalName());
        send(ownerOf(company), Type.COMPANY_APPROVED, data);
    }

    /**
     * VEHICLE_REJECTED to the owner of the company.
     *
     * @param reason null if it is not known, as over REST: Vehicle does not store it
     */
    public void vehicleRejected(Vehicle vehicle, String reason) {
        Map<String, Object> data = data("vehicleId", vehicle.getId());
        put(data, "plate", vehicle.getPlate());
        put(data, "reason", reason);
        send(ownerOf(vehicle), Type.VEHICLE_REJECTED, data);
    }

    /**
     * REMINDER_24H to the driver of a CONFIRMED booking, once.
     *
     * @return whether it was this call that reminded the driver
     */
    public boolean remindPickup(Long bookingId) {
        if (bookingRepository.markPickupReminderSent(bookingId, Instant.now()) == 0) {
            return false;
        }
        Booking booking = bookingRepository.findOneById(bookingId).orElseThrow();
        send(driverOf(booking), Type.REMINDER_24H, dataOf(booking));
        return true;
    }

    /**
     * RETURN_NOTICE to the driver of an ACTIVE booking, once.
     *
     * @return whether it was this call that notified the driver
     */
    public boolean noticeReturn(Long bookingId) {
        if (bookingRepository.markReturnNoticeSent(bookingId, Instant.now()) == 0) {
            return false;
        }
        Booking booking = bookingRepository.findOneById(bookingId).orElseThrow();
        send(driverOf(booking), Type.RETURN_NOTICE, dataOf(booking));
        return true;
    }

    private void sendAll(Type type, Map<String, Object> data, Long... userIds) {
        Stream.of(userIds).filter(Objects::nonNull).distinct().forEach(userId -> send(userId, type, data));
    }

    private void send(Long userId, Type type, Map<String, Object> data) {
        if (userId != null) {
            notificationService.send(userId, type, data, EnumSet.allOf(Notification.Channel.class));
        }
    }

    private static Long exceptFor(Long excludedId, Long userId) {
        return Objects.equals(excludedId, userId) ? null : userId;
    }

    private static Long driverOf(Booking booking) {
        return booking.getDriver() == null ? null : booking.getDriver().getId();
    }

    private Long ownerOf(Vehicle vehicle) {
        Vehicle stored = vehicle == null ? null : stored(Vehicle.class, vehicle.getId());
        return stored == null ? null : ownerOf(stored.getCompany());
    }

    private Long ownerOf(Company company) {
        Company stored = company == null ? null : stored(Company.class, company.getId());
        return stored == null || stored.getOwner() == null ? null : stored.getOwner().getId();
    }

    /** Over REST, associations resolved from URIs may be stubs carrying only the id. */
    private <T> T stored(Class<T> type, Long id) {
        return entityManager.find(type, id);
    }

    private Map<String, Object> dataOf(Booking booking) {
        Map<String, Object> data = data("bookingId", booking.getId());
        Vehicle vehicle = stored(Vehicle.class, booking.getVehicle().getId());
        put(data, "plate", vehicle == null ? null : vehicle.getPlate());
        put(data, "pickupTime", Objects.toString(booking.getPickupTime(), null));
        put(data, "returnTime", Objects.toString(booking.getReturnTime(), null));
        return data;
    }

    private Map<String, Object> dataOf(Incident incident, Booking booking) {
        Map<String, Object> data = dataOf(booking);
        data.put("incidentId", incident.getId());
        data.put("incidentType", incident.getType().name());
        return data;
    }

    private static Map<String, Object> data(String key, Object value) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put(key, value);
        return data;
    }

    private static void put(Map<String, Object> data, String key, Object value) {
        if (value != null) {
            data.put(key, value);
        }
    }
}
