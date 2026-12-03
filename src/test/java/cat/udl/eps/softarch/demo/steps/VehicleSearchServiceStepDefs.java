package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.service.AvailabilityService;
import cat.udl.eps.softarch.demo.service.VehicleSearchService;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class VehicleSearchServiceStepDefs {

    private final VehicleSearchService searchService;
    private final AvailabilityService availabilityService;
    private final VehicleRepository vehicleRepository;

    private Page<Vehicle> page;
    private Boolean available;
    private Exception error;

    public VehicleSearchServiceStepDefs(VehicleSearchService searchService,
                                        AvailabilityService availabilityService,
                                        VehicleRepository vehicleRepository) {
        this.searchService = searchService;
        this.availabilityService = availabilityService;
        this.vehicleRepository = vehicleRepository;
    }

    private void search(Long pickupPointId, String pickup, String ret, VehicleSearchService.Filters filters) {
        page = null;
        error = null;
        try {
            page = searchService.search(pickupPointId, Instant.parse(pickup), Instant.parse(ret),
                    filters, Pageable.unpaged());
        } catch (Exception e) {
            error = e;
        }
    }

    @When("I search with the service at pickup point {long} from {string} to {string}")
    public void iSearchWithTheService(long pickupPointId, String pickup, String ret) {
        search(pickupPointId, pickup, ret, null);
    }

    @When("I search with the service at pickup point {long} from {string} to {string} with category {string}")
    public void iSearchWithTheServiceWithCategory(long pickupPointId, String pickup, String ret, String category) {
        search(pickupPointId, pickup, ret, new VehicleSearchService.Filters(null, category, null));
    }

    @When("I search with the service without pickup point from {string} to {string}")
    public void iSearchWithTheServiceWithoutPickupPoint(String pickup, String ret) {
        search(null, pickup, ret, null);
    }

    @When("I check the availability of vehicle {string} from {string} to {string}")
    public void iCheckTheAvailability(String plate, String pickup, String ret) {
        Long vehicleId = vehicleRepository.findByPlate(plate).orElseThrow().getId();
        available = null;
        error = null;
        try {
            available = availabilityService.isAvailable(vehicleId, Instant.parse(pickup), Instant.parse(ret));
        } catch (Exception e) {
            error = e;
        }
    }

    @Then("The service search succeeds with the vehicles {string}")
    public void theServiceSearchSucceedsWith(String plates) {
        assertNull(error, () -> "Unexpected error: " + error);
        Set<String> expected = Set.copyOf(Arrays.asList(plates.split("\\s*,\\s*")));
        Set<String> actual = page.getContent().stream().map(Vehicle::getPlate).collect(Collectors.toSet());
        assertEquals(expected, actual);
    }

    @Then("The search service rejects it with {string}")
    public void theSearchServiceRejectsIt(String message) {
        assertNotNull(error, "Expected the call to be rejected");
        assertInstanceOf(IllegalArgumentException.class, error);
        assertEquals(message, error.getMessage());
    }

    @Then("The vehicle is available")
    public void theVehicleIsAvailable() {
        assertNull(error, () -> "Unexpected error: " + error);
        assertTrue(available);
    }

    @Then("The vehicle is not available")
    public void theVehicleIsNotAvailable() {
        assertNull(error, () -> "Unexpected error: " + error);
        assertFalse(available);
    }
}
