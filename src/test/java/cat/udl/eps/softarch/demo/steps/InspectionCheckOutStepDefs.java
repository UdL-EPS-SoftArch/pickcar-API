package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.InspectionComparison;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Check-out step definitions (#116): check-out without incidents, the differences shown by
 * the comparison and a lower fuel level that is never charged. The check-out step with
 * photos comes from InspectionCheckOutGuardsStepDefs and its outcome is checked with the
 * BookingServiceStepDefs "The booking operation ..." steps; the simple check-in/check-out and
 * the inspection steps come from InspectionServiceStepDefs and InspectionCheckInStepDefs, and the comparison from
 * InspectionEffectsStepDefs. Keeping the deposit while an incident is open is left to the
 * Incident aggregate (#146, #151).
 */
public class InspectionCheckOutStepDefs {

    private final InspectionEffectsStepDefs inspectionEffectsStepDefs;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;

    public InspectionCheckOutStepDefs(InspectionEffectsStepDefs inspectionEffectsStepDefs,
                                      BookingRepository bookingRepository,
                                      PaymentRepository paymentRepository, UserRepository userRepository) {
        this.inspectionEffectsStepDefs = inspectionEffectsStepDefs;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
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
