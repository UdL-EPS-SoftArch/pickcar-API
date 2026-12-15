package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.InspectionPhotoRepository;
import cat.udl.eps.softarch.demo.repository.InspectionRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

/**
 * Check-in guard step definitions (#112): photo format, immutability and no duplicate,
 * confirmed booking on its pickup day, and access control.
 * Check-ins and their outcome reuse the steps of InspectionServiceStepDefs,
 * InspectionCheckInStepDefs and BookingServiceStepDefs ("The booking operation ...").
 */
public class InspectionCheckInGuardsStepDefs {

    private final StepDefs stepDefs;
    private final BookingRepository bookingRepository;
    private final InspectionRepository inspectionRepository;
    private final InspectionPhotoRepository inspectionPhotoRepository;
    private final UserRepository userRepository;

    public InspectionCheckInGuardsStepDefs(StepDefs stepDefs, BookingRepository bookingRepository,
                                           InspectionRepository inspectionRepository,
                                           InspectionPhotoRepository inspectionPhotoRepository,
                                           UserRepository userRepository) {
        this.stepDefs = stepDefs;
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

    @Given("The booking of driver {string} is confirmed for pickup in {int} days")
    public void theBookingIsConfirmedForPickupInDays(String email, int days) {
        Booking booking = bookingOf(email);
        Instant pickup = Instant.now().plus(days, ChronoUnit.DAYS);
        booking.setPickupTime(pickup);
        booking.setReturnTime(pickup.plus(2, ChronoUnit.DAYS));
        booking.setStatus(Booking.Status.CONFIRMED);
        booking.setConfirmedAt(Instant.now());
        bookingRepository.save(booking);
    }

    @When("I try to modify the {string} inspection of driver {string} with mileage {int}")
    public void iTryToModifyTheInspection(String type, String email, int mileage) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                        patch(inspectionOf(type, email).getUri())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"mileage\":" + mileage + "}")
                                .characterEncoding(StandardCharsets.UTF_8)
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I try to delete the {string} photo of the {string} inspection of driver {string}")
    public void iTryToDeleteThePhoto(String position, String type, String email) throws Throwable {
        InspectionPhoto photo = inspectionPhotoRepository.findAllByInspection(inspectionOf(type, email)).stream()
                .filter(p -> p.getPosition() == InspectionPhoto.Position.valueOf(position))
                .findFirst()
                .orElseThrow();
        stepDefs.result = stepDefs.mockMvc.perform(
                        delete(photo.getUri())
                                .accept(MediaType.APPLICATION_JSON)
                                .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }
}
