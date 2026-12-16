package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehicleExtra;
import cat.udl.eps.softarch.demo.repository.VehicleExtraRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

public class ManageVehicleExtraStepDefs {
    private final StepDefs stepDefs;
    private final VehicleRepository vehicleRepository;
    private final VehicleExtraRepository vehicleExtraRepository;

    public ManageVehicleExtraStepDefs(StepDefs stepDefs, VehicleRepository vehicleRepository,
                                      VehicleExtraRepository vehicleExtraRepository) {
        this.stepDefs = stepDefs;
        this.vehicleRepository = vehicleRepository;
        this.vehicleExtraRepository = vehicleExtraRepository;
    }

    private Vehicle vehicleWithPlate(String plate) {
        return vehicleRepository.findByPlate(plate).orElseThrow();
    }

    private VehicleExtra extraNamed(String name) {
        return vehicleExtraRepository.findByName(name).orElseThrow();
    }

    private VehicleExtra newExtra(String name, String plate, int pricePerBookingCents) {
        VehicleExtra extra = new VehicleExtra();
        extra.setName(name);
        extra.setPricePerBookingCents(pricePerBookingCents);
        extra.setVehicle(vehicleWithPlate(plate));
        return extra;
    }

    @Given("There is a vehicle extra named {string} for vehicle {string}")
    public void thereIsAVehicleExtra(String name, String plate) {
        vehicleExtraRepository.save(newExtra(name, plate, 800));
    }

    @When("I create a vehicle extra named {string} for vehicle {string} priced {int} cents per booking")
    public void iCreateAVehicleExtra(String name, String plate, int pricePerBookingCents) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/vehicleExtras")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stepDefs.mapper.writeValueAsString(newExtra(name, plate, pricePerBookingCents)))
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I retrieve the vehicle extra named {string}")
    public void iRetrieveTheVehicleExtra(String name) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(extraNamed(name).getUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I change the price of the vehicle extra named {string} to {int} cents per booking")
    public void iChangeThePriceOfTheVehicleExtra(String name, int pricePerBookingCents) throws Throwable {
        patchExtra(name, "{\"pricePerBookingCents\":" + pricePerBookingCents + "}");
    }

    @When("I move the vehicle extra named {string} to vehicle {string}")
    public void iMoveTheVehicleExtra(String name, String plate) throws Throwable {
        patchExtra(name, "{\"vehicle\":\"" + vehicleWithPlate(plate).getUri() + "\"}");
    }

    @When("I delete the vehicle extra named {string}")
    public void iDeleteTheVehicleExtra(String name) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(extraNamed(name).getUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    private void patchExtra(String name, String content) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(extraNamed(name).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(content)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The vehicle extra named {string} belongs to vehicle {string}")
    public void theVehicleExtraBelongsToVehicle(String name, String plate) {
        assertEquals(vehicleWithPlate(plate).getId(), extraNamed(name).getVehicle().getId());
    }

    @And("The vehicle extra named {string} costs {int} cents per booking")
    public void theVehicleExtraCosts(String name, int pricePerBookingCents) {
        assertEquals(pricePerBookingCents, extraNamed(name).getPricePerBookingCents());
    }

    @And("The vehicle extra named {string} does not exist")
    public void theVehicleExtraDoesNotExist(String name) {
        assertTrue(vehicleExtraRepository.findByName(name).isEmpty());
    }
}
