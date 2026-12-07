package com.fleetops.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_notification_preferences")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserNotificationPreference {

    @Id
    @Column(name = "user_id", length = 36)
    private String userId;

    @Column(name = "email_security_alerts", nullable = false)
    @Builder.Default
    private boolean emailSecurityAlerts = true;

    @Column(name = "account_activity_notifications", nullable = false)
    @Builder.Default
    private boolean accountActivityNotifications = true;

    @Column(name = "system_notifications", nullable = false)
    @Builder.Default
    private boolean systemNotifications = true;

    @Column(name = "operational_notifications", nullable = false)
    @Builder.Default
    private boolean operationalNotifications = true;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
