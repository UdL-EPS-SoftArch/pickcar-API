package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.IncidentRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.EventNotificationService;
import cat.udl.eps.softarch.demo.service.PaymentGateway;
import cat.udl.eps.softarch.demo.service.PaymentService;
import cat.udl.eps.softarch.demo.service.SimulatedPaymentGateway;
import cat.udl.eps.softarch.demo.service.StripePaymentGateway;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

/**
 * Exercises StripePaymentGateway against a MockRestServiceServer standing in for the
 * Stripe API, so no network access or real key is needed.
 */
public class StripePaymentGatewayStepDefs {

    private static final String SECRET_KEY = "sk_test_pickcar";

    private final PaymentGateway applicationGateway;
    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final IncidentRepository incidentRepository;
    private final UserRepository userRepository;
    private final EventNotificationService eventNotificationService;

    private final MockRestServiceServer stripe;
    private final StripePaymentGateway gateway;

    private MockClientHttpRequest received;
    private PaymentGateway.Result result;
    private Exception error;

    public StripePaymentGatewayStepDefs(PaymentGateway applicationGateway, PaymentRepository paymentRepository,
                                        BookingRepository bookingRepository, IncidentRepository incidentRepository,
                                        UserRepository userRepository,
                                        EventNotificationService eventNotificationService) {
        this.applicationGateway = applicationGateway;
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.incidentRepository = incidentRepository;
        this.userRepository = userRepository;
        this.eventNotificationService = eventNotificationService;
        RestClient.Builder builder = RestClient.builder();
        this.stripe = MockRestServiceServer.bindTo(builder).build();
        this.gateway = new StripePaymentGateway(builder, SECRET_KEY, "eur");
    }

    private void run(Supplier<PaymentGateway.Result> action) {
        error = null;
        try {
            result = action.get();
        } catch (Exception e) {
            error = e;
        }
    }

    private Booking bookingOf(String email) {
        return bookingRepository.findAllByDriver(userRepository.findByEmail(email).orElseThrow())
                .stream().findFirst().orElseThrow();
    }

    private List<String> receivedParameters() throws Exception {
        assertNotNull(received, "Stripe received no request");
        String body = received.getBodyAsString(StandardCharsets.UTF_8);
        return Arrays.stream(body.split("&"))
                .map(param -> URLDecoder.decode(param, StandardCharsets.UTF_8))
                .toList();
    }

    private void assertReceived(String... parameters) throws Exception {
        List<String> params = receivedParameters();
        for (String parameter : parameters) {
            assertTrue(params.contains(parameter), "Stripe did not receive " + parameter + " in " + params);
        }
    }

    @Given("Stripe answers {string} with status {int} and body {string}")
    public void stripeAnswers(String request, int status, String body) {
        String[] parts = request.split(" ", 2);
        stripe.expect(requestTo(StripePaymentGateway.API_BASE + parts[1]))
                .andExpect(method(HttpMethod.valueOf(parts[0])))
                .andExpect(req -> received = (MockClientHttpRequest) req)
                .andRespond(withStatus(HttpStatus.valueOf(status))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body));
    }

    @When("I charge {int} to {string} with idempotency key {string} through Stripe")
    public void iChargeThroughStripe(int amountCents, String paymentMethodId, String idempotencyKey) {
        run(() -> gateway.charge(amountCents, paymentMethodId, idempotencyKey));
    }

    @When("I hold a deposit of {int} on {string} through Stripe")
    public void iHoldADepositThroughStripe(int amountCents, String paymentMethodId) {
        run(() -> gateway.authorize(amountCents, paymentMethodId));
    }

    @When("I capture {int} of the Stripe hold {string}")
    public void iCaptureTheStripeHold(int amountCents, String holdTransactionId) {
        run(() -> gateway.capture(holdTransactionId, amountCents));
    }

    @When("I release the Stripe hold {string}")
    public void iReleaseTheStripeHold(String holdTransactionId) {
        run(() -> gateway.release(holdTransactionId));
    }

    @When("I refund {int} of the Stripe charge {string}")
    public void iRefundTheStripeCharge(int amountCents, String chargeTransactionId) {
        run(() -> gateway.refund(chargeTransactionId, amountCents));
    }

    @When("I create the Stripe gateway without a secret key")
    public void iCreateTheStripeGatewayWithoutASecretKey() {
        run(() -> {
            new StripePaymentGateway(RestClient.builder(), " ", "eur");
            return null;
        });
    }

    @When("The driver {string} pays {int} for their booking with {string} through Stripe")
    public void theDriverPaysThroughStripe(String email, int amountCents, String paymentMethodId) {
        PaymentService service = new PaymentService(paymentRepository, bookingRepository, incidentRepository, gateway,
                eventNotificationService);
        service.processPayment(bookingOf(email).getId(), amountCents, paymentMethodId, "key-84");
    }

    @Then("Stripe received {string}")
    public void stripeReceived(String p1) throws Exception {
        assertReceived(p1);
    }

    @Then("Stripe received {string} and {string}")
    public void stripeReceived(String p1, String p2) throws Exception {
        assertReceived(p1, p2);
    }

    @Then("Stripe received {string}, {string} and {string}")
    public void stripeReceived(String p1, String p2, String p3) throws Exception {
        assertReceived(p1, p2, p3);
    }

    @Then("Stripe received {string}, {string}, {string} and {string}")
    public void stripeReceived(String p1, String p2, String p3, String p4) throws Exception {
        assertReceived(p1, p2, p3, p4);
    }

    @And("Stripe received the idempotency key {string} and the secret key {string}")
    public void stripeReceivedTheKeys(String idempotencyKey, String secretKey) {
        assertNotNull(received, "Stripe received no request");
        assertEquals(idempotencyKey, received.getHeaders().getFirst("Idempotency-Key"));
        assertEquals("Bearer " + secretKey, received.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
    }

    @Then("The Stripe operation succeeded with transaction {string}")
    public void theStripeOperationSucceeded(String transactionId) {
        assertNull(error, () -> "Unexpected error: " + error);
        stripe.verify();
        assertTrue(result.succeeded());
        assertEquals(transactionId, result.transactionId());
    }

    @Then("The Stripe operation failed with transaction {string}")
    public void theStripeOperationFailed(String transactionId) {
        assertNull(error, () -> "Unexpected error: " + error);
        stripe.verify();
        assertFalse(result.succeeded());
        assertEquals(transactionId, result.transactionId());
    }

    @Then("The Stripe operation fails with {string}")
    public void theStripeOperationFailsWith(String message) {
        assertNotNull(error, "The Stripe operation did not fail");
        assertEquals(message, error.getMessage());
    }

    @Then("The booking of driver {string} has a {string} payment {string} with Stripe transaction {string}")
    public void theBookingHasAPaymentWithStripeTransaction(String email, String type, String status,
                                                           String transactionId) {
        stripe.verify();
        Payment payment = paymentRepository.findByProviderTransactionId(transactionId).orElseThrow();
        assertEquals(bookingOf(email).getId(), payment.getBooking().getId());
        assertEquals(Payment.Type.valueOf(type), payment.getType());
        assertEquals(Payment.Status.valueOf(status), payment.getStatus());
    }

    @Then("The payment gateway in use is the simulated one")
    public void thePaymentGatewayInUseIsTheSimulatedOne() {
        assertInstanceOf(SimulatedPaymentGateway.class, applicationGateway);
    }
}
