package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.BookingExtra;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingExtraRepository;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import cat.udl.eps.softarch.demo.repository.VehicleRepository;
import cat.udl.eps.softarch.demo.service.BookingExpiryJob;
import cat.udl.eps.softarch.demo.service.BookingService;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BookingServiceStepDefs {

    private final BookingService bookingService;
    private final BookingExpiryJob bookingExpiryJob;
    private final BookingRepository bookingRepository;
    private final BookingExtraRepository bookingExtraRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;

    private Booking started;
    private Exception error;

    public BookingServiceStepDefs(BookingService bookingService, BookingExpiryJob bookingExpiryJob,
                                  BookingRepository bookingRepository,
                                  BookingExtraRepository bookingExtraRepository,
                                  UserRepository userRepository, VehicleRepository vehicleRepository) {
        this.bookingService = bookingService;
        this.bookingExpiryJob = bookingExpiryJob;
        this.bookingRepository = bookingRepository;
        this.bookingExtraRepository = bookingExtraRepository;
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
    }

    private Booking bookingOf(String email) {
        User driver = userRepository.findByEmail(email).orElseThrow();
        return bookingRepository.findAllByDriver(driver).stream().findFirst().orElseThrow();
    }

    /** Also used by CancellationServiceStepDefs, whose outcome is checked with this class's Then steps. */
    void run(Runnable action) {
        error = null;
        try {
            action.run();
        } catch (Exception e) {
            error = e;
        }
    }

    private void startBooking(String plate, String email, int startInDays, Duration length, List<BookingExtra> extras) {
        Instant pickup = Instant.now().plus(startInDays, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        startBookingBetween(plate, email, pickup, pickup.plus(length), extras);
    }

    /** Also used by BookingGuardsStepDefs, whose outcome is checked with this class's Then steps. */
    void startBookingBetween(String plate, String email, Instant pickup, Instant returnTime,
                             List<BookingExtra> extras) {
        Long vehicleId = vehicleRepository.findByPlate(plate).orElseThrow().getId();
        Long driverId = userRepository.findByEmail(email).orElseThrow().getId();
        run(() -> started = bookingService.startBooking(driverId, vehicleId, pickup, returnTime, extras));
    }

    private static Duration daysAndHours(int days, int hours) {
        return Duration.ofDays(days).plusHours(hours);
    }

    @Given("I act as the user {string}")
    public void iActAsTheUser(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        // UserDetails principal (not the domain User), as AuthenticationStepDefs does
        var principal = org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail())
                .password("password")
                .authorities(user.getAuthorities())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @When("I start a booking of vehicle {string} for driver {string} starting in {int} days for {int} days")
    public void iStartABooking(String plate, String email, int startInDays, int forDays) {
        startBooking(plate, email, startInDays, daysAndHours(forDays, 0), List.of());
    }

    @When("I start a booking of vehicle {string} for driver {string} starting in {int} days for {int} days with extras:")
    public void iStartABookingWithExtras(String plate, String email, int startInDays, int forDays, DataTable table) {
        startBooking(plate, email, startInDays, daysAndHours(forDays, 0), toExtras(table));
    }

    @When("I start a booking of vehicle {string} for driver {string} starting in {int} days for {int} days and {int} hours")
    public void iStartABookingForDaysAndHours(String plate, String email, int startInDays, int forDays, int forHours) {
        startBooking(plate, email, startInDays, daysAndHours(forDays, forHours), List.of());
    }

    @When("I start a booking of vehicle {string} for driver {string} starting in {int} days for {int} days and {int} hours with extras:")
    public void iStartABookingForDaysAndHoursWithExtras(String plate, String email, int startInDays, int forDays,
                                                        int forHours, DataTable table) {
        startBooking(plate, email, startInDays, daysAndHours(forDays, forHours), toExtras(table));
    }

    private static List<BookingExtra> toExtras(DataTable table) {
        return table.asMaps().stream().map(BookingServiceStepDefs::toExtra).toList();
    }

    private static BookingExtra toExtra(Map<String, String> row) {
        BookingExtra extra = new BookingExtra();
        extra.setName(row.get("name"));
        extra.setPriceCents(Integer.valueOf(row.get("priceCents")));
        extra.setQuantity(Integer.valueOf(row.get("quantity")));
        return extra;
    }

    @When("I confirm the booking of driver {string} with payment method {string}")
    public void iConfirmTheBooking(String email, String paymentMethodId) {
        Long id = bookingOf(email).getId();
        run(() -> bookingService.confirmBooking(id, paymentMethodId));
    }

    @When("I cancel the booking of driver {string}")
    public void iCancelTheBooking(String email) {
        Long id = bookingOf(email).getId();
        run(() -> bookingService.cancelBooking(id));
    }

    @Given("The hold of the booking of driver {string} expired {int} minutes ago")
    public void theHoldExpiredMinutesAgo(String email, int minutes) {
        setHold(email, Instant.now().minus(minutes, ChronoUnit.MINUTES));
    }

    @Given("The hold of the booking of driver {string} expires in {int} minutes")
    public void theHoldExpiresInMinutes(String email, int minutes) {
        setHold(email, Instant.now().plus(minutes, ChronoUnit.MINUTES));
    }

    private void setHold(String email, Instant holdExpiresAt) {
        Booking booking = bookingOf(email);
        booking.setHoldExpiresAt(holdExpiresAt);
        bookingRepository.save(booking);
    }

    @When("The booking expiry job runs")
    public void theBookingExpiryJobRuns() {
        run(bookingExpiryJob::expirePendingBookings);
        assertNull(error, () -> "Unexpected error: " + error);
    }

    @Then("The booking operation succeeds")
    public void theBookingOperationSucceeds() {
        assertNull(error, () -> "Unexpected error: " + error);
    }

    @Then("The booking operation fails with {string}")
    public void theBookingOperationFailsWith(String message) {
        assertNotNull(error, "Expected the booking operation to fail");
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @Then("The booking operation is denied")
    public void theBookingOperationIsDenied() {
        assertInstanceOf(AccessDeniedException.class, error);
    }

    @Then("The booking operation requires authentication")
    public void theBookingOperationRequiresAuthentication() {
        assertInstanceOf(AuthenticationCredentialsNotFoundException.class, error);
    }

    @And("The started booking has status {string} and a hold of about {int} minutes")
    public void theStartedBookingHasStatusAndHold(String status, int minutes) {
        Booking booking = bookingRepository.findOneById(started.getId()).orElseThrow();
        assertEquals(Booking.Status.valueOf(status), booking.getStatus());
        long secondsLeft = Duration.between(Instant.now(), booking.getHoldExpiresAt()).getSeconds();
        assertTrue(Math.abs(secondsLeft - minutes * 60L) < 60,
                "Hold expires in " + secondsLeft + "s, expected about " + minutes + " minutes");
    }

    @And("The started booking has daily price {int}, extras {int}, taxes {int} and total {int} with deposit {int}")
    public void theStartedBookingHasPrice(int daily, int extras, int taxes, int total, int deposit) {
        Booking booking = bookingRepository.findOneById(started.getId()).orElseThrow();
        assertEquals(daily, booking.getPriceSnapshot().getDailyPriceCents());
        assertEquals(extras, booking.getPriceSnapshot().getExtrasCents());
        assertEquals(taxes, booking.getPriceSnapshot().getTaxesCents());
        assertEquals(total, booking.getTotalAmountCents());
        assertEquals(deposit, booking.getDepositAmountCents());
    }

    @And("The started booking has {int} extras")
    public void theStartedBookingHasExtras(int count) {
        Booking booking = bookingRepository.findOneById(started.getId()).orElseThrow();
        assertEquals(count, bookingExtraRepository.findAllByBooking(booking).size());
    }

    @And("The booking of driver {string} is {string} with payment reference {string}")
    public void theBookingIsWithPaymentReference(String email, String status, String reference) {
        Booking booking = bookingOf(email);
        assertEquals(Booking.Status.valueOf(status), booking.getStatus());
        assertEquals(reference, booking.getPaymentIntentId());
        assertNotNull(booking.getConfirmedAt());
    }

    @And("The booking of driver {string} has stored status {string}")
    public void theBookingHasStoredStatus(String email, String status) {
        assertEquals(Booking.Status.valueOf(status), bookingOf(email).getStatus());
    }
}
