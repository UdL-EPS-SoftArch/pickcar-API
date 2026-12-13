package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.domain.Vehicle;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.service.BookingService;
import cat.udl.eps.softarch.demo.service.CompanyCancellationService;
import cat.udl.eps.softarch.demo.service.RefundCalculator;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Cancellation services (#86): refund by policy, driver and company cancellations.
 * Cancellations go through BookingServiceStepDefs#run, so their outcome is checked with its
 * "The booking operation ..." steps.
 */
public class CancellationServiceStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final BookingService bookingService;
    private final CompanyCancellationService companyCancellationService;
    private final RefundCalculator refundCalculator;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

    private int calculatedRefund;

    public CancellationServiceStepDefs(BookingServiceStepDefs bookingServiceStepDefs, BookingService bookingService,
                                       CompanyCancellationService companyCancellationService,
                                       RefundCalculator refundCalculator, BookingRepository bookingRepository,
                                       UserRepository userRepository) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.bookingService = bookingService;
        this.companyCancellationService = companyCancellationService;
        this.refundCalculator = refundCalculator;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    @When("I calculate the refund of a {string} booking of {int} cents cancelled {int} hours before pickup")
    public void iCalculateTheRefund(String policy, int totalPaidCents, int hoursUntilPickup) {
        calculatedRefund = refundCalculator.calculateRefund(
                Vehicle.CancellationPolicy.valueOf(policy), totalPaidCents, hoursUntilPickup);
    }

    @Then("The calculated refund is {int} cents")
    public void theCalculatedRefundIs(int refundCents) {
        assertEquals(refundCents, calculatedRefund);
    }

    @Given("The booking of driver {string} is confirmed with a total of {int} cents and pickup in {int} hours")
    public void theBookingIsConfirmed(String email, int totalCents, int hours) {
        Booking booking = bookingOf(email);
        // A few extra minutes so the whole hours left are exactly {hours} when cancelling
        Instant pickup = Instant.now().plus(hours, ChronoUnit.HOURS).plus(5, ChronoUnit.MINUTES);
        booking.setPickupTime(pickup);
        booking.setReturnTime(pickup.plus(2, ChronoUnit.DAYS));
        booking.setTotalAmountCents(totalCents);
        booking.setStatus(Booking.Status.CONFIRMED);
        booking.setConfirmedAt(Instant.now());
        bookingRepository.save(booking);
    }

    @Given("The booking of driver {string} has cancellation policy {string}")
    public void theBookingHasCancellationPolicy(String email, String policy) {
        Booking booking = bookingOf(email);
        booking.setCancellationPolicy(Vehicle.CancellationPolicy.valueOf(policy));
        bookingRepository.save(booking);
    }

    @When("I cancel the booking of driver {string} with reason {string}")
    public void iCancelTheBookingWithReason(String email, String reason) {
        Long id = bookingOf(email).getId();
        String currentUser = SecurityContextHolder.getContext().getAuthentication().getName();
        User cancelledBy = userRepository.findByEmail(currentUser).orElse(null);
        bookingServiceStepDefs.run(() -> bookingService.cancelBooking(id, cancelledBy, reason));
    }

    @When("The company cancels the booking of driver {string} with reason {string}")
    public void theCompanyCancelsTheBooking(String email, String reason) {
        Long id = bookingOf(email).getId();
        bookingServiceStepDefs.run(() -> companyCancellationService.cancelByCompany(id, reason));
    }

    @And("The booking of driver {string} was cancelled by {string} with a refund of {int} cents")
    public void theBookingWasCancelledBy(String email, String cancelledBy, int refundCents) {
        Booking booking = bookingOf(email);
        assertEquals(Booking.Status.CANCELLED, booking.getStatus());
        assertNotNull(booking.getCancelledAt());
        assertNotNull(booking.getCancelledBy());
        assertEquals(cancelledBy, booking.getCancelledBy().getEmail());
        assertEquals(refundCents, booking.getRefundAmountCents());
    }

    @And("The booking of driver {string} has cancellation reason {string}")
    public void theBookingHasCancellationReason(String email, String reason) {
        assertEquals(reason, bookingOf(email).getCancellationReason());
    }
}
