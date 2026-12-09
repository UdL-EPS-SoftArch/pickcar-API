package cat.udl.eps.softarch.demo.service;

import java.math.BigDecimal;

/**
 * Price of renting a vehicle for a period, as computed by PricingService. Amounts are
 * in cents, like Vehicle#dailyPriceCents; the tax rate is a fraction (0.2100 for 21%).
 *
 * @param rentalDays     days charged: every started day, at least one
 * @param dailyRateCents the vehicle's daily price
 * @param rentalCents    rentalDays × dailyRateCents
 * @param extrasCents    sum of each extra's price × quantity
 * @param taxRate        tax rate applied
 * @param taxesCents     (rental + extras) × taxRate, rounded half up
 * @param totalCents     rental + extras + taxes
 * @param depositCents   the vehicle's deposit, held apart from the total
 */
public record PriceBreakdown(
        long rentalDays,
        int dailyRateCents,
        int rentalCents,
        int extrasCents,
        BigDecimal taxRate,
        int taxesCents,
        int totalCents,
        int depositCents) {
}
