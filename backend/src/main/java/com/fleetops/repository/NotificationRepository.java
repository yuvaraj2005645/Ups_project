package com.fleetops.repository;
import com.fleetops.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, String> {
    List<Notification> findByUserIdIsNullOrUserId(String userId);
}
