package com.fleetops.security;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short-lived (10s) in-memory cache for per-request JWT filter lookups
 * (UserDetails + active UserSession) to avoid repeating remote DB queries
 * on every API call. Explicitly evicted on any auth/session/user mutation.
 */
@Component
public class AuthLookupCache {

    private static final long USER_TTL_MS = 10_000L;
    private static final long SESSION_TTL_MS = 10_000L;
    private static final long LAST_ACTIVITY_THROTTLE_MS = 300_000L; // 5 minutes
    private static final int MAX_USER_ENTRIES = 500;
    private static final int MAX_SESSION_ENTRIES = 2000;

    public static final class CachedSession {
        private final String sessionId;
        private final String userId;
        private final LocalDateTime expiresAt;
        private final long cachedUntilMs;
        private volatile long lastActivityWriteMs;

        public CachedSession(String sessionId, String userId, LocalDateTime expiresAt, long cachedUntilMs, long lastActivityWriteMs) {
            this.sessionId = sessionId;
            this.userId = userId;
            this.expiresAt = expiresAt;
            this.cachedUntilMs = cachedUntilMs;
            this.lastActivityWriteMs = lastActivityWriteMs;
        }

        public String getSessionId() { return sessionId; }
        public String getUserId() { return userId; }
        public LocalDateTime getExpiresAt() { return expiresAt; }
        public long getCachedUntilMs() { return cachedUntilMs; }
        public long getLastActivityWriteMs() { return lastActivityWriteMs; }
        public void markActivityWritten(long nowMs) { this.lastActivityWriteMs = nowMs; }
    }

    private record CachedUser(FleetOpsUserDetails userDetails, long expiresAtMs) {}

    private final Map<String, CachedUser> usersByEmail = new ConcurrentHashMap<>();
    private final Map<String, String> emailByUserId = new ConcurrentHashMap<>();
    private final Map<String, CachedSession> sessionsById = new ConcurrentHashMap<>();

    public FleetOpsUserDetails getUser(String email) {
        if (email == null) return null;
        String key = email.trim().toLowerCase(Locale.ROOT);
        CachedUser entry = usersByEmail.get(key);
        if (entry == null) return null;
        if (System.currentTimeMillis() > entry.expiresAtMs()) {
            usersByEmail.remove(key, entry);
            return null;
        }
        return entry.userDetails();
    }

    public void putUser(FleetOpsUserDetails userDetails) {
        if (userDetails == null || userDetails.getUsername() == null) return;
        if (usersByEmail.size() >= MAX_USER_ENTRIES) {
            usersByEmail.clear();
            emailByUserId.clear();
        }
        String key = userDetails.getUsername().trim().toLowerCase(Locale.ROOT);
        usersByEmail.put(key, new CachedUser(userDetails, System.currentTimeMillis() + USER_TTL_MS));
        if (userDetails.getUserId() != null) {
            emailByUserId.put(userDetails.getUserId(), key);
        }
    }

    public CachedSession getSession(String sessionId) {
        if (sessionId == null) return null;
        CachedSession entry = sessionsById.get(sessionId);
        if (entry == null) return null;
        long nowMs = System.currentTimeMillis();
        if (nowMs > entry.getCachedUntilMs()) {
            sessionsById.remove(sessionId, entry);
            return null;
        }
        if (entry.getExpiresAt() != null && entry.getExpiresAt().isBefore(LocalDateTime.now())) {
            sessionsById.remove(sessionId, entry);
            return null;
        }
        return entry;
    }

    public CachedSession putSession(String sessionId, String userId, LocalDateTime expiresAt, LocalDateTime lastActivityAt) {
        if (sessionId == null) return null;
        if (sessionsById.size() >= MAX_SESSION_ENTRIES) {
            sessionsById.clear();
        }
        long nowMs = System.currentTimeMillis();
        long writeMs = 0L;
        if (lastActivityAt != null && lastActivityAt.plusSeconds(300).isAfter(LocalDateTime.now())) {
            writeMs = nowMs;
        }
        CachedSession entry = new CachedSession(sessionId, userId, expiresAt, nowMs + SESSION_TTL_MS, writeMs);
        sessionsById.put(sessionId, entry);
        return entry;
    }

    public boolean shouldTouchLastActivity(CachedSession cached) {
        if (cached == null) return false;
        long nowMs = System.currentTimeMillis();
        return nowMs - cached.getLastActivityWriteMs() >= LAST_ACTIVITY_THROTTLE_MS;
    }

    public void evictSession(String sessionId) {
        if (sessionId != null) {
            sessionsById.remove(sessionId);
        }
    }

    public void evictUser(String userId, String email) {
        if (email != null) {
            usersByEmail.remove(email.trim().toLowerCase(Locale.ROOT));
        }
        if (userId != null) {
            String mappedEmail = emailByUserId.remove(userId);
            if (mappedEmail != null) {
                usersByEmail.remove(mappedEmail);
            }
            sessionsById.entrySet().removeIf(e -> userId.equals(e.getValue().getUserId()));
        }
    }

    public void evictUserId(String userId) {
        evictUser(userId, null);
    }

    public void evictAll() {
        usersByEmail.clear();
        emailByUserId.clear();
        sessionsById.clear();
    }
}
