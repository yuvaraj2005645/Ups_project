package com.fleetops.repository;

import com.fleetops.model.PasswordResetVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface PasswordResetVerificationRepository extends JpaRepository<PasswordResetVerification, String> {

    Optional<PasswordResetVerification> findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(String email);

    @Modifying
    @Query("UPDATE PasswordResetVerification p SET p.used = true WHERE LOWER(p.email) = LOWER(:email) AND p.used = false")
    void invalidateAllPendingByEmail(@Param("email") String email);

    @Modifying
    @Query("DELETE FROM PasswordResetVerification p WHERE p.expiresAt < :cutoff OR p.used = true")
    void deleteExpiredOrUsed(@Param("cutoff") LocalDateTime cutoff);
}
