package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Document;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.DocumentRepository;
import cat.udl.eps.softarch.demo.repository.PickupPointRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.service.FleetManagementService;
import cat.udl.eps.softarch.demo.service.VehicleData;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class FleetManagementServiceStepDefs {

    private final CompanyRepository companyRepository;
    private final VehicleRepository vehicleRepository;
    private final PickupPointRepository pickupPointRepository;
    private final DocumentRepository documentRepository;
    private final FleetManagementService service;

    private Vehicle vehicle;
    private Exception error;

    public FleetManagementServiceStepDefs(CompanyRepository companyRepository,
                                          VehicleRepository vehicleRepository,
                                          PickupPointRepository pickupPointRepository,
                                          DocumentRepository documentRepository,
                                          FleetManagementService service) {
        this.companyRepository = companyRepository;
        this.vehicleRepository = vehicleRepository;
        this.pickupPointRepository = pickupPointRepository;
        this.documentRepository = documentRepository;
        this.service = service;
    }

    private void run(Supplier<Vehicle> operation) {
        vehicle = null;
        error = null;
        try {
            vehicle = operation.get();
        } catch (Exception e) {
            error = e;
        }
    }

    private Long companyId(String cif) {
        return companyRepository.findByCif(cif).orElseThrow().getId();
    }

    private Long vehicleId(String plate) {
        return vehicleRepository.findByPlate(plate).orElseThrow().getId();
    }

    private Document documentNamed(String fileName) {
        return documentRepository.findByFileName(fileName).stream().findFirst().orElseThrow();
    }

    private static VehicleData vehicleData(String plate) {
        return VehicleData.builder()
                .plate(plate)
                .brand("Sample")
                .model("Model S")
                .year(2024)
                .category("SEDAN")
                .transmission("AUTOMATIC")
                .fuelType("ELECTRIC")
                .seats(5)
                .dailyPriceCents(8000)
                .depositCents(20000)
                .build();
    }

    @When("I add a vehicle with plate {string} to company {string}")
    public void iAddAVehicle(String plate, String cif) {
        Long companyId = companyId(cif);
        run(() -> service.addVehicle(companyId, vehicleData(plate)));
    }

    @When("I add a vehicle with plate {string} to company {string} at pickup point {string}")
    public void iAddAVehicleAtPickupPoint(String plate, String cif, String pickupPoint) {
        Long companyId = companyId(cif);
        VehicleData data = vehicleData(plate);
        data.setPickupPointId(pickupPointRepository.findByName(pickupPoint).orElseThrow().getId());
        run(() -> service.addVehicle(companyId, data));
    }

    @When("I add a vehicle with plate {string} and {int} seats to company {string}")
    public void iAddAVehicleWithSeats(String plate, int seats, String cif) {
        Long companyId = companyId(cif);
        VehicleData data = vehicleData(plate);
        data.setSeats(seats);
        run(() -> service.addVehicle(companyId, data));
    }

    @When("I update the daily price of the vehicle with plate {string} to {int} cents")
    public void iUpdateTheDailyPrice(String plate, int dailyPriceCents) {
        Long id = vehicleId(plate);
        VehicleData updates = VehicleData.builder().dailyPriceCents(dailyPriceCents).build();
        run(() -> service.updateVehicle(id, updates));
    }

    @When("I change the plate of the vehicle with plate {string} to {string}")
    public void iChangeThePlate(String plate, String newPlate) {
        Long id = vehicleId(plate);
        VehicleData updates = VehicleData.builder().plate(newPlate).build();
        run(() -> service.updateVehicle(id, updates));
    }

    @When("I pause the vehicle with plate {string}")
    public void iPauseTheVehicle(String plate) {
        Long id = vehicleId(plate);
        run(() -> service.pauseVehicle(id));
    }

    @When("I resume the vehicle with plate {string}")
    public void iResumeTheVehicle(String plate) {
        Long id = vehicleId(plate);
        run(() -> service.resumeVehicle(id));
    }

    @When("I retire the vehicle with plate {string}")
    public void iRetireTheVehicle(String plate) {
        Long id = vehicleId(plate);
        run(() -> service.retireVehicle(id));
    }

    @When("I resubmit the vehicle with plate {string}")
    public void iResubmitTheVehicle(String plate) {
        Long id = vehicleId(plate);
        run(() -> service.resubmitRejectedVehicle(id, List.of()));
    }

    @When("I resubmit the vehicle with plate {string} with the document {string}")
    public void iResubmitTheVehicleWithDocument(String plate, String fileName) {
        Long id = vehicleId(plate);
        Long documentId = documentNamed(fileName).getId();
        run(() -> service.resubmitRejectedVehicle(id, List.of(documentId)));
    }

    @Then("The fleet operation succeeds")
    public void theFleetOperationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error.getMessage());
        assertNotNull(vehicle);
    }

    @Then("The fleet operation fails with {string}")
    public void theFleetOperationFailsWith(String message) {
        assertNotNull(error, "Expected the fleet operation to fail");
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @And("There is no vehicle with plate {string}")
    public void thereIsNoVehicleWithPlate(String plate) {
        assertTrue(vehicleRepository.findByPlate(plate.trim().toUpperCase()).isEmpty());
    }

    @And("The vehicle with plate {string} has a daily price of {int} cents")
    public void theVehicleHasADailyPrice(String plate, int dailyPriceCents) {
        assertEquals(dailyPriceCents, vehicleRepository.findByPlate(plate).orElseThrow().getDailyPriceCents());
    }

    @And("The document {string} is linked to the vehicle with plate {string}")
    public void theDocumentIsLinkedToTheVehicle(String fileName, String plate) {
        Document document = documentNamed(fileName);
        assertEquals("Vehicle", document.getEntityType());
        assertEquals(vehicleId(plate), document.getEntityId());
    }
}
