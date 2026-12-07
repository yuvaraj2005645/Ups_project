package com.fleetops.repository;

import com.fleetops.model.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, String> {

    Optional<UserSession> findByIdAndRevokedFalse(String id);

    List<UserSession> findByUserIdAndRevokedFalseAndExpiresAtAfterOrderByLastActivityAtDesc(String userId, LocalDateTime now);

    long countByUserIdAndRevokedFalseAndExpiresAtAfter(String userId, LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.revoked = true, s.revokedAt = :revokedAt WHERE s.userId = :userId AND s.revoked = false AND s.id <> :keepSessionId")
    int revokeOtherSessions(
            @Param("userId") String userId,
            @Param("keepSessionId") String keepSessionId,
            @Param("revokedAt") LocalDateTime revokedAt
    );

    @Modifying
    @Query("UPDATE UserSession s SET s.revoked = true, s.revokedAt = :revokedAt WHERE s.userId = :userId AND s.revoked = false")
    int revokeAllSessions(
            @Param("userId") String userId,
            @Param("revokedAt") LocalDateTime revokedAt
    );

    @Modifying
    @Transactional
    @Query("UPDATE UserSession s SET s.lastActivityAt = :now WHERE s.id = :id AND s.revoked = false")
    int touchLastActivity(@Param("id") String id, @Param("now") LocalDateTime now);
}
