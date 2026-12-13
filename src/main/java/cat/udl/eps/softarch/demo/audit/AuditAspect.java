package cat.udl.eps.softarch.demo.audit;

import cat.udl.eps.softarch.demo.domain.UriEntity;
import cat.udl.eps.softarch.demo.service.AuditService;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Automatically audits service methods annotated with {@link Audited}.
 * <p>
 * It has the highest precedence so it wraps the transactional and method-security
 * advice: successful actions are logged only after their transaction has committed,
 * and access-denied attempts are logged as security events.
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1) // just after ExposeInvocationInterceptor
public class AuditAspect {

    private final AuditService auditService;

    public AuditAspect(AuditService auditService) {
        this.auditService = auditService;
    }

    @AfterReturning(pointcut = "@annotation(audited)", returning = "result")
    public void auditSuccess(JoinPoint joinPoint, Audited audited, Object result) {
        auditService.logAdminAction(audited.action(), audited.entityType(),
                entityId(joinPoint, result), "method: " + joinPoint.getSignature().toShortString());
    }

    @AfterThrowing(pointcut = "@annotation(audited)", throwing = "ex")
    public void auditDenied(JoinPoint joinPoint, Audited audited, AccessDeniedException ex) {
        auditService.logSecurityEvent("ACCESS_DENIED", audited.entityType(),
                entityId(joinPoint, null), "attempted " + audited.action());
    }

    private static Long entityId(JoinPoint joinPoint, Object result) {
        if (result instanceof UriEntity<?> entity && entity.getId() instanceof Long id) {
            return id;
        }
        for (Object arg : joinPoint.getArgs()) {
            if (arg instanceof Long id) {
                return id;
            }
        }
        return null;
    }
}
