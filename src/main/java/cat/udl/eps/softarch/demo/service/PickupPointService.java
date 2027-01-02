package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.domain.PickupPoint;
import cat.udl.eps.softarch.demo.repository.BookingRepository;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.PickupPointRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;

/**
 * Pickup point management for rental companies (#132): add pickup points to a company and
 * deactivate them.
 * <p>
 * Rules:
 * <ul>
 *   <li>Only the owner or a fleet manager of the company, or an ADMIN, can manage its pickup
 *       points.</li>
 *   <li>Pickup point data must satisfy the {@link PickupPoint} bean validation constraints;
 *       new pickup points start active.</li>
 *   <li>A pickup point cannot be deactivated while it has future bookings: PENDING_PAYMENT,
 *       CONFIRMED or ACTIVE bookings at that point whose return time has not passed yet.</li>
 * </ul>
 * The future bookings rule is also applied to {@code PATCH /pickupPoints/{id}} by
 * {@link cat.udl.eps.softarch.demo.handler.PickupPointEventHandler}.
 * <p>
 * Errors follow the other services: AccessDeniedException when the caller cannot manage
 * the pickup points, EntityNotFoundException for missing items, IllegalArgumentException
 * for missing input, IllegalStateException for business rules and
 * ConstraintViolationException for invalid pickup point data.
 */
@Service
@RequiredArgsConstructor
public class PickupPointService {

    private final PickupPointRepository pickupPointRepository;
    private final CompanyRepository companyRepository;
    private final BookingRepository bookingRepository;
    private final Validator validator;
    private final CompanyAccessService companyAccessService;

    /**
     * Adds an active pickup point to the company.
     *
     * @return the persisted pickup point
     */
    @Transactional
    public PickupPoint addPickupPoint(Long companyId, PickupPointData data) {
        Company company = (companyId == null ? null : companyRepository.findOneById(companyId).orElse(null));
        if (company == null) {
            throw new EntityNotFoundException("Company not found with id: " + companyId);
        }
        requireManager(company);
        if (data == null) {
            throw new IllegalArgumentException("Pickup point data is required");
        }

        PickupPoint pickupPoint = new PickupPoint();
        pickupPoint.setName(data.getName());
        pickupPoint.setAddress(data.getAddress());
        pickupPoint.setLatitude(data.getLatitude());
        pickupPoint.setLongitude(data.getLongitude());
        pickupPoint.setCompany(company);
        pickupPoint.setActive(true);

        validate(pickupPoint);
        return pickupPointRepository.save(pickupPoint);
    }

    /**
     * Deactivates an active pickup point that has no future bookings.
     *
     * @return the deactivated pickup point
     */
    @Transactional
    public PickupPoint deactivatePickupPoint(Long pickupPointId) {
        PickupPoint pickupPoint = (pickupPointId == null ? null
                : pickupPointRepository.findOneById(pickupPointId).orElse(null));
        if (pickupPoint == null) {
            throw new EntityNotFoundException("Pickup point not found with id: " + pickupPointId);
        }
        requireManager(pickupPoint.getCompany());
        if (!Boolean.TRUE.equals(pickupPoint.getActive())) {
            throw new IllegalStateException("The pickup point is already inactive");
        }
        requireNoFutureBookings(pickupPoint.getId());

        pickupPoint.setActive(false);
        return pickupPointRepository.save(pickupPoint);
    }

    /** @throws IllegalStateException if the pickup point has future bookings */
    @Transactional(readOnly = true)
    public void requireNoFutureBookings(Long pickupPointId) {
        if (bookingRepository.existsFutureAtPickupPoint(pickupPointId, Instant.now())) {
            throw new IllegalStateException("A pickup point with future bookings cannot be deactivated");
        }
    }

    private void requireManager(Company company) {
        if (currentUsername() == null) {
            throw new AccessDeniedException("Authentication is required to manage pickup points");
        }
        if (!isAdmin() && !companyAccessService.isAllowed(company, Permission.MANAGE_FLEET)) {
            throw new AccessDeniedException(
                    "Only the owner or a fleet manager of the company, or an ADMIN, can manage its pickup points");
        }
    }

    private void validate(PickupPoint pickupPoint) {
        Set<ConstraintViolation<PickupPoint>> violations = validator.validate(pickupPoint);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }

    private static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getPrincipal() instanceof String) {
            return null;
        }
        return authentication.getName();
    }

    private static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return currentUsername() != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
