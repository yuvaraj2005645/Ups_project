package com.fleetops.security;

import com.fleetops.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Set;
import java.util.function.Function;

@Component
public class JwtUtil {

    private static final Set<String> INSECURE_DEFAULTS = Set.of(
            "YW55dGhpbmcteW91LXdhbnQtdG8tdXNlLWFzLWEtc2VjcmV0LWtleS1mb3ItZmxlZXRvcHMtand0",
            "replace-with-a-long-random-secret-string-at-least-64-chars",
            "replace-with-a-long-random-secret-string-at-least-64-characters",
            "secret",
            "changeme"
    );

    @Value("${fleetops.jwt.secret:${JWT_SECRET:${FLEETOPS_JWT_SECRET:}}}")
    private String secret;

    @Value("${fleetops.jwt.expiration:${JWT_EXPIRATION:${FLEETOPS_JWT_EXPIRATION:86400000}}}")
    private long expiration;

    private SecretKey signingKey;

    @PostConstruct
    public void init() {
        if (secret == null || secret.trim().isEmpty()) {
            throw new IllegalStateException("JWT secret is not configured. Please set JWT_SECRET or FLEETOPS_JWT_SECRET.");
        }

        String trimmedSecret = secret.trim();
        if (INSECURE_DEFAULTS.contains(trimmedSecret)) {
            throw new IllegalStateException("Insecure default or placeholder JWT secret is not allowed in FleetOps.");
        }

        byte[] keyBytes = null;
        try {
            byte[] decoded = Decoders.BASE64.decode(trimmedSecret);
            if (decoded.length >= 32) {
                keyBytes = decoded;
            }
        } catch (Exception ignored) {
            // Not valid Base64; will fall back to UTF-8 bytes below
        }

        if (keyBytes == null) {
            keyBytes = trimmedSecret.getBytes(StandardCharsets.UTF_8);
        }

        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 256 bits (32 bytes) long. Provided length: " + keyBytes.length + " bytes.");
        }

        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    private SecretKey getSigningKey() {
        if (this.signingKey == null) {
            init();
        }
        return this.signingKey;
    }

    public String generateToken(User user) {
        return generateToken(user, null);
    }

    public String generateToken(User user, String sessionId) {
        var builder = Jwts.builder()
                .subject(user.getEmail())
                .claim("userId", user.getId())
                .claim("role", user.getRole() != null ? user.getRole().name() : "")
                .claim("tokenVersion", user.getTokenVersion())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration));
        if (sessionId != null && !sessionId.isBlank()) {
            builder.claim("sessionId", sessionId);
        }
        return builder.signWith(getSigningKey()).compact();
    }

    public String extractSessionId(String token) {
        return extractClaim(token, claims -> claims.get("sessionId", String.class));
    }

    public long getExpirationMs() {
        return expiration;
    }

    public Long extractTokenVersion(String token) {
        Object raw = extractClaim(token, claims -> claims.get("tokenVersion"));
        return raw instanceof Number num ? num.longValue() : null;
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public String extractRole(String token) {
        return extractClaim(token, claims -> claims.get("role", String.class));
    }

    public String extractUserId(String token) {
        return extractClaim(token, claims -> claims.get("userId", String.class));
    }

    public boolean isTokenExpired(String token) {
        try {
            Date exp = extractClaim(token, Claims::getExpiration);
            return exp.before(new Date());
        } catch (Exception e) {
            return true;
        }
    }
}
