package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.InspectionPhotoRepository;
import cat.udl.eps.softarch.demo.repository.InspectionRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.InspectionService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Check-in step definitions (#108): complete check-in, optional damage photos and notes,
 * missing or wrong required photos and invalid mileage or fuel level.
 * Check-ins go through BookingServiceStepDefs#run, so their outcome is checked with its
 * "The booking operation ..." steps; the simple check-in and the inspection steps come from
 * InspectionServiceStepDefs and ManageInspectionStepDefs.
 */
public class InspectionCheckInStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final InspectionService inspectionService;
    private final BookingRepository bookingRepository;
    private final InspectionRepository inspectionRepository;
    private final InspectionPhotoRepository inspectionPhotoRepository;
    private final UserRepository userRepository;

    public InspectionCheckInStepDefs(BookingServiceStepDefs bookingServiceStepDefs,
                                     InspectionService inspectionService, BookingRepository bookingRepository,
                                     InspectionRepository inspectionRepository,
                                     InspectionPhotoRepository inspectionPhotoRepository,
                                     UserRepository userRepository) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.inspectionService = inspectionService;
        this.bookingRepository = bookingRepository;
        this.inspectionRepository = inspectionRepository;
        this.inspectionPhotoRepository = inspectionPhotoRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private Inspection inspectionOf(String type, String email) {
        return inspectionRepository.findByBookingAndType(bookingOf(email), Inspection.Type.valueOf(type))
                .orElseThrow();
    }

    /** One photo of each required position, stored at inspections/<position>.jpg. */
    private static List<InspectionPhoto> allRequiredPhotos() {
        return Arrays.stream(InspectionPhoto.Position.values())
                .map(position -> photo(position.name(), "inspections/" + position.name().toLowerCase() + ".jpg", null))
                .toList();
    }

    private static InspectionPhoto photo(String position, String storagePath, String note) {
        InspectionPhoto photo = new InspectionPhoto();
        photo.setPosition(InspectionPhoto.Position.valueOf(position));
        photo.setStoragePath(storagePath);
        photo.setNote(note);
        return photo;
    }

    /** Rows with position, storagePath and an optional note column; empty cells are null. */
    private static List<InspectionPhoto> photos(DataTable table) {
        return table.asMaps().stream()
                .map(row -> photo(row.get("position"), row.get("storagePath"), row.get("note")))
                .toList();
    }

    private static Inspection.FuelLevel fuelLevel(String fuelLevel) {
        return fuelLevel == null || fuelLevel.isBlank() ? null : Inspection.FuelLevel.valueOf(fuelLevel);
    }

    private void checkIn(String email, List<InspectionPhoto> photos, Integer mileage, String fuelLevel,
                         List<InspectionPhoto> damagePhotos, String damageNotes) {
        Long id = bookingOf(email).getId();
        bookingServiceStepDefs.run(() ->
                inspectionService.checkIn(id, photos, mileage, fuelLevel(fuelLevel), damagePhotos, damageNotes));
    }

    @When("I check in the booking of driver {string} with mileage {int}, fuel level {string} and the damage photos:")
    public void iCheckInWithDamagePhotos(String email, int mileage, String fuelLevel, DataTable damagePhotos) {
        checkIn(email, allRequiredPhotos(), mileage, fuelLevel, photos(damagePhotos), null);
    }

    @When("I check in the booking of driver {string} with mileage {int}, fuel level {string} and damage notes {string}")
    public void iCheckInWithDamageNotes(String email, int mileage, String fuelLevel, String damageNotes) {
        checkIn(email, allRequiredPhotos(), mileage, fuelLevel, List.of(), damageNotes);
    }

    @When("I check in the booking of driver {string} with mileage {int}, fuel level {string} and damage notes of {int} characters")
    public void iCheckInWithLongDamageNotes(String email, int mileage, String fuelLevel, int length) {
        checkIn(email, allRequiredPhotos(), mileage, fuelLevel, List.of(), "x".repeat(length));
    }

    @When("I check in the booking of driver {string} with mileage {int}, fuel level {string} and no photos")
    public void iCheckInWithoutPhotos(String email, int mileage, String fuelLevel) {
        checkIn(email, List.of(), mileage, fuelLevel, List.of(), null);
    }

    @When("I check in the booking of driver {string} with mileage {int}, fuel level {string} and the required photos:")
    public void iCheckInWithRequiredPhotos(String email, int mileage, String fuelLevel, DataTable requiredPhotos) {
        checkIn(email, photos(requiredPhotos), mileage, fuelLevel, List.of(), null);
    }

    @When("I check in the booking of driver {string} with fuel level {string} and no mileage")
    public void iCheckInWithoutMileage(String email, String fuelLevel) {
        checkIn(email, allRequiredPhotos(), null, fuelLevel, List.of(), null);
    }

    @And("The {string} inspection of driver {string} has the {string} photos:")
    public void theInspectionHasThePhotos(String type, String email, String photoType, DataTable expected) {
        List<String> stored = inspectionPhotoRepository.findAllByInspection(inspectionOf(type, email)).stream()
                .filter(photo -> photo.getType() == InspectionPhoto.Type.valueOf(photoType))
                .map(photo -> describe(photo.getPosition().name(), photo.getStoragePath(), photo.getNote()))
                .sorted()
                .toList();
        List<String> wanted = expected.asMaps().stream()
                .map(row -> describe(row.get("position"), row.get("storagePath"), row.get("note")))
                .sorted()
                .toList();
        assertEquals(wanted, stored);
    }

    private static String describe(String position, String storagePath, String note) {
        return position + " | " + storagePath + " | " + Objects.toString(note, "");
    }

    @And("The {string} inspection of driver {string} has no damage notes")
    public void theInspectionHasNoDamageNotes(String type, String email) {
        assertNull(inspectionOf(type, email).getDamageNotes());
    }

    @And("The {string} inspection of driver {string} was recorded just now")
    public void theInspectionWasRecordedJustNow(String type, String email) {
        Instant timestamp = inspectionOf(type, email).getTimestamp();
        assertNotNull(timestamp);
        long secondsAgo = Duration.between(timestamp, Instant.now()).getSeconds();
        assertTrue(secondsAgo >= 0 && secondsAgo < 60, "Recorded " + secondsAgo + "s ago");
    }
}
