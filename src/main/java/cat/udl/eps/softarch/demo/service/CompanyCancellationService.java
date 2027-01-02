package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Cancellation of a booking by the rental company: the owner or an agent of the
 * company of the booked vehicle (#171), or an ADMIN, cancels a CONFIRMED booking, giving a reason, and the
 * driver always gets a full refund, whatever the cancellation policy. The refund and the
 * deposit release are settled with PaymentService#settleCancellation, and the cancellation
 * is audited and emailed to the driver with BookingService#recordCancellation.
 * <p>
 * Errors follow the other services: IllegalArgumentException for invalid input,
 * IllegalStateException for business rules, EntityNotFoundException for missing bookings
 * and AccessDeniedException for users who do not manage the vehicle's company.
 */
@Service
public class CompanyCancellationService {

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final BookingService bookingService;
    private final PaymentService paymentService;
    private final CompanyAccessService companyAccessService;

    public CompanyCancellationService(BookingRepository bookingRepository, UserRepository userRepository,
                                      BookingService bookingService, PaymentService paymentService,
                                      CompanyAccessService companyAccessService) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.bookingService = bookingService;
        this.paymentService = paymentService;
        this.companyAccessService = companyAccessService;
    }

    /**
     * @param reason why the company cancels, required, at most 500 characters
     * @throws IllegalArgumentException if the reason is missing or too long
     * @throws IllegalStateException    if the booking is not CONFIRMED
     * @throws AccessDeniedException    if the caller is not the owner or an agent of the vehicle's company, nor ADMIN
     * @throws EntityNotFoundException  if the booking does not exist
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Booking cancelByCompany(Long bookingId, String reason) {
        Booking booking = bookingRepository.findOneById(bookingId)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + bookingId));
        if (!isAdmin()
                && !companyAccessService.isAllowed(booking.getVehicle().getCompany(), Permission.CANCEL_BOOKINGS)) {
            throw new AccessDeniedException("Only the company of the vehicle can cancel this booking");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to cancel a booking as a company");
        }
        if (booking.getStatus() != Booking.Status.CONFIRMED) {
            throw new IllegalStateException("A company can only cancel CONFIRMED bookings");
        }

        User cancelledBy = userRepository.findByEmail(currentUsername()).orElse(null);
        bookingService.applyCancellation(booking, cancelledBy, reason,
                BookingService.paidCents(booking), Instant.now());
        Booking saved = bookingRepository.save(booking);
        paymentService.settleCancellation(saved);
        bookingService.recordCancellation(saved);
        return saved;
    }

    private static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    private static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
