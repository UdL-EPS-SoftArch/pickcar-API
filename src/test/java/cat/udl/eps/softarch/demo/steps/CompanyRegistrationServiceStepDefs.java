package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.CompanyRegistrationService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CompanyRegistrationServiceStepDefs {

    private static final String LEGAL_NAME = "Lleida Rentals SL";
    private static final String ADDRESS = "Carrer Major 1, Lleida";

    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final CompanyRegistrationService service;

    private Company registered;
    private Exception error;

    public CompanyRegistrationServiceStepDefs(UserRepository userRepository,
                                              CompanyRepository companyRepository,
                                              CompanyRegistrationService service) {
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
        this.service = service;
    }

    private void register(String cif, String cifDocument, String insuranceDocument, Long ownerId) {
        registered = null;
        error = null;
        try {
            registered = service.registerCompany(LEGAL_NAME, cif, ADDRESS, cifDocument, insuranceDocument, ownerId);
        } catch (Exception e) {
            error = e;
        }
    }

    private Long userId(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    @When("I register a company with CIF {string} for user {string}")
    public void iRegisterACompany(String cif, String email) {
        register(cif, "cif-doc", "insurance-doc", userId(email));
    }

    @When("I register a company with CIF {string} for a user that does not exist")
    public void iRegisterACompanyForAnUnknownUser(String cif) {
        register(cif, "cif-doc", "insurance-doc", Long.MAX_VALUE);
    }

    @When("I register a company with CIF {string} without documents for user {string}")
    public void iRegisterACompanyWithoutDocuments(String cif, String email) {
        register(cif, "", "", userId(email));
    }

    @Then("The company registration succeeds")
    public void theCompanyRegistrationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error.getMessage());
        assertNotNull(registered);
        assertNotNull(registered.getId());
    }

    @Then("The company registration fails with {string}")
    public void theCompanyRegistrationFailsWith(String message) {
        assertNotNull(error, "Expected the company registration to fail");
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @And("There is no company with CIF {string}")
    public void thereIsNoCompanyWithCif(String cif) {
        assertTrue(companyRepository.findByCif(cif.trim().toUpperCase()).isEmpty());
    }
}
