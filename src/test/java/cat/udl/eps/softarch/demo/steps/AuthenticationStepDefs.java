package cat.udl.eps.softarch.demo.steps;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

import cat.udl.eps.softarch.demo.domain.User;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

public class AuthenticationStepDefs {

    // Per thread, as scenarios run in parallel
    private static final ThreadLocal<String> CURRENT_USERNAME = new ThreadLocal<>();
    private static final ThreadLocal<String> CURRENT_PASSWORD = new ThreadLocal<>();

    @Before
    public void setup() {
        // Clear authentication credentials at the start of every test.
        setCredentials("", "");
        SecurityContextHolder.clearContext();
    }

    static RequestPostProcessor authenticate() {
        return currentUsername() != null ? httpBasic(currentUsername(), CURRENT_PASSWORD.get()) : anonymous();
    }

    static String currentUsername() {
        return CURRENT_USERNAME.get();
    }

    static void setCredentials(String username, String password) {
        CURRENT_USERNAME.set(username);
        CURRENT_PASSWORD.set(password);
    }

    @Given("I am authenticated as an ADMIN")
    public void iAmAuthenticatedAsAnAdmin() {
        authenticateAs(User.Role.ADMIN);
    }

    @Given("I am authenticated as a DRIVER")
    public void iAmAuthenticatedAsADriver() {
        authenticateAs(User.Role.DRIVER);
    }

    @Given("I am authenticated as a COMPANY_STAFF")
    public void iAmAuthenticatedAsACompanyStaff() {
        authenticateAs(User.Role.COMPANY_STAFF);
    }

    @Given("I am authenticated as a DRIVER with email {string}")
    public void iAmAuthenticatedAsADriverWithEmail(String email) {
        authenticateAs(email, User.Role.DRIVER);
    }

    private void authenticateAs(User.Role role) {
        authenticateAs(switch (role) {
            case ADMIN -> "admin@sample.app";
            case COMPANY_STAFF -> "owner@sample.app";
            default -> "user@sample.app";
        }, role);
    }

    private void authenticateAs(String email, User.Role role) {
        // Use a UserDetails principal (not a domain User) so the DriverProfile
        // @HandleBeforeCreate handler does not replace the profile's user with it.
        var principal = org.springframework.security.core.userdetails.User
                .withUsername(email)
                .password("password")
                .roles(role.name())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Given("^I login as \"([^\"]*)\" with password \"([^\"]*)\"$")
    public void iLoginAsWithPassword(String username, String password) {
        setCredentials(username, password);
    }

    @Given("^I'm not logged in$")
    public void iMNotLoggedIn() {
        setCredentials(null, null);
    }
}
