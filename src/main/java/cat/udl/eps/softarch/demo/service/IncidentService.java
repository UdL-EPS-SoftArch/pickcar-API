package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.audit.Audited;
import cat.udl.eps.softarch.demo.domain.Booking;
import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.domain.Incident;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.IncidentRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Incidents of a booking (#144, #145): reported by the booking's driver or by the company
 * owning the booked vehicle, then taken for review (OPEN to UNDER_REVIEW) and resolved
 * (UNDER_REVIEW to RESOLVED) by an ADMIN, who decides the deduction from the deposit.
 * <p>
 * Validation rules (#145): incidents can only be reported on ACTIVE or COMPLETED bookings;
 * only the company of the vehicle or an ADMIN can set the estimated cost, which must be
 * positive, so a driver reports without one. A driver can only report on their own bookings
 * and a company on the bookings of its vehicles; an ADMIN on any. The IncidentEventHandler
 * applies the same rules to incidents reported or edited over REST, through
 * {@link #checkReportable} and {@link #checkCanSetEstimatedCost}.
 * <p>
 * When the company (or an ADMIN on its behalf) reports an incident, the driver of the booking
 * is emailed with its type, description and estimated cost (#148). Reports and resolutions are
 * also notified to the driver and the company (EventNotificationService, #158).
 * <p>
 * The deposit of the booking is kept while any of its incidents is OPEN or UNDER_REVIEW (#146).
 * Resolving an incident records the ADMIN's decision, which is audited and emailed to the
 * driver and the company; the deductions of a booking must fit in its held deposit. Once the
 * booking is COMPLETED and all its incidents are RESOLVED, the deductions are captured from
 * the deposit and the rest is released (PaymentService#settleReturn), either here or at check-out.
 * <p>
 * Errors follow the other services: IllegalArgumentException for invalid input,
 * IllegalStateException for business rules, EntityNotFoundException for missing bookings or
 * incidents and AccessDeniedException for callers without access.
 */
@Service
public class IncidentService {

    private static final int MAX_TEXT = 2000;
    private static final Set<Booking.Status> REPORTABLE = EnumSet.of(Booking.Status.ACTIVE, Booking.Status.COMPLETED);

    private final IncidentRepository incidentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final PaymentService paymentService;
    private final IncidentResolutionEmailService emailService;
    private final IncidentReportEmailService reportEmailService;
    private final EventNotificationService eventNotificationService;
    private final CompanyAccessService companyAccessService;
    private final ObjectMapper mapper = new ObjectMapper();

    public IncidentService(IncidentRepository incidentRepository, BookingRepository bookingRepository,
                           UserRepository userRepository, PaymentService paymentService,
                           IncidentResolutionEmailService emailService,
                           IncidentReportEmailService reportEmailService,
                           EventNotificationService eventNotificationService,
                           CompanyAccessService companyAccessService) {
        this.incidentRepository = incidentRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.paymentService = paymentService;
        this.emailService = emailService;
        this.reportEmailService = reportEmailService;
        this.eventNotificationService = eventNotificationService;
        this.companyAccessService = companyAccessService;
    }

    /**
     * Reports an incident as the driver of the booking, without an estimated cost.
     *
     * @param photos optional storage paths of photos of the incident
     * @throws AccessDeniedException    if the caller is not the booking's driver nor an ADMIN
     * @throws IllegalArgumentException if the type, the description or a photo is not valid
     * @throws IllegalStateException    if the booking is not ACTIVE or COMPLETED
     * @throws EntityNotFoundException  if the booking does not exist
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Incident reportIncidentDriver(Long bookingId, Incident.Type type, String description, List<String> photos) {
        Booking booking = getBooking(bookingId);
        if (!isAdmin() && !isDriver(booking)) {
            throw new AccessDeniedException("Only the driver of the booking can report this incident");
        }
        return report(booking, type, description, photos, null);
    }

    /**
     * Reports an incident as the company owning the booked vehicle, and emails the driver of
     * the booking about it (#148).
     *
     * @param photos             optional storage paths of photos of the incident
     * @param estimatedCostCents optional estimated cost of the damage, in cents, positive
     * @throws AccessDeniedException    if the caller is not the owner, a fleet manager or an agent of the
     *                                  vehicle's company, nor ADMIN
     * @throws IllegalArgumentException if the type, the description, a photo or the estimated cost is not valid
     * @throws IllegalStateException    if the booking is not ACTIVE or COMPLETED
     * @throws EntityNotFoundException  if the booking does not exist
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Incident reportIncidentCompany(Long bookingId, Incident.Type type, String description, List<String> photos,
                                          Integer estimatedCostCents) {
        Booking booking = getBooking(bookingId);
        checkCanSetEstimatedCost(booking);
        if (estimatedCostCents != null && estimatedCostCents <= 0) {
            throw new IllegalArgumentException("The estimated cost must be positive");
        }
        Incident incident = report(booking, type, description, photos, estimatedCostCents);
        User driver = booking.getDriver();
        if (driver != null && driver.getEmail() != null) {
            reportEmailService.sendReportEmail(driver.getEmail(), booking.getId(), booking.getVehicle().getPlate(),
                    incident.getType().name(), incident.getDescription(), incident.getEstimatedCostCents());
        }
        return incident;
    }

    /**
     * Moves an OPEN incident to UNDER_REVIEW.
     *
     * @param adminId id of the ADMIN taking the incident, who must be the caller
     * @throws AccessDeniedException   if the caller is not an ADMIN or is not the given admin
     * @throws IllegalStateException   if the incident is not OPEN
     * @throws EntityNotFoundException if the incident does not exist
     */
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public Incident takeForReview(Long incidentId, Long adminId) {
        checkActingAdmin(adminId);
        Incident incident = getIncident(incidentId);
        if (incident.getStatus() != Incident.Status.OPEN) {
            throw new IllegalStateException("Only OPEN incidents can be taken for review");
        }
        incident.setStatus(Incident.Status.UNDER_REVIEW);
        return incidentRepository.save(incident);
    }

    /**
     * Resolves an incident UNDER_REVIEW, recording the deduction from the deposit and the
     * resolution (#147). If the booking is COMPLETED and this was its last unresolved
     * incident, its deposit is settled: the deductions are captured and the rest released
     * (#146). The resolution is audited and emailed to the driver and the company.
     *
     * @param deductionCents amount to deduct from the deposit, in cents, 0 for none
     * @param resolution     explanation of the decision, required, at most 2000 characters
     * @param adminId        id of the ADMIN resolving the incident, who must be the caller
     * @throws AccessDeniedException    if the caller is not an ADMIN or is not the given admin
     * @throws IllegalArgumentException if the deduction or the resolution is not valid
     * @throws IllegalStateException    if the incident is not UNDER_REVIEW, or the deduction needs a deposit
     *                                  that is not held or exceeds what is held
     * @throws EntityNotFoundException  if the incident does not exist
     */
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    @Audited(action = "RESOLVE_INCIDENT", entityType = "Incident")
    public Incident resolveIncident(Long incidentId, Integer deductionCents, String resolution, Long adminId) {
        User admin = checkActingAdmin(adminId);
        Incident incident = getIncident(incidentId);
        if (incident.getStatus() != Incident.Status.UNDER_REVIEW) {
            throw new IllegalStateException("Only incidents UNDER_REVIEW can be resolved");
        }
        if (deductionCents == null) {
            throw new IllegalArgumentException("A deduction is required, 0 for none");
        }
        if (deductionCents < 0) {
            throw new IllegalArgumentException("The deduction cannot be negative");
        }
        String text = requiredText(resolution, "A resolution is required", "The resolution");
        Booking booking = incident.getBooking();
        paymentService.checkDeduction(booking, deductionCents);

        incident.setDeductionAmountCents(deductionCents);
        incident.setResolution(text);
        incident.setResolvedBy(admin);
        incident.setResolvedAt(Instant.now());
        incident.setStatus(Incident.Status.RESOLVED);
        Incident resolved = incidentRepository.save(incident);

        if (booking.getStatus() == Booking.Status.COMPLETED) {
            paymentService.settleReturn(booking);
        }
        notifyResolution(resolved);
        eventNotificationService.incidentResolved(resolved);
        return resolved;
    }

    /** Emails the resolution to the driver of the booking and to the owner of the vehicle's company. */
    private void notifyResolution(Incident incident) {
        Booking booking = incident.getBooking();
        Company company = booking.getVehicle().getCompany();
        List<User> parties = new ArrayList<>();
        parties.add(booking.getDriver());
        if (company != null) {
            parties.add(company.getOwner());
        }
        parties.stream()
                .filter(user -> user != null && user.getEmail() != null)
                .map(User::getEmail)
                .distinct()
                .forEach(email -> emailService.sendResolutionEmail(email, booking.getId(), incident.getId(),
                        booking.getVehicle().getPlate(), incident.getType().name(), incident.getResolution(),
                        incident.getDeductionAmountCents()));
    }

    /**
     * Incidents can only be reported on ACTIVE or COMPLETED bookings (#145).
     *
     * @throws IllegalStateException if the booking is in any other status
     */
    public void checkReportable(Booking booking) {
        if (!REPORTABLE.contains(booking.getStatus())) {
            throw new IllegalStateException("Incidents can only be reported on ACTIVE or COMPLETED bookings");
        }
    }

    /**
     * Only the owner, a fleet manager or an agent of the company of the booked vehicle (#171),
     * or an ADMIN, can set the estimated cost of an incident of the booking (#145).
     *
     * @throws AccessDeniedException if the caller is anyone else, the driver included
     */
    public void checkCanSetEstimatedCost(Booking booking) {
        if (!isAdmin()
                && !companyAccessService.isAllowed(booking.getVehicle().getCompany(), Permission.REPORT_INCIDENTS)) {
            throw new AccessDeniedException("Only the company of the vehicle or an ADMIN can set the estimated cost");
        }
    }

    private Incident report(Booking booking, Incident.Type type, String description, List<String> photos,
                            Integer estimatedCostCents) {
        if (type == null) {
            throw new IllegalArgumentException("An incident type is required");
        }
        String text = requiredText(description, "A description is required", "The description");
        String storedPhotos = photosJson(photos);
        checkReportable(booking);

        Incident incident = new Incident();
        incident.setBooking(booking);
        incident.setReporter(userRepository.findByEmail(currentUsername())
                .orElseThrow(() -> new AccessDeniedException("Unknown reporter")));
        incident.setType(type);
        incident.setDescription(text);
        incident.setPhotos(storedPhotos);
        incident.setEstimatedCostCents(estimatedCostCents);
        incident.setStatus(Incident.Status.OPEN);
        Incident reported = incidentRepository.save(incident);
        eventNotificationService.incidentReported(reported);
        return reported;
    }

    private static String requiredText(String text, String missingMessage, String name) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(missingMessage);
        }
        String trimmed = text.trim();
        if (trimmed.length() > MAX_TEXT) {
            throw new IllegalArgumentException(name + " must be at most " + MAX_TEXT + " characters");
        }
        return trimmed;
    }

    /** Stored as a JSON array of storage paths, like Vehicle#photos; null when there are none. */
    private String photosJson(List<String> photos) {
        if (photos == null || photos.isEmpty()) {
            return null;
        }
        if (photos.stream().anyMatch(photo -> photo == null || photo.isBlank())) {
            throw new IllegalArgumentException("Every photo needs a storage path");
        }
        return mapper.writeValueAsString(photos.stream().map(String::trim).toList());
    }

    private Booking getBooking(Long bookingId) {
        return bookingRepository.findOneById(bookingId)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + bookingId));
    }

    private Incident getIncident(Long incidentId) {
        return incidentRepository.findOneById(incidentId)
                .orElseThrow(() -> new EntityNotFoundException("Incident not found with id: " + incidentId));
    }

    /** The admin id given must be the caller's: an ADMIN cannot act on behalf of someone else. */
    private User checkActingAdmin(Long adminId) {
        User caller = userRepository.findByEmail(currentUsername())
                .orElseThrow(() -> new AccessDeniedException("Unknown ADMIN"));
        if (adminId == null || !adminId.equals(caller.getId())) {
            throw new AccessDeniedException("An ADMIN can only act on their own behalf");
        }
        return caller;
    }

    private static boolean isDriver(Booking booking) {
        return booking.getDriver() != null && booking.getDriver().getEmail().equals(currentUsername());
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
