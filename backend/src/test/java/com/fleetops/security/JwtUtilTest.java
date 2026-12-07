package com.fleetops.security;

import com.fleetops.model.Role;
import com.fleetops.model.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

public class JwtUtilTest {

    @Test
    @DisplayName("Should throw IllegalStateException on startup if secret is missing or blank")
    void shouldThrowIfSecretMissing() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);

        assertThrows(IllegalStateException.class, jwtUtil::init);
    }

    @Test
    @DisplayName("Should throw IllegalStateException if default insecure placeholder is used")
    void shouldThrowIfInsecurePlaceholderUsed() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "replace-with-a-long-random-secret-string-at-least-64-chars");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);

        assertThrows(IllegalStateException.class, jwtUtil::init);
    }

    @Test
    @DisplayName("Should throw IllegalStateException if secret is too short (< 32 bytes)")
    void shouldThrowIfSecretTooShort() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "short-secret-key-12345");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);

        assertThrows(IllegalStateException.class, jwtUtil::init);
    }

    @Test
    @DisplayName("Should generate, validate, and extract claims from valid JWT token")
    void shouldGenerateAndValidateToken() {
        JwtUtil jwtUtil = new JwtUtil();
        String strongSecret = "AStrongAndSecureSecretKeyForFleetOpsManagementSystem2026SecureKey!";
        ReflectionTestUtils.setField(jwtUtil, "secret", strongSecret);
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);
        jwtUtil.init();

        User user = User.builder()
                .id("USR-12345")
                .email("dispatcher@fleetops.com")
                .role(Role.DISPATCHER)
                .build();

        String token = jwtUtil.generateToken(user);
        assertNotNull(token);
        assertTrue(jwtUtil.validateToken(token));
        assertEquals("dispatcher@fleetops.com", jwtUtil.extractEmail(token));
        assertEquals("DISPATCHER", jwtUtil.extractRole(token));
        assertEquals("USR-12345", jwtUtil.extractUserId(token));
        assertFalse(jwtUtil.isTokenExpired(token));
    }
}
