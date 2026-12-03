package cat.udl.eps.softarch.demo.util;

import java.time.Instant;

/**
 * Validation rules for vehicle search and availability parameters:
 * the location is required, both times are required, the pickup is not in the
 * past and the return is strictly after the pickup.
 * Every rule throws {@link IllegalArgumentException} with a descriptive message.
 */
public final class SearchParametersValidator {

    private SearchParametersValidator() {
    }

    /** Validates a full search: location plus rental period. */
    public static void validateSearch(Long pickupPointId, Instant pickupTime, Instant returnTime) {
        if (pickupPointId == null) {
            throw new IllegalArgumentException("Pickup location is required");
        }
        validatePeriod(pickupTime, returnTime);
    }

    /** Validates a rental period against the current time. */
    public static void validatePeriod(Instant pickupTime, Instant returnTime) {
        validatePeriod(pickupTime, returnTime, Instant.now());
    }

    /** Validates a rental period against the given reference time. */
    public static void validatePeriod(Instant pickupTime, Instant returnTime, Instant now) {
        if (pickupTime == null || returnTime == null) {
            throw new IllegalArgumentException("Pickup and return times are required");
        }
        if (pickupTime.isBefore(now)) {
            throw new IllegalArgumentException("Pickup time cannot be in the past");
        }
        if (!returnTime.isAfter(pickupTime)) {
            throw new IllegalArgumentException("Return time must be after pickup time");
        }
    }
}
