package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.model.Notification;
import com.fleetops.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Notification>>> getNotifications(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        List<Notification> list = notificationService.getAll(requirePrincipalEmail(userDetails));
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        long count = notificationService.getUnreadCount(requirePrincipalEmail(userDetails));
        return ResponseEntity.ok(ApiResponse.ok(Map.of("count", count)));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<Notification>> markRead(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Notification updated = notificationService.markRead(id, requirePrincipalEmail(userDetails));
        return ResponseEntity.ok(ApiResponse.ok("Notification marked as read", updated));
    }

    @PatchMapping({"/mark-all-read", "/read-all"})
    public ResponseEntity<ApiResponse<Void>> markAllRead(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        notificationService.markAllRead(requirePrincipalEmail(userDetails));
        return ResponseEntity.ok(ApiResponse.ok("All notifications marked as read", null));
    }

    private String requirePrincipalEmail(UserDetails userDetails) {
        if (userDetails == null || userDetails.getUsername() == null || userDetails.getUsername().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required.");
        }
        return userDetails.getUsername();
    }
}
