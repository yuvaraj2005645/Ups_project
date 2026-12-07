package com.fleetops.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CorsConfigTest {

    @Test
    @DisplayName("CorsConfig strips trailing slashes, excludes wildcards, and merges FRONTEND_URL")
    void resolvesStrictNormalizedOrigins() {
        CorsConfig config = new CorsConfig();
        ReflectionTestUtils.setField(config, "allowedOrigins", "https://fleetops-web.vercel.app/, *, http://localhost:5173/");
        ReflectionTestUtils.setField(config, "frontendBaseUrl", "https://custom.fleetops.app/");

        List<String> origins = config.resolveAllowedOrigins();
        assertEquals(
                List.of("https://fleetops-web.vercel.app", "http://localhost:5173", "https://custom.fleetops.app"),
                origins
        );
        assertFalse(origins.contains("*"));
    }
}
