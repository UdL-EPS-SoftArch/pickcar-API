package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.BookingExtra;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.service.PriceBreakdown;
import cat.udl.eps.softarch.demo.service.PricingService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Calls PricingService directly: it is a pure calculation, so the vehicle is not persisted. */
public class PricingServiceStepDefs {

    private final PricingService pricingService;

    private Vehicle vehicle;
    private PriceBreakdown breakdown;
    private Exception error;

    public PricingServiceStepDefs(PricingService pricingService) {
        this.pricingService = pricingService;
    }

    @Given("A vehicle priced at {int} cents per day with a deposit of {int} cents")
    public void aVehiclePricedAt(int dailyPriceCents, int depositCents) {
        vehicle = new Vehicle();
        vehicle.setDailyPriceCents(dailyPriceCents);
        vehicle.setDepositCents(depositCents);
    }

    @When("I calculate the price from {string} to {string} with tax rate {string}")
    public void iCalculateThePrice(String pickup, String ret, String taxRate) {
        calculate(pickup, ret, taxRate, List.of());
    }

    @When("I calculate the price from {string} to {string} with tax rate {string} and extras:")
    public void iCalculateThePriceWithExtras(String pickup, String ret, String taxRate, DataTable table) {
        List<BookingExtra> extras = table.asMaps().stream().map(row -> {
            BookingExtra extra = new BookingExtra();
            extra.setName(row.get("name"));
            extra.setPriceCents(Integer.valueOf(row.get("priceCents")));
            extra.setQuantity(Integer.valueOf(row.get("quantity")));
            return extra;
        }).toList();
        calculate(pickup, ret, taxRate, extras);
    }

    private void calculate(String pickup, String ret, String taxRate, List<BookingExtra> extras) {
        breakdown = null;
        error = null;
        try {
            breakdown = pricingService.calculateBreakdown(vehicle, Instant.parse(pickup), Instant.parse(ret),
                    extras, new BigDecimal(taxRate));
        } catch (Exception e) {
            error = e;
        }
    }

    @Then("The price breakdown is {long} days at {int}, rental {int}, extras {int}, taxes {int}, total {int} and deposit {int}")
    public void thePriceBreakdownIs(long days, int dailyRate, int rental, int extras, int taxes, int total,
                                    int deposit) {
        assertNull(error, () -> "Unexpected error: " + error);
        assertEquals(days, breakdown.rentalDays());
        assertEquals(dailyRate, breakdown.dailyRateCents());
        assertEquals(rental, breakdown.rentalCents());
        assertEquals(extras, breakdown.extrasCents());
        assertEquals(taxes, breakdown.taxesCents());
        assertEquals(total, breakdown.totalCents());
        assertEquals(deposit, breakdown.depositCents());
    }

    @Then("The price calculation fails with {string}")
    public void thePriceCalculationFailsWith(String message) {
        assertNotNull(error, "Expected the price calculation to fail");
        assertInstanceOf(IllegalArgumentException.class, error);
        assertEquals(message, error.getMessage());
    }
}
