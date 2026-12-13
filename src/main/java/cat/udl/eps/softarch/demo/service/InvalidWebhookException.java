package cat.udl.eps.softarch.demo.service;

/**
 * A webhook request that does not come from the payment provider, or is not an event:
 * missing, invalid or expired signature, or malformed payload. Answered with 400 Bad Request.
 */
public class InvalidWebhookException extends RuntimeException {

    public InvalidWebhookException(String message) {
        super(message);
    }
}
