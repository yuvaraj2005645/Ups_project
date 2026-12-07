package com.fleetops.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Configuration
public class CorsConfig {

    @Value("${fleetops.cors.allowed-origins:http://localhost:5173,http://localhost:3000}")
    private String allowedOrigins;

    @Value("${fleetops.app.base-url:}")
    private String frontendBaseUrl;

    @Value("${fleetops.cors.production-origins:}")
    private String productionOrigins;

    private void addNormalizedOrigins(Set<String> target, String rawOrigins) {
        if (rawOrigins == null || rawOrigins.isBlank()) {
            return;
        }
        Arrays.stream(rawOrigins.split(","))
                .map(s -> s.trim().replaceAll("/+$", ""))
                .filter(s -> !s.isEmpty() && !"*".equals(s))
                .forEach(target::add);
    }

    List<String> resolveAllowedOrigins() {
        Set<String> origins = new LinkedHashSet<>();
        addNormalizedOrigins(origins, productionOrigins);
        addNormalizedOrigins(origins, allowedOrigins);
        addNormalizedOrigins(origins, frontendBaseUrl);
        if (origins.isEmpty()) {
            origins.add("http://localhost:5173");
            origins.add("http://localhost:3000");
        }
        return List.copyOf(origins);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(resolveAllowedOrigins());
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin"));
        configuration.setExposedHeaders(List.of("Authorization", "Content-Disposition", "Cache-Control", "Content-Type"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
