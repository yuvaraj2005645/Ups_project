package com.fleetops.repository;

import com.fleetops.model.NotificationReadReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationReadReceiptRepository extends JpaRepository<NotificationReadReceipt, String> {
    List<NotificationReadReceipt> findByUserId(String userId);
    boolean existsByNotificationIdAndUserId(String notificationId, String userId);
}
