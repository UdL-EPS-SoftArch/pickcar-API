package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.BookingExtra;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Prices a rental: every started day is charged at the vehicle's daily price (at least one
 * day), extras are added by price × quantity, taxes apply to rental plus extras and are
 * rounded half up to the cent, and the vehicle's deposit is reported apart from the total.
 * <p>
 * Pure calculation, with no persistence or security: callers such as BookingService decide
 * who may book and when. Invalid input throws IllegalArgumentException.
 */
@Service
public class PricingService {

    private static final long SECONDS_PER_DAY = Duration.ofDays(1).getSeconds();
    private static final int TAX_RATE_SCALE = 4;

    private final BigDecimal defaultTaxRate;

    public PricingService(@Value("${pickcar.booking.tax-rate:0.21}") BigDecimal defaultTaxRate) {
        this.defaultTaxRate = validTaxRate(defaultTaxRate);
    }

    /** The tax rate configured in {@code pickcar.booking.tax-rate}, with scale 4. */
    public BigDecimal getDefaultTaxRate() {
        return defaultTaxRate;
    }

    /** Same as {@link #calculateBreakdown(Vehicle, Instant, Instant, List, BigDecimal)} with the default tax rate. */
    public PriceBreakdown calculateBreakdown(Vehicle vehicle, Instant pickupTime, Instant returnTime,
                                             List<BookingExtra> extras) {
        return calculateBreakdown(vehicle, pickupTime, returnTime, extras, defaultTaxRate);
    }

    /**
     * Calculates the price of renting the vehicle from pickup to return with the given extras.
     *
     * @param extras  extras with name, unit price and quantity; null means none
     * @param taxRate fraction between 0 and 1, e.g. 0.21 for 21%
     * @throws IllegalArgumentException if the vehicle has no prices, the period is not valid,
     *                                  an extra is not valid or the tax rate is out of range
     */
    public PriceBreakdown calculateBreakdown(Vehicle vehicle, Instant pickupTime, Instant returnTime,
                                             List<BookingExtra> extras, BigDecimal taxRate) {
        if (vehicle == null || vehicle.getDailyPriceCents() == null || vehicle.getDailyPriceCents() < 0
                || vehicle.getDepositCents() == null || vehicle.getDepositCents() < 0) {
            throw new IllegalArgumentException("The vehicle must have a daily price and a deposit");
        }
        if (pickupTime == null || returnTime == null) {
            throw new IllegalArgumentException("Pickup and return times are required");
        }
        if (!returnTime.isAfter(pickupTime)) {
            throw new IllegalArgumentException("Return time must be after pickup time");
        }
        List<BookingExtra> selectedExtras = extras == null ? List.of() : extras;
        validateExtras(selectedExtras);
        BigDecimal rate = validTaxRate(taxRate);

        long seconds = Duration.between(pickupTime, returnTime).getSeconds();
        long days = Math.max(1, (seconds + SECONDS_PER_DAY - 1) / SECONDS_PER_DAY);
        int dailyRateCents = vehicle.getDailyPriceCents();
        int rentalCents = Math.toIntExact(Math.multiplyExact(days, (long) dailyRateCents));
        int extrasCents = selectedExtras.stream()
                .mapToInt(e -> Math.multiplyExact(e.getPriceCents(), e.getQuantity()))
                .reduce(0, Math::addExact);
        int subtotalCents = Math.addExact(rentalCents, extrasCents);
        int taxesCents = BigDecimal.valueOf(subtotalCents)
                .multiply(rate)
                .setScale(0, RoundingMode.HALF_UP)
                .intValueExact();

        return new PriceBreakdown(days, dailyRateCents, rentalCents, extrasCents, rate, taxesCents,
                Math.addExact(subtotalCents, taxesCents), vehicle.getDepositCents());
    }

    /**
     * Checks that every extra has a name, a non-negative price and a positive quantity.
     *
     * @throws IllegalArgumentException if an extra is not valid
     */
    public static void validateExtras(List<BookingExtra> extras) {
        for (BookingExtra extra : extras) {
            if (extra == null || extra.getName() == null || extra.getName().isBlank()
                    || extra.getPriceCents() == null || extra.getPriceCents() < 0
                    || extra.getQuantity() == null || extra.getQuantity() <= 0) {
                throw new IllegalArgumentException(
                        "Extras must have a name, a non-negative price and a positive quantity");
            }
        }
    }

    private static BigDecimal validTaxRate(BigDecimal taxRate) {
        if (taxRate == null || taxRate.signum() < 0 || taxRate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Tax rate must be between 0 and 1");
        }
        return taxRate.setScale(TAX_RATE_SCALE, RoundingMode.HALF_UP);
    }
}
