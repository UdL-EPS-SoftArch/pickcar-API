package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.NotificationPreference;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.service.NotificationService;
import org.springframework.data.rest.core.annotation.HandleBeforeCreate;
import org.springframework.data.rest.core.annotation.HandleBeforeSave;
import org.springframework.data.rest.core.annotation.RepositoryEventHandler;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * A preference belongs to the user who creates it. The user is read-only over JSON, so it
 * cannot change later, and other users' preferences are hidden by the repository. Mandatory
 * notifications cannot be disabled (409), as in NotificationService#updatePreferences.
 */
@Component
@RepositoryEventHandler
public class NotificationPreferenceEventHandler {

    private final NotificationService notificationService;

    public NotificationPreferenceEventHandler(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @HandleBeforeCreate
    public void handleNotificationPreferencePreCreate(NotificationPreference preference) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User user) {
            preference.setUser(user);
        }
        checkCanBeSet(preference);
    }

    @HandleBeforeSave
    public void handleNotificationPreferencePreSave(NotificationPreference preference) {
        checkCanBeSet(preference);
    }

    private void checkCanBeSet(NotificationPreference preference) {
        try {
            notificationService.checkCanBeSet(preference.getType(), preference.getEnabled());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }
}
