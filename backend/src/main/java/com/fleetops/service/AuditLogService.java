package com.fleetops.service;

import com.fleetops.model.AuditLog;
import com.fleetops.model.User;
import com.fleetops.repository.AuditLogRepository;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Transactional
    public void record(String userId, String userName, String userRole, String action, String entityType, String entityId, String details) {
        try {
            AuditLog entry = AuditLog.builder()
                    .id("AUD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                    .userId(userId)
                    .userName(userName != null ? userName : "System")
                    .userRole(userRole != null ? userRole : "SYSTEM")
                    .action(action)
                    .entityType(entityType)
                    .entityId(entityId)
                    .details(details)
                    .createdAt(LocalDateTime.now())
                    .build();

            auditLogRepository.save(entry);
        } catch (Exception e) {
            log.error("[AuditLogService] Failed to record audit log: {}", e.getMessage());
        }
    }

    @Transactional
    public void recordCurrent(String action, String entityType, String entityId, String details) {
        String userId = null;
        String userName = "System";
        String userRole = "SYSTEM";

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() != null) {
            String email = auth.getName();
            User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
            if (user != null) {
                userId = user.getId();
                userName = user.getName();
                userRole = user.getRole().name();
            } else {
                userName = email;
            }
        }

        record(userId, userName, userRole, action, entityType, entityId, details);
    }

    public List<AuditLog> getAll(String entityType, String action, String search) {
        String cleanEntity = (entityType != null && !entityType.isBlank() && !entityType.equalsIgnoreCase("ALL")) ? entityType.trim() : null;
        String cleanAction = (action != null && !action.isBlank() && !action.equalsIgnoreCase("ALL")) ? action.trim() : null;
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim() : null;

        if (cleanEntity == null && cleanAction == null && cleanSearch == null) {
            return auditLogRepository.findAllByOrderByCreatedAtDesc();
        }
        return auditLogRepository.searchLogs(cleanEntity, cleanAction, cleanSearch);
    }
}
