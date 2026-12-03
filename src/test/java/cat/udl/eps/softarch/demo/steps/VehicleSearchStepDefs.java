package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

public class VehicleSearchStepDefs {

    private static final String SEARCH_URL = "/vehicles/search/findAvailable";

    private static final String DRIVER_EMAIL = "driver@sample.app";

    private final StepDefs stepDefs;
    private final VehicleRepository vehicleRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    public VehicleSearchStepDefs(StepDefs stepDefs, VehicleRepository vehicleRepository,
                                 BookingRepository bookingRepository, UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.vehicleRepository = vehicleRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    @Given("The vehicle with plate {string} has category {string}, transmission {string}, daily price {int} and pickup point {long}")
    public void theVehicleHasSearchAttributes(String plate, String category, String transmission,
                                              int dailyPriceCents, long pickupPointId) {
        Vehicle vehicle = vehicleRepository.findByPlate(plate).orElseThrow();
        vehicle.setCategory(category);
        vehicle.setTransmission(transmission);
        vehicle.setDailyPriceCents(dailyPriceCents);
        vehicle.setPickupPointId(pickupPointId);
        vehicleRepository.save(vehicle);
    }

    @Given("There is a {string} booking of vehicle {string} from {string} to {string}")
    public void thereIsABooking(String status, String plate, String pickupTime, String returnTime) {
        Booking booking = new Booking();
        booking.setDriver(userRepository.findByEmail(DRIVER_EMAIL).orElseThrow());
        booking.setVehicle(vehicleRepository.findByPlate(plate).orElseThrow());
        booking.setPickupTime(Instant.parse(pickupTime));
        booking.setReturnTime(Instant.parse(returnTime));
        booking.setStatus(Booking.Status.valueOf(status));
        bookingRepository.save(booking);
    }

    @When("I search for available vehicles")
    public void iSearchForAvailableVehicles() throws Throwable {
        search(Map.of());
    }

    @When("I search for available vehicles with:")
    public void iSearchForAvailableVehiclesWith(Map<String, String> filters) throws Throwable {
        search(filters);
    }

    private void search(Map<String, String> filters) throws Throwable {
        MockHttpServletRequestBuilder request = get(SEARCH_URL)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate());
        filters.forEach((name, value) -> request.param(name, value));
        stepDefs.result = stepDefs.mockMvc.perform(request).andDo(print());
    }

    @Then("The search returns the vehicles {string}")
    public void theSearchReturnsTheVehicles(String plates) throws Throwable {
        Set<String> expected = new HashSet<>(Arrays.asList(plates.split("\\s*,\\s*")));
        assertEquals(expected, returnedPlates());
    }

    @And("The search returns no vehicles")
    public void theSearchReturnsNoVehicles() throws Throwable {
        assertEquals(Set.of(), returnedPlates());
    }

    private Set<String> returnedPlates() throws Throwable {
        String body = stepDefs.result.andReturn().getResponse().getContentAsString();
        JsonNode vehicles = stepDefs.mapper.readTree(body).path("_embedded").path("vehicles");
        Set<String> plates = new HashSet<>();
        vehicles.forEach(v -> plates.add(v.path("plate").asString()));
        return plates;
    }
}
