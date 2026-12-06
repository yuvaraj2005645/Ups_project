package com.fleetops.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "notifications")
public class Notification {
    @Id
    private String id;
    @Enumerated(EnumType.STRING)
    private NotificationType type; // NEW_SHIPMENT, DRIVER_ASSIGNED, VEHICLE_ASSIGNED, SHIPMENT_DELAYED, DELIVERY_COMPLETED, VEHICLE_MAINTENANCE, LICENSE_EXPIRY
    private String title;
    @Column(columnDefinition = "TEXT")
    private String message;
    @Column(name="related_id")
    private String relatedId;
    @Column(name="user_id")
    private String userId; // null means broadcast to all
    private boolean read;
    @Column(name="created_at")
    private LocalDateTime createdAt;
}
