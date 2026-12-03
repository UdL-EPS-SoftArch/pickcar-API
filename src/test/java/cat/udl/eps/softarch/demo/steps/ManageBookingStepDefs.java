package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.BookingExtra;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingExtraRepository;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ManageBookingStepDefs {

    private final StepDefs stepDefs;
    private final BookingRepository bookingRepository;
    private final BookingExtraRepository bookingExtraRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;

    public ManageBookingStepDefs(StepDefs stepDefs, BookingRepository bookingRepository,
                                 BookingExtraRepository bookingExtraRepository,
                                 UserRepository userRepository, VehicleRepository vehicleRepository) {
        this.stepDefs = stepDefs;
        this.bookingRepository = bookingRepository;
        this.bookingExtraRepository = bookingExtraRepository;
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    @Given("There is a booking of vehicle {string} by driver {string}")
    public void thereIsABookingByDriver(String plate, String email) {
        Vehicle vehicle = vehicleRepository.findByPlate(plate).orElseThrow();
        Instant pickup = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        Booking booking = new Booking();
        booking.setDriver(userRepository.findByEmail(email).orElseThrow());
        booking.setVehicle(vehicle);
        booking.setPickupPointId(vehicle.getPickupPointId());
        booking.setPickupTime(pickup);
        booking.setReturnTime(pickup.plus(2, ChronoUnit.DAYS));
        booking.setCancellationPolicy(vehicle.getCancellationPolicy());
        bookingRepository.save(booking);
    }

    @Given("The booking of driver {string} has an extra {string} priced {int}")
    public void theBookingHasAnExtra(String email, String name, int priceCents) {
        BookingExtra extra = new BookingExtra();
        extra.setBooking(bookingOf(email));
        extra.setName(name);
        extra.setPriceCents(priceCents);
        bookingExtraRepository.save(extra);
    }

    @When("I retrieve the booking of driver {string}")
    public void iRetrieveTheBookingOfDriver(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(bookingOf(email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The booking has status {string}")
    public void theBookingHasStatus(String status) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$.status", is(status)));
    }

    @When("I list the bookings")
    public void iListTheBookings() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/bookings")
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The booking list has {int} bookings")
    public void theBookingListHas(int count) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$._embedded.bookings", hasSize(count)));
    }

    @When("I retrieve the extras of the booking of driver {string}")
    public void iRetrieveTheExtrasOfTheBooking(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/bookingExtras/search/findByBooking")
                    .param("booking", bookingOf(email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The extras list contains {string} priced {int}")
    public void theExtrasListContains(String name, int priceCents) throws Throwable {
        stepDefs.result
            .andExpect(jsonPath("$._embedded.bookingExtras[*].name", hasItem(name)))
            .andExpect(jsonPath("$._embedded.bookingExtras[*].priceCents", hasItem(priceCents)));
    }

    @And("The extras list is empty")
    public void theExtrasListIsEmpty() throws Throwable {
        stepDefs.result.andExpect(jsonPath("$._embedded.bookingExtras", empty()));
    }

    @When("I try to create a booking of vehicle {string}")
    public void iTryToCreateABooking(String plate) throws Throwable {
        String vehicleUri = vehicleRepository.findByPlate(plate).orElseThrow().getUri();
        Instant pickup = Instant.now().plus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        String body = "{\"vehicle\":\"" + vehicleUri + "\","
                + "\"pickupTime\":\"" + pickup + "\","
                + "\"returnTime\":\"" + pickup.plus(1, ChronoUnit.DAYS) + "\"}";
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/bookings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I try to delete the booking of driver {string}")
    public void iTryToDeleteTheBooking(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(bookingOf(email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }
}
