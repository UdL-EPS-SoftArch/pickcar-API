package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Over REST only an ADMIN can create notifications or change their content: the recipient can
 * just mark them as read (readAt).
 */
@Component
@RepositoryEventHandler
public class NotificationEventHandler {

    @PersistenceContext
    private EntityManager entityManager;

    @HandleBeforeCreate
    public void handleNotificationPreCreate(Notification notification) {
        if (!isAdmin()) {
            throw new AccessDeniedException("Only an ADMIN can create notifications");
        }
    }

    @HandleBeforeSave
    public void handleNotificationPreSave(Notification notification) {
        if (!isAdmin() && !Arrays.equals(persistedContent(notification.getId()), contentOf(notification))) {
            throw new AccessDeniedException("Only the read date of a notification can be changed");
        }
    }

    private static Object[] contentOf(Notification notification) {
        User user = notification.getUser();
        return new Object[] {user == null ? null : user.getId(), notification.getType(),
                notification.getTitle(), notification.getBody(), notification.getData(),
                notification.getChannel()};
    }

    private Object[] persistedContent(Long id) {
        return entityManager.createQuery(
                "SELECT n.user.id, n.type, n.title, n.body, n.data, n.channel "
                + "FROM Notification n WHERE n.id = :id", Object[].class)
                .setParameter("id", id)
                // Do not flush the dirty entity we are about to validate.
                .setFlushMode(FlushModeType.COMMIT)
                .getSingleResult();
    }

    private static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
