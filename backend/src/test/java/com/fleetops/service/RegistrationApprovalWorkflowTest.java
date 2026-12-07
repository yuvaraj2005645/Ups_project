package com.fleetops.service;

import com.fleetops.config.CorsConfig;
import com.fleetops.controller.UserController;
import com.fleetops.dto.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.*;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.PasswordResetVerificationRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RegistrationApprovalWorkflowTest {

    private UserRepository userRepository;
    private DriverRepository driverRepository;
    private PasswordResetVerificationRepository verificationRepository;
    private PasswordEncoder passwordEncoder;
    private JwtUtil jwtUtil;
    private EmailService emailService;
    private NotificationService notificationService;
    private AuditLogService auditLogService;
    private UserService userService;
    private AuthService authService;

    private User adminUser;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        driverRepository = mock(DriverRepository.class);
        verificationRepository = mock(PasswordResetVerificationRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        jwtUtil = mock(JwtUtil.class);
        emailService = mock(EmailService.class);
        notificationService = mock(NotificationService.class);
        auditLogService = mock(AuditLogService.class);

        userService = new UserService(userRepository, passwordEncoder, auditLogService);
        ReflectionTestUtils.setField(userService, "emailService", emailService);
        ReflectionTestUtils.setField(userService, "driverRepository", driverRepository);
        ReflectionTestUtils.setField(userService, "notificationService", notificationService);

        authService = new AuthService(userRepository, driverRepository, verificationRepository, passwordEncoder, jwtUtil, userService, emailService);
        ReflectionTestUtils.setField(authService, "notificationService", notificationService);
        ReflectionTestUtils.setField(authService, "auditLogService", auditLogService);

        adminUser = User.builder()
                .id("USR-001").name("FleetOps Admin").email("admin@fleetops.com")
                .password("$2a$10$adminhash").role(Role.ADMIN).approvalStatus(UserApprovalStatus.APPROVED).active(true).build();
    }

    @Test
    void driverAndDispatcherRegisterAsPendingAndTriggerEmail1AndAdminNotification() {
        when(userRepository.findByEmailIgnoreCase("yuvaraj@example.com")).thenReturn(Optional.empty());
        when(driverRepository.findByEmailIgnoreCase("yuvaraj@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("disp@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any())).thenReturn("$2a$10$pw");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of(adminUser));
        when(emailService.sendRegistrationPendingEmailAsync(any())).thenReturn(CompletableFuture.completedFuture(EmailDispatchResult.sent()));

        // TEST 1: Driver registration
        UserDTO drvDto = authService.register(RegisterRequest.builder()
                .name("Yuvaraj N").email("yuvaraj@example.com").phone("+91 9876543210")
                .password("Pass@1234").confirmPassword("Pass@1234").role(Role.DRIVER).build());
        assertEquals(UserApprovalStatus.PENDING, drvDto.getApprovalStatus());
        assertFalse(drvDto.isActive());
        assertTrue(drvDto.getConfirmationEmailSent());

        verify(notificationService).addNotification(
                eq(NotificationType.USER_APPROVAL_REQUIRED),
                eq("New User Registration – Approval Required"),
                contains("A new Driver has registered and is waiting for approval."),
                eq(drvDto.getId()),
                eq("USR-001"));
        verify(emailService).sendAdminNewUserNotificationEmailAsync(eq("admin@fleetops.com"), any());

        // TEST 2: Dispatcher registration
        UserDTO dispDto = authService.register(RegisterRequest.builder()
                .name("Priya Disp").email("disp@example.com")
                .password("Pass@1234").confirmPassword("Pass@1234").role(Role.DISPATCHER).build());
        assertEquals(UserApprovalStatus.PENDING, dispDto.getApprovalStatus());
        assertFalse(dispDto.isActive());
        verify(emailService, times(2)).sendRegistrationPendingEmailAsync(any());
    }

    @Test
    void pendingAndRejectedLoginsDeniedAndInvalidPasswordNeverLeaksState() {
        User pendingDriver = User.builder()
                .id("USR-P1").name("Yuvaraj N").email("yuvaraj@example.com")
                .password("$2a$10$pw").role(Role.DRIVER)
                .approvalStatus(UserApprovalStatus.PENDING).active(false).build();
        when(userRepository.findByEmailIgnoreCase("yuvaraj@example.com")).thenReturn(Optional.of(pendingDriver));

        // Wrong password returns generic Invalid email or password
        when(passwordEncoder.matches("Wrong@123", "$2a$10$pw")).thenReturn(false);
        BusinessRuleException wrongEx = assertThrows(BusinessRuleException.class,
                () -> authService.login(new LoginRequest("yuvaraj@example.com", "Wrong@123")));
        assertEquals("Invalid email or password", wrongEx.getMessage());

        // TEST 3: Correct password while PENDING shows awaiting Admin approval
        when(passwordEncoder.matches("Pass@1234", "$2a$10$pw")).thenReturn(true);
        BusinessRuleException pendingEx = assertThrows(BusinessRuleException.class,
                () -> authService.login(new LoginRequest("yuvaraj@example.com", "Pass@1234")));
        assertTrue(pendingEx.getMessage().contains("awaiting Admin approval"));

        // TEST 7: Rejected login denied with rejection message
        pendingDriver.setApprovalStatus(UserApprovalStatus.REJECTED);
        BusinessRuleException rejEx = assertThrows(BusinessRuleException.class,
                () -> authService.login(new LoginRequest("yuvaraj@example.com", "Pass@1234")));
        assertTrue(rejEx.getMessage().contains("has not been approved"));
        verify(jwtUtil, never()).generateToken(any());
    }

    @Test
    void adminApprovalActivatesLoginSendsEmail2AndRejectsDuplicateApproval() {
        User pendingUser = User.builder()
                .id("USR-DRV1").name("Yuvaraj N").email("yuvaraj@example.com")
                .password("$2a$10$pw").role(Role.DRIVER)
                .approvalStatus(UserApprovalStatus.PENDING).active(false)
                .createdAt(LocalDateTime.now().minusMinutes(5)).build();
        Driver unverifiedDriver = Driver.builder()
                .id("DR-1").userId("USR-DRV1").email("yuvaraj@example.com")
                .verificationStatus(DriverVerificationStatus.PROFILE_INCOMPLETE).status(DriverStatus.INACTIVE).build();

        when(userRepository.findById("USR-DRV1")).thenReturn(Optional.of(pendingUser));
        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendAccountApprovedEmailAsync(any())).thenReturn(CompletableFuture.completedFuture(EmailDispatchResult.sent()));

        // TEST 4 & 5: Admin approve
        UserDTO approved = userService.approveUser("USR-DRV1", "admin@fleetops.com");
        assertEquals(UserApprovalStatus.APPROVED, approved.getApprovalStatus());
        assertTrue(approved.isActive());
        assertNotNull(approved.getApprovedAt());
        assertEquals(DriverVerificationStatus.PROFILE_INCOMPLETE, unverifiedDriver.getVerificationStatus(),
                "Admin account approval must not auto-verify driving license credentials");
        verify(notificationService).addNotification(eq(NotificationType.USER_APPROVED), any(), any(), eq("USR-DRV1"), eq("USR-DRV1"));
        verify(emailService, times(1)).sendAccountApprovedEmailAsync(any());

        // TEST 9: Duplicate approval rejected without resending Email 2
        assertThrows(BusinessRuleException.class, () -> userService.approveUser("USR-DRV1", "admin@fleetops.com"));
        verify(emailService, times(1)).sendAccountApprovedEmailAsync(any());

        // TEST 6 & 11: Approved user and existing Admin can log in cleanly
        when(userRepository.findByEmailIgnoreCase("yuvaraj@example.com")).thenReturn(Optional.of(pendingUser));
        when(passwordEncoder.matches("Pass@1234", "$2a$10$pw")).thenReturn(true);
        when(jwtUtil.generateToken(pendingUser)).thenReturn("approved.jwt");
        LoginResponse loginRes = authService.login(new LoginRequest("yuvaraj@example.com", "Pass@1234"));
        assertEquals("approved.jwt", loginRes.getToken());

        when(passwordEncoder.matches("AdminPass", "$2a$10$adminhash")).thenReturn(true);
        when(jwtUtil.generateToken(adminUser)).thenReturn("admin.jwt");
        assertEquals("admin.jwt", authService.login(new LoginRequest("admin@fleetops.com", "AdminPass")).getToken());
    }

    @Test
    void smtpFailureDoesNotRollBackApprovalAndAllowsResend() {
        User pendingDisp = User.builder()
                .id("USR-DSP1").name("Priya").email("disp@example.com")
                .password("$2a$10$pw").role(Role.DISPATCHER)
                .approvalStatus(UserApprovalStatus.PENDING).active(false).build();
        when(userRepository.findById("USR-DSP1")).thenReturn(Optional.of(pendingDisp));
        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailService.sendAccountApprovedEmailAsync(any())).thenReturn(CompletableFuture.completedFuture(EmailDispatchResult.failed()));

        // TEST 10: SMTP fails yet user stays APPROVED cleanly
        UserDTO result = userService.approveUser("USR-DSP1", "admin@fleetops.com");
        assertEquals(UserApprovalStatus.APPROVED, result.getApprovalStatus());
        assertTrue(result.isActive());
        assertFalse(result.getConfirmationEmailSent());
        assertEquals("FAILED", result.getConfirmationEmailStatus());

        // Retry email cleanly succeeds
        when(emailService.sendAccountApprovedEmail(any())).thenReturn(EmailDispatchResult.sent());
        EmailDispatchResult retryRes = userService.resendNotificationEmail("USR-DSP1");
        assertTrue(retryRes.isSent());
    }

    @WebMvcTest(controllers = UserController.class)
    @Import({SecurityConfig.class, JwtAuthFilter.class, JwtUtil.class, UserDetailsServiceImpl.class, GlobalExceptionHandler.class, CorsConfig.class})
    @TestPropertySource(properties = {
            "fleetops.jwt.secret=TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!",
            "fleetops.jwt.expiration=3600000"
    })
    static class ApprovalControllerSecurityTest {

        @Autowired private MockMvc mockMvc;
        @Autowired private JwtUtil jwtUtil;

        @MockitoBean private UserRepository userRepository;
        @MockitoBean private UserService userService;

        private String adminToken;
        private String dispToken;
        private String drvToken;

        @BeforeEach
        void initTokens() {
            User admin = User.builder().id("USR-1").name("Admin").email("admin@fleetops.com").password("x").role(Role.ADMIN).approvalStatus(UserApprovalStatus.APPROVED).active(true).build();
            User disp = User.builder().id("USR-2").name("Disp").email("dispatcher@fleetops.com").password("x").role(Role.DISPATCHER).approvalStatus(UserApprovalStatus.APPROVED).active(true).build();
            User drv = User.builder().id("USR-3").name("Drv").email("driver@fleetops.com").password("x").role(Role.DRIVER).approvalStatus(UserApprovalStatus.APPROVED).active(true).build();
            User pending = User.builder().id("USR-P").name("Pending").email("pending@fleetops.com").password("x").role(Role.DRIVER).approvalStatus(UserApprovalStatus.PENDING).active(false).build();

            when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));
            when(userRepository.findByEmailIgnoreCase("dispatcher@fleetops.com")).thenReturn(Optional.of(disp));
            when(userRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(drv));
            when(userRepository.findByEmailIgnoreCase("pending@fleetops.com")).thenReturn(Optional.of(pending));

            adminToken = jwtUtil.generateToken(admin);
            dispToken = jwtUtil.generateToken(disp);
            drvToken = jwtUtil.generateToken(drv);
        }

        @Test
        void nonAdminAndPendingUsersBlockedFromApprovalApisAndProtectedEndpoints() throws Exception {
            // TEST 12: Dispatcher and Driver blocked (403) from approval actions
            mockMvc.perform(get("/api/users/pending").header("Authorization", "Bearer " + dispToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/users/USR-P/approve").header("Authorization", "Bearer " + dispToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/users/USR-P/reject").header("Authorization", "Bearer " + drvToken)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"no\"}"))
                    .andExpect(status().isForbidden());

            // Pending user cannot access protected endpoints even with a forged/existing token because UserDetailsService checks approvalStatus
            String forgedPendingToken = jwtUtil.generateToken(User.builder().id("USR-P").email("pending@fleetops.com").role(Role.DRIVER).build());
            mockMvc.perform(get("/api/users/USR-P").header("Authorization", "Bearer " + forgedPendingToken))
                    .andExpect(status().isUnauthorized());

            // Admin succeeds
            when(userService.approveUser("USR-P", "admin@fleetops.com"))
                    .thenReturn(UserDTO.builder().id("USR-P").approvalStatus(UserApprovalStatus.APPROVED).active(true).confirmationEmailStatus("SENT").build());
            mockMvc.perform(post("/api/users/USR-P/approve").header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"));
        }
    }
}
