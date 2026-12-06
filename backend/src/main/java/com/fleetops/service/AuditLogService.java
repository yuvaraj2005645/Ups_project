package com.fleetops.service;

import com.fleetops.model.AuditLog;
import com.fleetops.model.User;
import com.fleetops.repository.AuditLogRepository;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Autowired(required = false)
    private DashboardEventService dashboardEventService;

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
            if (dashboardEventService != null) {
                dashboardEventService.publishAfterCommit(action != null ? action : "OPS_UPDATED", entityId);
            }
        } catch (Exception e) {
            log.error("[AuditLogService] Failed to record audit log: {}", e.getMessage());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependent(String userId, String userName, String userRole, String action, String entityType, String entityId, String details) {
        record(userId, userName, userRole, action, entityType, entityId, details);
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

    @Transactional(readOnly = true)
    public List<AuditLog> getAll(String entityType, String action, String search) {
        String cleanEntity = (entityType != null && !entityType.isBlank() && !entityType.equalsIgnoreCase("ALL")) ? entityType.trim().toLowerCase() : null;
        String cleanAction = (action != null && !action.isBlank() && !action.equalsIgnoreCase("ALL")) ? action.trim().toLowerCase() : null;
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim().toLowerCase() : null;

        if (cleanEntity == null && cleanAction == null && cleanSearch == null) {
            return auditLogRepository.findAllByOrderByCreatedAtDesc();
        }

        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (cleanEntity != null) {
                predicates.add(cb.equal(cb.lower(root.get("entityType")), cleanEntity));
            }
            if (cleanAction != null) {
                predicates.add(cb.equal(cb.lower(root.get("action")), cleanAction));
            }
            if (cleanSearch != null) {
                String pattern = "%" + cleanSearch + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("details"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("userName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("entityId"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return auditLogRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
