package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.domain.VehicleExtra;
import cat.udl.eps.softarch.demo.domain.VehiclePhoto;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.PickupPointRepository;
import cat.udl.eps.softarch.demo.repository.VehicleExtraRepository;
import cat.udl.eps.softarch.demo.repository.VehiclePhotoRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

/** Invalid pickup point, vehicle and extra data over REST, and the resulting fleet (#137). */
public class FleetSetupStepDefs {

    private final StepDefs stepDefs;
    private final CompanyRepository companyRepository;
    private final PickupPointRepository pickupPointRepository;
    private final VehicleRepository vehicleRepository;
    private final VehiclePhotoRepository vehiclePhotoRepository;
    private final VehicleExtraRepository vehicleExtraRepository;

    public FleetSetupStepDefs(StepDefs stepDefs, CompanyRepository companyRepository,
                              PickupPointRepository pickupPointRepository, VehicleRepository vehicleRepository,
                              VehiclePhotoRepository vehiclePhotoRepository,
                              VehicleExtraRepository vehicleExtraRepository) {
        this.stepDefs = stepDefs;
        this.companyRepository = companyRepository;
        this.pickupPointRepository = pickupPointRepository;
        this.vehicleRepository = vehicleRepository;
        this.vehiclePhotoRepository = vehiclePhotoRepository;
        this.vehicleExtraRepository = vehicleExtraRepository;
    }

    private Company companyWithCif(String cif) {
        return companyRepository.findByCif(cif).orElseThrow();
    }

    private Vehicle vehicleWithPlate(String plate) {
        return vehicleRepository.findByPlate(plate).orElseThrow();
    }

    // JSON bodies are built as maps, not entities, so that fields can be null or left out
    private Map<String, Object> pickupPointBody(String name, String cif) {
        return new HashMap<>(Map.of(
                "name", name,
                "address", "Carrer Major 1, Lleida",
                "latitude", 41.6206,
                "longitude", 0.6330,
                "company", companyWithCif(cif).getUri()));
    }

    private Map<String, Object> vehicleBody(String plate, String cif) {
        return new HashMap<>(Map.ofEntries(
                Map.entry("plate", plate),
                Map.entry("brand", "Sample"),
                Map.entry("model", "Model S"),
                Map.entry("year", 2024),
                Map.entry("category", "SEDAN"),
                Map.entry("transmission", "AUTOMATIC"),
                Map.entry("fuelType", "ELECTRIC"),
                Map.entry("seats", 5),
                Map.entry("dailyPriceCents", 8000),
                Map.entry("depositCents", 20000),
                Map.entry("cancellationPolicy", "STRICT"),
                Map.entry("company", companyWithCif(cif).getUri())));
    }

    /** Converts an example value to its JSON value: null, a number or a string. */
    private static Object jsonValue(String value) {
        if ("null".equals(value)) {
            return null;
        }
        if (value.matches("-?\\d+")) {
            return Integer.valueOf(value);
        }
        return value.matches("-?\\d+\\.\\d+") ? Double.valueOf(value) : value;
    }

    private void postJson(String uri, Map<String, Object> body) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post(uri)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stepDefs.mapper.writeValueAsString(body))
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @When("I create a pickup point named {string} for company {string} with {string} set to {string}")
    public void iCreateAPickupPointWithField(String name, String cif, String field, String value) throws Throwable {
        Map<String, Object> body = pickupPointBody(name, cif);
        body.put(field, jsonValue(value));
        postJson("/pickupPoints", body);
    }

    @When("I create a vehicle with plate {string} for company {string} with {string} set to {string}")
    public void iCreateAVehicleWithField(String plate, String cif, String field, String value) throws Throwable {
        Map<String, Object> body = vehicleBody(plate, cif);
        body.put(field, jsonValue(value));
        postJson("/vehicles", body);
    }

    @When("I create a vehicle with plate {string} for company {string} without cancellation policy")
    public void iCreateAVehicleWithoutCancellationPolicy(String plate, String cif) throws Throwable {
        Map<String, Object> body = vehicleBody(plate, cif);
        body.remove("cancellationPolicy");
        postJson("/vehicles", body);
    }

    @When("I create a vehicle extra named {string} for vehicle {string} with price {string}")
    public void iCreateAVehicleExtraWithPrice(String name, String plate, String price) throws Throwable {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("vehicle", vehicleWithPlate(plate).getUri());
        body.put("pricePerBookingCents", jsonValue(price));
        postJson("/vehicleExtras", body);
    }

    @And("The company with CIF {string} has no vehicles")
    public void theCompanyHasNoVehicles(String cif) {
        assertTrue(vehicleRepository.findAllByCompany(companyWithCif(cif)).isEmpty());
    }

    @And("The vehicle with plate {string} has cancellation policy {string}")
    public void theVehicleHasCancellationPolicy(String plate, String policy) {
        assertEquals(Vehicle.CancellationPolicy.valueOf(policy), vehicleWithPlate(plate).getCancellationPolicy());
    }

    @And("The vehicle with plate {string} is assigned to pickup point {string}")
    public void theVehicleIsAssignedToPickupPoint(String plate, String name) {
        assertEquals(pickupPointRepository.findByName(name).orElseThrow().getId(),
                vehicleWithPlate(plate).getPickupPointId());
    }

    @And("The vehicle with plate {string} has the photos in order:")
    public void theVehicleHasThePhotosInOrder(String plate, List<String> storagePaths) {
        assertEquals(storagePaths,
                vehiclePhotoRepository.findAllByVehicleOrderBySortOrderAsc(vehicleWithPlate(plate)).stream()
                        .map(VehiclePhoto::getStoragePath)
                        .toList());
    }

    @And("The vehicle with plate {string} has the extras:")
    public void theVehicleHasTheExtras(String plate, Map<String, Integer> pricesByName) {
        assertEquals(pricesByName,
                vehicleExtraRepository.findAllByVehicle(vehicleWithPlate(plate)).stream()
                        .collect(Collectors.toMap(VehicleExtra::getName, VehicleExtra::getPricePerBookingCents)));
    }
}
