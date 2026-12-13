package cat.udl.eps.softarch.demo.controller;

import cat.udl.eps.softarch.demo.service.InvalidWebhookException;
import cat.udl.eps.softarch.demo.service.PaymentWebhookService.Outcome;
import cat.udl.eps.softarch.demo.service.StripeWebhookService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Endpoint for payment provider webhooks. Spring Data REST cannot receive them: the provider
 * posts its own event format, without a PickCar login, authenticated by a signature over the
 * raw body. The endpoint is open to anyone (see WebSecurityConfig) and the signature is
 * checked by StripeWebhookService. A plain @RestController, not a @BasePathAwareController,
 * so the raw body is read with the standard MVC converters, byte for byte.
 * <ul>
 *   <li>200 {@code {"outcome": "UPDATED" | "UNCHANGED" | "IGNORED"}}: the event was accepted.</li>
 *   <li>400: missing, invalid or expired signature, or a payload that is not an event.</li>
 *   <li>503: webhooks are not configured (no webhook secret).</li>
 * </ul>
 */
@RestController
public class PaymentWebhookController {

    private final StripeWebhookService stripeWebhookService;

    public PaymentWebhookController(StripeWebhookService stripeWebhookService) {
        this.stripeWebhookService = stripeWebhookService;
    }

    @PostMapping("/webhooks/stripe")
    public ResponseEntity<Map<String, String>> receiveStripeEvent(
            @RequestBody byte[] payload,
            @RequestHeader(name = StripeWebhookService.SIGNATURE_HEADER, required = false) String signature) {
        Outcome outcome = stripeWebhookService.handle(payload, signature);
        return ResponseEntity.ok(Map.of("outcome", outcome.name()));
    }

    @ExceptionHandler(InvalidWebhookException.class)
    public ResponseEntity<Map<String, String>> handleInvalidWebhook(InvalidWebhookException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleNotConfigured(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", e.getMessage()));
    }
}
