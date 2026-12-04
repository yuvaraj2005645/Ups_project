package com.fleetops.repository;

import com.fleetops.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, String> {

    List<Notification> findByUserIdIsNullOrUserId(String userId);

    @Query("SELECT n FROM Notification n WHERE n.userId IS NULL OR LOWER(n.userId) = LOWER(:userId) OR LOWER(n.userId) = LOWER(:email) ORDER BY n.createdAt DESC")
    List<Notification> findVisibleToUser(@Param("userId") String userId, @Param("email") String email);

    List<Notification> findByCreatedAtAfter(LocalDateTime cutoff);
}
