package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Document;
import cat.udl.eps.softarch.demo.domain.DriverProfile;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.DocumentRepository;
import cat.udl.eps.softarch.demo.repository.DriverProfileRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.service.AdminVerificationService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AdminVerificationStepDefs {

    private final AdminVerificationService service;
    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final DocumentRepository documentRepository;
    private final CompanyRepository companyRepository;
    private final VehicleRepository vehicleRepository;

    private Exception error;

    public AdminVerificationStepDefs(AdminVerificationService service, UserRepository userRepository,
                                     DriverProfileRepository driverProfileRepository,
                                     DocumentRepository documentRepository,
                                     CompanyRepository companyRepository, VehicleRepository vehicleRepository) {
        this.service = service;
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.documentRepository = documentRepository;
        this.companyRepository = companyRepository;
        this.vehicleRepository = vehicleRepository;
    }

    private DriverProfile profileOf(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        return driverProfileRepository.findAllByUser(user).stream().findFirst().orElseThrow();
    }

    private Long companyId(String cif) {
        return companyRepository.findByCif(cif).orElseThrow().getId();
    }

    private Long vehicleId(String plate) {
        return vehicleRepository.findByPlate(plate).orElseThrow().getId();
    }

    private void review(Runnable action) {
        error = null;
        try {
            action.run();
        } catch (Exception e) {
            error = e;
        }
    }

    @Given("The licence {word} side of the driver profile for user {string} is uploaded")
    public void theLicenceSideIsUploaded(String side, String email) {
        DriverProfile profile = profileOf(email);
        Document document = new Document();
        document.setFileName("licence-" + side + ".png");
        document.setContentType("image/png");
        document.setFileSize(1024L);
        document.setStoragePath("/tmp/licence-" + side + ".png");
        document.setEntityType("DriverProfile");
        document.setEntityId(profile.getId());
        document.setUploadedBy(profile.getUser());
        String documentId = String.valueOf(documentRepository.save(document).getId());

        if ("front".equals(side)) {
            profile.setLicenceFrontDoc(documentId);
        } else {
            profile.setLicenceBackDoc(documentId);
        }
        driverProfileRepository.save(profile);
    }

    @Given("The driver profile for user {string} is set to status {string}")
    public void theDriverProfileIsSetToStatus(String email, String status) {
        DriverProfile profile = profileOf(email);
        profile.setVerificationStatus(DriverProfile.VerificationStatus.valueOf(status));
        driverProfileRepository.save(profile);
    }

    @When("I approve the driver profile for user {string}")
    public void iApproveTheDriverProfile(String email) {
        Long id = profileOf(email).getId();
        review(() -> service.approveDriver(id));
    }

    @When("I reject the driver profile for user {string} with reason {string}")
    public void iRejectTheDriverProfile(String email, String reason) {
        Long id = profileOf(email).getId();
        review(() -> service.rejectDriver(id, reason));
    }

    @When("I approve a driver profile that does not exist")
    public void iApproveANonExistingDriverProfile() {
        review(() -> service.approveDriver(Long.MAX_VALUE));
    }

    @When("I approve the company with CIF {string}")
    public void iApproveTheCompany(String cif) {
        Long id = companyId(cif);
        review(() -> service.approveCompany(id));
    }

    @When("I reject the company with CIF {string} with reason {string}")
    public void iRejectTheCompany(String cif, String reason) {
        Long id = companyId(cif);
        review(() -> service.rejectCompany(id, reason));
    }

    @When("I suspend the company with CIF {string}")
    public void iSuspendTheCompany(String cif) {
        Long id = companyId(cif);
        review(() -> service.suspendCompany(id));
    }

    @When("I reinstate the company with CIF {string}")
    public void iReinstateTheCompany(String cif) {
        Long id = companyId(cif);
        review(() -> service.reinstateCompany(id));
    }

    @When("I approve the vehicle with plate {string}")
    public void iApproveTheVehicle(String plate) {
        Long id = vehicleId(plate);
        review(() -> service.approveVehicle(id));
    }

    @When("I reject the vehicle with plate {string} with reason {string}")
    public void iRejectTheVehicle(String plate, String reason) {
        Long id = vehicleId(plate);
        review(() -> service.rejectVehicle(id, reason));
    }

    @Then("The verification succeeds")
    public void theVerificationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error);
    }

    @Then("The verification fails with {string}")
    public void theVerificationFailsWith(String message) {
        assertNotNull(error, "Expected the verification to fail");
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @Then("The verification is denied")
    public void theVerificationIsDenied() {
        assertInstanceOf(AccessDeniedException.class, error);
    }

    @Then("The verification requires authentication")
    public void theVerificationRequiresAuthentication() {
        assertInstanceOf(AuthenticationCredentialsNotFoundException.class, error);
    }

    @And("The driver profile for user {string} has rejection reason {string}")
    public void theDriverProfileHasRejectionReason(String email, String reason) {
        assertEquals(reason, profileOf(email).getRejectionReason());
    }

    @And("The company with CIF {string} has rejection reason {string}")
    public void theCompanyHasRejectionReason(String cif, String reason) {
        assertEquals(reason, companyRepository.findByCif(cif).orElseThrow().getRejectionReason());
    }
}
