package com.fleetops.repository;

import com.fleetops.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, String> {

    List<AuditLog> findAllByOrderByCreatedAtDesc();

    @Query("SELECT a FROM AuditLog a WHERE " +
           "(:entityType IS NULL OR LOWER(a.entityType) = LOWER(:entityType)) AND " +
           "(:action IS NULL OR LOWER(a.action) = LOWER(:action)) AND " +
           "(:search IS NULL OR LOWER(a.details) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(a.userName) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(a.entityId) LIKE LOWER(CONCAT('%', :search, '%'))) " +
           "ORDER BY a.createdAt DESC")
    List<AuditLog> searchLogs(
            @Param("entityType") String entityType,
            @Param("action") String action,
            @Param("search") String search
    );
}
