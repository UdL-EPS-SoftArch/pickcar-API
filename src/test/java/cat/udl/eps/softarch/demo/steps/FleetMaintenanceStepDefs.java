package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Listing and editing the vehicles of a fleet over REST (#139). Pause, resume, retire and
 * resubmit go through FleetManagementServiceStepDefs.
 */
public class FleetMaintenanceStepDefs {

    private final StepDefs stepDefs;
    private final VehicleRepository vehicleRepository;

    public FleetMaintenanceStepDefs(StepDefs stepDefs, VehicleRepository vehicleRepository) {
        this.stepDefs = stepDefs;
        this.vehicleRepository = vehicleRepository;
    }

    private Vehicle vehicleWithPlate(String plate) {
        return vehicleRepository.findByPlate(plate).orElseThrow();
    }

    @When("I list the vehicles")
    public void iListTheVehicles() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/vehicles")
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I set {string} of the vehicle with plate {string} to {string}")
    public void iSetAFieldOfTheVehicle(String field, String plate, String value) throws Throwable {
        Object jsonValue = value.matches("-?\\d+") ? Integer.valueOf(value) : value;
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(vehicleWithPlate(plate).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stepDefs.mapper.writeValueAsString(Map.of(field, jsonValue)))
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The list contains only the vehicles {string}")
    public void theListContainsOnlyTheVehicles(String plates) throws Throwable {
        Object[] expected = Arrays.stream(plates.split(",")).map(String::trim).toArray();
        stepDefs.result.andExpect(jsonPath("$._embedded.vehicles[*].plate", containsInAnyOrder(expected)));
    }

    @And("The vehicle with plate {string} has {string} set to {string}")
    public void theVehicleHasFieldSetTo(String plate, String field, String value) {
        assertEquals(value, String.valueOf(new BeanWrapperImpl(vehicleWithPlate(plate)).getPropertyValue(field)));
    }
}
