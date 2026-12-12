package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Cancellation refund (#91): refund by policy and timing, the refund preview a driver sees
 * before cancelling (Booking#refundPreviewCents) and declining the cancellation.
 * Bookings are retrieved and cancelled with the REST steps of ManageBookingStepDefs and
 * BookingLifecycleStepDefs, and seeded with CancellationServiceStepDefs.
 */
public class CancellationRefundStepDefs {

    private final StepDefs stepDefs;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    public CancellationRefundStepDefs(StepDefs stepDefs, BookingRepository bookingRepository,
                                      UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    @And("The booking refund preview is {int} cents")
    public void theBookingRefundPreviewIs(int refundCents) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$.refundPreviewCents").value(refundCents));
    }

    @And("The booking has no refund preview")
    public void theBookingHasNoRefundPreview() throws Throwable {
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        JsonNode preview = stepDefs.mapper.readTree(body).get("refundPreviewCents");
        assertTrue(preview == null || preview.isNull(), () -> "Unexpected refund preview " + preview);
    }

    @And("The booking of driver {string} has no cancellation recorded")
    public void theBookingHasNoCancellationRecorded(String email) {
        Booking booking = bookingOf(email);
        assertNull(booking.getCancelledAt());
        assertNull(booking.getCancelledBy());
        assertNull(booking.getCancellationReason());
        assertNull(booking.getRefundAmountCents());
    }
}
