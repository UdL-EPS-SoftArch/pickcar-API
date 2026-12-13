package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class BookingLifecycleStepDefs {

    private final StepDefs stepDefs;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;

    public BookingLifecycleStepDefs(StepDefs stepDefs, BookingRepository bookingRepository,
                                    UserRepository userRepository, VehicleRepository vehicleRepository) {
        this.stepDefs = stepDefs;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private void createBooking(String plate, String driverEmail, int startInDays, int forDays,
                               String extraFields) throws Throwable {
        String vehicleUri = vehicleRepository.findByPlate(plate).orElseThrow().getUri();
        if (driverEmail != null) {
            extraFields += ",\"driver\":\"" + userRepository.findByEmail(driverEmail).orElseThrow().getUri() + "\"";
        }
        Instant pickup = Instant.now().plus(startInDays, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        String body = "{\"vehicle\":\"" + vehicleUri + "\","
                + "\"pickupTime\":\"" + pickup + "\","
                + "\"returnTime\":\"" + pickup.plus(forDays, ChronoUnit.DAYS) + "\""
                + extraFields + "}";
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/bookings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    private void patchBooking(String email, String content) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(bookingOf(email).getUri())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(content)
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I create a booking of vehicle {string} for driver {string} starting in {int} days for {int} days")
    public void iCreateABooking(String plate, String email, int startInDays, int forDays) throws Throwable {
        createBooking(plate, email, startInDays, forDays, "");
    }

    @When("I create a booking of vehicle {string} for driver {string} starting in {int} days for {int} days with status {string}")
    public void iCreateABookingWithStatus(String plate, String email, int startInDays, int forDays,
                                          String status) throws Throwable {
        createBooking(plate, email, startInDays, forDays, ",\"status\":\"" + status + "\"");
    }

    @When("I create a booking of vehicle {string} for driver {string} starting {int} days ago for {int} days")
    public void iCreateABookingInThePast(String plate, String email, int daysAgo, int forDays) throws Throwable {
        createBooking(plate, email, -daysAgo, forDays, "");
    }

    @When("I create a booking of vehicle {string} without driver starting in {int} days for {int} days")
    public void iCreateABookingWithoutDriver(String plate, int startInDays, int forDays) throws Throwable {
        createBooking(plate, null, startInDays, forDays, "");
    }

    @And("The created booking belongs to driver {string}")
    public void theCreatedBookingBelongsToDriver(String email) throws Throwable {
        String driverUri = userRepository.findByEmail(email).orElseThrow().getUri();
        String location = stepDefs.result.andReturn().getResponse().getHeader("Location");
        Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));
        Booking booking = bookingRepository.findOneById(id).orElseThrow();
        assertTrue(booking.getDriver().getUri().equals(driverUri),
                "Expected driver " + driverUri + " but was " + booking.getDriver().getUri());
    }

    @And("The booking price snapshot has daily price {int}, extras {int} and taxes {int}")
    public void theBookingPriceSnapshotHas(int daily, int extras, int taxes) throws Throwable {
        stepDefs.result
            .andExpect(jsonPath("$.priceSnapshot.dailyPriceCents", is(daily)))
            .andExpect(jsonPath("$.priceSnapshot.extrasCents", is(extras)))
            .andExpect(jsonPath("$.priceSnapshot.taxesCents", is(taxes)));
    }

    @And("The booking total is {int} with deposit {int} and tax rate {double}")
    public void theBookingTotalIs(int total, int deposit, double taxRate) throws Throwable {
        stepDefs.result
            .andExpect(jsonPath("$.totalAmountCents", is(total)))
            .andExpect(jsonPath("$.depositAmountCents", is(deposit)))
            .andExpect(jsonPath("$.taxRate", closeTo(taxRate, 0.0001)));
    }

    @And("The booking hold expires in about {int} minutes")
    public void theBookingHoldExpiresIn(int minutes) throws Throwable {
        String json = stepDefs.result.andReturn().getResponse().getContentAsString();
        Instant holdExpiresAt = Instant.parse(
                stepDefs.mapper.readTree(json).get("holdExpiresAt").asString());
        long secondsLeft = Duration.between(Instant.now(), holdExpiresAt).getSeconds();
        assertTrue(Math.abs(secondsLeft - minutes * 60L) < 60,
                "Hold expires in " + secondsLeft + "s, expected about " + minutes + " minutes");
    }

    @Given("The booking of driver {string} has status {string}")
    public void theBookingOfDriverHasStatus(String email, String status) {
        Booking booking = bookingOf(email);
        booking.setStatus(Booking.Status.valueOf(status));
        bookingRepository.save(booking);
    }

    @When("I change the status of the booking of driver {string} to {string}")
    public void iChangeTheStatusOfTheBooking(String email, String status) throws Throwable {
        patchBooking(email, "{\"status\":\"" + status + "\"}");
    }

    @When("I move the booking of driver {string} {int} days later")
    public void iMoveTheBooking(String email, int days) throws Throwable {
        Booking booking = bookingOf(email);
        patchBooking(email, "{\"pickupTime\":\"" + booking.getPickupTime().plus(days, ChronoUnit.DAYS) + "\","
                + "\"returnTime\":\"" + booking.getReturnTime().plus(days, ChronoUnit.DAYS) + "\"}");
    }
}
