package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.service.PaymentWebhookService;
import cat.udl.eps.softarch.demo.service.StripeWebhookService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * Posts Stripe-like events to the webhook endpoint, signed as Stripe does
 * (https://docs.stripe.com/webhooks#verify-manually) with the secret of application-test.yml.
 */
public class PaymentWebhooksStepDefs {

    private static final String WEBHOOK_SECRET = "whsec_test_pickcar";

    private final StepDefs stepDefs;
    private final PaymentRepository paymentRepository;
    private final PaymentWebhookService paymentWebhookService;

    private Exception error;

    public PaymentWebhooksStepDefs(StepDefs stepDefs, PaymentRepository paymentRepository,
                                   PaymentWebhookService paymentWebhookService) {
        this.stepDefs = stepDefs;
        this.paymentRepository = paymentRepository;
        this.paymentWebhookService = paymentWebhookService;
    }

    private static String event(String type, String objectId, String status) {
        return "{\"id\":\"evt_" + UUID.randomUUID() + "\",\"object\":\"event\",\"type\":\"" + type + "\","
                + "\"data\":{\"object\":{\"id\":\"" + objectId + "\""
                + (status == null ? "" : ",\"status\":\"" + status + "\"") + "}}}";
    }

    private static String signature(String payload, String secret, long timestamp) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
        return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
    }

    private void send(String payload, String signatureHeader) throws Exception {
        MockHttpServletRequestBuilder request = post("/webhooks/stripe")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload.getBytes(StandardCharsets.UTF_8))
                .accept(MediaType.APPLICATION_JSON);
        if (signatureHeader != null) {
            request.header(StripeWebhookService.SIGNATURE_HEADER, signatureHeader);
        }
        stepDefs.result = stepDefs.mockMvc.perform(request).andDo(print());
    }

    private void sendSigned(String payload) throws Exception {
        send(payload, signature(payload, WEBHOOK_SECRET, Instant.now().getEpochSecond()));
    }

    private Payment paymentWithTransaction(String transactionId) {
        return paymentRepository.findByProviderTransactionId(transactionId).orElseThrow();
    }

    @Given("The payment with transaction {string} was marked {string}")
    public void thePaymentWasMarked(String transactionId, String status) {
        Payment payment = paymentWithTransaction(transactionId);
        payment.setStatus(Payment.Status.valueOf(status));
        paymentRepository.save(payment);
    }

    @When("Stripe sends the event {string} for the object {string}")
    public void stripeSendsTheEvent(String type, String objectId) throws Exception {
        sendSigned(event(type, objectId, null));
    }

    @When("Stripe sends the event {string} for the object {string} with status {string}")
    public void stripeSendsTheEventWithStatus(String type, String objectId, String status) throws Exception {
        sendSigned(event(type, objectId, status));
    }

    @When("Stripe sends the event {string} for the object {string} signed with another secret")
    public void stripeSendsTheEventSignedWithAnotherSecret(String type, String objectId) throws Exception {
        String payload = event(type, objectId, null);
        send(payload, signature(payload, "whsec_another", Instant.now().getEpochSecond()));
    }

    @When("Stripe sends the event {string} for the object {string} signed {int} minutes ago")
    public void stripeSendsTheEventSignedMinutesAgo(String type, String objectId, int minutes) throws Exception {
        String payload = event(type, objectId, null);
        send(payload, signature(payload, WEBHOOK_SECRET, Instant.now().minusSeconds(minutes * 60L).getEpochSecond()));
    }

    @When("Stripe sends the event {string} for the object {string} without a signature")
    public void stripeSendsTheEventWithoutASignature(String type, String objectId) throws Exception {
        send(event(type, objectId, null), null);
    }

    @When("Stripe sends a signed webhook with body {string}")
    public void stripeSendsASignedWebhookWithBody(String body) throws Exception {
        sendSigned(body);
    }

    @When("I verify a Stripe webhook without a webhook secret")
    public void iVerifyAStripeWebhookWithoutAWebhookSecret() throws Exception {
        String payload = event("payment_intent.succeeded", "pi_charge_1", null);
        error = null;
        try {
            new StripeWebhookService(paymentWebhookService, " ")
                    .handle(payload.getBytes(StandardCharsets.UTF_8),
                            signature(payload, WEBHOOK_SECRET, Instant.now().getEpochSecond()));
        } catch (IllegalStateException e) {
            error = e;
        }
    }

    @Then("The webhook verification fails with {string}")
    public void theWebhookVerificationFailsWith(String message) {
        assertNotNull(error, "The webhook verification did not fail");
        assertEquals(message, error.getMessage());
    }

    @And("The webhook outcome is {string}")
    public void theWebhookOutcomeIs(String outcome) throws Exception {
        stepDefs.result.andExpect(jsonPath("$.outcome", is(outcome)));
    }

    @And("The payment with transaction {string} has status {string}")
    public void thePaymentHasStatus(String transactionId, String status) {
        assertEquals(Payment.Status.valueOf(status), paymentWithTransaction(transactionId).getStatus());
    }
}
