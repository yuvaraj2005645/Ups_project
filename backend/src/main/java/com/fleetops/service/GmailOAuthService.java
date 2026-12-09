package com.fleetops.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.AppSetting;
import com.fleetops.repository.AppSettingRepository;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.UserCredentials;
import jakarta.annotation.PostConstruct;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages Google OAuth2 authorization, encrypted refresh-token persistence in Neon PostgreSQL,
 * and automatic access-token refresh for FleetOps system email delivery via Gmail API (HTTPS).
 */
@Slf4j
@Service
public class GmailOAuthService {

    public static final String GMAIL_SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send";
    private static final String GOOGLE_AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String DEFAULT_TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    private static final String SETTING_REFRESH_TOKEN_ENC = "gmail_oauth_refresh_token_enc";
    private static final String SETTING_PENDING_STATE = "gmail_oauth_pending_state";
    private static final long STATE_TTL_SECONDS = 600L;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, PendingState> pendingStates = new ConcurrentHashMap<>();
    private final Object credentialLock = new Object();

    @Autowired(required = false)
    private AppSettingRepository appSettingRepository;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    private HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    private String tokenEndpoint = DEFAULT_TOKEN_ENDPOINT;

    @Value("${fleetops.mail.enabled:${GMAIL_API_ENABLED:true}}")
    private boolean mailEnabled = true;

    @Value("${fleetops.gmail.client-id:${GOOGLE_CLIENT_ID:}}")
    private String clientId = "";

    @Value("${fleetops.gmail.client-secret:${GOOGLE_CLIENT_SECRET:}}")
    private String clientSecret = "";

    @Value("${fleetops.gmail.redirect-uri:${GOOGLE_REDIRECT_URI:}}")
    private String redirectUri = "";

    @Value("${fleetops.gmail.refresh-token:${GOOGLE_REFRESH_TOKEN:}}")
    private String configuredRefreshToken = "";

    @Value("${fleetops.gmail.sender-email:${GOOGLE_SENDER_EMAIL:}}")
    private String senderEmail = "";

    @Value("${fleetops.jwt.secret:${JWT_SECRET:${FLEETOPS_JWT_SECRET:}}}")
    private String encryptionSeedSecret = "";

    private volatile UserCredentials cachedCredentials;
    private volatile String cachedRefreshTokenFingerprint;
    private volatile String lastLoggedDecryptedFingerprint;
    private volatile boolean refreshTokenInvalidated;
    private volatile String lastError;
    private volatile String lastDecryptionError;
    private volatile String lastMessageId;
    private volatile Instant lastSuccessAt;

    private record PendingState(String stateHash, String adminEmail, Instant expiresAt) {}

    @Data
    @Builder
    public static class GmailOAuthStatus {
        private boolean enabled;
        private boolean configured;
        private boolean oauthClientConfigured;
        private boolean senderConfigured;
        private boolean refreshTokenAvailable;
        private boolean hasClientId;
        private boolean hasClientSecret;
        private boolean hasRefreshToken;
        private String refreshTokenSource;
        private String authorizationStatus;
        private List<String> missingRequirements;
        private String senderEmail;
        private String redirectUri;
        private String scope;
        private String lastError;
        private String lastMessageId;
        private String lastSuccessAt;
    }

    @Data
    @Builder
    public static class OAuthAuthorizationInit {
        private String authorizationUrl;
        private String redirectUri;
        private String scope;
        private long expiresInSeconds;
    }

    @Data
    @Builder
    public static class OAuthCallbackResult {
        private boolean authorized;
        private String message;
        private String authorizedBy;
        private String senderEmail;
    }

    @PostConstruct
    void logStartupSummary() {
        GmailOAuthStatus status = getStatus();
        if (!status.isEnabled()) {
            log.info("[FleetOps Gmail OAuth] Gmail API email delivery is disabled (GMAIL_API_ENABLED=false).");
        } else if (status.isConfigured()) {
            log.info("[FleetOps Gmail OAuth] Gmail API ready (authorizationStatus={}, senderConfigured={}, refreshTokenSource={}, scope={}).",
                    status.getAuthorizationStatus(), status.isSenderConfigured(), status.getRefreshTokenSource(), GMAIL_SEND_SCOPE);
        } else {
            log.warn("[FleetOps Gmail OAuth] Gmail API not ready ({}).", describeConfigurationIssue(status));
        }
    }

    void setHttpClientForTesting(HttpClient httpClient) {
        if (httpClient != null) {
            this.httpClient = httpClient;
        }
    }

    void setTokenEndpointForTesting(String tokenEndpoint) {
        if (tokenEndpoint != null && !tokenEndpoint.isBlank()) {
            this.tokenEndpoint = tokenEndpoint;
        }
    }

    public boolean isEnabled() {
        return mailEnabled;
    }

    public boolean isReady() {
        return mailEnabled
                && isOAuthClientConfigured()
                && isSenderConfigured()
                && !resolveRefreshToken().isBlank()
                && !refreshTokenInvalidated;
    }

    public boolean isOAuthClientConfigured() {
        return hasClientId() && hasClientSecret();
    }

    public boolean isSenderConfigured() {
        return !getSenderEmail().isBlank();
    }

    public String getSenderEmail() {
        return cleanConfigValue(senderEmail);
    }

    public String getRedirectUri() {
        return cleanConfigValue(redirectUri);
    }

    public boolean hasClientId() {
        return !cleanConfigValue(clientId).isBlank();
    }

    public boolean hasClientSecret() {
        return !cleanConfigValue(clientSecret).isBlank();
    }

    public OAuthAuthorizationInit createAuthorizationUrl(String adminEmail) {
        if (!hasClientId() || !hasClientSecret()) {
            throw new BusinessRuleException(
                    "Google OAuth2 client credentials (GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET) are not configured on the server.");
        }
        String cleanRedirectUri = getRedirectUri();
        if (cleanRedirectUri.isBlank()) {
            throw new BusinessRuleException(
                    "Google OAuth2 redirect URI (GOOGLE_REDIRECT_URI) is not configured on the server.");
        }

        byte[] rawBytes = new byte[32];
        SECURE_RANDOM.nextBytes(rawBytes);
        String rawState = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);
        String stateHash = sha256Hex(rawState);
        Instant expiresAt = Instant.now().plusSeconds(STATE_TTL_SECONDS);
        String actor = (adminEmail != null && !adminEmail.isBlank()) ? adminEmail.trim() : "admin";

        PendingState pending = new PendingState(stateHash, actor, expiresAt);
        pendingStates.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(Instant.now()));
        pendingStates.put(stateHash, pending);
        persistPendingState(pending);

        StringBuilder url = new StringBuilder(GOOGLE_AUTH_ENDPOINT)
                .append("?client_id=").append(urlEncode(cleanConfigValue(clientId)))
                .append("&redirect_uri=").append(urlEncode(cleanRedirectUri))
                .append("&response_type=code")
                .append("&scope=").append(urlEncode(GMAIL_SEND_SCOPE))
                .append("&access_type=offline")
                .append("&prompt=consent")
                .append("&include_granted_scopes=true")
                .append("&state=").append(urlEncode(rawState));

        String cleanSender = getSenderEmail();
        if (!cleanSender.isBlank()) {
            url.append("&login_hint=").append(urlEncode(cleanSender));
        }

        log.info("[FleetOps Gmail OAuth] Generated one-time Gmail authorization URL for admin {}.", actor);
        return OAuthAuthorizationInit.builder()
                .authorizationUrl(url.toString())
                .redirectUri(cleanRedirectUri)
                .scope(GMAIL_SEND_SCOPE)
                .expiresInSeconds(STATE_TTL_SECONDS)
                .build();
    }

    public OAuthCallbackResult handleAuthorizationCallback(String code, String state, String oauthError) {
        if (oauthError != null && !oauthError.isBlank()) {
            String sanitizedErr = sanitize(oauthError);
            this.lastError = "Google OAuth consent error: " + sanitizedErr;
            log.warn("[FleetOps Gmail OAuth] Authorization declined or returned error: {}", sanitizedErr);
            throw new BusinessRuleException("Google authorization was not completed: " + sanitizedErr);
        }
        if (state == null || state.isBlank() || code == null || code.isBlank()) {
            throw new BusinessRuleException("Missing required OAuth authorization code or state parameter.");
        }

        PendingState matched = consumeAndVerifyState(state.trim());
        if (matched == null) {
            throw new BusinessRuleException("Invalid or expired OAuth state parameter. Please initiate Gmail authorization again.");
        }

        if (!hasClientId() || !hasClientSecret() || getRedirectUri().isBlank()) {
            throw new BusinessRuleException("Google OAuth2 server configuration is incomplete.");
        }

        try {
            String formBody = "code=" + urlEncode(code.trim())
                    + "&client_id=" + urlEncode(cleanConfigValue(clientId))
                    + "&client_secret=" + urlEncode(cleanConfigValue(clientSecret))
                    + "&redirect_uri=" + urlEncode(getRedirectUri())
                    + "&grant_type=authorization_code";

            HttpRequest request = HttpRequest.newBuilder(URI.create(tokenEndpoint))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(formBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String snippet = sanitizeTokenEndpointError(response.body());
                this.lastError = "Token exchange failed with HTTP " + response.statusCode() + ": " + snippet;
                log.error("[FleetOps Gmail OAuth] Authorization code exchange failed (HTTP {}): {}",
                        response.statusCode(), snippet);
                throw new BusinessRuleException("Google token exchange failed (HTTP " + response.statusCode() + "). Please retry authorization.");
            }

            JsonNode json = objectMapper.readTree(response.body());
            String accessToken = json.path("access_token").asText("");
            String refreshToken = json.path("refresh_token").asText("");
            long expiresIn = json.path("expires_in").asLong(3600L);
            String grantedScope = json.path("scope").asText("");

            if (accessToken.isBlank()) {
                throw new BusinessRuleException("Google token response did not contain a valid access token.");
            }
            if (!grantedScope.isBlank() && !grantedScope.contains(GMAIL_SEND_SCOPE)) {
                throw new BusinessRuleException("Required Gmail send permission (gmail.send) was not granted.");
            }

            if (refreshToken.isBlank()) {
                refreshToken = resolveRefreshToken();
            }
            if (refreshToken.isBlank()) {
                throw new BusinessRuleException(
                        "Google did not return a refresh token. Revoke prior app access in your Google Account and reauthorize with consent.");
            }

            persistEncryptedRefreshToken(refreshToken, matched.adminEmail());
            synchronized (credentialLock) {
                this.cachedCredentials = UserCredentials.newBuilder()
                        .setClientId(cleanConfigValue(clientId))
                        .setClientSecret(cleanConfigValue(clientSecret))
                        .setRefreshToken(refreshToken)
                        .setAccessToken(new AccessToken(accessToken, java.util.Date.from(Instant.now().plusSeconds(Math.max(60L, expiresIn)))))
                        .build();
                this.cachedRefreshTokenFingerprint = sha256Hex(refreshToken);
                this.refreshTokenInvalidated = false;
                this.lastError = null;
                this.lastDecryptionError = null;
            }

            if (auditLogService != null) {
                auditLogService.record(null, matched.adminEmail(), "ADMIN",
                        "GMAIL_OAUTH_AUTHORIZED", "EMAIL_SYSTEM", "GMAIL_API",
                        "Gmail API OAuth2 authorization completed with gmail.send scope");
            }
            log.info("[FleetOps Gmail OAuth] Successfully authorized Gmail API sender via admin {}.", matched.adminEmail());

            return OAuthCallbackResult.builder()
                    .authorized(true)
                    .message("Gmail API OAuth2 authorization succeeded. Encrypted refresh token saved.")
                    .authorizedBy(matched.adminEmail())
                    .senderEmail(getSenderEmail())
                    .build();
        } catch (BusinessRuleException bre) {
            throw bre;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new BusinessRuleException("Google OAuth token exchange was interrupted.");
        } catch (Exception ex) {
            String msg = sanitize(ex.getMessage());
            this.lastError = "OAuth token exchange error: " + msg;
            log.error("[FleetOps Gmail OAuth] Unexpected token exchange failure ({}): {}", ex.getClass().getSimpleName(), msg);
            throw new BusinessRuleException("Failed to complete Google OAuth2 authorization: " + msg);
        }
    }

    public UserCredentials getCredentials() throws IOException {
        if (!mailEnabled) {
            throw new IllegalStateException("Gmail API email delivery is disabled.");
        }
        if (!hasClientId() || !hasClientSecret()) {
            throw new IllegalStateException("Google OAuth2 client ID/secret are not configured.");
        }
        String refreshToken = resolveRefreshToken();
        if (refreshToken.isBlank()) {
            throw new IllegalStateException("Google OAuth2 refresh token is not configured or authorized yet.");
        }
        String fingerprint = sha256Hex(refreshToken);
        synchronized (credentialLock) {
            if (cachedCredentials == null || !fingerprint.equals(cachedRefreshTokenFingerprint)) {
                cachedCredentials = UserCredentials.newBuilder()
                        .setClientId(cleanConfigValue(clientId))
                        .setClientSecret(cleanConfigValue(clientSecret))
                        .setRefreshToken(refreshToken)
                        .build();
                cachedRefreshTokenFingerprint = fingerprint;
                this.refreshTokenInvalidated = false;
            }
            boolean needsRefresh = needsAccessTokenRefresh(cachedCredentials);
            try {
                cachedCredentials.refreshIfExpired();
                this.refreshTokenInvalidated = false;
                if (needsRefresh) {
                    log.info("[FleetOps Gmail OAuth] OAuth2 access token generated/refreshed successfully.");
                }
                return cachedCredentials;
            } catch (IOException ex) {
                handleAccessTokenRefreshFailure(ex);
                throw ex;
            }
        }
    }

    public UserCredentials forceRefreshCredentials() throws IOException {
        synchronized (credentialLock) {
            String refreshToken = resolveRefreshToken();
            if (!hasClientId() || !hasClientSecret() || refreshToken.isBlank()) {
                throw new IllegalStateException("Google OAuth2 credentials are incomplete.");
            }
            if (cachedCredentials == null || !sha256Hex(refreshToken).equals(cachedRefreshTokenFingerprint)) {
                cachedCredentials = UserCredentials.newBuilder()
                        .setClientId(cleanConfigValue(clientId))
                        .setClientSecret(cleanConfigValue(clientSecret))
                        .setRefreshToken(refreshToken)
                        .build();
                cachedRefreshTokenFingerprint = sha256Hex(refreshToken);
                this.refreshTokenInvalidated = false;
            }
            try {
                cachedCredentials.refresh();
                this.refreshTokenInvalidated = false;
                log.info("[FleetOps Gmail OAuth] OAuth2 access token force-refreshed successfully.");
                return cachedCredentials;
            } catch (IOException ex) {
                handleAccessTokenRefreshFailure(ex);
                throw ex;
            }
        }
    }

    private boolean needsAccessTokenRefresh(UserCredentials credentials) {
        if (credentials == null || credentials.getAccessToken() == null
                || credentials.getAccessToken().getExpirationTime() == null) {
            return true;
        }
        return credentials.getAccessToken().getExpirationTime().toInstant()
                .isBefore(Instant.now().plusSeconds(300));
    }

    private void handleAccessTokenRefreshFailure(IOException ex) {
        String sanitized = sanitize(ex.getMessage());
        if (isInvalidGrantError(ex)) {
            this.refreshTokenInvalidated = true;
            this.cachedCredentials = null;
            this.cachedRefreshTokenFingerprint = null;
            this.lastError = "Google OAuth2 refresh token is expired or revoked (invalid_grant). Re-authorize Gmail in Admin Settings.";
            log.error("[FleetOps Gmail OAuth] Access-token generation failed because refresh token was rejected (invalid_grant): {}", sanitized);
        } else {
            this.lastError = "OAuth2 access-token generation failed (" + sanitized + ").";
            log.error("[FleetOps Gmail OAuth] Access-token generation failed: {}", sanitized);
        }
    }

    private boolean isInvalidGrantError(IOException ex) {
        String msg = ex != null && ex.getMessage() != null ? ex.getMessage().toLowerCase() : "";
        return msg.contains("invalid_grant") || msg.contains("expired or revoked") || msg.contains("token has been revoked");
    }

    public void revokeStoredToken(String adminEmail) {
        synchronized (credentialLock) {
            cachedCredentials = null;
            cachedRefreshTokenFingerprint = null;
            lastLoggedDecryptedFingerprint = null;
            refreshTokenInvalidated = false;
            lastDecryptionError = null;
        }
        if (appSettingRepository != null) {
            appSettingRepository.findById(SETTING_REFRESH_TOKEN_ENC)
                    .ifPresent(appSettingRepository::delete);
        }
        if (auditLogService != null) {
            auditLogService.recordCurrent("GMAIL_OAUTH_REVOKED", "EMAIL_SYSTEM", "GMAIL_API",
                    "Cleared persisted Gmail OAuth2 refresh token by " + (adminEmail != null ? adminEmail : "admin"));
        }
        log.info("[FleetOps Gmail OAuth] Persisted refresh token cleared by {}.", adminEmail != null ? adminEmail : "admin");
    }

    public void recordSuccess(String messageId) {
        this.refreshTokenInvalidated = false;
        this.lastError = null;
        this.lastMessageId = messageId;
        this.lastSuccessAt = Instant.now();
    }

    public void recordFailure(String sanitizedError) {
        this.lastError = sanitizedError;
    }

    public GmailOAuthStatus getStatus() {
        String source = resolveRefreshTokenSource();
        boolean oauthClientConfigured = isOAuthClientConfigured();
        boolean senderConfigured = isSenderConfigured();
        boolean refreshTokenAvailable = !"NONE".equals(source);
        boolean tokenInvalidated = refreshTokenAvailable && refreshTokenInvalidated;
        boolean configured = mailEnabled && oauthClientConfigured && senderConfigured && refreshTokenAvailable && !tokenInvalidated;

        List<String> missing = new ArrayList<>();
        if (!mailEnabled) {
            missing.add("GMAIL_API_ENABLED (currently disabled)");
        }
        if (!hasClientId()) {
            missing.add("GOOGLE_CLIENT_ID");
        }
        if (!hasClientSecret()) {
            missing.add("GOOGLE_CLIENT_SECRET");
        }
        if (!senderConfigured) {
            missing.add("GOOGLE_SENDER_EMAIL");
        }
        if (!refreshTokenAvailable) {
            if (lastDecryptionError != null && !lastDecryptionError.isBlank()) {
                missing.add("REFRESH_TOKEN_DECRYPTION_FAILED (re-authorize Gmail via Admin Settings)");
            } else {
                missing.add("REFRESH_TOKEN (authorize via Admin Settings or set GOOGLE_REFRESH_TOKEN)");
            }
        } else if (tokenInvalidated) {
            missing.add("VALID_REFRESH_TOKEN (stored token expired or revoked; re-authorize Gmail via Admin Settings)");
        }

        String authStatus;
        if (!mailEnabled) {
            authStatus = "DISABLED";
        } else if (!oauthClientConfigured) {
            authStatus = "CLIENT_NOT_CONFIGURED";
        } else if (!senderConfigured) {
            authStatus = "SENDER_NOT_CONFIGURED";
        } else if (!refreshTokenAvailable) {
            authStatus = (lastDecryptionError != null && !lastDecryptionError.isBlank())
                    ? "TOKEN_DECRYPTION_FAILED"
                    : "AUTHORIZATION_REQUIRED";
        } else if (tokenInvalidated) {
            authStatus = "REAUTHORIZATION_REQUIRED";
        } else {
            authStatus = "CONNECTED";
        }

        String effectiveLastError = lastError != null ? lastError : lastDecryptionError;

        return GmailOAuthStatus.builder()
                .enabled(mailEnabled)
                .configured(configured)
                .oauthClientConfigured(oauthClientConfigured)
                .senderConfigured(senderConfigured)
                .refreshTokenAvailable(refreshTokenAvailable)
                .hasClientId(hasClientId())
                .hasClientSecret(hasClientSecret())
                .hasRefreshToken(refreshTokenAvailable)
                .refreshTokenSource(source)
                .authorizationStatus(authStatus)
                .missingRequirements(List.copyOf(missing))
                .senderEmail(getSenderEmail())
                .redirectUri(getRedirectUri())
                .scope(GMAIL_SEND_SCOPE)
                .lastError(effectiveLastError)
                .lastMessageId(lastMessageId)
                .lastSuccessAt(lastSuccessAt != null ? lastSuccessAt.toString() : null)
                .build();
    }

    public String describeConfigurationIssue() {
        return describeConfigurationIssue(getStatus());
    }

    private String describeConfigurationIssue(GmailOAuthStatus status) {
        return "enabled=" + status.isEnabled()
                + ", oauthClientConfigured=" + status.isOauthClientConfigured()
                + ", senderConfigured=" + status.isSenderConfigured()
                + ", refreshTokenAvailable=" + status.isRefreshTokenAvailable()
                + ", refreshTokenSource=" + status.getRefreshTokenSource()
                + ", authorizationStatus=" + status.getAuthorizationStatus()
                + ", missing=" + status.getMissingRequirements();
    }

    String resolveRefreshToken() {
        String dbToken = resolveDatabaseRefreshToken();
        if (!dbToken.isBlank()) {
            return dbToken;
        }
        String envToken = cleanConfigValue(configuredRefreshToken);
        if (!envToken.isBlank()) {
            return envToken;
        }
        return "";
    }

    private String resolveDatabaseRefreshToken() {
        if (appSettingRepository == null) {
            return "";
        }
        Optional<AppSetting> saved = appSettingRepository.findById(SETTING_REFRESH_TOKEN_ENC);
        if (saved.isPresent() && saved.get().getValue() != null && !saved.get().getValue().isBlank()) {
            try {
                String decrypted = decryptSecret(saved.get().getValue().trim());
                if (!decrypted.isBlank()) {
                    this.lastDecryptionError = null;
                    String trimmed = decrypted.trim();
                    String fp = sha256Hex(trimmed);
                    if (!fp.equals(lastLoggedDecryptedFingerprint)) {
                        lastLoggedDecryptedFingerprint = fp;
                        log.info("[FleetOps Gmail OAuth] Persisted Gmail OAuth2 refresh token decrypted successfully from app_settings.");
                    }
                    return trimmed;
                }
            } catch (Exception ex) {
                String sanitized = sanitize(ex.getMessage());
                this.lastDecryptionError = "Stored refresh token decryption failed (" + sanitized + "). Re-authorize Gmail in Admin Settings.";
                log.error("[FleetOps Gmail OAuth] Unable to decrypt persisted refresh token: {}", sanitized);
                return "";
            }
        }
        return "";
    }

    private String resolveRefreshTokenSource() {
        if (!resolveDatabaseRefreshToken().isBlank()) {
            return "DATABASE";
        }
        if (!cleanConfigValue(configuredRefreshToken).isBlank()) {
            return "ENVIRONMENT";
        }
        return "NONE";
    }

    private static String cleanConfigValue(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || (trimmed.startsWith("<") && trimmed.endsWith(">"))) {
            return "";
        }
        return trimmed;
    }

    private void persistEncryptedRefreshToken(String refreshToken, String updatedBy) throws Exception {
        if (appSettingRepository == null) {
            return;
        }
        String encrypted = encryptSecret(refreshToken);
        appSettingRepository.save(AppSetting.builder()
                .key(SETTING_REFRESH_TOKEN_ENC)
                .value(encrypted)
                .updatedBy(truncate(updatedBy != null ? updatedBy : "admin", 100))
                .updatedAt(OffsetDateTime.now())
                .build());
    }

    private void persistPendingState(PendingState pending) {
        if (appSettingRepository == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(Map.of(
                    "stateHash", pending.stateHash(),
                    "adminEmail", pending.adminEmail(),
                    "expiresAt", pending.expiresAt().toString()
            ));
            appSettingRepository.save(AppSetting.builder()
                    .key(SETTING_PENDING_STATE)
                    .value(json)
                    .updatedBy(truncate(pending.adminEmail(), 100))
                    .updatedAt(OffsetDateTime.now())
                    .build());
        } catch (Exception ex) {
            log.debug("[FleetOps Gmail OAuth] Could not persist pending OAuth state to DB: {}", ex.getMessage());
        }
    }

    private static String truncate(String val, int maxLen) {
        if (val == null || val.isBlank()) {
            return "admin";
        }
        String clean = val.trim();
        return clean.length() > maxLen ? clean.substring(0, maxLen) : clean;
    }

    private PendingState consumeAndVerifyState(String rawState) {
        String incomingHash = sha256Hex(rawState);
        Instant now = Instant.now();

        for (Map.Entry<String, PendingState> entry : pendingStates.entrySet()) {
            if (MessageDigest.isEqual(
                    entry.getKey().getBytes(StandardCharsets.UTF_8),
                    incomingHash.getBytes(StandardCharsets.UTF_8))) {
                PendingState removed = pendingStates.remove(entry.getKey());
                clearPersistedPendingState();
                if (removed != null && removed.expiresAt().isAfter(now)) {
                    return removed;
                }
                return null;
            }
        }

        if (appSettingRepository != null) {
            Optional<AppSetting> rowOpt = appSettingRepository.findById(SETTING_PENDING_STATE);
            if (rowOpt.isPresent()) {
                try {
                    JsonNode node = objectMapper.readTree(rowOpt.get().getValue());
                    String storedHash = node.path("stateHash").asText("");
                    String adminEmail = node.path("adminEmail").asText("admin");
                    Instant expiresAt = Instant.parse(node.path("expiresAt").asText(""));
                    if (MessageDigest.isEqual(
                            storedHash.getBytes(StandardCharsets.UTF_8),
                            incomingHash.getBytes(StandardCharsets.UTF_8))) {
                        clearPersistedPendingState();
                        if (expiresAt.isAfter(now)) {
                            return new PendingState(storedHash, adminEmail, expiresAt);
                        }
                    }
                } catch (Exception ignored) {
                    clearPersistedPendingState();
                }
            }
        }
        return null;
    }

    private void clearPersistedPendingState() {
        if (appSettingRepository != null) {
            try {
                appSettingRepository.findById(SETTING_PENDING_STATE).ifPresent(appSettingRepository::delete);
            } catch (Exception ignored) {
                // Best-effort cleanup
            }
        }
    }

    private SecretKeySpec deriveEncryptionKey() throws Exception {
        String seed = (encryptionSeedSecret != null ? encryptionSeedSecret.trim() : "")
                + "|" + (clientSecret != null ? clientSecret.trim() : "");
        if (seed.equals("|")) {
            throw new IllegalStateException("No server secret available to protect persisted OAuth tokens.");
        }
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(hash, "AES");
    }

    String encryptSecret(String plaintext) throws Exception {
        byte[] iv = new byte[GCM_IV_BYTES];
        SECURE_RANDOM.nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, deriveEncryptionKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(iv) + "." + Base64.getEncoder().encodeToString(ciphertext);
    }

    String decryptSecret(String encoded) throws Exception {
        String[] parts = encoded.split("\\.", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Invalid encrypted token format");
        }
        byte[] iv = Base64.getDecoder().decode(parts[0]);
        byte[] ciphertext = Base64.getDecoder().decode(parts[1]);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, deriveEncryptionKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }

    private String sanitizeTokenEndpointError(String body) {
        if (body == null || body.isBlank()) {
            return "no detail";
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            String err = node.path("error").asText("");
            String desc = node.path("error_description").asText("");
            if (!err.isBlank() || !desc.isBlank()) {
                return sanitize((err + " " + desc).trim());
            }
        } catch (Exception ignored) {
            // Fall through to sanitized raw snippet
        }
        return sanitize(body);
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    private static String sanitize(String msg) {
        if (msg == null || msg.isBlank()) {
            return "no detail";
        }
        String clean = msg.replaceAll("\\s+", " ").trim()
                .replaceAll("(?i)(client_secret|refresh_token|access_token|bearer|secret|password|code)\\s*[:=]?\\s*\\S+", "$1=[REDACTED]");
        return clean.length() > 240 ? clean.substring(0, 240) + "..." : clean;
    }
}
