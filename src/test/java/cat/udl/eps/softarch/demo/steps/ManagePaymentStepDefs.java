package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

public class ManagePaymentStepDefs {

    private final StepDefs stepDefs;
    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    public ManagePaymentStepDefs(StepDefs stepDefs, PaymentRepository paymentRepository,
                                 BookingRepository bookingRepository, UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private Payment paymentWithTransaction(String transactionId) {
        return paymentRepository.findByProviderTransactionId(transactionId).orElseThrow();
    }

    @Given("The booking of driver {string} has a {string} payment of {int} with transaction {string}")
    public void theBookingHasAPayment(String email, String type, int amountCents, String transactionId) {
        Payment payment = new Payment();
        payment.setBooking(bookingOf(email));
        payment.setType(Payment.Type.valueOf(type));
        payment.setAmountCents(amountCents);
        payment.setProviderTransactionId(transactionId);
        paymentRepository.save(payment);
    }

    @When("I retrieve the payment with transaction {string}")
    public void iRetrieveThePayment(String transactionId) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get(paymentWithTransaction(transactionId).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The payment has type {string}, status {string} and amount {int}")
    public void thePaymentHas(String type, String status, int amountCents) throws Throwable {
        stepDefs.result
            .andExpect(jsonPath("$.type", is(type)))
            .andExpect(jsonPath("$.status", is(status)))
            .andExpect(jsonPath("$.amountCents", is(amountCents)));
    }

    @When("I list the payments")
    public void iListThePayments() throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/payments")
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I retrieve the payments of the booking of driver {string}")
    public void iRetrieveThePaymentsOfTheBooking(String email) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                get("/payments/search/findByBooking")
                    .param("booking", bookingOf(email).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @And("The payment list has {int} payments")
    public void thePaymentListHas(int count) throws Throwable {
        stepDefs.result.andExpect(jsonPath("$._embedded.payments", hasSize(count)));
    }

    @When("I try to create a payment for the booking of driver {string}")
    public void iTryToCreateAPayment(String email) throws Throwable {
        String body = "{\"booking\":\"" + bookingOf(email).getUri() + "\","
                + "\"type\":\"CHARGE\",\"amountCents\":100}";
        stepDefs.result = stepDefs.mockMvc.perform(
                post("/payments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
                    .characterEncoding(StandardCharsets.UTF_8)
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }

    @When("I try to delete the payment with transaction {string}")
    public void iTryToDeleteThePayment(String transactionId) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(paymentWithTransaction(transactionId).getUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .with(AuthenticationStepDefs.authenticate()))
            .andDo(print());
    }
}
