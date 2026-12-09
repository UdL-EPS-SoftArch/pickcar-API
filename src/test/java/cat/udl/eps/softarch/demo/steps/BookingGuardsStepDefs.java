package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.service.BookingService;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Booking guards (#80): who can book, vehicle availability, concurrent attempts and invalid dates.
 * Single bookings go through BookingServiceStepDefs, so their outcome is checked with its
 * "The booking operation ..." steps.
 */
public class BookingGuardsStepDefs {

    private final BookingServiceStepDefs bookingServiceStepDefs;
    private final BookingService bookingService;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;

    private final List<String> concurrentDrivers = new ArrayList<>();
    private final List<Exception> concurrentResults = new ArrayList<>();

    public BookingGuardsStepDefs(BookingServiceStepDefs bookingServiceStepDefs, BookingService bookingService,
                                 BookingRepository bookingRepository, UserRepository userRepository,
                                 VehicleRepository vehicleRepository) {
        this.bookingServiceStepDefs = bookingServiceStepDefs;
        this.bookingService = bookingService;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
    }

    private static Instant inDays(int days) {
        return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
    }

    @Given("The user {string} has role {string}")
    public void theUserHasRole(String email, String role) {
        User user = userRepository.findByEmail(email).orElseThrow();
        user.setRole(User.Role.valueOf(role));
        userRepository.save(user);
    }

    // Availability

    @When("I start a booking of vehicle {string} for driver {string} right after the booking of driver {string} for {int} days")
    public void iStartABookingRightAfter(String plate, String email, String otherEmail, int forDays) {
        User other = userRepository.findByEmail(otherEmail).orElseThrow();
        Instant pickup = bookingRepository.findAllByDriver(other).stream().findFirst().orElseThrow().getReturnTime();
        bookingServiceStepDefs.startBookingBetween(plate, email, pickup, pickup.plus(forDays, ChronoUnit.DAYS), List.of());
    }

    // Invalid dates

    @When("I start a booking of vehicle {string} for driver {string} starting {int} days ago for {int} days")
    public void iStartABookingInThePast(String plate, String email, int daysAgo, int forDays) {
        Instant pickup = inDays(-daysAgo);
        bookingServiceStepDefs.startBookingBetween(plate, email, pickup, pickup.plus(forDays, ChronoUnit.DAYS), List.of());
    }

    @When("I start a booking of vehicle {string} for driver {string} starting in {int} days and returning {int} days before the pickup")
    public void iStartABookingReturningBeforePickup(String plate, String email, int startInDays, int daysBefore) {
        Instant pickup = inDays(startInDays);
        bookingServiceStepDefs.startBookingBetween(plate, email, pickup, pickup.minus(daysBefore, ChronoUnit.DAYS), List.of());
    }

    @When("I start a booking of vehicle {string} for driver {string} without dates")
    public void iStartABookingWithoutDates(String plate, String email) {
        bookingServiceStepDefs.startBookingBetween(plate, email, null, null, List.of());
    }

    // Concurrency

    @When("Drivers {string} and {string} start a booking of vehicle {string} at the same time starting in {int} days for {int} days")
    public void driversStartABookingAtTheSameTime(String firstEmail, String secondEmail, String plate,
                                                  int startInDays, int forDays) throws Exception {
        Long vehicleId = vehicleRepository.findByPlate(plate).orElseThrow().getId();
        Instant pickup = inDays(startInDays);
        Instant returnTime = pickup.plus(forDays, ChronoUnit.DAYS);
        concurrentDrivers.clear();
        concurrentDrivers.addAll(List.of(firstEmail, secondEmail));

        CyclicBarrier startTogether = new CyclicBarrier(concurrentDrivers.size());
        ExecutorService pool = Executors.newFixedThreadPool(concurrentDrivers.size());
        try {
            List<Future<Exception>> attempts = new ArrayList<>();
            for (String email : concurrentDrivers) {
                Long driverId = userRepository.findByEmail(email).orElseThrow().getId();
                attempts.add(pool.submit(() -> {
                    // The security context is per thread: each driver acts as themselves
                    bookingServiceStepDefs.iActAsTheUser(email);
                    try {
                        startTogether.await(10, TimeUnit.SECONDS);
                        bookingService.startBooking(driverId, vehicleId, pickup, returnTime, List.of());
                        return null;
                    } catch (Exception e) {
                        return e;
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }
            concurrentResults.clear();
            for (Future<Exception> attempt : attempts) {
                concurrentResults.add(attempt.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Then("Only one of the concurrent bookings succeeds and the other fails with {string}")
    public void onlyOneConcurrentBookingSucceeds(String message) {
        List<Exception> failures = concurrentResults.stream().filter(e -> e != null).toList();
        assertEquals(1, concurrentResults.size() - failures.size(), () -> "Failures: " + failures);
        assertEquals(1, failures.size(), "Expected exactly one concurrent booking to fail");
        assertTrue(String.valueOf(failures.getFirst().getMessage()).contains(message),
                failures.getFirst().toString());
    }

    @Then("Only {int} booking of vehicle {string} is stored for the concurrent drivers")
    public void onlyBookingsAreStored(int count, String plate) {
        long stored = concurrentDrivers.stream()
                .map(email -> userRepository.findByEmail(email).orElseThrow())
                .flatMap(driver -> bookingRepository.findAllByDriver(driver).stream())
                .map(Booking::getVehicle)
                .filter(vehicle -> plate.equals(vehicle.getPlate()))
                .count();
        assertEquals(count, stored);
    }
}
