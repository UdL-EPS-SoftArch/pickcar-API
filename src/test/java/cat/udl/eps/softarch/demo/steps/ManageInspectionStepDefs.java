package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Inspection;
import cat.udl.eps.softarch.demo.domain.InspectionPhoto;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.InspectionPhotoRepository;
import cat.udl.eps.softarch.demo.repository.InspectionRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ManageInspectionStepDefs {

    private final StepDefs stepDefs;
    private final InspectionRepository inspectionRepository;
    private final InspectionPhotoRepository inspectionPhotoRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    private Exception storeError;

    public ManageInspectionStepDefs(StepDefs stepDefs, InspectionRepository inspectionRepository,
                                    InspectionPhotoRepository inspectionPhotoRepository,
                                    BookingRepository bookingRepository, UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.inspectionRepository = inspectionRepository;
        this.inspectionPhotoRepository = inspectionPhotoRepository;
        this.bookingRepository = bookingRepository;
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

    private Inspection newInspection(Booking booking, String type, int mileage, String fuelLevel) {
        Inspection inspection = new Inspection();
        inspection.setBooking(booking);
        inspection.setType(Inspection.Type.valueOf(type));
        inspection.setMileage(mileage);
        inspection.setFuelLevel(Inspection.FuelLevel.valueOf(fuelLevel));
        inspection.setLocation("Lleida");
        inspection.setTimestamp(Instant.now());
        return inspection;
    }

    @Given("The booking of driver {string} has a {string} inspection with mileage {int} and fuel level {string}")
    public void theBookingHasAnInspection(String email, String type, int mileage, String fuelLevel) {
        inspectionRepository.save(newInspection(bookingOf(email), type, mileage, fuelLevel));
    }

    @Given("The {string} inspection of driver {string} has a {string} photo of position {string}")
    public void theInspectionHasAPhoto(String inspectionType, String email, String photoType, String position) {
        InspectionPhoto photo = new InspectionPhoto();
        photo.setInspection(inspectionOf(inspectionType, email));
        photo.setType(InspectionPhoto.Type.valueOf(photoType));
        photo.setPosition(InspectionPhoto.Position.valueOf(position));
        photo.setStoragePath("inspections/" + position.toLowerCase() + ".jpg");
        inspectionPhotoRepository.save(photo);
    }

    @When("I retrieve the {string} inspection of driver {string}")
    public void iRetrieveTheInspection(String type, String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(inspectionOf(type, email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The inspection has type {string}, mileage {int} and fuel level {string}")
    public void theInspectionHas(String type, int mileage, String fuelLevel) throws Throwable {
        stepDefs.result
            .andExpect(jsonPath("$.type", is(type)))
            .andExpect(jsonPath("$.mileage", is(mileage)))
            .andExpect(jsonPath("$.fuelLevel", is(fuelLevel)));
    }

    @When("I list the inspections")
    public void iListTheInspections() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/inspections")
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The inspection list has {int} inspections")
    public void theInspectionListHas(int count) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$._embedded.inspections", hasSize(count)));
    }

    @When("I retrieve the photos of the {string} inspection of driver {string}")
    public void iRetrieveThePhotosOfTheInspection(String type, String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/inspectionPhotos/search/findByInspection")
                    .param("inspection", inspectionOf(type, email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The inspection photo list has {int} photos")
    public void theInspectionPhotoListHas(int count) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$._embedded.inspectionPhotos", hasSize(count)));
    }

    @When("I try to create a {string} inspection for the booking of driver {string}")
    public void iTryToCreateAnInspection(String type, String email) throws Throwable {
        String body = "{\"booking\":\"" + bookingOf(email).getUri() + "\","
                + "\"type\":\"" + type + "\",\"mileage\":15100,\"fuelLevel\":\"FULL\","
                + "\"timestamp\":\"" + Instant.now() + "\"}";
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/inspections")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I try to delete the {string} inspection of driver {string}")
    public void iTryToDeleteTheInspection(String type, String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(inspectionOf(type, email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I store another {string} inspection for the booking of driver {string}")
    public void iStoreAnotherInspection(String type, String email) {
        try {
            inspectionRepository.save(newInspection(bookingOf(email), type, 15500, "HALF"));
            storeError = null;
        } catch (Exception e) {
            storeError = e;
        }
    }

    @Then("The inspection is rejected as a duplicate")
    public void theInspectionIsRejectedAsADuplicate() {
        assertInstanceOf(DataIntegrityViolationException.class, storeError);
    }
}
