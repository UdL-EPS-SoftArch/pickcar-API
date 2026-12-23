package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Notification;

/** Whether a user wants a type of notification by a channel, for {@link NotificationService#updatePreferences}. */
public record NotificationPreferenceData(Notification.Type type, Notification.Channel channel, Boolean enabled) {
}
