package cat.udl.eps.softarch.demo.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * PaymentGateway backed by the Stripe API (https://docs.stripe.com/api), enabled with
 * {@code pickcar.payments.provider=stripe} and a secret key in
 * {@code pickcar.payments.stripe.secret-key} (STRIPE_SECRET_KEY).
 * <ul>
 *   <li>charge: a PaymentIntent confirmed at once; succeeds when its status is {@code succeeded}.</li>
 *   <li>authorize: a confirmed PaymentIntent with {@code capture_method=manual}; succeeds when
 *       its status is {@code requires_capture}.</li>
 *   <li>capture / release: capture or cancel that PaymentIntent.</li>
 *   <li>refund: a Refund of the charged PaymentIntent.</li>
 * </ul>
 * Payment methods that need the customer to act (3-D Secure, redirects) are not supported:
 * those intents are reported as failed. A card declined by Stripe (HTTP 402) is a failed
 * result; any other Stripe error is thrown as a PaymentProviderException.
 */
@Component
@ConditionalOnProperty(name = "pickcar.payments.provider", havingValue = "stripe")
public class StripePaymentGateway implements PaymentGateway {

    public static final String API_BASE = "https://api.stripe.com";

    private final RestClient restClient;
    private final String currency;
    private final ObjectMapper mapper = new ObjectMapper();

    @Autowired
    public StripePaymentGateway(@Value("${pickcar.payments.stripe.secret-key:}") String secretKey,
                                @Value("${pickcar.payments.stripe.currency:eur}") String currency) {
        this(RestClient.builder(), secretKey, currency);
    }

    /** Builds the gateway on the given RestClient builder, e.g. one bound to a mock server in tests. */
    public StripePaymentGateway(RestClient.Builder builder, String secretKey, String currency) {
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException("pickcar.payments.stripe.secret-key is required to use Stripe");
        }
        this.currency = currency;
        this.restClient = builder
                .baseUrl(API_BASE)
                .defaultHeader("Authorization", "Bearer " + secretKey)
                .build();
    }

    @Override
    public Result charge(int amountCents, String paymentMethodId, String idempotencyKey) {
        JsonNode intent = post("/v1/payment_intents", paymentIntent(amountCents, paymentMethodId), idempotencyKey);
        return result(intent, "succeeded");
    }

    @Override
    public Result authorize(int amountCents, String paymentMethodId) {
        MultiValueMap<String, String> form = paymentIntent(amountCents, paymentMethodId);
        form.add("capture_method", "manual");
        return result(post("/v1/payment_intents", form, null), "requires_capture");
    }

    /** The capture is identified by the Charge it creates, since the hold already uses the PaymentIntent id. */
    @Override
    public Result capture(String holdTransactionId, int amountCents) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("amount_to_capture", String.valueOf(amountCents));
        JsonNode intent = post("/v1/payment_intents/" + holdTransactionId + "/capture", form, null);
        return new Result(hasStatus(intent, "succeeded"), text(intent, "latest_charge"));
    }

    /**
     * Stripe creates no new object when a hold is cancelled, so the release is identified
     * by the PaymentIntent id with a {@code :canceled} suffix, unique among Payments.
     */
    @Override
    public Result release(String holdTransactionId) {
        JsonNode intent = post("/v1/payment_intents/" + holdTransactionId + "/cancel",
                new LinkedMultiValueMap<>(), null);
        String id = text(intent, "id");
        return new Result(hasStatus(intent, "canceled"), id == null ? null : id + ":canceled");
    }

    /** A refund still {@code pending} at Stripe counts as accepted; its final outcome arrives by webhook. */
    @Override
    public Result refund(String chargeTransactionId, int amountCents) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("payment_intent", chargeTransactionId);
        form.add("amount", String.valueOf(amountCents));
        JsonNode refund = post("/v1/refunds", form, null);
        return new Result(hasStatus(refund, "succeeded") || hasStatus(refund, "pending"), text(refund, "id"));
    }

    private MultiValueMap<String, String> paymentIntent(int amountCents, String paymentMethodId) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("amount", String.valueOf(amountCents));
        form.add("currency", currency);
        form.add("payment_method", paymentMethodId);
        form.add("confirm", "true");
        // Without a return_url, only payment methods that never redirect the customer can be confirmed
        form.add("automatic_payment_methods[enabled]", "true");
        form.add("automatic_payment_methods[allow_redirects]", "never");
        return form;
    }

    /**
     * Posts the form and returns the object Stripe answers with. A declined card (HTTP 402)
     * returns the PaymentIntent of the error, so it is recorded as a failed payment.
     */
    private JsonNode post(String path, MultiValueMap<String, String> form, String idempotencyKey) {
        try {
            return restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .headers(headers -> {
                        if (idempotencyKey != null) {
                            headers.set("Idempotency-Key", idempotencyKey);
                        }
                    })
                    .body(form)
                    .exchange((request, response) -> {
                        JsonNode body = readJson(response.getBody().readAllBytes());
                        if (response.getStatusCode().is2xxSuccessful()) {
                            return body;
                        }
                        JsonNode error = body.path("error");
                        if (response.getStatusCode().value() == HttpStatus.PAYMENT_REQUIRED.value()
                                && "card_error".equals(error.path("type").asString(null))) {
                            return error.path("payment_intent");
                        }
                        String message = error.path("message").asString(null);
                        throw new PaymentProviderException("Stripe could not process the request: "
                                + (message != null ? message : "HTTP " + response.getStatusCode().value()));
                    });
        } catch (RestClientException e) {
            throw new PaymentProviderException("Stripe could not be reached", e);
        }
    }

    private JsonNode readJson(byte[] body) {
        if (body.length == 0) {
            return mapper.createObjectNode();
        }
        try {
            return mapper.readTree(body);
        } catch (JacksonException e) {
            throw new PaymentProviderException("Stripe returned an invalid response", e);
        }
    }

    private static Result result(JsonNode intent, String successStatus) {
        return new Result(hasStatus(intent, successStatus), text(intent, "id"));
    }

    private static boolean hasStatus(JsonNode object, String status) {
        return status.equals(text(object, "status"));
    }

    private static String text(JsonNode object, String field) {
        JsonNode value = object.path(field);
        return value.isString() ? value.asString() : null;
    }
}
