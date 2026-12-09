package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

public class BookingHappyPathStepDefs {

    private final StepDefs stepDefs;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;

    public BookingHappyPathStepDefs(StepDefs stepDefs, BookingRepository bookingRepository,
                                    PaymentRepository paymentRepository, UserRepository userRepository,
                                    VehicleRepository vehicleRepository) {
        this.stepDefs = stepDefs;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private void patchJson(String uri, String content) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                patch(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(content)
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I change the price of the vehicle {string} to {int} per day with a deposit of {int}")
    public void iChangeThePriceOfTheVehicle(String plate, int dailyPriceCents, int depositCents) throws Throwable {
        String uri = vehicleRepository.findByPlate(plate).orElseThrow().getUri();
        patchJson(uri, "{\"dailyPriceCents\":" + dailyPriceCents + ",\"depositCents\":" + depositCents + "}");
    }

    @When("I try to set the price of the booking of driver {string} to daily price {int}, taxes {int}, total {int} and deposit {int}")
    public void iTryToSetThePriceOfTheBooking(String email, int daily, int taxes, int total, int deposit)
            throws Throwable {
        patchJson(bookingOf(email).getUri(), "{"
                + "\"priceSnapshot\":{\"dailyPriceCents\":" + daily + ",\"extrasCents\":0,\"taxesCents\":" + taxes + "},"
                + "\"totalAmountCents\":" + total + ","
                + "\"depositAmountCents\":" + deposit + ","
                + "\"taxRate\":0}");
    }

    @And("The booking of driver {string} has daily price {int}, extras {int}, taxes {int} and total {int} with deposit {int}")
    public void theBookingOfDriverHasPrice(String email, int daily, int extras, int taxes, int total, int deposit) {
        Booking booking = bookingOf(email);
        assertEquals(daily, booking.getPriceSnapshot().getDailyPriceCents());
        assertEquals(extras, booking.getPriceSnapshot().getExtrasCents());
        assertEquals(taxes, booking.getPriceSnapshot().getTaxesCents());
        assertEquals(total, booking.getTotalAmountCents());
        assertEquals(deposit, booking.getDepositAmountCents());
    }

    @And("The booking of driver {string} was charged its total and holds its deposit")
    public void theBookingWasChargedItsTotalAndHoldsItsDeposit(String email) {
        Booking booking = bookingOf(email);
        List<Payment> succeeded = paymentRepository.findAllByBooking(booking).stream()
                .filter(p -> p.getStatus() == Payment.Status.SUCCEEDED)
                .toList();
        assertEquals(List.of(booking.getTotalAmountCents()), amountsOf(succeeded, Payment.Type.CHARGE));
        assertEquals(List.of(booking.getDepositAmountCents()), amountsOf(succeeded, Payment.Type.DEPOSIT_HOLD));
    }

    private static List<Integer> amountsOf(List<Payment> payments, Payment.Type type) {
        return payments.stream().filter(p -> p.getType() == type).map(Payment::getAmountCents).toList();
    }
}
