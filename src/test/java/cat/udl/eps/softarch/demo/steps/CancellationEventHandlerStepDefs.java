package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Payment;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.PaymentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Cancellation settlement (#90): refund payments and deposit release after a cancellation.
 * Cancellations reuse the REST step of BookingLifecycleStepDefs and the service steps of
 * CancellationServiceStepDefs; payments are seeded and counted with PaymentServiceStepDefs.
 */
public class CancellationEventHandlerStepDefs {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    public CancellationEventHandlerStepDefs(PaymentRepository paymentRepository,
                                            BookingRepository bookingRepository,
                                            UserRepository userRepository) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    @And("The booking of driver {string} was refunded {int} cents")
    public void theBookingWasRefunded(String email, int refundedCents) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        int refunded = bookingRepository.findAllByDriver(driver).stream()
                .flatMap(booking -> paymentRepository.findAllByBookingAndTypeAndStatus(
                        booking, Payment.Type.REFUND, Payment.Status.SUCCEEDED).stream())
                .mapToInt(Payment::getAmountCents)
                .sum();
        assertEquals(refundedCents, refunded);
    }
}
