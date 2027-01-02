package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.CompanyStaffService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.data.repository.query.SecurityEvaluationContextExtension;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

/** Role hierarchy, company roles and staff of a company (#171). */
public class CompanyRolesStepDefs {

    private final StepDefs stepDefs;
    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final CompanyStaffService companyStaffService;
    private final SecurityEvaluationContextExtension securityExtension;

    private Exception error;

    public CompanyRolesStepDefs(StepDefs stepDefs, UserRepository userRepository, CompanyRepository companyRepository,
                                CompanyStaffService companyStaffService,
                                SecurityEvaluationContextExtension securityExtension) {
        this.stepDefs = stepDefs;
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
        this.companyStaffService = companyStaffService;
        this.securityExtension = securityExtension;
    }

    private Company companyWithCif(String cif) {
        return companyRepository.findByCif(cif).orElseThrow();
    }

    private User userWithEmail(String email) {
        return userRepository.findByEmail(email).orElseThrow();
    }

    private void run(Runnable operation) {
        error = null;
        try {
            operation.run();
        } catch (Exception e) {
            error = e;
        }
    }

    private void perform(MockHttpServletRequestBuilder request) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                request.accept(MediaType.APPLICATION_JSON)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    private MockHttpServletRequestBuilder patchWith(String uri, Map<String, String> body) {
        return patch(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(stepDefs.mapper.writeValueAsString(body))
                .characterEncoding(StandardCharsets.UTF_8);
    }

    @Given("There is a {string} with email {string} in the staff of company {string}")
    public void thereIsAStaffMember(String companyRole, String email, String cif) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("password");
        user.encodePassword();
        user.setRole(User.Role.COMPANY_STAFF);
        user.setCompany(companyWithCif(cif));
        user.setCompanyRole(CompanyRole.valueOf(companyRole));
        userRepository.save(user);
    }

    /** The roles hasRole() accepts in the SpEL expressions of the repository queries. */
    @Then("I am granted the roles {string}")
    public void iAmGrantedTheRoles(String roles) {
        Set<String> expected = Arrays.stream(roles.split(",")).map(String::trim).collect(Collectors.toSet());
        Set<String> granted = Arrays.stream(User.Role.values()).map(Enum::name)
                .filter(role -> securityExtension.getRootObject().hasRole(role))
                .collect(Collectors.toSet());
        assertEquals(expected, granted);
    }

    @When("I set the address of the company with CIF {string} to {string}")
    public void iSetTheAddressOfTheCompany(String cif, String address) throws Throwable {
        perform(patchWith(companyWithCif(cif).getUri(), Map.of("address", address)));
    }

    @When("I delete the company with CIF {string}")
    public void iDeleteTheCompany(String cif) throws Throwable {
        perform(delete(companyWithCif(cif).getUri()));
    }

    @When("I try to set company {string} and company role {string} to the user {string}")
    public void iTryToSetTheCompanyRole(String cif, String companyRole, String email) throws Throwable {
        perform(patchWith(userWithEmail(email).getUri(),
                Map.of("company", companyWithCif(cif).getUri(), "companyRole", companyRole)));
    }

    @When("I assign the user {string} to the staff of company {string} as {string}")
    public void iAssignTheUser(String email, String cif, String companyRole) {
        Long companyId = companyWithCif(cif).getId();
        Long userId = userWithEmail(email).getId();
        run(() -> companyStaffService.assignStaff(companyId, userId, CompanyRole.valueOf(companyRole)));
    }

    @When("I remove the user {string} from the staff of company {string}")
    public void iRemoveTheUser(String email, String cif) {
        Long companyId = companyWithCif(cif).getId();
        Long userId = userWithEmail(email).getId();
        run(() -> companyStaffService.removeStaff(companyId, userId));
    }

    @Then("The staff operation succeeds")
    public void theStaffOperationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error.getMessage());
    }

    @Then("The staff operation fails with {string}")
    public void theStaffOperationFailsWith(String message) {
        assertNotNull(error, "Expected the staff operation to fail");
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @Then("The staff operation is denied")
    public void theStaffOperationIsDenied() {
        assertInstanceOf(AccessDeniedException.class, error);
    }

    @And("The user {string} has company role {string} in company {string}")
    public void theUserHasCompanyRole(String email, String companyRole, String cif) {
        User user = userWithEmail(email);
        assertEquals(CompanyRole.valueOf(companyRole), user.getCompanyRole());
        assertEquals(companyWithCif(cif).getId(), user.getCompany().getId());
    }

    @And("The user {string} has no company role")
    public void theUserHasNoCompanyRole(String email) {
        User user = userWithEmail(email);
        assertNull(user.getCompany());
        assertNull(user.getCompanyRole());
    }
}
