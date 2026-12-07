package com.fleetops.controller;

import com.fleetops.config.CorsConfig;
import com.fleetops.dto.AccountSecurityDtos.*;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.model.UserSession;
import com.fleetops.repository.UserRepository;
import com.fleetops.repository.UserSessionRepository;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.AccountSecurityService;
import com.fleetops.service.AuditLogService;
import com.fleetops.service.AuthService;
import com.fleetops.service.SystemSettingsService;
import com.fleetops.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AuthController.class,
        UserController.class,
        SystemSettingsController.class,
        AuditLogController.class
})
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
        "fleetops.jwt.expiration=3600000"
})
class ProfileSecurityWebMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private AuthService authService;
    @MockitoBean private AccountSecurityService accountSecurityService;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private UserSessionRepository userSessionRepository;
    @MockitoBean private UserService userService;
    @MockitoBean private SystemSettingsService systemSettingsService;
    @MockitoBean private AuditLogService auditLogService;

    private String adminToken;
    private String dispatcherToken;

    @BeforeEach
    void setup() {
        User admin = User.builder()
                .id("USR-ADM1").email("admin@fleetops.com").password("x")
                .role(Role.ADMIN).approvalStatus(UserApprovalStatus.APPROVED).active(true).tokenVersion(0L).build();
        User dispatcher = User.builder()
                .id("USR-DSP1").email("disp@fleetops.com").password("x")
                .role(Role.DISPATCHER).approvalStatus(UserApprovalStatus.APPROVED).active(true).tokenVersion(0L).build();

        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase("disp@fleetops.com")).thenReturn(Optional.of(dispatcher));

        UserSession activeAdminSession = UserSession.builder()
                .id("SES-ACTIVE1")
                .userId("USR-ADM1")
                .revoked(false)
                .expiresAt(LocalDateTime.now().plusHours(1))
                .lastActivityAt(LocalDateTime.now())
                .build();
        when(userSessionRepository.findByIdAndRevokedFalse("SES-ACTIVE1")).thenReturn(Optional.of(activeAdminSession));
        when(userSessionRepository.findByIdAndRevokedFalse("SES-REVOKED")).thenReturn(Optional.empty());

        adminToken = jwtUtil.generateToken(admin, "SES-ACTIVE1");
        dispatcherToken = jwtUtil.generateToken(dispatcher);
    }

    @Test
    void unauthenticatedRequestsToNewProfileSecurityEndpointsReturn401() throws Exception {
        mockMvc.perform(get("/api/auth/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/login-history")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/sessions")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/logout-other-sessions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/notification-preferences")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/2fa/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void revokedSessionTokenIsRejectedWith401() throws Exception {
        User admin = userRepository.findByEmailIgnoreCase("admin@fleetops.com").orElseThrow();
        String revokedSessionToken = jwtUtil.generateToken(admin, "SES-REVOKED");

        mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + revokedSessionToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedAdminProfileSessionsPreferencesAndTwoFactorEndpointsWork() throws Exception {
        when(authService.getCurrentUser("admin@fleetops.com")).thenReturn(UserDTO.builder()
                .id("USR-ADM1")
                .name("FleetOps Admin")
                .email("admin@fleetops.com")
                .role(Role.ADMIN)
                .active(true)
                .build());

        mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("admin@fleetops.com"));

        when(accountSecurityService.getSessionActivity("admin@fleetops.com", "SES-ACTIVE1"))
                .thenReturn(SessionActivityResponse.builder()
                        .activeSessionCount(2)
                        .currentSessionId("SES-ACTIVE1")
                        .activeSessions(List.of())
                        .recentLoginHistory(List.of())
                        .build());

        mockMvc.perform(get("/api/auth/sessions").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeSessionCount").value(2))
                .andExpect(jsonPath("$.data.currentSessionId").value("SES-ACTIVE1"));

        when(accountSecurityService.logoutOtherSessions("admin@fleetops.com", "SES-ACTIVE1"))
                .thenReturn(LogoutOtherSessionsResponse.builder()
                        .revokedCount(1).activeSessionCount(1).currentSessionPreserved(true).message("Done").build());

        mockMvc.perform(post("/api/auth/logout-other-sessions").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revokedCount").value(1));

        when(accountSecurityService.updateNotificationPreferences(eq("admin@fleetops.com"), any()))
                .thenReturn(NotificationPreferencesDto.builder()
                        .emailSecurityAlerts(false)
                        .accountActivityNotifications(true)
                        .systemNotifications(true)
                        .operationalNotifications(true)
                        .emailDeliveryConfigured(true)
                        .build());

        mockMvc.perform(put("/api/auth/notification-preferences")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailSecurityAlerts\":false,\"accountActivityNotifications\":true,\"systemNotifications\":true,\"operationalNotifications\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailSecurityAlerts").value(false));

        when(accountSecurityService.getTwoFactorStatus("admin@fleetops.com"))
                .thenReturn(TwoFactorStatusDto.builder().enabled(false).emailConfigured(true).otpPending(false).build());

        mockMvc.perform(get("/api/auth/2fa/status").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.emailConfigured").value(true));

        // Role isolation: dispatcher still blocked from admin-only endpoints
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/settings").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/audit-logs").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void staleSessionLastActivityTouchFailureDoesNotRejectVerifiedSession() throws Exception {
        User admin = userRepository.findByEmailIgnoreCase("admin@fleetops.com").orElseThrow();
        UserSession staleSession = UserSession.builder()
                .id("SES-STALE1")
                .userId("USR-ADM1")
                .revoked(false)
                .expiresAt(LocalDateTime.now().plusHours(1))
                .lastActivityAt(LocalDateTime.now().minusMinutes(5))
                .build();
        when(userSessionRepository.findByIdAndRevokedFalse("SES-STALE1")).thenReturn(Optional.of(staleSession));
        when(userSessionRepository.save(any(UserSession.class)))
                .thenThrow(new RuntimeException("Transient DB write timeout"));
        when(authService.getCurrentUser("admin@fleetops.com")).thenReturn(UserDTO.builder()
                .id("USR-ADM1")
                .name("FleetOps Admin")
                .email("admin@fleetops.com")
                .role(Role.ADMIN)
                .active(true)
                .build());

        String staleToken = jwtUtil.generateToken(admin, "SES-STALE1");
        mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + staleToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("admin@fleetops.com"));
    }
}
