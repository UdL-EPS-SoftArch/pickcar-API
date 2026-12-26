package cat.udl.eps.softarch.demo.steps;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

public class JwtAuthenticationStepDefs {

    private final StepDefs stepDefs;
    private final UserRepository userRepository;
    private final JwtEncoder jwtEncoder;

    private String token;

    public JwtAuthenticationStepDefs(StepDefs stepDefs, UserRepository userRepository, JwtEncoder jwtEncoder) {
        this.stepDefs = stepDefs;
        this.userRepository = userRepository;
        this.jwtEncoder = jwtEncoder;
    }

    @When("I request a token with email {string} and password {string}")
    public void iRequestAToken(String email, String password) throws Exception {
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stepDefs.mapper.writeValueAsString(Map.of("email", email, "password", password)))
                        .characterEncoding(StandardCharsets.UTF_8)
                        .accept(MediaType.APPLICATION_JSON));
        var response = stepDefs.result.andReturn().getResponse();
        if (response.getStatus() == 200) {
            token = stepDefs.mapper.readTree(response.getContentAsString()).get("token").asString();
        }
    }

    @Then("The response contains a bearer token")
    public void theResponseContainsABearerToken() throws Exception {
        stepDefs.result
                .andExpect(jsonPath("$.token", not(emptyString())))
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.expiresIn", greaterThan(0)));
    }

    @When("I send a {word} request to {string} with the token")
    public void iSendARequestWithTheToken(String method, String path) throws Exception {
        stepDefs.result = stepDefs.mockMvc.perform(
                request(HttpMethod.valueOf(method), path)
                        .accept(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    @And("The identity is {string}")
    public void theIdentityIs(String email) throws Exception {
        stepDefs.result.andExpect(jsonPath("$.email", is(email)));
    }

    @Given("I have a malformed token for {string}")
    public void iHaveAMalformedToken(String email) {
        token = "not-a-jwt";
    }

    @Given("I have an expired token for {string}")
    public void iHaveAnExpiredToken(String email) {
        token = encode(jwtEncoder, email, Instant.now().minus(1, ChronoUnit.HOURS));
    }

    @Given("I have a wrongly signed token for {string}")
    public void iHaveAWronglySignedToken(String email) {
        byte[] otherKey = "another-key-that-is-not-the-servers".getBytes(StandardCharsets.UTF_8);
        token = encode(new NimbusJwtEncoder(new ImmutableSecret<>(otherKey)), email,
                Instant.now().plus(1, ChronoUnit.HOURS));
    }

    @And("The account {string} is removed")
    public void theAccountIsRemoved(String email) {
        userRepository.delete(userRepository.findByEmail(email).orElseThrow());
    }

    private String encode(JwtEncoder encoder, String email, Instant expiresAt) {
        User user = userRepository.findByEmail(email).orElseThrow();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(expiresAt.minus(1, ChronoUnit.HOURS))
                .expiresAt(expiresAt)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
