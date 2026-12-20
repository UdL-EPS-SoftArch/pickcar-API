package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.InspectionService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

/**
 * Check-out guard step definitions (#120): missing or wrong photos, lower mileage,
 * ACTIVE booking only, immutability and access control.
 * Check-outs go through BookingServiceStepDefs#run, so their outcome is checked with its
 * "The booking operation ..." steps; the simple check-in and check-out and the inspection
 * steps come from InspectionServiceStepDefs, InspectionCheckInStepDefs,
 * InspectionCheckInGuardsStepDefs and ManageInspectionStepDefs.
 */
public class InspectionCheckOutGuardsStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final InspectionService inspectionService;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    public InspectionCheckOutGuardsStepDefs(BookingServiceStepDefs bookingServiceStepDefs,
                                            InspectionService inspectionService,
                                            BookingRepository bookingRepository,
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

    /** Rows with position and storagePath columns; empty cells are null. */
    private static List<InspectionPhoto> photos(DataTable table) {
        return table.asMaps().stream()
                .map(row -> {
                    InspectionPhoto photo = new InspectionPhoto();
                    photo.setPosition(InspectionPhoto.Position.valueOf(row.get("position")));
                    photo.setStoragePath(row.get("storagePath"));
                    return photo;
                })
                .toList();
    }

    private void checkOut(String email, List<InspectionPhoto> photos, int mileage, String fuelLevel) {
        Long id = bookingOf(email).getId();
        Inspection.FuelLevel fuel = fuelLevel == null || fuelLevel.isBlank() ? null : Inspection.FuelLevel.valueOf(fuelLevel);
        bookingServiceStepDefs.run(() -> inspectionService.checkOut(id, photos, mileage, fuel));
    }

    @Given("I act as an anonymous user")
    public void iActAsAnAnonymousUser() {
        SecurityContextHolder.clearContext();
    }

    @When("I check out the booking of driver {string} with mileage {int}, fuel level {string} and no photos")
    public void iCheckOutWithoutPhotos(String email, int mileage, String fuelLevel) {
        checkOut(email, List.of(), mileage, fuelLevel);
    }

    @When("I check out the booking of driver {string} with mileage {int}, fuel level {string} and the required photos:")
    public void iCheckOutWithRequiredPhotos(String email, int mileage, String fuelLevel, DataTable requiredPhotos) {
        checkOut(email, photos(requiredPhotos), mileage, fuelLevel);
    }
}
