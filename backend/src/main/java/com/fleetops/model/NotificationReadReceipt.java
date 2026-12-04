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
@Table(
        name = "notification_read_receipts",
        uniqueConstraints = @UniqueConstraint(name = "uq_notification_user_receipt", columnNames = {"notification_id", "user_id"})
)
public class NotificationReadReceipt {
    @Id
    private String id;

    @Column(name = "notification_id", nullable = false, length = 36)
    private String notificationId;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "read_at", nullable = false)
    private LocalDateTime readAt;
}
