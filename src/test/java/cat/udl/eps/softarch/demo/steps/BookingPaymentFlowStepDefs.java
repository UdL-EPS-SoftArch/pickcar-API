package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.service.AvailabilityService;
import io.cucumber.java.en.Then;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Steps for the booking payment flow (#78): the temporary hold of the vehicle while a
 * booking is PENDING_PAYMENT. Starting, paying and expiring bookings reuse the steps of
 * BookingServiceStepDefs and PaymentServiceStepDefs.
 */
public class BookingPaymentFlowStepDefs {

    private final AvailabilityService availabilityService;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;

    public BookingPaymentFlowStepDefs(AvailabilityService availabilityService, BookingRepository bookingRepository,
                                      UserRepository userRepository, VehicleRepository vehicleRepository) {
        this.availabilityService = availabilityService;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    private boolean isAvailableForBookingPeriod(String plate, String email) {
        Long vehicleId = vehicleRepository.findByPlate(plate).orElseThrow().getId();
        Booking booking = bookingOf(email);
        return availabilityService.isAvailable(vehicleId, booking.getPickupTime(), booking.getReturnTime());
    }

    @Then("The booking of driver {string} is held pending payment")
    public void theBookingIsHeldPendingPayment(String email) {
        Booking booking = bookingOf(email);
        assertEquals(Booking.Status.PENDING_PAYMENT, booking.getStatus());
        assertNotNull(booking.getHoldExpiresAt(), "The booking has no payment hold");
        assertTrue(booking.getHoldExpiresAt().isAfter(Instant.now()),
                () -> "The payment hold expired at " + booking.getHoldExpiresAt());
    }

    @Then("The vehicle {string} is not available for the period of the booking of driver {string}")
    public void theVehicleIsNotAvailableForTheBookingPeriod(String plate, String email) {
        assertFalse(isAvailableForBookingPeriod(plate, email), "Expected the vehicle to be held");
    }

    @Then("The vehicle {string} is available for the period of the booking of driver {string}")
    public void theVehicleIsAvailableForTheBookingPeriod(String plate, String email) {
        assertTrue(isAvailableForBookingPeriod(plate, email), "Expected the vehicle to be free");
    }
}
