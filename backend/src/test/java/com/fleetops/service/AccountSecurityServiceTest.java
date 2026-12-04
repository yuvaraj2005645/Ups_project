package com.fleetops.service;

import com.fleetops.dto.AccountSecurityDtos.*;
import com.fleetops.dto.LoginRequest;
import com.fleetops.dto.LoginResponse;
import com.fleetops.dto.UpdateUserRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import com.fleetops.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountSecurityServiceTest {

    private UserRepository userRepository;
    private UserLoginHistoryRepository loginHistoryRepository;
    private UserSessionRepository sessionRepository;
    private UserNotificationPreferenceRepository preferenceRepository;
    private PasswordEncoder passwordEncoder;
    private JwtUtil jwtUtil;
    private EmailService emailService;
    private AuditLogService auditLogService;
    private AccountSecurityService securityService;

    private User adminUser;

    @BeforeEach
    void setup() {
        userRepository = mock(UserRepository.class);
        loginHistoryRepository = mock(UserLoginHistoryRepository.class);
        sessionRepository = mock(UserSessionRepository.class);
        preferenceRepository = mock(UserNotificationPreferenceRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);
        jwtUtil.init();
        emailService = mock(EmailService.class);
        auditLogService = mock(AuditLogService.class);

        securityService = new AccountSecurityService(
                userRepository,
                loginHistoryRepository,
                sessionRepository,
                preferenceRepository,
                passwordEncoder,
                jwtUtil,
                emailService,
                auditLogService
        );

        adminUser = User.builder()
                .id("USR-ADM1")
                .name("Fleet Admin")
                .email("admin@fleetops.com")
                .password(passwordEncoder.encode("Current#123"))
                .role(Role.ADMIN)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .createdAt(LocalDateTime.now().minusDays(30))
                .build();
    }

    @Test
    void sessionTrackingAndLogoutOtherDevicesPreservesCurrentSession() {
        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AccountSecurityService.ClientMetadata meta = new AccountSecurityService.ClientMetadata(
                "203.0.113.10",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/130.0",
                "Google Chrome on Windows",
                null
        );
        String sessionId = securityService.startSessionAndRecordSuccess(adminUser, meta);

        assertNotNull(sessionId);
        assertEquals("203.0.113.10", adminUser.getLastLoginIp());
        assertEquals("Google Chrome on Windows", adminUser.getLastLoginDevice());
        verify(sessionRepository).save(any(UserSession.class));
        verify(loginHistoryRepository).save(any(UserLoginHistory.class));

        when(sessionRepository.revokeOtherSessions(eq("USR-ADM1"), eq(sessionId), any(LocalDateTime.class))).thenReturn(2);
        when(sessionRepository.countByUserIdAndRevokedFalseAndExpiresAtAfter(eq("USR-ADM1"), any(LocalDateTime.class)))
                .thenReturn(1L);
        when(preferenceRepository.findById("USR-ADM1")).thenReturn(Optional.empty());

        LogoutOtherSessionsResponse resp = securityService.logoutOtherSessions("admin@fleetops.com", sessionId);

        assertEquals(2, resp.getRevokedCount());
        assertEquals(1L, resp.getActiveSessionCount());
        assertTrue(resp.isCurrentSessionPreserved());
        verify(emailService).sendSecurityAlertEmailAsync(eq("admin@fleetops.com"), eq("Fleet Admin"), anyString(), anyString());
    }

    @Test
    void twoFactorSetupVerifyAndDisableFlowWorksEndToEnd() {
        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.isConfigured()).thenReturn(true);

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        doNothing().when(emailService).sendTwoFactorOtpEmail(eq("admin@fleetops.com"), otpCaptor.capture(), anyString());

        TwoFactorSetupResponse setupRes = securityService.initiateTwoFactorSetup("admin@fleetops.com");
        assertEquals("EMAIL_OTP", setupRes.getMethod());
        String sentOtp = otpCaptor.getValue();
        assertTrue(sentOtp.matches("^[0-9]{6}$"));
        assertNotEquals(sentOtp, adminUser.getTwoFactorOtpHash());

        assertThrows(BusinessRuleException.class,
                () -> securityService.verifyAndEnableTwoFactor("admin@fleetops.com", "000000".equals(sentOtp) ? "111111" : "000000"));
        assertEquals(1, adminUser.getTwoFactorOtpAttempts());

        TwoFactorStatusDto enabled = securityService.verifyAndEnableTwoFactor("admin@fleetops.com", sentOtp);
        assertTrue(enabled.isEnabled());
        assertEquals("EMAIL_OTP", enabled.getMethod());
        assertNull(adminUser.getTwoFactorOtpHash());

        assertThrows(BusinessRuleException.class,
                () -> securityService.disableTwoFactor("admin@fleetops.com", "WrongPass#99"));
        TwoFactorStatusDto disabled = securityService.disableTwoFactor("admin@fleetops.com", "Current#123");
        assertFalse(disabled.isEnabled());
        assertNull(disabled.getMethod());
    }

    @Test
    void authLoginEnforcesTwoFactorChallengeWhenEnabled() {
        adminUser.setTwoFactorEnabled(true);
        adminUser.setTwoFactorMethod("EMAIL_OTP");

        DriverRepository driverRepo = mock(DriverRepository.class);
        PasswordResetVerificationRepository prvRepo = mock(PasswordResetVerificationRepository.class);
        UserService userService = new UserService(userRepository, passwordEncoder, auditLogService);
        AuthService authService = new AuthService(userRepository, driverRepo, prvRepo, passwordEncoder, jwtUtil, userService, emailService);
        ReflectionTestUtils.setField(authService, "accountSecurityService", securityService);
        ReflectionTestUtils.setField(authService, "auditLogService", auditLogService);

        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.isConfigured()).thenReturn(true);

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        doNothing().when(emailService).sendTwoFactorOtpEmail(eq("admin@fleetops.com"), otpCaptor.capture(), anyString());

        LoginResponse challenge = authService.login(new LoginRequest("admin@fleetops.com", "Current#123"));
        assertTrue(challenge.isTwoFactorRequired());
        assertNull(challenge.getToken());

        LoginResponse verified = authService.login(LoginRequest.builder()
                .email("admin@fleetops.com")
                .password("Current#123")
                .otp(otpCaptor.getValue())
                .build());
        assertFalse(verified.isTwoFactorRequired());
        assertNotNull(verified.getToken());
        assertNotNull(verified.getSessionId());
    }

    @Test
    void changePasswordAndProfileUpdateValidateStrictly() {
        DriverRepository driverRepo = mock(DriverRepository.class);
        PasswordResetVerificationRepository prvRepo = mock(PasswordResetVerificationRepository.class);
        UserService userService = new UserService(userRepository, passwordEncoder, auditLogService);
        AuthService authService = new AuthService(userRepository, driverRepo, prvRepo, passwordEncoder, jwtUtil, userService, emailService);
        ReflectionTestUtils.setField(authService, "accountSecurityService", securityService);
        ReflectionTestUtils.setField(authService, "auditLogService", auditLogService);

        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        // Reject weak password, identical password, and wrong current password
        assertThrows(BusinessRuleException.class,
                () -> authService.changePassword("admin@fleetops.com", "Current#123", "weakpass"));
        assertThrows(BusinessRuleException.class,
                () -> authService.changePassword("admin@fleetops.com", "Current#123", "Current#123"));
        assertThrows(BusinessRuleException.class,
                () -> authService.changePassword("admin@fleetops.com", "Wrong#123", "StrongNew#456"));

        authService.changePassword("admin@fleetops.com", "Current#123", "StrongNew#456");
        assertEquals(1L, adminUser.getTokenVersion());
        verify(sessionRepository).revokeAllSessions(eq("USR-ADM1"), any(LocalDateTime.class));

        // Profile photo & phone validation
        assertThrows(BusinessRuleException.class, () -> authService.updateProfile(
                "admin@fleetops.com", UpdateUserRequest.builder().profilePicture("not-an-image").build()));
        assertThrows(BusinessRuleException.class, () -> authService.updateProfile(
                "admin@fleetops.com", UpdateUserRequest.builder().phone("abc").build()));

        var updated = authService.updateProfile("admin@fleetops.com", UpdateUserRequest.builder()
                .name("Fleet Super Admin")
                .phone("+91 98765 43210")
                .profilePicture("data:image/png;base64,iVBORw0KGgo=")
                .build());
        assertEquals("Fleet Super Admin", updated.getName());
        assertEquals("+91 98765 43210", updated.getPhone());
        assertEquals("data:image/png;base64,iVBORw0KGgo=", updated.getProfilePicture());
        assertEquals(Role.ADMIN, updated.getRole());
    }

    @Test
    void notificationPreferencesFilterNotificationsAndPersist() {
        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
        when(preferenceRepository.save(any(UserNotificationPreference.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.isConfigured()).thenReturn(true);

        NotificationPreferencesDto updated = securityService.updateNotificationPreferences(
                "admin@fleetops.com",
                NotificationPreferencesDto.builder()
                        .emailSecurityAlerts(false)
                        .accountActivityNotifications(true)
                        .systemNotifications(false)
                        .operationalNotifications(true)
                        .build()
        );
        assertFalse(updated.isEmailSecurityAlerts());
        assertFalse(updated.isSystemNotifications());

        NotificationRepository notifRepo = mock(NotificationRepository.class);
        NotificationService notificationService = new NotificationService(notifRepo);
        ReflectionTestUtils.setField(notificationService, "userRepository", userRepository);
        ReflectionTestUtils.setField(notificationService, "preferenceRepository", preferenceRepository);

        UserNotificationPreference savedPref = UserNotificationPreference.builder()
                .userId("USR-ADM1")
                .emailSecurityAlerts(false)
                .accountActivityNotifications(true)
                .systemNotifications(false)
                .operationalNotifications(true)
                .build();
        when(preferenceRepository.findById("USR-ADM1")).thenReturn(Optional.of(savedPref));

        Notification sysNotif = notificationService.addNotification(
                NotificationType.VEHICLE_MAINTENANCE, "Maint", "Check vehicle", "VH-1", "USR-ADM1");
        assertNull(sysNotif);
        verify(notifRepo, never()).save(any());

        when(notifRepo.findVisibleToUser("USR-ADM1", "admin@fleetops.com")).thenReturn(List.of(
                Notification.builder().id("N1").type(NotificationType.VEHICLE_MAINTENANCE).title("Sys").build(),
                Notification.builder().id("N2").type(NotificationType.NEW_SHIPMENT).title("Ops").build()
        ));
        List<Notification> visible = notificationService.getAll("admin@fleetops.com");
        assertEquals(1, visible.size());
        assertEquals("N2", visible.get(0).getId());
    }
}
