package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.NotificationPreference;
import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * A preference belongs to the user who creates it. The user is read-only over JSON, so it
 * cannot change later, and other users' preferences are hidden by the repository.
 */
@Component
@RepositoryEventHandler
public class NotificationPreferenceEventHandler {

    @HandleBeforeCreate
    public void handleNotificationPreferencePreCreate(NotificationPreference preference) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User user) {
            preference.setUser(user);
        }
    }
}
