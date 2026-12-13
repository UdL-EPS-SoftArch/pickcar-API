package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.AuditLog;
import cat.udl.eps.softarch.demo.domain.UriEntity;
import cat.udl.eps.softarch.demo.service.AuditService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.hibernate.Hibernate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.data.rest.core.annotation.HandleAfterCreate;
import org.springframework.data.rest.core.annotation.HandleAfterDelete;
import org.springframework.data.rest.core.annotation.HandleAfterSave;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Auto-creates audit entries for admin actions performed through Spring Data REST
 * (create, update, status change and delete of any exported entity).
 * <p>
 * Service-level operations that bypass REST are audited by {@code AuditAspect}
 * through the {@code @Audited} annotation, so the two mechanisms never overlap.
 */
@Component
@RepositoryEventHandler
public class AuditLogEventHandler {

    /** Status properties whose changes are recorded as STATUS_CHANGE. */
    private static final List<String> STATUS_PROPERTIES = List.of("status", "verificationStatus");

    /** Persisted status captured before save, per entity, for the current request thread. */
    private static final ThreadLocal<Map<String, Object>> PREVIOUS_STATUS =
            ThreadLocal.withInitial(HashMap::new);

    private final AuditService auditService;

    @PersistenceContext
    private EntityManager entityManager;

    public AuditLogEventHandler(AuditService auditService) {
        this.auditService = auditService;
    }

    @HandleAfterCreate
    public void handleAfterCreate(Object entity) {
        if (shouldAudit(entity)) {
            auditService.logAdminAction("CREATE", entityType(entity), entityId(entity), null);
        }
    }

    @HandleBeforeSave
    public void handleBeforeSave(Object entity) {
        if (!shouldAudit(entity) || entityId(entity) == null) {
            return;
        }
        String property = statusProperty(entity);
        if (property != null) {
            PREVIOUS_STATUS.get().put(key(entity), persistedValue(entity, property));
        }
    }

    @HandleAfterSave
    public void handleAfterSave(Object entity) {
        if (!shouldAudit(entity)) {
            return;
        }
        String property = statusProperty(entity);
        Map<String, Object> previous = PREVIOUS_STATUS.get();
        boolean captured = previous.containsKey(key(entity));
        Object oldStatus = previous.remove(key(entity));
        if (previous.isEmpty()) {
            PREVIOUS_STATUS.remove();
        }
        Object newStatus = property != null ? new BeanWrapperImpl(entity).getPropertyValue(property) : null;

        if (captured && !Objects.equals(String.valueOf(oldStatus), String.valueOf(newStatus))) {
            auditService.logStatusChange(entityType(entity), entityId(entity), oldStatus, newStatus);
        } else {
            auditService.logAdminAction("UPDATE", entityType(entity), entityId(entity), null);
        }
    }

    @HandleAfterDelete
    public void handleAfterDelete(Object entity) {
        if (shouldAudit(entity)) {
            auditService.logAdminAction("DELETE", entityType(entity), entityId(entity), null);
        }
    }

    private static boolean shouldAudit(Object entity) {
        return entity instanceof UriEntity<?> && !(entity instanceof AuditLog) && AuditService.isAdmin();
    }

    private static String entityType(Object entity) {
        return Hibernate.getClass(entity).getSimpleName();
    }

    private static Long entityId(Object entity) {
        return ((UriEntity<?>) entity).getId() instanceof Long id ? id : null;
    }

    private static String key(Object entity) {
        return entityType(entity) + "#" + entityId(entity);
    }

    private static String statusProperty(Object entity) {
        BeanWrapperImpl wrapper = new BeanWrapperImpl(entity);
        return STATUS_PROPERTIES.stream().filter(wrapper::isReadableProperty).findFirst().orElse(null);
    }

    /** Reads the stored value without flushing the pending changes of the entity being saved. */
    private Object persistedValue(Object entity, String property) {
        Query query = entityManager.createQuery(
                "SELECT e." + property + " FROM " + entityType(entity) + " e WHERE e.id = :id");
        query.setParameter("id", entityId(entity));
        query.setFlushMode(FlushModeType.COMMIT);
        try {
            return query.getSingleResult();
        } catch (NoResultException e) {
            return null;
        }
    }
}
