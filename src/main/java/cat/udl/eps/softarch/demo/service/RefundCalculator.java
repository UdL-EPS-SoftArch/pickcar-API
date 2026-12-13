package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Vehicle.CancellationPolicy;
import org.springframework.stereotype.Component;

/**
 * Refund of a driver cancellation by the booking's cancellation policy and the time left
 * until pickup:
 * <ul>
 *   <li>FLEXIBLE: full refund with at least 24 hours to pickup, nothing after.</li>
 *   <li>STRICT: full refund with at least 7 days (168 hours) to pickup, half with at least
 *       48 hours, nothing after.</li>
 * </ul>
 * Amounts are in cents; a partial refund is rounded down to the cent.
 */
@Component
public class RefundCalculator {

    static final long FLEXIBLE_FULL_REFUND_HOURS = 24;
    static final long STRICT_FULL_REFUND_HOURS = 7 * 24;
    static final long STRICT_HALF_REFUND_HOURS = 48;

    /**
     * @param policy           cancellation policy frozen in the booking
     * @param totalPaidCents   amount paid by the driver, in cents
     * @param hoursUntilPickup whole hours left until pickup; negative once pickup has passed
     * @return the amount to refund, in cents, between 0 and {@code totalPaidCents}
     * @throws IllegalArgumentException if the policy is missing or the amount paid is negative
     */
    public int calculateRefund(CancellationPolicy policy, int totalPaidCents, long hoursUntilPickup) {
        if (policy == null) {
            throw new IllegalArgumentException("A cancellation policy is required");
        }
        if (totalPaidCents < 0) {
            throw new IllegalArgumentException("The amount paid cannot be negative");
        }
        int refundPercent = switch (policy) {
            case FLEXIBLE -> hoursUntilPickup >= FLEXIBLE_FULL_REFUND_HOURS ? 100 : 0;
            case STRICT -> hoursUntilPickup >= STRICT_FULL_REFUND_HOURS ? 100
                    : hoursUntilPickup >= STRICT_HALF_REFUND_HOURS ? 50 : 0;
        };
        return (int) ((long) totalPaidCents * refundPercent / 100);
    }
}
