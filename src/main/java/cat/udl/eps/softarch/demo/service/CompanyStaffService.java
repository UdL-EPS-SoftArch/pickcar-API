package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.CompanyRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Staff of a rental company (#171): its owner or an ADMIN assigns users to it with a
 * {@link CompanyRole} and removes them. A user belongs to one company at most, and its
 * owner is not part of the staff.
 * <p>
 * Errors follow the other services: AccessDeniedException when the caller cannot manage the
 * staff, EntityNotFoundException for missing items, IllegalArgumentException for invalid
 * input and IllegalStateException for business rules.
 */
@Service
@RequiredArgsConstructor
public class CompanyStaffService {

    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final CompanyAccessService companyAccessService;

    /** Makes the user COMPANY_STAFF of the company, or changes their role if they already are. */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public User assignStaff(Long companyId, Long userId, CompanyRole companyRole) {
        Company company = getManageableCompany(companyId);
        if (companyRole == null) {
            throw new IllegalArgumentException("A company role is required");
        }
        if (companyRole == CompanyRole.OWNER) {
            throw new IllegalArgumentException("The OWNER role belongs to the company owner");
        }
        User user = getUser(userId);
        if (user.getRole() == User.Role.ADMIN) {
            throw new IllegalStateException("An ADMIN cannot be part of the staff");
        }
        if (company.getOwner() != null && Objects.equals(company.getOwner().getId(), user.getId())) {
            throw new IllegalStateException("The company owner cannot be part of its staff");
        }
        if (user.getCompany() != null && !isStaffOf(user, company)) {
            throw new IllegalStateException("The user already belongs to another company");
        }

        user.setRole(User.Role.COMPANY_STAFF);
        user.setCompany(company);
        user.setCompanyRole(companyRole);
        return userRepository.save(user);
    }

    /** Removes the user from the staff of the company; they become a DRIVER again. */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public User removeStaff(Long companyId, Long userId) {
        Company company = getManageableCompany(companyId);
        User user = getUser(userId);
        if (!isStaffOf(user, company)) {
            throw new IllegalStateException("The user is not part of the staff of the company");
        }

        user.setRole(User.Role.DRIVER);
        user.setCompany(null);
        user.setCompanyRole(null);
        return userRepository.save(user);
    }

    private static boolean isStaffOf(User user, Company company) {
        return user.getCompany() != null && Objects.equals(user.getCompany().getId(), company.getId());
    }

    private Company getManageableCompany(Long companyId) {
        Company company = (companyId == null ? null : companyRepository.findOneById(companyId).orElse(null));
        if (company == null) {
            throw new EntityNotFoundException("Company not found with id: " + companyId);
        }
        if (!isAdmin() && !companyAccessService.isAllowed(company, CompanyRole.Permission.MANAGE_COMPANY)) {
            throw new AccessDeniedException("Only the company owner or an ADMIN can manage its staff");
        }
        return company;
    }

    private User getUser(Long userId) {
        User user = (userId == null ? null : userRepository.findOneById(userId).orElse(null));
        if (user == null) {
            throw new EntityNotFoundException("User not found with id: " + userId);
        }
        return user;
    }

    private static boolean isAdmin() {
        return SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
