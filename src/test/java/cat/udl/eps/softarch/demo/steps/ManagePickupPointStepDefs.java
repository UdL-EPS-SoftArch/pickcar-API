package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.PickupPoint;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.PickupPointRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

public class ManagePickupPointStepDefs {
    private final StepDefs stepDefs;
    private final CompanyRepository companyRepository;
    private final PickupPointRepository pickupPointRepository;

    public ManagePickupPointStepDefs(StepDefs stepDefs, CompanyRepository companyRepository,
                                     PickupPointRepository pickupPointRepository) {
        this.stepDefs = stepDefs;
        this.companyRepository = companyRepository;
        this.pickupPointRepository = pickupPointRepository;
    }

    private Company companyWithCif(String cif) {
        return companyRepository.findByCif(cif).orElseThrow();
    }

    private PickupPoint pickupPointNamed(String name) {
        return pickupPointRepository.findByName(name).orElseThrow();
    }

    private PickupPoint newPickupPoint(String name, String cif, double latitude, double longitude) {
        PickupPoint pickupPoint = new PickupPoint();
        pickupPoint.setName(name);
        pickupPoint.setAddress("Carrer Major 1, Lleida");
        pickupPoint.setLatitude(latitude);
        pickupPoint.setLongitude(longitude);
        pickupPoint.setCompany(companyWithCif(cif));
        return pickupPoint;
    }

    @Given("There is a pickup point named {string} for company {string}")
    public void thereIsAPickupPoint(String name, String cif) {
        pickupPointRepository.save(newPickupPoint(name, cif, 41.6176, 0.6200));
    }

    @When("I create a pickup point named {string} for company {string} at latitude {double} and longitude {double}")
    public void iCreateAPickupPoint(String name, String cif, double latitude, double longitude) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/pickupPoints")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stepDefs.mapper.writeValueAsString(newPickupPoint(name, cif, latitude, longitude)))
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I retrieve the pickup point named {string}")
    public void iRetrieveThePickupPoint(String name) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(pickupPointNamed(name).getUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I deactivate the pickup point named {string}")
    public void iDeactivateThePickupPoint(String name) throws Throwable {
        patchPickupPoint(name, "{\"active\":false}");
    }

    @When("I change the company of the pickup point named {string} to {string}")
    public void iChangeTheCompany(String name, String cif) throws Throwable {
        patchPickupPoint(name, "{\"company\":\"" + companyWithCif(cif).getUri() + "\"}");
    }

    @When("I delete the pickup point named {string}")
    public void iDeleteThePickupPoint(String name) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(pickupPointNamed(name).getUri())
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    private void patchPickupPoint(String name, String content) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(pickupPointNamed(name).getUri())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(content)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The pickup point named {string} belongs to company {string}")
    public void thePickupPointBelongsToCompany(String name, String cif) {
        assertEquals(companyWithCif(cif).getId(), pickupPointNamed(name).getCompany().getId());
    }

    @And("The pickup point named {string} is active")
    public void thePickupPointIsActive(String name) {
        assertTrue(pickupPointNamed(name).getActive());
    }

    @And("The pickup point named {string} is not active")
    public void thePickupPointIsNotActive(String name) {
        assertFalse(pickupPointNamed(name).getActive());
    }

    @And("The pickup point named {string} no longer exists")
    public void thePickupPointNoLongerExists(String name) {
        assertTrue(pickupPointRepository.findByName(name).isEmpty());
    }
}
