package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Payment.Status;
import cat.udl.eps.softarch.demo.service.PaymentWebhookService.Outcome;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Receives Stripe webhook events (https://docs.stripe.com/webhooks) and turns them into
 * payment status updates for the PaymentWebhookService. The signing secret of the
 * endpoint goes in {@code pickcar.payments.stripe.webhook-secret} (STRIPE_WEBHOOK_SECRET).
 * <p>
 * Each event must carry a valid {@code Stripe-Signature}: an HMAC-SHA256 of
 * {@code <timestamp>.<payload>} made with that secret, no older than five minutes, so
 * forged or replayed events are rejected. Events handled, matched to Payments by the ids
 * that StripePaymentGateway records:
 * <ul>
 *   <li>{@code payment_intent.succeeded}, {@code payment_intent.amount_capturable_updated}:
 *       the charge or deposit hold succeeded.</li>
 *   <li>{@code payment_intent.payment_failed}: the charge or deposit hold failed.</li>
 *   <li>{@code payment_intent.canceled}: the release of the hold succeeded, and the
 *       PaymentIntent, if still pending, failed.</li>
 *   <li>{@code refund.updated}, {@code refund.failed}, {@code charge.refund.updated}: the
 *       refund succeeded, or failed if it was canceled or failed; a pending refund is left as is.</li>
 * </ul>
 * Any other event is acknowledged and ignored, so that Stripe does not retry it.
 */
@Service
public class StripeWebhookService {

    public static final String SIGNATURE_HEADER = "Stripe-Signature";
    static final Duration TOLERANCE = Duration.ofMinutes(5);

    private final PaymentWebhookService paymentWebhookService;
    private final String webhookSecret;
    private final ObjectMapper mapper = new ObjectMapper();

    public StripeWebhookService(PaymentWebhookService paymentWebhookService,
                                @Value("${pickcar.payments.stripe.webhook-secret:}") String webhookSecret) {
        this.paymentWebhookService = paymentWebhookService;
        this.webhookSecret = webhookSecret;
    }

    /**
     * Verifies the signature of a Stripe event and applies it to the matching payments.
     *
     * @param payload         the raw request body, exactly as Stripe sent it
     * @param signatureHeader the value of the {@value #SIGNATURE_HEADER} header
     * @return UPDATED if a payment changed, UNCHANGED if the payments already had that status, IGNORED otherwise
     * @throws IllegalStateException    if no webhook secret is configured
     * @throws InvalidWebhookException  if the signature is missing, not valid or expired, or the payload is not an event
     */
    @Transactional
    public Outcome handle(byte[] payload, String signatureHeader) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new IllegalStateException(
                    "pickcar.payments.stripe.webhook-secret is required to receive Stripe webhooks");
        }
        verifySignature(payload, signatureHeader);
        JsonNode event = readEvent(payload);
        String type = event.path("type").asString("");
        JsonNode object = event.path("data").path("object");
        String id = object.path("id").asString("");

        return switch (type) {
            case "payment_intent.succeeded", "payment_intent.amount_capturable_updated" ->
                    paymentWebhookService.updateStatus(id, Status.SUCCEEDED);
            case "payment_intent.payment_failed" -> paymentWebhookService.updateStatus(id, Status.FAILED);
            // StripePaymentGateway#release records the release with this suffix
            case "payment_intent.canceled" -> combine(
                    paymentWebhookService.updateStatus(id + ":canceled", Status.SUCCEEDED),
                    paymentWebhookService.updateStatus(id, Status.FAILED));
            case "refund.updated", "refund.failed", "charge.refund.updated" -> refundStatus(object)
                    .map(status -> paymentWebhookService.updateStatus(id, status))
                    .orElse(Outcome.IGNORED);
            default -> Outcome.IGNORED;
        };
    }

    private static Optional<Status> refundStatus(JsonNode refund) {
        return switch (refund.path("status").asString("")) {
            case "succeeded" -> Optional.of(Status.SUCCEEDED);
            case "failed", "canceled" -> Optional.of(Status.FAILED);
            default -> Optional.empty();
        };
    }

    private static Outcome combine(Outcome first, Outcome second) {
        if (first == Outcome.UPDATED || second == Outcome.UPDATED) {
            return Outcome.UPDATED;
        }
        return first == Outcome.UNCHANGED || second == Outcome.UNCHANGED ? Outcome.UNCHANGED : Outcome.IGNORED;
    }

    private JsonNode readEvent(byte[] payload) {
        try {
            JsonNode event = mapper.readTree(payload);
            if (event == null || !event.isObject() || !event.path("type").isString()
                    || event.path("data").path("object").path("id").asString("").isBlank()) {
                throw new InvalidWebhookException("The webhook payload is not a valid Stripe event");
            }
            return event;
        } catch (JacksonException e) {
            throw new InvalidWebhookException("The webhook payload is not a valid Stripe event");
        }
    }

    /** See https://docs.stripe.com/webhooks#verify-manually */
    private void verifySignature(byte[] payload, String signatureHeader) {
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new InvalidWebhookException("The webhook signature is missing");
        }
        Long timestamp = null;
        List<String> signatures = new ArrayList<>();
        for (String element : signatureHeader.split(",")) {
            String[] pair = element.trim().split("=", 2);
            if (pair.length != 2) {
                continue;
            }
            if ("t".equals(pair[0])) {
                try {
                    timestamp = Long.parseLong(pair[1]);
                } catch (NumberFormatException e) {
                    throw new InvalidWebhookException("The webhook signature is not valid");
                }
            } else if ("v1".equals(pair[0])) {
                signatures.add(pair[1]);
            }
        }
        if (timestamp == null || signatures.isEmpty()) {
            throw new InvalidWebhookException("The webhook signature is not valid");
        }

        byte[] expected = HexFormat.of().formatHex(hmac(timestamp, payload)).getBytes(StandardCharsets.UTF_8);
        boolean valid = signatures.stream().anyMatch(signature ->
                MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8)));
        if (!valid) {
            throw new InvalidWebhookException("The webhook signature is not valid");
        }
        if (Instant.now().getEpochSecond() - timestamp > TOLERANCE.toSeconds()) {
            throw new InvalidWebhookException("The webhook signature has expired");
        }
    }

    private byte[] hmac(long timestamp, byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(payload);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
