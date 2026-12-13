package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.AuditLog;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AuditLogRepository;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.DriverProfileRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

public class AuditLogStepDefs {
    private final StepDefs stepDefs;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final CompanyRepository companyRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final VehicleRepository vehicleRepository;

    private AuditLog auditEntry;

    public AuditLogStepDefs(StepDefs stepDefs, UserRepository userRepository,
        AuditLogRepository auditLogRepository, CompanyRepository companyRepository,
        DriverProfileRepository driverProfileRepository, VehicleRepository vehicleRepository) {
        this.vehicleRepository = vehicleRepository;
        this.stepDefs = stepDefs;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.companyRepository = companyRepository;
        this.driverProfileRepository = driverProfileRepository;
    }

    @Given("There is a registered admin with email {string} and password {string}")
    public void thereIsARegisteredAdmin(String email, String password) {
        if (userRepository.findByEmail(email).isEmpty()) {
            User admin = new User();
            admin.setEmail(email);
            admin.setPassword(password);
            admin.encodePassword();
            admin.setRole(User.Role.ADMIN);
            admin.setStatus(User.Status.ACTIVE);
            userRepository.save(admin);
        }
    }

    @Given("There is an audit entry {string} for entity type {string} and id {long}")
    public void thereIsAnAuditEntry(String action, String entityType, Long entityId) {
        AuditLog entry = new AuditLog();
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        auditEntry = auditLogRepository.save(entry);
    }

    @When("I list the audit log")
    public void iListTheAuditLog() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/auditLogs")
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I create an audit entry through the API")
    public void iCreateAnAuditEntryThroughTheApi() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/auditLogs")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"action\":\"FAKE\",\"entityType\":\"Company\",\"entityId\":1}")
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I delete that audit entry through the API")
    public void iDeleteThatAuditEntryThroughTheApi() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(auditEntry.getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @Then("There is an audit entry {string} for the company with CIF {string} by {string}")
    public void thereIsAnAuditEntryForCompany(String action, String cif, String email) {
        Long companyId = companyRepository.findByCif(cif).orElseThrow().getId();
        List<AuditLog> entries = auditLogRepository.findByEntityTypeAndEntityId("Company", companyId);
        assertTrue(entries.stream().anyMatch(e -> action.equals(e.getAction()) && byUser(e, email)),
            "Expected audit entry " + action + " for company " + cif + " by " + email + ", found " + entries);
    }

    @Then("There is an audit entry {string} for the vehicle with plate {string} by {string}")
    public void thereIsAnAuditEntryForVehicle(String action, String plate, String email) {
        Long vehicleId = vehicleRepository.findByPlate(plate).orElseThrow().getId();
        List<AuditLog> entries = auditLogRepository.findByEntityTypeAndEntityId("Vehicle", vehicleId);
        assertTrue(entries.stream().anyMatch(e -> action.equals(e.getAction()) && byUser(e, email)),
            "Expected audit entry " + action + " for vehicle " + plate + " by " + email + ", found " + entries);
    }

    @Then("There is an audit entry {string} for entity type {string} by {string}")
    public void thereIsAnAuditEntryForEntityTypeBy(String action, String entityType, String email) {
        List<AuditLog> entries = auditLogRepository.findByAction(action);
        assertTrue(entries.stream().anyMatch(e -> entityType.equals(e.getEntityType())
                && e.getEntityId() != null && byUser(e, email)),
            "Expected audit entry " + action + " for " + entityType + " by " + email + ", found " + entries);
    }

    @And("There is an audit entry {string} for entity type {string}")
    public void thereIsAnAuditEntryForEntityType(String action, String entityType) {
        List<AuditLog> entries = auditLogRepository.findByAction(action);
        assertTrue(entries.stream().anyMatch(e -> entityType.equals(e.getEntityType())),
            "Expected audit entry " + action + " for " + entityType + ", found " + entries);
    }

    @Then("There is an audit entry {string} for the driver profile of user {string} by {string}")
    public void thereIsAnAuditEntryForDriverProfile(String action, String driverEmail, String email) {
        User user = userRepository.findByEmail(driverEmail).orElseThrow();
        Long profileId = driverProfileRepository.findAllByUser(user).stream().findFirst().orElseThrow().getId();
        List<AuditLog> entries = auditLogRepository.findByEntityTypeAndEntityId("DriverProfile", profileId);
        assertTrue(entries.stream().anyMatch(e -> action.equals(e.getAction()) && byUser(e, email)),
            "Expected audit entry " + action + " for driver profile of " + driverEmail + " by " + email + ", found " + entries);
    }

    @And("There is no audit entry {string} for the vehicle with plate {string}")
    public void thereIsNoAuditEntryForVehicle(String action, String plate) {
        Long vehicleId = vehicleRepository.findByPlate(plate).orElseThrow().getId();
        List<AuditLog> entries = auditLogRepository.findByEntityTypeAndEntityId("Vehicle", vehicleId);
        assertFalse(entries.stream().anyMatch(e -> action.equals(e.getAction())),
            "No audit entry " + action + " expected for vehicle " + plate + ", found " + entries);
    }

    @And("There is no audit entry for the driver profile of user {string}")
    public void thereIsNoAuditEntryForDriverProfile(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        Long profileId = driverProfileRepository.findAllByUser(user).stream().findFirst().orElseThrow().getId();
        assertFalse(auditLogRepository.findByEntityTypeAndEntityId("DriverProfile", profileId).iterator().hasNext(),
            "No audit entry expected for a non-admin update");
    }

    private static boolean byUser(AuditLog entry, String email) {
        return entry.getAdmin() != null && email.equals(entry.getAdmin().getEmail());
    }
}
