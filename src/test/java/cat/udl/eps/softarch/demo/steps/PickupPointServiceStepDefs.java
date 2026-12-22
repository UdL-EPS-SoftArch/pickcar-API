package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.PickupPoint;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.PickupPointRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.service.PickupPointData;
import cat.udl.eps.softarch.demo.service.PickupPointService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PickupPointServiceStepDefs {

    private final CompanyRepository companyRepository;
    private final PickupPointRepository pickupPointRepository;
    private final VehicleRepository vehicleRepository;
    private final PickupPointService service;

    private PickupPoint pickupPoint;
    private Exception error;

    public PickupPointServiceStepDefs(CompanyRepository companyRepository,
                                      PickupPointRepository pickupPointRepository,
                                      VehicleRepository vehicleRepository,
                                      PickupPointService service) {
        this.companyRepository = companyRepository;
        this.pickupPointRepository = pickupPointRepository;
        this.vehicleRepository = vehicleRepository;
        this.service = service;
    }

    private void run(Supplier<PickupPoint> operation) {
        pickupPoint = null;
        error = null;
        try {
            pickupPoint = operation.get();
        } catch (Exception e) {
            error = e;
        }
    }

    private Long companyId(String cif) {
        return companyRepository.findByCif(cif).orElseThrow().getId();
    }

    private PickupPoint pickupPointNamed(String name) {
        return pickupPointRepository.findByName(name).orElseThrow();
    }

    private static PickupPointData pickupPointData(String name, double latitude) {
        return PickupPointData.builder()
                .name(name)
                .address("Carrer Major 1, Lleida")
                .latitude(latitude)
                .longitude(0.6330)
                .build();
    }

    @Given("The vehicle with plate {string} is at pickup point {string}")
    public void theVehicleIsAtPickupPoint(String plate, String name) {
        Vehicle vehicle = vehicleRepository.findByPlate(plate).orElseThrow();
        vehicle.setPickupPointId(pickupPointNamed(name).getId());
        vehicleRepository.save(vehicle);
    }

    @Given("The pickup point named {string} has been deactivated")
    public void thePickupPointHasBeenDeactivated(String name) {
        PickupPoint existing = pickupPointNamed(name);
        existing.setActive(false);
        pickupPointRepository.save(existing);
    }

    @When("I add a pickup point named {string} to company {string}")
    public void iAddAPickupPoint(String name, String cif) {
        Long companyId = companyId(cif);
        run(() -> service.addPickupPoint(companyId, pickupPointData(name, 41.6206)));
    }

    @When("I add a pickup point named {string} to company {string} at latitude {double}")
    public void iAddAPickupPointAtLatitude(String name, String cif, double latitude) {
        Long companyId = companyId(cif);
        run(() -> service.addPickupPoint(companyId, pickupPointData(name, latitude)));
    }

    @When("I deactivate through the service the pickup point named {string}")
    public void iDeactivateThroughTheService(String name) {
        Long id = pickupPointNamed(name).getId();
        run(() -> service.deactivatePickupPoint(id));
    }

    @Then("The pickup point operation succeeds")
    public void thePickupPointOperationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error.getMessage());
        assertNotNull(pickupPoint);
    }

    @Then("The pickup point operation fails with {string}")
    public void thePickupPointOperationFailsWith(String message) {
        assertNotNull(error, "Expected the pickup point operation to fail");
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @And("There is no pickup point named {string}")
    public void thereIsNoPickupPointNamed(String name) {
        assertTrue(pickupPointRepository.findByName(name).isEmpty());
    }
}
