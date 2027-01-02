package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Company;
import cat.udl.eps.softarch.demo.domain.CompanyRole;
import cat.udl.eps.softarch.demo.domain.CompanyRole.Permission;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Company role checks (#171), shared by the services and event handlers of the company's
 * resources. ADMINs have no company role: callers let them through on their own.
 */
@Service
@RequiredArgsConstructor
public class CompanyAccessService {

    private final UserRepository userRepository;

    /**
     * Whether the role of the authenticated user in the company allows the permission.
     *
     * @param company the persisted company, not a stub with only its id
     */
    public boolean isAllowed(Company company, Permission permission) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && roleIn(company, authentication.getName()).filter(role -> role.allows(permission)).isPresent();
    }

    private Optional<CompanyRole> roleIn(Company company, String email) {
        if (company == null || email == null) {
            return Optional.empty();
        }
        if (company.getOwner() != null && email.equals(company.getOwner().getEmail())) {
            return Optional.of(CompanyRole.OWNER);
        }
        return userRepository.findCompanyRole(email, company.getId());
    }
}
