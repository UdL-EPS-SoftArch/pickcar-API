package cat.udl.eps.softarch.demo.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a service method whose successful execution must be recorded in the audit log
 * by {@link AuditAspect}. Denied invocations are recorded as security events.
 * <p>
 * Use it on service operations that do not go through Spring Data REST; REST
 * repository events are audited by {@code AuditLogEventHandler} instead, so an
 * action is never logged twice.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Audited {

    /** Action name stored in the audit entry, e.g. {@code APPROVE}. */
    String action();

    /** Audited entity type, e.g. {@code DriverProfile}. */
    String entityType();
}
