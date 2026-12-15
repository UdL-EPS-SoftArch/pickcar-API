package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.InspectionComparison;
import cat.udl.eps.softarch.demo.service.InspectionService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Check-out step definitions (#116): check-out without incidents, the differences shown by
 * the comparison and a lower fuel level that is never charged. Check-outs go through
 * BookingServiceStepDefs#run, so their outcome is checked with its "The booking operation ..."
 * steps; the simple check-in/check-out and the inspection steps come from
 * InspectionServiceStepDefs and InspectionCheckInStepDefs, and the comparison from
 * InspectionEffectsStepDefs. Keeping the deposit while an incident is open is left to the
 * Incident aggregate (#146, #151).
 */
public class InspectionCheckOutStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final InspectionEffectsStepDefs inspectionEffectsStepDefs;
    private final InspectionService inspectionService;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;

    public InspectionCheckOutStepDefs(BookingServiceStepDefs bookingServiceStepDefs,
                                      InspectionEffectsStepDefs inspectionEffectsStepDefs,
                                      InspectionService inspectionService, BookingRepository bookingRepository,
                                      PaymentRepository paymentRepository, UserRepository userRepository) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.inspectionEffectsStepDefs = inspectionEffectsStepDefs;
        this.inspectionService = inspectionService;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    /** Rows with position and storagePath; an empty storagePath is null. */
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

    @When("I check out the booking of driver {string} with mileage {int}, fuel level {string} and the required photos:")
    public void iCheckOutWithRequiredPhotos(String email, int mileage, String fuelLevel, DataTable requiredPhotos) {
        Long id = bookingOf(email).getId();
        List<InspectionPhoto> photos = photos(requiredPhotos);
        bookingServiceStepDefs.run(() ->
                inspectionService.checkOut(id, photos, mileage, Inspection.FuelLevel.valueOf(fuelLevel)));
    }

    @And("The comparison shows the photos:")
    public void theComparisonShowsThePhotos(DataTable expected) {
        List<String> shown = inspectionEffectsStepDefs.comparison().photos().stream()
                .map(pair -> pair.position() + " | " + storagePath(pair.checkIn()) + " | " + storagePath(pair.checkOut()))
                .toList();
        List<String> wanted = expected.asMaps().stream()
                .map(row -> row.get("position") + " | " + row.get("checkIn") + " | " + row.get("checkOut"))
                .toList();
        assertEquals(wanted, shown);
    }

    private static String storagePath(InspectionPhoto photo) {
        return photo == null ? null : photo.getStoragePath();
    }

    /** Every payment of the booking, whatever its type or status: no other payment may exist. */
    @And("The booking of driver {string} has only the payments:")
    public void theBookingHasOnlyThePayments(String email, DataTable expected) {
        List<String> stored = paymentRepository.findAllByBooking(bookingOf(email)).stream()
                .map(p -> p.getType() + " | " + p.getStatus() + " | " + p.getAmountCents())
                .sorted()
                .toList();
        List<String> wanted = expected.asMaps().stream()
                .map(row -> row.get("type") + " | " + row.get("status") + " | " + row.get("amountCents"))
                .sorted()
                .toList();
        assertEquals(wanted, stored);
    }
}
