package com.fleetops.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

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

    @Test
    @DisplayName("CorsConfig enforces exact production origin, explicit headers, and stateless JWT CORS policy")
    void configuresProductionCorsPolicyWithoutWildcards() {
        CorsConfig config = new CorsConfig();
        ReflectionTestUtils.setField(config, "productionOrigins", "https://fleetops-frontend-nine.vercel.app/");
        ReflectionTestUtils.setField(config, "allowedOrigins", "http://localhost:5173");
        ReflectionTestUtils.setField(config, "frontendBaseUrl", "");

        CorsConfigurationSource source = config.corsConfigurationSource();
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/auth/login");
        CorsConfiguration cors = source.getCorsConfiguration(request);

        assertNotNull(cors);
        assertEquals(List.of("https://fleetops-frontend-nine.vercel.app", "http://localhost:5173"), cors.getAllowedOrigins());
        assertEquals(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"), cors.getAllowedMethods());
        assertEquals(List.of("Authorization", "Content-Type", "Accept", "Origin"), cors.getAllowedHeaders());
        assertNotNull(cors.getExposedHeaders());
        assertTrue(cors.getExposedHeaders().contains("Authorization"));
        assertEquals(Boolean.FALSE, cors.getAllowCredentials());
    }
}
