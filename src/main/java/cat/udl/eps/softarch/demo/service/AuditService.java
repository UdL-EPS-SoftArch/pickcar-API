package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AuditLog;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AuditLogRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records audit entries for admin actions, status changes and security events.
 * Each entry is written in its own transaction so it survives a rollback of the
 * business transaction that triggered it (e.g. a denied or failed operation).
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    public static final String SECURITY_ENTITY_TYPE = "Security";
    private static final int MAX_DETAILS = 1000;

    private final Logger logger = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog log(String action, String entityType, Long entityId, String details) {
        AuditLog entry = new AuditLog();
        entry.setAdmin(currentUser());
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setDetails(truncate(details));
        logger.info("Audit: {} {}#{} by {}", action, entityType, entityId, currentUsername());
        return auditLogRepository.save(entry);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog logAdminAction(String action, String entityType, Long entityId, String details) {
        return log(action, entityType, entityId, details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog logStatusChange(String entityType, Long entityId, Object oldStatus, Object newStatus) {
        return log("STATUS_CHANGE", entityType, entityId, "status: " + oldStatus + " -> " + newStatus);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog logSecurityEvent(String action, String entityType, Long entityId, String details) {
        return log(action, entityType != null ? entityType : SECURITY_ENTITY_TYPE, entityId,
                "user: " + currentUsername() + (details != null ? "; " + details : ""));
    }

    /** True when the current request is authenticated with the ADMIN role. */
    public static boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof User user && user.getId() != null) {
            return userRepository.findById(user.getId()).orElse(null);
        }
        if (principal instanceof UserDetails details) {
            return userRepository.findByEmail(details.getUsername()).orElse(null);
        }
        return null;
    }

    private static String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : "anonymous";
    }

    private static String truncate(String details) {
        return details != null && details.length() > MAX_DETAILS ? details.substring(0, MAX_DETAILS) : details;
    }
}
