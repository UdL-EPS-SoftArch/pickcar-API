package cat.udl.eps.softarch.demo.service;

/**
 * The payment provider could not process a request (bad credentials, invalid request,
 * outage...). Unlike a declined card, nothing happened at the provider, so the
 * PaymentService transaction is rolled back and no Payment is recorded.
 */
public class PaymentProviderException extends RuntimeException {

    public PaymentProviderException(String message) {
        super(message);
    }

    public PaymentProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
