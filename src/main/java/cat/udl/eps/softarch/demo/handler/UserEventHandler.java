package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.EmailToken;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.EmailTokenRepository;
import cat.udl.eps.softarch.demo.service.VerificationEmailService;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.rest.core.annotation.HandleAfterCreate;
import org.springframework.data.rest.core.annotation.HandleAfterDelete;
import org.springframework.data.rest.core.annotation.HandleAfterLinkSave;
import org.springframework.data.rest.core.annotation.HandleAfterSave;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.HandleBeforeDelete;
import org.springframework.data.rest.core.annotation.HandleBeforeLinkSave;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.rest.core.RepositoryConstraintViolationException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.Errors;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.time.temporal.ChronoUnit;

@Component
@RepositoryEventHandler
public class UserEventHandler {

    public static final String CURRENT_PASSWORD_HEADER = "X-Current-Password";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    final Logger logger = LoggerFactory.getLogger(User.class);

    final UserRepository userRepository;
    final EmailTokenRepository emailTokenRepository;

    final Validator validator;

    final VerificationEmailService verificationEmailService;

    public UserEventHandler(UserRepository userRepository, EmailTokenRepository emailTokenRepository, Validator validator,
                            VerificationEmailService verificationEmailService) {
        this.verificationEmailService = verificationEmailService;
        this.validator = validator;
        this.userRepository = userRepository;
        this.emailTokenRepository = emailTokenRepository;
    }

    @HandleBeforeCreate
    @Transactional
    public void handleUserPreCreate(User user) {
        logger.info("Before creating user");
        // Validate the plaintext password before it is replaced by its hash
        validatePlaintext(user);
        // Hash before persisting so plaintext never reaches the database
        user.encodePassword();
        // Self-registration always creates a driver pending email verification
        user.setRole(User.Role.DRIVER);
        user.setStatus(User.Status.PENDING_EMAIL);
        user.setEmailVerifiedAt(null);
        user.setCompany(null);
        user.setCompanyRole(null);

        // Generate verification token
        String token = generateVerificationToken();
        user.setVerificationToken(token);
    }

    @HandleAfterCreate
    @Transactional
    public void handleUserPostCreate(User user) {
        logger.info("After creating user {}", user.getId());

        // Create verification token linked to the now-persisted user
        ZonedDateTime expiresAt = ZonedDateTime.now().plus(24, ChronoUnit.HOURS);
        EmailToken emailToken = new EmailToken();
        emailToken.setToken(user.getVerificationToken());
        emailToken.setHash(sha256Hex(user.getVerificationToken()));
        emailToken.setExpiresAt(expiresAt);
        emailToken.setType(EmailToken.TokenType.EMAIL_VERIFICATION);
        emailToken.setStatus(EmailToken.VerificationStatus.PENDING);
        emailToken.setUser(user);

        emailTokenRepository.save(emailToken);

        verificationEmailService.sendVerificationEmail(user.getEmail(), emailToken.getToken(), 24);
    }

    @HandleBeforeSave
    public void handleUserPreSave(User user) {
        logger.info("Before updating user {}", user.getId());
        // Staff are assigned by CompanyStaffService, never by editing the user
        Long companyId = user.getCompany() == null ? null : user.getCompany().getId();
        if (user.getId() != null
                && (!Objects.equals(userRepository.findCompanyIdById(user.getId()).orElse(null), companyId)
                || userRepository.findCompanyRoleById(user.getId()).orElse(null) != user.getCompanyRole())) {
            throw new AccessDeniedException("The company and company role of a user cannot be changed");
        }
        // Hash only if the password differs from the stored hash (i.e. it has been changed)
        String stored = user.getId() == null ? null : userRepository.findPasswordHashById(user.getId()).orElse(null);
        if (stored == null || !stored.equals(user.getPassword())) {
            requireCurrentPassword(user, stored);
            validatePlaintext(user);
            user.encodePassword();
        }
    }

    @HandleBeforeDelete
    public void handleUserPreDelete(User user) {
        logger.info("Before deleting user {}", user.getId());
    }

    @HandleBeforeLinkSave
    public void handleUserPreLinkSave(User user, Object o) {
        logger.info("Before linking user {}", user.getId());
    }

    @HandleAfterSave
    public void handleUserPostSave(User user) {
        logger.info("After updating user {}", user.getId());
    }

    @HandleAfterDelete
    public void handleUserPostDelete(User user) {
        logger.info("After deleting user {}", user.getId());
    }

    @HandleAfterLinkSave
    public void handleUserPostLinkSave(User user, Object o) {
        logger.info("After linking user {}", user.getId());
    }

    private void requireCurrentPassword(User user, String storedHash) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (admin) {
            return;
        }
        // Spring Data REST ignores transient properties on PATCH, so it is sent as a header
        String current = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            current = attrs.getRequest().getHeader(CURRENT_PASSWORD_HEADER);
        }
        if (storedHash == null || current == null || !User.passwordEncoder.matches(current, storedHash)) {
            throw new AccessDeniedException("Current password is required to change the password");
        }
    }

    private void validatePlaintext(User user) {
        Errors errors = new BeanPropertyBindingResult(user, "user");
        validator.validate(user, errors);
        if (errors.hasErrors()) {
            throw new RepositoryConstraintViolationException(errors);
        }
    }

    private String generateVerificationToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
