package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.PaymentService;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;

import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PaymentServiceStepDefs {

    private final PaymentService paymentService;
    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    private Payment previous;
    private Payment current;
    private Exception error;

    public PaymentServiceStepDefs(PaymentService paymentService, PaymentRepository paymentRepository,
                                  BookingRepository bookingRepository, UserRepository userRepository) {
        this.paymentService = paymentService;
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private Payment paymentOf(String email, Payment.Type type) {
        return paymentRepository.findAllByBooking(bookingOf(email)).stream()
                .filter(p -> p.getType() == type)
                .findFirst().orElseThrow();
    }

    /** Runs a payment operation, keeping the previous result to compare duplicate submissions. */
    private void run(Supplier<Payment> action) {
        error = null;
        try {
            Payment result = action.get();
            previous = current;
            current = result;
        } catch (Exception e) {
            error = e;
        }
    }

    @Given("The booking of driver {string} has a succeeded {string} payment of {int}")
    public void theBookingHasASucceededPayment(String email, String type, int amountCents) {
        Payment payment = new Payment();
        payment.setBooking(bookingOf(email));
        payment.setType(Payment.Type.valueOf(type));
        payment.setStatus(Payment.Status.SUCCEEDED);
        payment.setAmountCents(amountCents);
        payment.setProviderTransactionId("pi_seed_" + UUID.randomUUID());
        paymentRepository.save(payment);
    }

    @When("I pay {int} for the booking of driver {string} with payment method {string} and idempotency key {string}")
    public void iPayForTheBooking(int amountCents, String email, String paymentMethodId, String idempotencyKey) {
        Long bookingId = bookingOf(email).getId();
        run(() -> paymentService.processPayment(bookingId, amountCents, paymentMethodId, idempotencyKey));
    }

    @When("I authorize a deposit of {int} for the booking of driver {string} with payment method {string}")
    public void iAuthorizeADeposit(int amountCents, String email, String paymentMethodId) {
        Long bookingId = bookingOf(email).getId();
        run(() -> paymentService.authorizeDeposit(bookingId, amountCents, paymentMethodId));
    }

    @When("I capture the deposit hold of the booking of driver {string}")
    public void iCaptureTheDepositHold(String email) {
        Long bookingId = bookingOf(email).getId();
        run(() -> paymentService.captureDepositHold(bookingId));
    }

    @When("I release the deposit hold of the booking of driver {string}")
    public void iReleaseTheDepositHold(String email) {
        Long bookingId = bookingOf(email).getId();
        run(() -> paymentService.releaseDepositHold(bookingId));
    }

    @When("I refund {int} of the charge of the booking of driver {string}")
    public void iRefundOfTheCharge(int amountCents, String email) {
        iRefundOfThePayment(amountCents, "CHARGE", email);
    }

    @When("I refund {int} of the {string} payment of the booking of driver {string}")
    public void iRefundOfThePayment(int amountCents, String type, String email) {
        Long paymentId = paymentOf(email, Payment.Type.valueOf(type)).getId();
        run(() -> paymentService.refund(amountCents, paymentId));
    }

    @Then("The payment operation succeeds")
    public void thePaymentOperationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error);
    }

    @Then("The payment operation fails with {string}")
    public void thePaymentOperationFailsWith(String message) {
        assertNotNull(error, "Expected the payment operation to fail");
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @Then("The payment operation is denied")
    public void thePaymentOperationIsDenied() {
        assertInstanceOf(AccessDeniedException.class, error);
    }

    @Then("The payment operation requires authentication")
    public void thePaymentOperationRequiresAuthentication() {
        assertInstanceOf(AuthenticationCredentialsNotFoundException.class, error);
    }

    @And("The resulting payment has type {string}, status {string} and amount {int}")
    public void theResultingPaymentHas(String type, String status, int amountCents) {
        assertNull(error, () -> "Unexpected error: " + error);
        Payment stored = paymentRepository.findByProviderTransactionId(current.getProviderTransactionId())
                .orElseThrow();
        assertEquals(Payment.Type.valueOf(type), stored.getType());
        assertEquals(Payment.Status.valueOf(status), stored.getStatus());
        assertEquals(amountCents, stored.getAmountCents());
    }

    @And("Both submissions returned the same payment")
    public void bothSubmissionsReturnedTheSamePayment() {
        assertNotNull(previous, "Expected two successful submissions");
        assertEquals(previous.getId(), current.getId());
    }

    @And("The booking of driver {string} has {int} {string} payments with status {string}")
    public void theBookingHasPayments(String email, int count, String type, String status) {
        long found = paymentRepository.findAllByBooking(bookingOf(email)).stream()
                .filter(p -> p.getType() == Payment.Type.valueOf(type))
                .filter(p -> p.getStatus() == Payment.Status.valueOf(status))
                .count();
        assertEquals(count, found);
    }
}
