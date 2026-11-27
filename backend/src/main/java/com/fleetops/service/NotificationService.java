package com.fleetops.service;

import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.Notification;
import com.fleetops.model.NotificationType;
import com.fleetops.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService {

    private final NotificationRepository repository;

    public List<Notification> getAll(String userId) {
        return repository.findAll().stream()
                .filter(n -> n.getUserId() == null || n.getUserId().equalsIgnoreCase(userId))
                .sorted(Comparator.comparing(Notification::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public Notification markRead(String notificationId) {
        Notification notification = repository.findAll().stream()
                .filter(n -> n.getId().equals(notificationId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + notificationId));
        notification.setRead(true);
        return notification;
    }

    public void markAllRead(String userId) {
        repository.findAll().stream()
                .filter(n -> n.getUserId() == null || n.getUserId().equalsIgnoreCase(userId))
                .forEach(n -> n.setRead(true));
    }

    public Notification addNotification(NotificationType type, String title, String message, String relatedId, String userId) {
        Notification notification = Notification.builder()
                .id("NT-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .type(type)
                .title(title)
                .message(message)
                .relatedId(relatedId)
                .userId(userId)
                .read(false)
                .createdAt(LocalDateTime.now())
                .build();
        return repository.save(notification);
    }
}
