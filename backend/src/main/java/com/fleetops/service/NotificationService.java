package com.fleetops.service;

import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.Notification;
import com.fleetops.model.NotificationReadReceipt;
import com.fleetops.model.NotificationType;
import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserNotificationPreference;
import com.fleetops.repository.NotificationReadReceiptRepository;
import com.fleetops.repository.NotificationRepository;
import com.fleetops.repository.UserNotificationPreferenceRepository;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService {

    private final NotificationRepository repository;

    @Autowired(required = false)
    private UserRepository userRepository;

    @Autowired(required = false)
    private NotificationReadReceiptRepository readReceiptRepository;

    @Autowired(required = false)
    private UserNotificationPreferenceRepository preferenceRepository;

    @Transactional(readOnly = true)
    public List<Notification> getAll(String userEmailOrId) {
        if (userEmailOrId == null || userEmailOrId.isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required to view notifications.");
        }

        User user = resolveUser(userEmailOrId);
        String resolvedUserId = user != null ? user.getId() : userEmailOrId;
        String resolvedEmail = user != null ? user.getEmail() : userEmailOrId;
        boolean isDriver = user != null && user.getRole() == Role.DRIVER;

        Set<String> readBroadcastIds = resolveReadReceiptIds(resolvedUserId);
        UserNotificationPreference userPref = resolvePreferences(resolvedUserId);

        return repository.findVisibleToUser(resolvedUserId, resolvedEmail).stream()
                .filter(n -> matchesRecipient(n, resolvedUserId, resolvedEmail, isDriver))
                .filter(n -> isNotificationAllowedByPreference(n.getType(), userPref))
                .sorted(Comparator.comparing(Notification::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(n -> copyWithUserReadState(n, n.getUserId() == null ? readBroadcastIds.contains(n.getId()) : n.isRead()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(String userEmailOrId) {
        return getAll(userEmailOrId).stream().filter(n -> !n.isRead()).count();
    }

    public Notification markRead(String notificationId) {
        return markRead(notificationId, null);
    }

    public Notification markRead(String notificationId, String userEmailOrId) {
        if (userEmailOrId == null || userEmailOrId.isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required to update notifications.");
        }

        Notification notification = repository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + notificationId));

        User user = resolveUser(userEmailOrId);
        String resolvedUserId = user != null ? user.getId() : userEmailOrId;
        boolean isAdmin = user != null && user.getRole() != null && user.getRole().isAdminLevel();
        boolean isDriver = user != null && user.getRole() == Role.DRIVER;

        if (notification.getUserId() == null) {
            if (isDriver) {
                throw new AccessDeniedException("Drivers are not authorized to access broadcast operational alerts.");
            }
            recordBroadcastReadReceipt(notification.getId(), resolvedUserId);
            return copyWithUserReadState(notification, true);
        }

        boolean owns = (user != null && (user.getId().equalsIgnoreCase(notification.getUserId())
                || user.getEmail().equalsIgnoreCase(notification.getUserId())))
                || userEmailOrId.equalsIgnoreCase(notification.getUserId());
        if (!isAdmin && !owns) {
            throw new AccessDeniedException("You are not authorized to modify this notification.");
        }

        notification.setRead(true);
        return repository.save(notification);
    }

    public void markAllRead(String userEmailOrId) {
        if (userEmailOrId == null || userEmailOrId.isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required to update notifications.");
        }

        User user = resolveUser(userEmailOrId);
        String resolvedUserId = user != null ? user.getId() : userEmailOrId;
        String resolvedEmail = user != null ? user.getEmail() : userEmailOrId;
        boolean isDriver = user != null && user.getRole() == Role.DRIVER;
        Set<String> alreadyReadBroadcastIds = resolveReadReceiptIds(resolvedUserId);

        List<Notification> matching = repository.findVisibleToUser(resolvedUserId, resolvedEmail).stream()
                .filter(n -> matchesRecipient(n, resolvedUserId, resolvedEmail, isDriver))
                .toList();

        List<NotificationReadReceipt> receiptsToSave = new ArrayList<>();
        List<Notification> notificationsToSave = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (Notification n : matching) {
            if (n.getUserId() == null) {
                if (readReceiptRepository != null && !alreadyReadBroadcastIds.contains(n.getId())) {
                    receiptsToSave.add(NotificationReadReceipt.builder()
                            .id("NR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                            .notificationId(n.getId())
                            .userId(resolvedUserId)
                            .readAt(now)
                            .build());
                }
            } else if (!n.isRead()) {
                n.setRead(true);
                notificationsToSave.add(n);
            }
        }
        if (readReceiptRepository != null && !receiptsToSave.isEmpty()) {
            readReceiptRepository.saveAll(receiptsToSave);
        }
        if (!notificationsToSave.isEmpty()) {
            repository.saveAll(notificationsToSave);
        }
    }

    public Notification addNotification(NotificationType type, String title, String message, String relatedId, String userId) {
        String normalizedUserId = null;
        if (userId != null && !userId.isBlank()) {
            User targetUser = resolveUser(userId);
            if (targetUser != null) {
                normalizedUserId = targetUser.getId();
                if (!isNotificationAllowedByPreference(type, resolvePreferences(normalizedUserId))) {
                    return null;
                }
            } else if (userRepository != null) {
                // Prevent FK / VARCHAR(20) constraint failures when userId is an unlinked email address
                return null;
            } else {
                normalizedUserId = userId;
            }
        }
        final String recipientUserId = normalizedUserId;
        LocalDateTime dedupeCutoff = LocalDateTime.now().minusSeconds(10);
        Notification existing = repository.findByCreatedAtAfter(dedupeCutoff).stream()
                .filter(n -> n.getType() == type
                        && ((relatedId == null && n.getRelatedId() == null)
                            || (relatedId != null && relatedId.equalsIgnoreCase(n.getRelatedId())))
                        && ((recipientUserId == null && n.getUserId() == null)
                            || (recipientUserId != null && recipientUserId.equalsIgnoreCase(n.getUserId())))
                        && title != null && title.equals(n.getTitle())
                        && n.getCreatedAt() != null && n.getCreatedAt().isAfter(dedupeCutoff))
                .findFirst()
                .orElse(null);
        if (existing != null) {
            return existing;
        }

        Notification notification = Notification.builder()
                .id("NT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .type(type)
                .title(title)
                .message(message)
                .relatedId(relatedId)
                .userId(recipientUserId)
                .read(false)
                .createdAt(LocalDateTime.now())
                .build();
        return repository.save(notification);
    }

    private Set<String> resolveReadReceiptIds(String userId) {
        if (readReceiptRepository == null || userId == null || userId.isBlank()) {
            return Collections.emptySet();
        }
        return readReceiptRepository.findByUserId(userId).stream()
                .map(NotificationReadReceipt::getNotificationId)
                .collect(Collectors.toSet());
    }

    private void recordBroadcastReadReceipt(String notificationId, String userId) {
        if (readReceiptRepository == null || userId == null || userId.isBlank()) {
            return;
        }
        if (!readReceiptRepository.existsByNotificationIdAndUserId(notificationId, userId)) {
            readReceiptRepository.save(NotificationReadReceipt.builder()
                    .id("NR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                    .notificationId(notificationId)
                    .userId(userId)
                    .readAt(LocalDateTime.now())
                    .build());
        }
    }

    private Notification copyWithUserReadState(Notification n, boolean readState) {
        return Notification.builder()
                .id(n.getId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .relatedId(n.getRelatedId())
                .userId(n.getUserId())
                .read(readState)
                .createdAt(n.getCreatedAt())
                .build();
    }

    private User resolveUser(String emailOrId) {
        if (userRepository == null || emailOrId == null || emailOrId.isBlank()) return null;
        return userRepository.findByEmailIgnoreCase(emailOrId.trim())
                .or(() -> userRepository.findById(emailOrId.trim()))
                .orElse(null);
    }

    private boolean matchesRecipient(Notification n, String resolvedUserId, String resolvedEmail, boolean isDriver) {
        if (n.getUserId() == null) {
            return !isDriver;
        }
        return (resolvedUserId != null && n.getUserId().equalsIgnoreCase(resolvedUserId))
                || (resolvedEmail != null && n.getUserId().equalsIgnoreCase(resolvedEmail));
    }

    private UserNotificationPreference resolvePreferences(String userId) {
        if (preferenceRepository == null || userId == null || userId.isBlank()) {
            return null;
        }
        return preferenceRepository.findById(userId).orElse(null);
    }

    private boolean isNotificationAllowedByPreference(NotificationType type, UserNotificationPreference pref) {
        if (pref == null || type == null) {
            return true;
        }
        return switch (type) {
            case NEW_USER_REGISTERED, USER_APPROVAL_REQUIRED, USER_APPROVED, USER_REJECTED, DRIVER_ACCOUNT_STATUS ->
                    pref.isAccountActivityNotifications();
            case VEHICLE_MAINTENANCE, LICENSE_EXPIRY, DRIVER_VERIFICATION, INSPECTION_FAILED ->
                    pref.isSystemNotifications();
            case NEW_SHIPMENT, DRIVER_ASSIGNED, VEHICLE_ASSIGNED, ROUTE_ASSIGNED, ROUTE_UPDATED,
                    SHIPMENT_DELAYED, SHIPMENT_STATUS_UPDATED, DELIVERY_COMPLETED, DELIVERY_EXCEPTION,
                    DEADLINE_REMINDER, BREAKDOWN_REPORT ->
                    pref.isOperationalNotifications();
        };
    }
}
