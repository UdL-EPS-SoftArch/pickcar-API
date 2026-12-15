package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.InspectionComparison;
import cat.udl.eps.softarch.demo.service.InspectionService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Effects of the InspectionService (#106): booking status transitions, deposit release on
 * check-out and the check-in/check-out comparison. Check-in and check-out reuse the steps of
 * InspectionServiceStepDefs, and outcomes are checked with BookingServiceStepDefs'
 * "The booking operation ..." steps.
 */
public class InspectionEffectsStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final InspectionService inspectionService;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    private InspectionComparison comparison;

    public InspectionEffectsStepDefs(BookingServiceStepDefs bookingServiceStepDefs,
                                     InspectionService inspectionService, BookingRepository bookingRepository,
                                     UserRepository userRepository) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.inspectionService = inspectionService;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private InspectionComparison comparison() {
        assertNotNull(comparison, "No comparison was returned");
        return comparison;
    }

    @When("I compare the inspections of the booking of driver {string}")
    public void iCompareTheInspections(String email) {
        Long id = bookingOf(email).getId();
        comparison = null;
        bookingServiceStepDefs.run(() -> comparison = inspectionService.compare(id));
    }

    @And("The comparison shows mileage {int} to {int}, a distance of {int} km")
    public void theComparisonShowsMileage(int checkInMileage, int checkOutMileage, int distanceKm) {
        assertEquals(checkInMileage, comparison().checkIn().getMileage());
        assertEquals(checkOutMileage, comparison().checkOut().getMileage());
        assertEquals(distanceKm, comparison().distanceKm());
    }

    @And("The comparison shows fuel level {string} to {string} and fuel lower {string}")
    public void theComparisonShowsFuelLevel(String checkInFuel, String checkOutFuel, String lower) {
        assertEquals(Inspection.FuelLevel.valueOf(checkInFuel), comparison().checkIn().getFuelLevel());
        assertEquals(Inspection.FuelLevel.valueOf(checkOutFuel), comparison().checkOut().getFuelLevel());
        assertEquals(Boolean.parseBoolean(lower), comparison().fuelLower());
    }

    @And("The comparison shows the check-in and check-out photos of the {int} positions side by side")
    public void theComparisonShowsPhotosSideBySide(int positions) {
        List<InspectionComparison.PhotoPair> pairs = comparison().photos();
        assertEquals(positions, pairs.size());
        assertEquals(Arrays.asList(InspectionPhoto.Position.values()),
                pairs.stream().map(InspectionComparison.PhotoPair::position).toList());
        for (InspectionComparison.PhotoPair pair : pairs) {
            assertPhoto(pair.checkIn(), pair.position(), comparison().checkIn());
            assertPhoto(pair.checkOut(), pair.position(), comparison().checkOut());
        }
    }

    private static void assertPhoto(InspectionPhoto photo, InspectionPhoto.Position position, Inspection inspection) {
        assertNotNull(photo, () -> "Missing " + inspection.getType() + " photo of " + position);
        assertEquals(position, photo.getPosition());
        assertEquals(InspectionPhoto.Type.REQUIRED, photo.getType());
        assertEquals(inspection.getId(), photo.getInspection().getId());
    }

    @And("The comparison shows {int} check-in damage photos and damage notes {string}")
    public void theComparisonShowsCheckInDamage(int count, String notes) {
        assertEquals(count, comparison().checkInDamagePhotos().size());
        comparison().checkInDamagePhotos()
                .forEach(photo -> assertEquals(InspectionPhoto.Type.DAMAGE, photo.getType()));
        assertEquals(notes, comparison().checkInDamageNotes());
    }
}
