package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehiclePhoto;
import cat.udl.eps.softarch.demo.repository.VehiclePhotoRepository;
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

public class ManageVehiclePhotoStepDefs {
    private final StepDefs stepDefs;
    private final VehicleRepository vehicleRepository;
    private final VehiclePhotoRepository vehiclePhotoRepository;

    public ManageVehiclePhotoStepDefs(StepDefs stepDefs, VehicleRepository vehicleRepository,
                                      VehiclePhotoRepository vehiclePhotoRepository) {
        this.stepDefs = stepDefs;
        this.vehicleRepository = vehicleRepository;
        this.vehiclePhotoRepository = vehiclePhotoRepository;
    }

    private Vehicle vehicleWithPlate(String plate) {
        return vehicleRepository.findByPlate(plate).orElseThrow();
    }

    private VehiclePhoto photoStoredAt(String storagePath) {
        return vehiclePhotoRepository.findByStoragePath(storagePath).orElseThrow();
    }

    private VehiclePhoto newPhoto(String storagePath, String plate, int sortOrder) {
        VehiclePhoto photo = new VehiclePhoto();
        photo.setStoragePath(storagePath);
        photo.setSortOrder(sortOrder);
        photo.setVehicle(vehicleWithPlate(plate));
        return photo;
    }

    @Given("There is a vehicle photo stored at {string} for vehicle {string}")
    public void thereIsAVehiclePhoto(String storagePath, String plate) {
        vehiclePhotoRepository.save(newPhoto(storagePath, plate, 0));
    }

    @When("I create a vehicle photo stored at {string} for vehicle {string} with sort order {int}")
    public void iCreateAVehiclePhoto(String storagePath, String plate, int sortOrder) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/vehiclePhotos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stepDefs.mapper.writeValueAsString(newPhoto(storagePath, plate, sortOrder)))
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I retrieve the vehicle photo stored at {string}")
    public void iRetrieveTheVehiclePhoto(String storagePath) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(photoStoredAt(storagePath).getUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I change the sort order of the vehicle photo stored at {string} to {int}")
    public void iChangeTheSortOrder(String storagePath, int sortOrder) throws Throwable {
        patchPhoto(storagePath, "{\"sortOrder\":" + sortOrder + "}");
    }

    @When("I move the vehicle photo stored at {string} to vehicle {string}")
    public void iMoveTheVehiclePhoto(String storagePath, String plate) throws Throwable {
        patchPhoto(storagePath, "{\"vehicle\":\"" + vehicleWithPlate(plate).getUri() + "\"}");
    }

    @When("I delete the vehicle photo stored at {string}")
    public void iDeleteTheVehiclePhoto(String storagePath) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(photoStoredAt(storagePath).getUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    private void patchPhoto(String storagePath, String content) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(photoStoredAt(storagePath).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(content)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The vehicle photo stored at {string} belongs to vehicle {string}")
    public void theVehiclePhotoBelongsToVehicle(String storagePath, String plate) {
        assertEquals(vehicleWithPlate(plate).getId(), photoStoredAt(storagePath).getVehicle().getId());
    }

    @And("The vehicle photo stored at {string} has sort order {int}")
    public void theVehiclePhotoHasSortOrder(String storagePath, int sortOrder) {
        assertEquals(sortOrder, photoStoredAt(storagePath).getSortOrder());
    }

    @And("The vehicle photo stored at {string} does not exist")
    public void theVehiclePhotoDoesNotExist(String storagePath) {
        assertTrue(vehiclePhotoRepository.findByStoragePath(storagePath).isEmpty());
    }
}
