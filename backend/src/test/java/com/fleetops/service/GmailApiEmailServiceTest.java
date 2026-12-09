package com.fleetops.service;

import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.AppSetting;
import com.fleetops.repository.AppSettingRepository;
import com.google.api.client.googleapis.json.GoogleJsonError;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.http.HttpResponseException;
import com.google.api.services.gmail.model.Message;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.UserCredentials;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GmailApiEmailServiceTest {

    private GmailOAuthService createReadyOAuthService() {
        GmailOAuthService oauth = new GmailOAuthService();
        ReflectionTestUtils.setField(oauth, "mailEnabled", true);
        ReflectionTestUtils.setField(oauth, "clientId", "test-client-id.apps.googleusercontent.com");
        ReflectionTestUtils.setField(oauth, "clientSecret", "test-client-secret");
        ReflectionTestUtils.setField(oauth, "redirectUri", "https://fleetops-backend-q27d.onrender.com/api/admin/email/oauth/callback");
        ReflectionTestUtils.setField(oauth, "configuredRefreshToken", "1//test-refresh-token");
        ReflectionTestUtils.setField(oauth, "senderEmail", "fleetops.sender@gmail.com");
        ReflectionTestUtils.setField(oauth, "encryptionSeedSecret", "TestOnlyStrongJwtSecretKeyForFleetOps2026With64CharsMinimumLength!");
        UserCredentials creds = UserCredentials.newBuilder()
                .setClientId("test-client-id.apps.googleusercontent.com")
                .setClientSecret("test-client-secret")
                .setRefreshToken("1//test-refresh-token")
                .setAccessToken(new AccessToken("ya29.test-access-token", Date.from(Instant.now().plusSeconds(3600))))
                .build();
        ReflectionTestUtils.setField(oauth, "cachedCredentials", creds);
        ReflectionTestUtils.setField(oauth, "cachedRefreshTokenFingerprint",
                ReflectionTestUtils.invokeMethod(oauth, "sha256Hex", "1//test-refresh-token"));
        return oauth;
    }

    @Test
    @DisplayName("Creates valid UTF-8 RFC 2822 MIME message and encodes in Base64 URL-safe format")
    void buildsMimeMessageAndEncodesBase64UrlSafe() throws Exception {
        GmailOAuthService oauth = createReadyOAuthService();
        GmailApiEmailService service = new GmailApiEmailService(oauth);

        EmailTemplateService.RenderedEmail rendered = new EmailTemplateService.RenderedEmail(
                "FleetOps – Security Verification",
                "<html><body><h1>Hello</h1><p>Code: <b>123456</b></p></body></html>",
                "Hello\nCode: 123456"
        );

        MimeMessage mime = service.buildMimeMessage(
                "fleetops.sender@gmail.com",
                "FleetOps Security Team",
                "driver@example.com",
                rendered
        );
        assertEquals("FleetOps – Security Verification", mime.getSubject());
        assertEquals("driver@example.com", mime.getAllRecipients()[0].toString());

        Message encoded = service.encodeToGmailMessage(mime);
        assertNotNull(encoded.getRaw());
        assertFalse(encoded.getRaw().contains("+"));
        assertFalse(encoded.getRaw().contains("/"));
        assertFalse(encoded.getRaw().endsWith("="));

        byte[] decoded = Base64.getUrlDecoder().decode(encoded.getRaw());
        String rawText = new String(decoded, StandardCharsets.UTF_8);
        assertTrue(rawText.contains("From: FleetOps Security Team <fleetops.sender@gmail.com>"));
        assertTrue(rawText.contains("To: driver@example.com"));
        assertTrue(rawText.contains("multipart/alternative"));
        assertTrue(rawText.contains("123456"));
    }

    @Test
    @DisplayName("OAuth2 authorization URL, state CSRF validation, code exchange, and encrypted refresh-token persistence")
    @SuppressWarnings("unchecked")
    void oauthAuthorizationFlowPersistsEncryptedRefreshToken() throws Exception {
        AppSettingRepository settingRepo = mock(AppSettingRepository.class);
        Map<String, AppSetting> dbStore = new HashMap<>();
        when(settingRepo.save(any(AppSetting.class))).thenAnswer(inv -> {
            AppSetting s = inv.getArgument(0);
            dbStore.put(s.getKey(), s);
            return s;
        });
        when(settingRepo.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(dbStore.get(inv.getArgument(0))));
        doAnswer(inv -> {
            AppSetting s = inv.getArgument(0);
            dbStore.remove(s.getKey());
            return null;
        }).when(settingRepo).delete(any(AppSetting.class));

        GmailOAuthService oauth = new GmailOAuthService();
        ReflectionTestUtils.setField(oauth, "appSettingRepository", settingRepo);
        ReflectionTestUtils.setField(oauth, "clientId", "client-123");
        ReflectionTestUtils.setField(oauth, "clientSecret", "secret-456");
        ReflectionTestUtils.setField(oauth, "redirectUri", "https://fleetops-backend-q27d.onrender.com/api/admin/email/oauth/callback");
        ReflectionTestUtils.setField(oauth, "senderEmail", "fleetops.sender@gmail.com");
        ReflectionTestUtils.setField(oauth, "encryptionSeedSecret", "TestOnlyStrongJwtSecretKeyForFleetOps2026With64CharsMinimumLength!");

        GmailOAuthService.OAuthAuthorizationInit init = oauth.createAuthorizationUrl("admin@fleetops.com");
        assertTrue(init.getAuthorizationUrl().contains("https://accounts.google.com/o/oauth2/v2/auth"));
        assertTrue(init.getAuthorizationUrl().contains("access_type=offline"));
        assertTrue(init.getAuthorizationUrl().contains("prompt=consent"));
        assertTrue(init.getAuthorizationUrl().contains("gmail.send"));

        String state = URI.create(init.getAuthorizationUrl()).getQuery();
        String extractedState = Arrays.stream(state.split("&"))
                .filter(p -> p.startsWith("state="))
                .map(p -> p.substring(6))
                .findFirst()
                .orElseThrow();

        // Tampered state must fail
        assertThrows(BusinessRuleException.class,
                () -> oauth.handleAuthorizationCallback("auth-code", "tampered-state", null));

        // Mock token endpoint exchange
        HttpClient mockHttp = mock(HttpClient.class);
        HttpResponse<String> mockResp = mock(HttpResponse.class);
        when(mockResp.statusCode()).thenReturn(200);
        when(mockResp.body()).thenReturn("""
                {
                  "access_token": "ya29.fresh-token",
                  "expires_in": 3599,
                  "refresh_token": "1//persisted-refresh-token",
                  "scope": "https://www.googleapis.com/auth/gmail.send",
                  "token_type": "Bearer"
                }
                """);
        when(mockHttp.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(mockResp);
        oauth.setHttpClientForTesting(mockHttp);

        GmailOAuthService.OAuthCallbackResult callbackResult =
                oauth.handleAuthorizationCallback("valid-auth-code", extractedState, null);
        assertTrue(callbackResult.isAuthorized());
        assertEquals("admin@fleetops.com", callbackResult.getAuthorizedBy());

        // Single-use state replay must fail
        assertThrows(BusinessRuleException.class,
                () -> oauth.handleAuthorizationCallback("valid-auth-code", extractedState, null));

        // Persisted token in DB must be encrypted (not plaintext) and decryptable by GmailOAuthService
        AppSetting savedRow = dbStore.get("gmail_oauth_refresh_token_enc");
        assertNotNull(savedRow);
        assertFalse(savedRow.getValue().contains("1//persisted-refresh-token"));
        assertEquals("1//persisted-refresh-token", oauth.resolveRefreshToken());
        assertTrue(oauth.isReady());
    }

    @Test
    @DisplayName("Gmail API successful response returns message ID and records status")
    void sendEmailSuccessReturnsMessageId() throws Exception {
        GmailOAuthService oauth = createReadyOAuthService();
        GmailApiEmailService service = new GmailApiEmailService(oauth);
        service.setMessageSenderForTesting((creds, msg) -> new Message().setId("gmail-msg-001"));

        EmailTemplateService.RenderedEmail rendered = new EmailTemplateService.RenderedEmail("Subj", "<p>Hi</p>", "Hi");
        String id = service.sendEmail("user@example.com", "FleetOps", rendered);

        assertEquals("gmail-msg-001", id);
        assertEquals("gmail-msg-001", oauth.getStatus().getLastMessageId());
        assertNull(oauth.getStatus().getLastError());
    }

    @Test
    @DisplayName("Invalid or missing OAuth credentials fail without claiming delivery")
    void invalidCredentialsFailClearly() {
        GmailOAuthService oauth = new GmailOAuthService();
        ReflectionTestUtils.setField(oauth, "mailEnabled", true);
        ReflectionTestUtils.setField(oauth, "clientId", "");
        ReflectionTestUtils.setField(oauth, "clientSecret", "");
        GmailApiEmailService service = new GmailApiEmailService(oauth);

        EmailTemplateService.RenderedEmail rendered = new EmailTemplateService.RenderedEmail("Subj", "<p>Hi</p>", "Hi");
        assertThrows(IllegalStateException.class, () -> service.sendEmail("user@example.com", "FleetOps", rendered));
    }

    @Test
    @DisplayName("Gmail API 401 forces access-token refresh once and retries")
    void gmail401RefreshesTokenAndRetriesOnce() throws Exception {
        GmailOAuthService oauth = spy(createReadyOAuthService());
        UserCredentials refreshedCreds = UserCredentials.newBuilder()
                .setClientId("c")
                .setClientSecret("s")
                .setRefreshToken("1//test-refresh-token")
                .setAccessToken(new AccessToken("ya29.refreshed", Date.from(Instant.now().plusSeconds(3600))))
                .build();
        doReturn(refreshedCreds).when(oauth).forceRefreshCredentials();

        GmailApiEmailService service = new GmailApiEmailService(oauth);
        AtomicInteger calls = new AtomicInteger(0);
        service.setMessageSenderForTesting((creds, msg) -> {
            if (calls.incrementAndGet() == 1) {
                throw new HttpResponseException.Builder(401, "Unauthorized", new HttpHeaders()).build();
            }
            return new Message().setId("gmail-msg-after-401");
        });

        String id = service.sendEmail("user@example.com", "FleetOps",
                new EmailTemplateService.RenderedEmail("Subj", "<p>Hi</p>", "Hi"));
        assertEquals("gmail-msg-after-401", id);
        assertEquals(2, calls.get());
        verify(oauth, times(1)).forceRefreshCredentials();
    }

    @Test
    @DisplayName("Gmail API 403 Forbidden fails immediately without retrying")
    void gmail403FailsWithoutRetry() {
        GmailOAuthService oauth = createReadyOAuthService();
        GmailApiEmailService service = new GmailApiEmailService(oauth);

        AtomicInteger calls = new AtomicInteger(0);
        service.setMessageSenderForTesting((creds, msg) -> {
            calls.incrementAndGet();
            GoogleJsonError details = new GoogleJsonError();
            details.setCode(403);
            details.setMessage("Gmail API has not been used in project");
            throw new GoogleJsonResponseException(
                    new HttpResponseException.Builder(403, "Forbidden", new HttpHeaders()), details);
        });

        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                service.sendEmail("user@example.com", "FleetOps",
                        new EmailTemplateService.RenderedEmail("Subj", "<p>Hi</p>", "Hi")));
        assertTrue(ex.getMessage().contains("HTTP 403"));
        assertEquals(1, calls.get());
        assertNotNull(oauth.getStatus().getLastError());
    }

    @Test
    @DisplayName("Gmail API 429 rate limit retries transient failure and succeeds")
    void gmail429RetriesAndSucceeds() throws Exception {
        GmailOAuthService oauth = createReadyOAuthService();
        GmailApiEmailService service = new GmailApiEmailService(oauth);

        AtomicInteger calls = new AtomicInteger(0);
        service.setMessageSenderForTesting((creds, msg) -> {
            if (calls.incrementAndGet() < 3) {
                throw new HttpResponseException.Builder(429, "Too Many Requests", new HttpHeaders()).build();
            }
            return new Message().setId("gmail-msg-429-ok");
        });

        String id = service.sendEmail("user@example.com", "FleetOps",
                new EmailTemplateService.RenderedEmail("Subj", "<p>Hi</p>", "Hi"));
        assertEquals("gmail-msg-429-ok", id);
        assertEquals(3, calls.get());
    }

    @Test
    @DisplayName("Persistent network timeout fails after bounded retries and records diagnostic error")
    void networkTimeoutFailsCleanlyAfterBoundedRetries() {
        GmailOAuthService oauth = createReadyOAuthService();
        GmailApiEmailService service = new GmailApiEmailService(oauth);

        AtomicInteger calls = new AtomicInteger(0);
        service.setMessageSenderForTesting((creds, msg) -> {
            calls.incrementAndGet();
            throw new SocketTimeoutException("Read timed out");
        });

        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                service.sendEmail("user@example.com", "FleetOps",
                        new EmailTemplateService.RenderedEmail("Subj", "<p>Hi</p>", "Hi")));
        assertTrue(ex.getMessage().contains("SocketTimeoutException"));
        assertEquals(3, calls.get());
        assertNotNull(oauth.getStatus().getLastError());
    }

    @Test
    @DisplayName("Diagnostics accurately report disabled Gmail, missing client ID/secret, missing sender, and missing token")
    void statusAndDiagnosticsReportExactMissingRequirements() {
        GmailOAuthService disabled = createReadyOAuthService();
        ReflectionTestUtils.setField(disabled, "mailEnabled", false);
        assertFalse(disabled.isReady());
        assertEquals("DISABLED", disabled.getStatus().getAuthorizationStatus());
        assertFalse(disabled.getStatus().isEnabled());

        GmailOAuthService noClientId = createReadyOAuthService();
        ReflectionTestUtils.setField(noClientId, "clientId", "");
        assertFalse(noClientId.isReady());
        assertFalse(noClientId.getStatus().isOauthClientConfigured());
        assertEquals("CLIENT_NOT_CONFIGURED", noClientId.getStatus().getAuthorizationStatus());
        assertTrue(noClientId.getStatus().getMissingRequirements().contains("GOOGLE_CLIENT_ID"));

        GmailOAuthService noClientSecret = createReadyOAuthService();
        ReflectionTestUtils.setField(noClientSecret, "clientSecret", "   ");
        assertFalse(noClientSecret.isReady());
        assertFalse(noClientSecret.getStatus().isOauthClientConfigured());
        assertTrue(noClientSecret.getStatus().getMissingRequirements().contains("GOOGLE_CLIENT_SECRET"));

        GmailOAuthService noSender = createReadyOAuthService();
        ReflectionTestUtils.setField(noSender, "senderEmail", "");
        assertFalse(noSender.isReady());
        assertFalse(noSender.getStatus().isSenderConfigured());
        assertEquals("SENDER_NOT_CONFIGURED", noSender.getStatus().getAuthorizationStatus());
        assertTrue(noSender.getStatus().getMissingRequirements().contains("GOOGLE_SENDER_EMAIL"));

        GmailOAuthService noToken = createReadyOAuthService();
        ReflectionTestUtils.setField(noToken, "configuredRefreshToken", "<obtained-via-one-time-admin-oauth-consent>");
        assertFalse(noToken.isReady());
        assertFalse(noToken.getStatus().isRefreshTokenAvailable());
        assertEquals("NONE", noToken.getStatus().getRefreshTokenSource());
        assertEquals("AUTHORIZATION_REQUIRED", noToken.getStatus().getAuthorizationStatus());
    }

    @Test
    @DisplayName("Database encrypted refresh token loads from app_settings without GOOGLE_REFRESH_TOKEN env var and handles decryption failure")
    void databaseRefreshTokenLoadsAndDecryptionFailureIsDiagnosed() throws Exception {
        AppSettingRepository settingRepo = mock(AppSettingRepository.class);
        GmailOAuthService oauth = new GmailOAuthService();
        ReflectionTestUtils.setField(oauth, "appSettingRepository", settingRepo);
        ReflectionTestUtils.setField(oauth, "mailEnabled", true);
        ReflectionTestUtils.setField(oauth, "clientId", "client-id.apps.googleusercontent.com");
        ReflectionTestUtils.setField(oauth, "clientSecret", "client-secret-value");
        ReflectionTestUtils.setField(oauth, "senderEmail", "sender@gmail.com");
        ReflectionTestUtils.setField(oauth, "configuredRefreshToken", "");
        ReflectionTestUtils.setField(oauth, "encryptionSeedSecret", "TestOnlyStrongJwtSecretKeyForFleetOps2026With64CharsMinimumLength!");

        String encrypted = oauth.encryptSecret("1//neon-db-refresh-token");
        when(settingRepo.findById("gmail_oauth_refresh_token_enc")).thenReturn(Optional.of(
                AppSetting.builder().key("gmail_oauth_refresh_token_enc").value(encrypted).build()
        ));

        assertTrue(oauth.isReady());
        assertEquals("1//neon-db-refresh-token", oauth.resolveRefreshToken());
        GmailOAuthService.GmailOAuthStatus status = oauth.getStatus();
        assertTrue(status.isConfigured());
        assertTrue(status.isRefreshTokenAvailable());
        assertEquals("DATABASE", status.getRefreshTokenSource());
        assertEquals("CONNECTED", status.getAuthorizationStatus());

        // Decryption failure must fail safely without leaking secret material and report TOKEN_DECRYPTION_FAILED
        when(settingRepo.findById("gmail_oauth_refresh_token_enc")).thenReturn(Optional.of(
                AppSetting.builder().key("gmail_oauth_refresh_token_enc").value("corrupted-ciphertext").build()
        ));
        assertFalse(oauth.isReady());
        GmailOAuthService.GmailOAuthStatus brokenStatus = oauth.getStatus();
        assertEquals("TOKEN_DECRYPTION_FAILED", brokenStatus.getAuthorizationStatus());
        assertNotNull(brokenStatus.getLastError());
        assertFalse(brokenStatus.getLastError().contains("client-secret-value"));
    }

    @Test
    @DisplayName("Stored refresh token survives simulated Render restart and invalid_grant is recoverable via reauthorization")
    @SuppressWarnings("unchecked")
    void restartPersistenceAndExpiredRefreshTokenRecovery() throws Exception {
        AppSettingRepository settingRepo = mock(AppSettingRepository.class);
        Map<String, AppSetting> dbStore = new HashMap<>();
        when(settingRepo.save(any(AppSetting.class))).thenAnswer(inv -> {
            AppSetting s = inv.getArgument(0);
            dbStore.put(s.getKey(), s);
            return s;
        });
        when(settingRepo.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(dbStore.get(inv.getArgument(0))));

        GmailOAuthService instance1 = new GmailOAuthService();
        ReflectionTestUtils.setField(instance1, "appSettingRepository", settingRepo);
        ReflectionTestUtils.setField(instance1, "mailEnabled", true);
        ReflectionTestUtils.setField(instance1, "clientId", "client-id.apps.googleusercontent.com");
        ReflectionTestUtils.setField(instance1, "clientSecret", "client-secret-value");
        ReflectionTestUtils.setField(instance1, "redirectUri", "https://fleetops-backend-q27d.onrender.com/api/admin/email/oauth/callback");
        ReflectionTestUtils.setField(instance1, "senderEmail", "sender@gmail.com");
        ReflectionTestUtils.setField(instance1, "encryptionSeedSecret", "StableProductionJwtSecretForRestartTest64CharsMinimumLength123456!");

        dbStore.put("gmail_oauth_refresh_token_enc", AppSetting.builder()
                .key("gmail_oauth_refresh_token_enc")
                .value(instance1.encryptSecret("1//persisted-across-restart"))
                .build());

        // Simulate Render container restart: fresh GmailOAuthService bean reading from Neon app_settings
        GmailOAuthService restarted = new GmailOAuthService();
        ReflectionTestUtils.setField(restarted, "appSettingRepository", settingRepo);
        ReflectionTestUtils.setField(restarted, "mailEnabled", true);
        ReflectionTestUtils.setField(restarted, "clientId", "client-id.apps.googleusercontent.com");
        ReflectionTestUtils.setField(restarted, "clientSecret", "client-secret-value");
        ReflectionTestUtils.setField(restarted, "redirectUri", "https://fleetops-backend-q27d.onrender.com/api/admin/email/oauth/callback");
        ReflectionTestUtils.setField(restarted, "senderEmail", "sender@gmail.com");
        ReflectionTestUtils.setField(restarted, "encryptionSeedSecret", "StableProductionJwtSecretForRestartTest64CharsMinimumLength123456!");

        assertTrue(restarted.isReady());
        assertEquals("1//persisted-across-restart", restarted.resolveRefreshToken());
        assertEquals("DATABASE", restarted.getStatus().getRefreshTokenSource());
        assertEquals("CONNECTED", restarted.getStatus().getAuthorizationStatus());

        // Simulate expired/revoked refresh token (invalid_grant) during access-token generation
        ReflectionTestUtils.invokeMethod(restarted, "handleAccessTokenRefreshFailure",
                new java.io.IOException("400 Bad Request: invalid_grant (Token has been expired or revoked.)"));
        assertFalse(restarted.isReady());
        assertEquals("REAUTHORIZATION_REQUIRED", restarted.getStatus().getAuthorizationStatus());
        assertTrue(restarted.getStatus().getLastError().contains("invalid_grant"));

        // Re-authorizing via OAuth callback recovers cleanly
        GmailOAuthService.OAuthAuthorizationInit init = restarted.createAuthorizationUrl("admin@fleetops.com");
        String state = Arrays.stream(URI.create(init.getAuthorizationUrl()).getQuery().split("&"))
                .filter(p -> p.startsWith("state="))
                .map(p -> p.substring(6))
                .findFirst()
                .orElseThrow();

        HttpClient mockHttp = mock(HttpClient.class);
        HttpResponse<String> mockResp = mock(HttpResponse.class);
        when(mockResp.statusCode()).thenReturn(200);
        when(mockResp.body()).thenReturn("""
                {
                  "access_token": "ya29.recovered-token",
                  "expires_in": 3599,
                  "refresh_token": "1//new-valid-refresh-token",
                  "scope": "https://www.googleapis.com/auth/gmail.send",
                  "token_type": "Bearer"
                }
                """);
        when(mockHttp.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(mockResp);
        restarted.setHttpClientForTesting(mockHttp);

        GmailOAuthService.OAuthCallbackResult res = restarted.handleAuthorizationCallback("auth-code", state, null);
        assertTrue(res.isAuthorized());
        assertTrue(restarted.isReady());
        assertEquals("CONNECTED", restarted.getStatus().getAuthorizationStatus());
        assertEquals("1//new-valid-refresh-token", restarted.resolveRefreshToken());
    }

    @Test
    @DisplayName("Invalid recipient email fails validation before invoking Gmail API")
    void invalidRecipientEmailFailsCleanly() {
        GmailOAuthService oauth = createReadyOAuthService();
        GmailApiEmailService service = new GmailApiEmailService(oauth);
        AtomicInteger calls = new AtomicInteger(0);
        service.setMessageSenderForTesting((creds, msg) -> {
            calls.incrementAndGet();
            return new Message().setId("should-not-send");
        });

        EmailTemplateService.RenderedEmail rendered = new EmailTemplateService.RenderedEmail("Subj", "<p>Hi</p>", "Hi");
        assertThrows(IllegalArgumentException.class, () -> service.sendEmail("not-an-email", "FleetOps", rendered));
        assertThrows(IllegalArgumentException.class, () -> service.sendEmail("   ", "FleetOps", rendered));
        assertEquals(0, calls.get());
    }
}
