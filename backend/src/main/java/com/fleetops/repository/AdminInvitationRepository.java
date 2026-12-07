package com.fleetops.repository;

import com.fleetops.model.AdminInvitation;
import com.fleetops.model.AdminInvitationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface AdminInvitationRepository extends JpaRepository<AdminInvitation, String> {

    Optional<AdminInvitation> findByTokenHash(String tokenHash);

    Optional<AdminInvitation> findFirstByEmailIgnoreCaseAndStatus(String email, AdminInvitationStatus status);

    List<AdminInvitation> findAllByOrderByCreatedAtDesc();

    List<AdminInvitation> findByStatusOrderByCreatedAtDesc(AdminInvitationStatus status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE AdminInvitation i
            SET i.status = com.fleetops.model.AdminInvitationStatus.EXPIRED,
                i.updatedAt = :now
            WHERE i.status = com.fleetops.model.AdminInvitationStatus.PENDING
              AND i.expiresAt < :now
            """)
    int markExpiredPendingInvitations(@Param("now") LocalDateTime now);
}
