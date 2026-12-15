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
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * InspectionService (#104): check-in and check-out with their validations.
 * Inspections go through BookingServiceStepDefs#run, so their outcome is checked with its
 * "The booking operation ..." steps.
 */
public class InspectionServiceStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final InspectionService inspectionService;
    private final BookingRepository bookingRepository;
    private final InspectionRepository inspectionRepository;
    private final InspectionPhotoRepository inspectionPhotoRepository;
    private final UserRepository userRepository;

    public InspectionServiceStepDefs(BookingServiceStepDefs bookingServiceStepDefs,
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

    private static InspectionPhoto photo(InspectionPhoto.Position position) {
        InspectionPhoto photo = new InspectionPhoto();
        photo.setPosition(position);
        photo.setStoragePath("inspections/" + position.name().toLowerCase() + ".jpg");
        return photo;
    }

    /** One photo of each required position, except the excluded one (if any). */
    private static List<InspectionPhoto> requiredPhotosWithout(String excluded) {
        return Arrays.stream(InspectionPhoto.Position.values())
                .filter(position -> !position.name().equals(excluded))
                .map(InspectionServiceStepDefs::photo)
                .toList();
    }

    private static Inspection.FuelLevel fuelLevel(String fuelLevel) {
        return fuelLevel == null || fuelLevel.isBlank() ? null : Inspection.FuelLevel.valueOf(fuelLevel);
    }

    private void checkIn(String email, List<InspectionPhoto> photos, int mileage, String fuelLevel,
                         List<InspectionPhoto> damagePhotos, String damageNotes) {
        Long id = bookingOf(email).getId();
        bookingServiceStepDefs.run(() ->
                inspectionService.checkIn(id, photos, mileage, fuelLevel(fuelLevel), damagePhotos, damageNotes));
    }

    private void checkOut(String email, List<InspectionPhoto> photos, int mileage, String fuelLevel) {
        Long id = bookingOf(email).getId();
        bookingServiceStepDefs.run(() -> inspectionService.checkOut(id, photos, mileage, fuelLevel(fuelLevel)));
    }

    @Given("The booking of driver {string} is confirmed for pickup today")
    public void theBookingIsConfirmedForPickupToday(String email) {
        Booking booking = bookingOf(email);
        Instant pickup = Instant.now();
        booking.setPickupTime(pickup);
        booking.setReturnTime(pickup.plus(2, ChronoUnit.DAYS));
        booking.setStatus(Booking.Status.CONFIRMED);
        booking.setConfirmedAt(Instant.now());
        bookingRepository.save(booking);
    }

    @When("I check in the booking of driver {string} with mileage {int} and fuel level {string}")
    public void iCheckIn(String email, int mileage, String fuelLevel) {
        checkIn(email, requiredPhotosWithout(null), mileage, fuelLevel, List.of(), null);
    }

    @When("I check in the booking of driver {string} with mileage {int} and fuel level {string} without the {string} photo")
    public void iCheckInWithoutPhoto(String email, int mileage, String fuelLevel, String position) {
        checkIn(email, requiredPhotosWithout(position), mileage, fuelLevel, List.of(), null);
    }

    @When("I check in the booking of driver {string} with mileage {int} and fuel level {string}, a damage photo of position {string} and notes {string}")
    public void iCheckInWithDamage(String email, int mileage, String fuelLevel, String position, String notes) {
        InspectionPhoto damage = photo(InspectionPhoto.Position.valueOf(position));
        damage.setStoragePath("inspections/damage-" + position.toLowerCase() + ".jpg");
        checkIn(email, requiredPhotosWithout(null), mileage, fuelLevel, List.of(damage), notes);
    }

    @When("I check out the booking of driver {string} with mileage {int} and fuel level {string}")
    public void iCheckOut(String email, int mileage, String fuelLevel) {
        checkOut(email, requiredPhotosWithout(null), mileage, fuelLevel);
    }

    @When("I check out the booking of driver {string} with mileage {int} and fuel level {string} without the {string} photo")
    public void iCheckOutWithoutPhoto(String email, int mileage, String fuelLevel, String position) {
        checkOut(email, requiredPhotosWithout(position), mileage, fuelLevel);
    }

    @Then("The {string} inspection of driver {string} has mileage {int} and fuel level {string}")
    public void theInspectionHasMileageAndFuelLevel(String type, String email, int mileage, String fuelLevel) {
        Inspection inspection = inspectionOf(type, email);
        assertEquals(mileage, inspection.getMileage());
        assertEquals(Inspection.FuelLevel.valueOf(fuelLevel), inspection.getFuelLevel());
    }

    @And("The {string} inspection of driver {string} has {int} {string} photos and {int} {string} photos")
    public void theInspectionHasPhotos(String type, String email, int firstCount, String firstType,
                                       int secondCount, String secondType) {
        List<InspectionPhoto> photos = inspectionPhotoRepository.findAllByInspection(inspectionOf(type, email));
        assertEquals(firstCount, photos.stream()
                .filter(photo -> photo.getType() == InspectionPhoto.Type.valueOf(firstType)).count());
        assertEquals(secondCount, photos.stream()
                .filter(photo -> photo.getType() == InspectionPhoto.Type.valueOf(secondType)).count());
    }

    @And("The {string} inspection of driver {string} has damage notes {string}")
    public void theInspectionHasDamageNotes(String type, String email, String notes) {
        assertEquals(notes, inspectionOf(type, email).getDamageNotes());
    }

    @And("The booking of driver {string} has no {string} inspection")
    public void theBookingHasNoInspection(String email, String type) {
        assertTrue(inspectionRepository.findByBookingAndType(bookingOf(email), Inspection.Type.valueOf(type))
                .isEmpty());
    }
}
