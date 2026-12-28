package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.NotificationPreference;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.NotificationPreferenceRepository;
import cat.udl.eps.softarch.demo.repository.NotificationRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Notifications sent to the users and their preferences (#157). Sending stores a Notification
 * per channel, which the recipient sees in /notifications; nothing is emailed or pushed.
 * <p>
 * Without a preference of the user for a type and channel, every type is enabled but MARKETING.
 * Mandatory types (Notification.Type#isMandatory) are always sent and cannot be disabled; the
 * NotificationPreferenceEventHandler applies the same rule over REST, through
 * {@link #checkCanBeSet}.
 * <p>
 * Errors follow the other services: IllegalArgumentException for invalid input,
 * IllegalStateException for business rules, EntityNotFoundException for missing users or
 * notifications and AccessDeniedException for callers without access.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final UserRepository userRepository;
    private final ObjectMapper mapper = new ObjectMapper();

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationPreferenceRepository preferenceRepository,
                               UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.preferenceRepository = preferenceRepository;
        this.userRepository = userRepository;
    }

    /**
     * Sends a notification by those of the given channels that the user has enabled for the
     * type, or by all of them if the type is mandatory. For other services and jobs: the
     * caller is not checked, as there may be no authenticated user.
     *
     * @param data optional details of the event, stored as JSON
     * @return the notifications created, one per channel, none if the user disabled them all
     * @throws IllegalArgumentException if the type or the channels are missing
     * @throws EntityNotFoundException  if the user does not exist
     */
    @Transactional
    public List<Notification> send(Long userId, Notification.Type type, Map<String, Object> data,
                                   Collection<Notification.Channel> channels) {
        requireType(type);
        if (channels == null || channels.isEmpty() || channels.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("At least one channel is required");
        }
        User user = getUser(userId);
        List<NotificationPreference> preferences = preferenceRepository.findAllByUser(user);
        return EnumSet.copyOf(channels).stream()
                .filter(channel -> isEnabled(preferences, type, channel))
                .map(channel -> create(user, type, data, channel))
                .toList();
    }

    /**
     * Sends a notification of a mandatory type by every channel, whatever the preferences of
     * the user. The caller is not checked, like in {@link #send}.
     *
     * @throws IllegalArgumentException if the type is missing or is not mandatory
     * @throws EntityNotFoundException  if the user does not exist
     */
    @Transactional
    public List<Notification> sendMandatory(Long userId, Notification.Type type, Map<String, Object> data) {
        requireType(type);
        if (!type.isMandatory()) {
            throw new IllegalArgumentException(type + " notifications are not mandatory");
        }
        return send(userId, type, data, EnumSet.allOf(Notification.Channel.class));
    }

    /**
     * Marks a notification as read, keeping the first date if it already was.
     *
     * @throws AccessDeniedException   if the caller is not the recipient nor an ADMIN
     * @throws EntityNotFoundException if the notification does not exist
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public Notification markAsRead(Long notificationId) {
        Notification notification = notificationRepository.findOneById(notificationId).orElseThrow(() ->
                new EntityNotFoundException("Notification not found with id: " + notificationId));
        checkIsUserOrAdmin(notification.getUser());
        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
        }
        return notificationRepository.save(notification);
    }

    /**
     * The notifications of a user, most recent first.
     *
     * @throws AccessDeniedException   if the caller is not the user nor an ADMIN
     * @throws EntityNotFoundException if the user does not exist
     */
    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public List<Notification> getNotifications(Long userId) {
        User user = getUser(userId);
        checkIsUserOrAdmin(user);
        return notificationRepository.findAllByUserOrderByCreatedAtDescIdDesc(user);
    }

    /**
     * Creates or changes the given preferences of a user, all or none; the others are kept.
     *
     * @return all the preferences stored for the user
     * @throws AccessDeniedException    if the caller is not the user nor an ADMIN
     * @throws IllegalArgumentException if a preference lacks its type, channel or enabled flag
     * @throws IllegalStateException    if a mandatory type would be disabled
     * @throws EntityNotFoundException  if the user does not exist
     */
    @Transactional
    @PreAuthorize("isAuthenticated()")
    public List<NotificationPreference> updatePreferences(Long userId,
                                                          Collection<NotificationPreferenceData> preferences) {
        User user = getUser(userId);
        checkIsUserOrAdmin(user);
        if (preferences == null) {
            throw new IllegalArgumentException("The preferences are required");
        }
        for (NotificationPreferenceData data : preferences) {
            if (data == null || data.type() == null || data.channel() == null || data.enabled() == null) {
                throw new IllegalArgumentException("A preference needs a type, a channel and whether it is enabled");
            }
            checkCanBeSet(data.type(), data.enabled());
        }

        List<NotificationPreference> stored = new ArrayList<>(preferenceRepository.findAllByUser(user));
        for (NotificationPreferenceData data : preferences) {
            NotificationPreference preference = find(stored, data.type(), data.channel());
            if (preference == null) {
                preference = new NotificationPreference();
                preference.setUser(user);
                preference.setType(data.type());
                preference.setChannel(data.channel());
                stored.add(preference);
            }
            preference.setEnabled(data.enabled());
        }
        preferenceRepository.saveAll(stored);
        return stored;
    }

    /**
     * Mandatory notifications cannot be disabled.
     *
     * @throws IllegalStateException if the type is mandatory and enabled is false
     */
    public void checkCanBeSet(Notification.Type type, Boolean enabled) {
        if (type != null && type.isMandatory() && Boolean.FALSE.equals(enabled)) {
            throw new IllegalStateException(type + " notifications are mandatory and cannot be disabled");
        }
    }

    private static boolean isEnabled(List<NotificationPreference> preferences, Notification.Type type,
                                     Notification.Channel channel) {
        if (type.isMandatory()) {
            return true;
        }
        NotificationPreference preference = find(preferences, type, channel);
        return preference == null ? type != Notification.Type.MARKETING : preference.getEnabled();
    }

    private static NotificationPreference find(List<NotificationPreference> preferences, Notification.Type type,
                                               Notification.Channel channel) {
        return preferences.stream()
                .filter(preference -> preference.getType() == type && preference.getChannel() == channel)
                .findFirst().orElse(null);
    }

    private Notification create(User user, Notification.Type type, Map<String, Object> data,
                                Notification.Channel channel) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setTitle(titleOf(type));
        notification.setBody(bodyOf(type));
        notification.setData(data == null ? null : mapper.writeValueAsString(data));
        notification.setChannel(channel);
        return notificationRepository.save(notification);
    }

    private static String titleOf(Notification.Type type) {
        return switch (type) {
            case BOOKING_CONFIRMED -> "Booking confirmed";
            case REMINDER_24H -> "Your booking starts soon";
            case RETURN_NOTICE -> "Time to return the vehicle";
            case DEPOSIT_RELEASED -> "Deposit released";
            case DEPOSIT_RETAINED -> "Deposit retained";
            case INCIDENT_RESOLVED -> "Incident resolved";
            case BOOKING_CANCELLED -> "Booking cancelled";
            case DRIVER_APPROVED -> "Driver profile approved";
            case DRIVER_REJECTED -> "Driver profile rejected";
            case COMPANY_APPROVED -> "Company approved";
            case VEHICLE_REJECTED -> "Vehicle rejected";
            case INCIDENT_REPORTED -> "Incident reported";
            case BOOKING_RECEIVED -> "New booking received";
            case MARKETING -> "News from PickCar";
        };
    }

    private static String bodyOf(Notification.Type type) {
        return switch (type) {
            case BOOKING_CONFIRMED -> "Your booking has been confirmed.";
            case REMINDER_24H -> "Your booking starts in less than 24 hours.";
            case RETURN_NOTICE -> "The return time of your booking is approaching.";
            case DEPOSIT_RELEASED -> "The deposit of your booking has been released.";
            case DEPOSIT_RETAINED -> "The deposit of your booking is retained until its incidents are resolved.";
            case INCIDENT_RESOLVED -> "An incident of a booking has been resolved.";
            case BOOKING_CANCELLED -> "A booking has been cancelled.";
            case DRIVER_APPROVED -> "Your driver profile has been approved.";
            case DRIVER_REJECTED -> "Your driver profile has been rejected.";
            case COMPANY_APPROVED -> "Your company has been approved.";
            case VEHICLE_REJECTED -> "One of your vehicles has been rejected.";
            case INCIDENT_REPORTED -> "An incident has been reported on a booking.";
            case BOOKING_RECEIVED -> "One of your vehicles has been booked.";
            case MARKETING -> "Discover the latest offers from PickCar.";
        };
    }

    private static void requireType(Notification.Type type) {
        if (type == null) {
            throw new IllegalArgumentException("A notification type is required");
        }
    }

    private User getUser(Long userId) {
        return userRepository.findOneById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id: " + userId));
    }

    private static void checkIsUserOrAdmin(User user) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        if (!isAdmin && !user.getEmail().equals(authentication.getName())) {
            throw new AccessDeniedException("Only the user or an ADMIN can access these notifications");
        }
    }
}
