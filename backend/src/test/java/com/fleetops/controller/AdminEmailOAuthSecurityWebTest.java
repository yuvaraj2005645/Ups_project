package com.fleetops.controller;

import com.fleetops.config.CorsConfig;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.EmailTemplateService;
import com.fleetops.service.GmailApiEmailService;
import com.fleetops.service.GmailOAuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = AdminEmailOAuthController.class)
@Import({
        SecurityConfig.class,
        JwtAuthFilter.class,
        JwtUtil.class,
        UserDetailsServiceImpl.class,
        GlobalExceptionHandler.class,
        CorsConfig.class
})
@TestPropertySource(properties = {
        "fleetops.jwt.secret=TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!",
        "fleetops.jwt.expiration=3600000",
        "fleetops.app.base-url=https://fleetops-frontend-nine.vercel.app"
})
class AdminEmailOAuthSecurityWebTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private GmailOAuthService gmailOAuthService;
    @MockitoBean private GmailApiEmailService gmailApiEmailService;
    @MockitoBean private EmailTemplateService emailTemplateService;

    private String adminToken;
    private String dispatcherToken;

    @BeforeEach
    void setUp() {
        User admin = User.builder()
                .id("USR-1").name("Admin").email("admin@fleetops.com").password("x")
                .role(Role.ADMIN).approvalStatus(UserApprovalStatus.APPROVED).active(true).build();
        User disp = User.builder()
                .id("USR-2").name("Dispatcher").email("disp@fleetops.com").password("x")
                .role(Role.DISPATCHER).approvalStatus(UserApprovalStatus.APPROVED).active(true).build();

        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase("disp@fleetops.com")).thenReturn(Optional.of(disp));

        adminToken = jwtUtil.generateToken(admin);
        dispatcherToken = jwtUtil.generateToken(disp);
    }

    @Test
    void onlyAdminsCanCheckStatusOrInitiateAuthorization() throws Exception {
        mockMvc.perform(get("/api/admin/email/oauth/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/email/oauth/authorize")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/email/oauth/status").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/email/oauth/authorize").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/email/oauth/test").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());

        when(gmailOAuthService.getStatus()).thenReturn(GmailOAuthService.GmailOAuthStatus.builder()
                .enabled(true).configured(true).senderEmail("sender@gmail.com").build());

        mockMvc.perform(get("/api/admin/email/oauth/status").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.configured").value(true));
    }

    @Test
    void callbackValidatesCsrfStateAndRejectsInvalidRequests() throws Exception {
        when(gmailOAuthService.handleAuthorizationCallback("bad-code", "invalid-state", null))
                .thenThrow(new BusinessRuleException("Invalid or expired OAuth state parameter."));

        mockMvc.perform(get("/api/admin/email/oauth/callback")
                        .param("code", "bad-code")
                        .param("state", "invalid-state"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Gmail Authorization Failed")));

        when(gmailOAuthService.handleAuthorizationCallback("good-code", "valid-state", null))
                .thenReturn(GmailOAuthService.OAuthCallbackResult.builder()
                        .authorized(true)
                        .message("Gmail API OAuth2 authorization succeeded.")
                        .senderEmail("kanishkarr65@gmail.com")
                        .build());

        mockMvc.perform(get("/api/admin/email/oauth/callback")
                        .param("code", "good-code")
                        .param("state", "valid-state"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Gmail API Authorized")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("https://fleetops-frontend-nine.vercel.app/settings")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("FLEETOPS_GMAIL_OAUTH_RESULT")));
    }

    @Test
    @DisplayName("Admin test-email endpoint sends diagnostic email via Gmail API without exposing secrets")
    void adminCanSendDiagnosticTestEmail() throws Exception {
        when(gmailOAuthService.getSenderEmail()).thenReturn("sender@gmail.com");
        when(emailTemplateService.buildSecurityAlertEmail(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(new EmailTemplateService.RenderedEmail("Diagnostic", "<p>OK</p>", "OK"));
        when(gmailApiEmailService.sendEmail(
                org.mockito.ArgumentMatchers.eq("admin@fleetops.com"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn("gmail-test-msg-42");

        mockMvc.perform(post("/api/admin/email/oauth/test")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json")
                        .content("{\"toEmail\":\"admin@fleetops.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.sent").value(true))
                .andExpect(jsonPath("$.data.messageId").value("gmail-test-msg-42"))
                .andExpect(jsonPath("$.data.recipient").value("admin@fleetops.com"));
    }
}
