package cat.udl.eps.softarch.demo.service;

/**
 * Port to the payment provider used by the PaymentService. The application ships a
 * simulated implementation (SimulatedPaymentGateway); the real provider (Stripe/Adyen)
 * is integrated in #84 as another implementation of this interface.
 */
public interface PaymentGateway {

    /** Outcome of a provider operation: its transaction id and whether it succeeded. */
    record Result(boolean succeeded, String transactionId) {
    }

    /** Charges the amount to the payment method; the key lets the provider drop duplicates. */
    Result charge(int amountCents, String paymentMethodId, String idempotencyKey);

    /** Holds (authorizes without charging) the amount on the payment method. */
    Result authorize(int amountCents, String paymentMethodId);

    /** Charges the amount of a previously authorized hold. */
    Result capture(String holdTransactionId, int amountCents);

    /** Cancels a previously authorized hold, so nothing is charged. */
    Result release(String holdTransactionId);

    /** Returns the amount of a previous charge to the payer. */
    Result refund(String chargeTransactionId, int amountCents);
}
