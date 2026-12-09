package cat.udl.eps.softarch.demo.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Payment provider simulation, used unless another provider is selected with
 * {@code pickcar.payments.provider} (see StripePaymentGateway). Every operation
 * succeeds, except charges and holds on a payment method whose id starts with
 * {@value #DECLINED_PREFIX} (like Stripe's test card {@code pm_card_declined}).
 */
@Component
@ConditionalOnProperty(name = "pickcar.payments.provider", havingValue = "simulated", matchIfMissing = true)
public class SimulatedPaymentGateway implements PaymentGateway {

    static final String DECLINED_PREFIX = "pm_card_declined";

    @Override
    public Result charge(int amountCents, String paymentMethodId, String idempotencyKey) {
        return new Result(!isDeclined(paymentMethodId), newId("ch"));
    }

    @Override
    public Result authorize(int amountCents, String paymentMethodId) {
        return new Result(!isDeclined(paymentMethodId), newId("pi"));
    }

    @Override
    public Result capture(String holdTransactionId, int amountCents) {
        return new Result(true, newId("cp"));
    }

    @Override
    public Result release(String holdTransactionId) {
        return new Result(true, newId("rl"));
    }

    @Override
    public Result refund(String chargeTransactionId, int amountCents) {
        return new Result(true, newId("re"));
    }

    private static boolean isDeclined(String paymentMethodId) {
        return paymentMethodId.startsWith(DECLINED_PREFIX);
    }

    private static String newId(String prefix) {
        return prefix + "_sim_" + UUID.randomUUID();
    }
}
