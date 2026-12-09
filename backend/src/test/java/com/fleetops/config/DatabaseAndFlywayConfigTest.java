package com.fleetops.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseAndFlywayConfigTest {

    @Test
    @DisplayName("Default properties use env vars, safe Neon/HikariCP cold-start timeouts, Flyway retries, and Gmail API")
    void defaultPropertiesUseSafeNeonAndFlywaySettings() throws IOException {
        Properties props = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));

        assertEquals("${DB_URL:${DATABASE_URL:}}", props.getProperty("spring.datasource.url"));
        assertEquals("${DB_USERNAME}", props.getProperty("spring.datasource.username"));
        assertEquals("${DB_PASSWORD}", props.getProperty("spring.datasource.password"));
        assertEquals("org.postgresql.Driver", props.getProperty("spring.datasource.driver-class-name"));

        assertTrue(Integer.parseInt(props.getProperty("spring.datasource.hikari.connection-timeout")) >= 30000);
        assertTrue(Integer.parseInt(props.getProperty("spring.datasource.hikari.data-source-properties.connectTimeout")) >= 20);
        assertTrue(Integer.parseInt(props.getProperty("spring.datasource.hikari.data-source-properties.loginTimeout")) >= 25);
        assertTrue(Integer.parseInt(props.getProperty("spring.datasource.hikari.data-source-properties.socketTimeout")) >= 25);

        assertEquals("true", props.getProperty("spring.flyway.enabled"));
        assertEquals("true", props.getProperty("spring.flyway.clean-disabled"));
        assertTrue(Integer.parseInt(props.getProperty("spring.flyway.connect-retries")) >= 3);
        assertNotNull(props.getProperty("spring.flyway.connect-retries-interval"));

        // Ensure Gmail API HTTPS configuration remains intact and SMTP/Brevo are absent
        assertEquals("${GMAIL_API_ENABLED:${FLEETOPS_MAIL_ENABLED:true}}", props.getProperty("fleetops.mail.enabled"));
        assertNull(props.getProperty("spring.mail.host"));
        assertNull(props.getProperty("fleetops.mail.brevo.api-key"));
    }

    @Test
    @DisplayName("Prod profile preserves Flyway safety, Neon cold-start resilience, and HTTPS Gmail OAuth redirect")
    void prodPropertiesPreserveResilientDatabaseAndGmailSettings() throws IOException {
        Properties prod = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"));

        assertEquals("validate", prod.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("true", prod.getProperty("spring.flyway.enabled"));
        assertEquals("true", prod.getProperty("spring.flyway.clean-disabled"));
        assertTrue(Integer.parseInt(prod.getProperty("spring.flyway.connect-retries")) >= 3);
        assertTrue(Integer.parseInt(prod.getProperty("spring.datasource.hikari.connection-timeout")) >= 30000);
        assertEquals("-1", prod.getProperty("spring.datasource.hikari.initialization-fail-timeout"));

        assertEquals("${GMAIL_API_ENABLED:${FLEETOPS_MAIL_ENABLED:true}}", prod.getProperty("fleetops.mail.enabled"));
        assertEquals(
                "${GOOGLE_REDIRECT_URI:https://fleetops-backend-q27d.onrender.com/api/admin/email/oauth/callback}",
                prod.getProperty("fleetops.gmail.redirect-uri")
        );
    }

    @Test
    @DisplayName("Dockerfile forces IPv4 JVM networking so Neon AAAA records do not stall Render containers")
    void dockerfilePrefersIpv4Stack() throws IOException {
        Path dockerfile = Path.of("Dockerfile");
        if (!Files.exists(dockerfile)) {
            dockerfile = Path.of("backend/Dockerfile");
        }
        String content = Files.readString(dockerfile);
        assertTrue(content.contains("-Djava.net.preferIPv4Stack=true"),
                "Dockerfile ENTRYPOINT must set -Djava.net.preferIPv4Stack=true");
    }
}
