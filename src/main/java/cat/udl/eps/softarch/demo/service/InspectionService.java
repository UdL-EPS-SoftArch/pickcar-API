package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.InspectionPhotoRepository;
import cat.udl.eps.softarch.demo.repository.InspectionRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Vehicle inspections done by the driver: check-in at pickup and check-out at return.
 * Each records the mileage, the fuel level and a photo of each of the five required
 * positions (FRONT, REAR, LEFT, RIGHT, INTERIOR); check-in may also add damage photos
 * and notes about damage the vehicle already had. Every photo must be a JPEG or PNG
 * image, told by the extension of its storage path.
 * <p>
 * Check-in is only allowed for a CONFIRMED booking on its pickup day (in the
 * {@code pickcar.inspection.zone} time zone), and check-out for an ACTIVE booking that
 * was checked in, with a mileage not lower than at check-in. Each booking has at most one
 * inspection of each type.
 * <p>
 * A check-in moves the booking to ACTIVE, and a check-out moves it to COMPLETED and
 * settles its deposit hold (PaymentService#settleReturn, #106): the deposit is kept while
 * an incident of the booking is OPEN or UNDER_REVIEW, and otherwise the deductions of its
 * resolved incidents are captured and the rest released (#146). The driver is notified if
 * it is kept (#161).
 * {@link #compare} reports the differences between both inspections (#107).
 * <p>
 * Callers must be authenticated; a driver can only inspect their own bookings and an
 * ADMIN any. Errors follow the other services: IllegalArgumentException for invalid
 * input, IllegalStateException for business rules and EntityNotFoundException for
 * missing (or not visible) bookings.
 */
@Service
public class InspectionService {

    private static final int MAX_DAMAGE_NOTES = 1000;
    private static final int MAX_PHOTO_NOTE = 500;
    /** Photo formats accepted, by the extension of their storage path (#112). */
    private static final List<String> PHOTO_EXTENSIONS = List.of(".jpg", ".jpeg", ".png");

    private final BookingRepository bookingRepository;
    private final InspectionRepository inspectionRepository;
    private final InspectionPhotoRepository inspectionPhotoRepository;
    private final PaymentService paymentService;
    private final EventNotificationService eventNotificationService;
    private final ZoneId zone;

    public InspectionService(BookingRepository bookingRepository,
                             InspectionRepository inspectionRepository,
                             InspectionPhotoRepository inspectionPhotoRepository,
                             PaymentService paymentService,
                             EventNotificationService eventNotificationService,
                             @Value("${pickcar.inspection.zone:Europe/Madrid}") String zone) {
        this.bookingRepository = bookingRepository;
        this.inspectionRepository = inspectionRepository;
        this.inspectionPhotoRepository = inspectionPhotoRepository;
        this.paymentService = paymentService;
        this.eventNotificationService = eventNotificationService;
        this.zone = ZoneId.of(zone);
    }

    /**
     * Records the check-in of a booking.
     *
     * @param photos       one REQUIRED photo of each position (position, storagePath and an optional note)
     * @param mileage      odometer reading in km, positive
     * @param damagePhotos optional photos of existing damage (position, storagePath and an optional note)
     * @param damageNotes  optional description of existing damage, at most 1000 characters
     * @throws IllegalArgumentException if a photo, the mileage, the fuel level or the notes are not valid
     * @throws IllegalStateException    if the booking is not CONFIRMED, it is not its pickup day,
     *                                  or it was already checked in
     * @throws EntityNotFoundException  if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Inspection checkIn(Long bookingId, List<InspectionPhoto> photos, Integer mileage,
                              Inspection.FuelLevel fuelLevel, List<InspectionPhoto> damagePhotos,
                              String damageNotes) {
        Booking booking = getOwnBooking(bookingId);
        validateReadings(photos, mileage, fuelLevel);
        List<InspectionPhoto> damage = damagePhotos == null ? List.of() : damagePhotos;
        damage.forEach(InspectionService::validatePhoto);
        String notes = damageNotes == null || damageNotes.isBlank() ? null : damageNotes.trim();
        if (notes != null && notes.length() > MAX_DAMAGE_NOTES) {
            throw new IllegalArgumentException("The damage notes must be at most " + MAX_DAMAGE_NOTES + " characters");
        }

        if (inspectionRepository.findByBookingAndType(booking, Inspection.Type.CHECK_IN).isPresent()) {
            throw new IllegalStateException("The booking already has a check-in");
        }
        if (booking.getStatus() != Booking.Status.CONFIRMED) {
            throw new IllegalStateException("Check-in is only allowed for CONFIRMED bookings");
        }
        LocalDate pickupDay = LocalDate.ofInstant(booking.getPickupTime(), zone);
        if (!LocalDate.now(zone).equals(pickupDay)) {
            throw new IllegalStateException("Check-in is only allowed on the pickup day");
        }

        Inspection inspection = save(booking, Inspection.Type.CHECK_IN, mileage, fuelLevel, notes);
        savePhotos(inspection, photos, InspectionPhoto.Type.REQUIRED);
        savePhotos(inspection, damage, InspectionPhoto.Type.DAMAGE);
        booking.setStatus(Booking.Status.ACTIVE);
        bookingRepository.save(booking);
        return inspection;
    }

    /**
     * Records the check-out of a booking.
     *
     * @param photos  one REQUIRED photo of each position (position, storagePath and an optional note)
     * @param mileage odometer reading in km, positive and not lower than at check-in
     * @throws IllegalArgumentException if a photo, the mileage or the fuel level are not valid
     * @throws IllegalStateException    if the booking is not ACTIVE, was not checked in,
     *                                  or was already checked out
     * @throws EntityNotFoundException  if the booking does not exist or is not the caller's
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Inspection checkOut(Long bookingId, List<InspectionPhoto> photos, Integer mileage,
                               Inspection.FuelLevel fuelLevel) {
        Booking booking = getOwnBooking(bookingId);
        validateReadings(photos, mileage, fuelLevel);

        if (inspectionRepository.findByBookingAndType(booking, Inspection.Type.CHECK_OUT).isPresent()) {
            throw new IllegalStateException("The booking already has a check-out");
        }
        if (booking.getStatus() != Booking.Status.ACTIVE) {
            throw new IllegalStateException("Check-out is only allowed for ACTIVE bookings");
        }
        Inspection checkIn = inspectionRepository.findByBookingAndType(booking, Inspection.Type.CHECK_IN)
                .orElseThrow(() -> new IllegalStateException("The booking has no check-in"));
        if (mileage < checkIn.getMileage()) {
            throw new IllegalArgumentException("The check-out mileage cannot be lower than the check-in mileage");
        }

        Inspection inspection = save(booking, Inspection.Type.CHECK_OUT, mileage, fuelLevel, null);
        savePhotos(inspection, photos, InspectionPhoto.Type.REQUIRED);
        booking.setStatus(Booking.Status.COMPLETED);
        Booking completed = bookingRepository.save(booking);
        paymentService.settleReturn(completed);
        paymentService.findRetainedDeposit(completed)
                .ifPresent(hold -> eventNotificationService.depositRetained(completed, hold.getAmountCents()));
        return inspection;
    }

    /**
     * Compares the check-in and the check-out of a booking (#107): mileage driven, fuel
     * levels and the REQUIRED photos of each position side by side, plus the damage
     * reported at check-in.
     *
     * @throws IllegalStateException   if the booking has no check-in or no check-out yet
     * @throws EntityNotFoundException if the booking does not exist or is not the caller's
     */
    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public InspectionComparison compare(Long bookingId) {
        Booking booking = getOwnBooking(bookingId);
        Inspection checkIn = inspectionRepository.findByBookingAndType(booking, Inspection.Type.CHECK_IN)
                .orElseThrow(() -> new IllegalStateException("The booking has no check-in"));
        Inspection checkOut = inspectionRepository.findByBookingAndType(booking, Inspection.Type.CHECK_OUT)
                .orElseThrow(() -> new IllegalStateException("The booking has no check-out"));

        List<InspectionPhoto> checkInPhotos = inspectionPhotoRepository.findAllByInspection(checkIn);
        List<InspectionPhoto> checkOutPhotos = inspectionPhotoRepository.findAllByInspection(checkOut);
        List<InspectionComparison.PhotoPair> pairs = Arrays.stream(InspectionPhoto.Position.values())
                .map(position -> new InspectionComparison.PhotoPair(position,
                        requiredPhoto(checkInPhotos, position), requiredPhoto(checkOutPhotos, position)))
                .toList();
        List<InspectionPhoto> damagePhotos = checkInPhotos.stream()
                .filter(photo -> photo.getType() == InspectionPhoto.Type.DAMAGE)
                .toList();

        // FuelLevel is declared from FULL to EMPTY, so a higher ordinal means less fuel
        boolean fuelLower = checkOut.getFuelLevel().ordinal() > checkIn.getFuelLevel().ordinal();
        return new InspectionComparison(booking.getId(), checkIn, checkOut,
                checkOut.getMileage() - checkIn.getMileage(), fuelLower, pairs, damagePhotos,
                checkIn.getDamageNotes());
    }

    private static InspectionPhoto requiredPhoto(List<InspectionPhoto> photos, InspectionPhoto.Position position) {
        return photos.stream()
                .filter(photo -> photo.getType() == InspectionPhoto.Type.REQUIRED && photo.getPosition() == position)
                .findFirst()
                .orElse(null);
    }

    /** Required photos of every position, a positive mileage and a fuel level. */
    private static void validateReadings(List<InspectionPhoto> photos, Integer mileage, Inspection.FuelLevel fuelLevel) {
        List<InspectionPhoto> required = photos == null ? List.of() : photos;
        required.forEach(InspectionService::validatePhoto);
        Set<InspectionPhoto.Position> seen = EnumSet.noneOf(InspectionPhoto.Position.class);
        for (InspectionPhoto photo : required) {
            if (!seen.add(photo.getPosition())) {
                throw new IllegalArgumentException("Duplicate required photo: " + photo.getPosition());
            }
        }
        for (InspectionPhoto.Position position : InspectionPhoto.Position.values()) {
            if (!seen.contains(position)) {
                throw new IllegalArgumentException("Missing required photo: " + position);
            }
        }
        if (mileage == null || mileage <= 0) {
            throw new IllegalArgumentException("Mileage must be positive");
        }
        if (fuelLevel == null) {
            throw new IllegalArgumentException("A fuel level is required");
        }
    }

    private static void validatePhoto(InspectionPhoto photo) {
        if (photo == null || photo.getPosition() == null) {
            throw new IllegalArgumentException("Every photo needs a position");
        }
        if (photo.getStoragePath() == null || photo.getStoragePath().isBlank()) {
            throw new IllegalArgumentException("The " + photo.getPosition() + " photo has no storage path");
        }
        String path = photo.getStoragePath().trim().toLowerCase(Locale.ROOT);
        if (PHOTO_EXTENSIONS.stream().noneMatch(path::endsWith)) {
            throw new IllegalArgumentException("The " + photo.getPosition() + " photo must be a JPEG or PNG image");
        }
        if (photo.getNote() != null && photo.getNote().length() > MAX_PHOTO_NOTE) {
            throw new IllegalArgumentException("A photo note must be at most " + MAX_PHOTO_NOTE + " characters");
        }
    }

    private Inspection save(Booking booking, Inspection.Type type, Integer mileage,
                            Inspection.FuelLevel fuelLevel, String damageNotes) {
        Inspection inspection = new Inspection();
        inspection.setBooking(booking);
        inspection.setType(type);
        inspection.setMileage(mileage);
        inspection.setFuelLevel(fuelLevel);
        inspection.setDamageNotes(damageNotes);
        inspection.setTimestamp(Instant.now());
        return inspectionRepository.save(inspection);
    }

    private void savePhotos(Inspection inspection, List<InspectionPhoto> photos, InspectionPhoto.Type type) {
        for (InspectionPhoto given : photos) {
            InspectionPhoto photo = new InspectionPhoto();
            photo.setInspection(inspection);
            photo.setType(type);
            photo.setPosition(given.getPosition());
            photo.setStoragePath(given.getStoragePath().trim());
            photo.setNote(given.getNote());
            inspectionPhotoRepository.save(photo);
        }
    }

    /** Another driver's booking is reported as not found, like the REST row filter does. */
    private Booking getOwnBooking(Long bookingId) {
        return bookingRepository.findOneById(bookingId)
                .filter(b -> isAdmin() || b.getDriver().getEmail().equals(currentUsername()))
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + bookingId));
    }

    private static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    private static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
