package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.DriverProfile;
import cat.udl.eps.softarch.demo.repository.DriverProfileRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.DocumentUploadService;
import cat.udl.eps.softarch.demo.service.DriverProfileService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DriverProfileOwnershipStepDefs {

    private final DriverProfileService driverProfileService;
    private final DocumentUploadService documentUploadService;
    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;

    private Exception error;

    public DriverProfileOwnershipStepDefs(DriverProfileService driverProfileService,
                                          DocumentUploadService documentUploadService,
                                          UserRepository userRepository,
                                          DriverProfileRepository driverProfileRepository) {
        this.driverProfileService = driverProfileService;
        this.documentUploadService = documentUploadService;
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
    }

    private List<DriverProfile> profilesOf(String email) {
        return driverProfileRepository.findAllByUser(userRepository.findByEmail(email).orElseThrow());
    }

    private static MockMultipartFile licence(String name) {
        return new MockMultipartFile("file", name, "image/png", "content".getBytes());
    }

    private void attempt(Runnable operation) {
        error = null;
        try {
            operation.run();
        } catch (Exception e) {
            error = e;
        }
    }

    @When("^I (view|change the licence of|upload the licence front of|upload the licence back of|re-upload the licence of|delete) the driver profile of \"([^\"]*)\" through the service$")
    public void iManageTheDriverProfile(String operation, String email) {
        Long id = profilesOf(email).getFirst().getId();
        attempt(() -> {
            switch (operation) {
                case "view" -> driverProfileService.getProfileById(id);
                case "change the licence of" -> driverProfileService.updateLicenceDocs(id, "new-front", "new-back");
                case "upload the licence front of" ->
                        documentUploadService.uploadLicenceFront(id, licence("front.png"));
                case "upload the licence back of" ->
                        documentUploadService.uploadLicenceBack(id, licence("back.png"));
                case "re-upload the licence of" ->
                        documentUploadService.reuploadAfterRejection(id, licence("front.png"), licence("back.png"));
                case "delete" -> driverProfileService.deleteProfile(id);
                default -> throw new IllegalArgumentException("Unknown operation: " + operation);
            }
        });
    }

    @When("I create a driver profile for {string} through the service")
    public void iCreateADriverProfileFor(String email) {
        DriverProfile profile = new DriverProfile();
        profile.setUser(userRepository.findByEmail(email).orElseThrow());
        profile.setLicenceFrontDoc("front-doc");
        profile.setLicenceBackDoc("back-doc");
        attempt(() -> driverProfileService.createProfile(profile));
    }

    @Then("The driver profile operation succeeds")
    public void theOperationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error);
    }

    @Then("The driver profile operation is denied")
    public void theOperationIsDenied() {
        assertInstanceOf(AccessDeniedException.class, error);
    }

    @Then("The driver profile operation requires authentication")
    public void theOperationRequiresAuthentication() {
        assertInstanceOf(AuthenticationCredentialsNotFoundException.class, error);
    }

    @And("The licence documents of the driver profile for user {string} are unchanged")
    public void theLicenceDocumentsAreUnchanged(String email) {
        DriverProfile profile = profilesOf(email).getFirst();
        assertEquals("front-doc", profile.getLicenceFrontDoc());
        assertEquals("back-doc", profile.getLicenceBackDoc());
    }

    @And("There is no driver profile for user {string}")
    public void thereIsNoDriverProfile(String email) {
        assertTrue(profilesOf(email).isEmpty());
    }
}
