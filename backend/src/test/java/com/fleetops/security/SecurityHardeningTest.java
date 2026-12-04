package com.fleetops.security;

import com.fleetops.config.CorsConfig;
import com.fleetops.controller.AuthController;
import com.fleetops.controller.DispatcherAiController;
import com.fleetops.controller.DriverPortalController;
import com.fleetops.controller.NotificationController;
import com.fleetops.controller.VehicleController;
import com.fleetops.controller.WarehouseController;
import com.fleetops.dto.LoginRequest;
import com.fleetops.dto.ResetPasswordRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import com.fleetops.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SecurityHardeningTest {

    @Test
    void loginRejectsHardcodedDefaultPasswordsWhenHashDoesNotMatchAndNeverOverwritesPassword() {
        UserRepository userRepo = mock(UserRepository.class);
        DriverRepository driverRepo = mock(DriverRepository.class);
        PasswordResetVerificationRepository verRepo = mock(PasswordResetVerificationRepository.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "TestOnlyStrongSecretKeyForFleetOpsSecuritySuite2026With64CharsMinimum!");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);
        jwtUtil.init();

        UserService userService = new UserService(userRepo, encoder, mock(AuditLogService.class));
        AuthService authService = new AuthService(userRepo, driverRepo, verRepo, encoder, jwtUtil, userService, mock(EmailService.class));

        String realEncoded = encoder.encode("MySecureRealPassword#99");
        User admin = User.builder()
                .id("USR-001")
                .email("admin@fleetops.com")
                .password(realEncoded)
                .role(Role.ADMIN)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .build();
        when(userRepo.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));

        assertThrows(BusinessRuleException.class, () ->
                authService.login(new LoginRequest("admin@fleetops.com", "admin@123456")));
        assertThrows(BusinessRuleException.class, () ->
                authService.login(new LoginRequest("admin@fleetops.com", "Admin@123")));
        assertEquals(realEncoded, admin.getPassword());
        verify(userRepo, never()).save(any());
    }

    @Test
    void passwordChangeAndResetAndRoleChangeIncrementTokenVersion() {
        UserRepository userRepo = mock(UserRepository.class);
        DriverRepository driverRepo = mock(DriverRepository.class);
        PasswordResetVerificationRepository verRepo = mock(PasswordResetVerificationRepository.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder();
        JwtUtil jwtUtil = new JwtUtil();
        UserService userService = new UserService(userRepo, encoder, mock(AuditLogService.class));
        AuthService authService = new AuthService(userRepo, driverRepo, verRepo, encoder, jwtUtil, userService, mock(EmailService.class));

        User user = User.builder()
                .id("USR-10")
                .email("disp@fleetops.com")
                .password(encoder.encode("OldPass#123"))
                .role(Role.DISPATCHER)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();
        when(userRepo.findByEmailIgnoreCase("disp@fleetops.com")).thenReturn(Optional.of(user));
        when(userRepo.findById("USR-10")).thenReturn(Optional.of(user));
        when(userRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        authService.changePassword("disp@fleetops.com", "OldPass#123", "NewPass#456");
        assertEquals(1L, user.getTokenVersion());

        userService.updateRole("USR-10", Role.ADMIN);
        assertEquals(2L, user.getTokenVersion());

        userService.deactivate("USR-10");
        assertEquals(3L, user.getTokenVersion());
        assertFalse(user.isActive());

        String resetToken = "valid-reset-token";
        PasswordResetVerification verification = PasswordResetVerification.builder()
                .id("PRV-1")
                .email("disp@fleetops.com")
                .verified(true)
                .used(false)
                .resetTokenHash(encoder.encode(resetToken))
                .resetTokenExpiresAt(LocalDateTime.now().plusMinutes(5))
                .build();
        when(verRepo.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("disp@fleetops.com"))
                .thenReturn(Optional.of(verification));

        authService.resetPassword(ResetPasswordRequest.builder()
                .email("disp@fleetops.com")
                .resetToken(resetToken)
                .newPassword("ResetPass#789")
                .build());
        assertEquals(4L, user.getTokenVersion());
    }

    @Test
    void broadcastNotificationReadReceiptIsPerUserAndDoesNotMutateGlobalRow() {
        NotificationRepository notifRepo = mock(NotificationRepository.class);
        NotificationReadReceiptRepository receiptRepo = mock(NotificationReadReceiptRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        NotificationService service = new NotificationService(notifRepo);
        ReflectionTestUtils.setField(service, "userRepository", userRepo);
        ReflectionTestUtils.setField(service, "readReceiptRepository", receiptRepo);

        User admin = User.builder().id("USR-1").email("admin@fleetops.com").role(Role.ADMIN).active(true).build();
        User disp = User.builder().id("USR-2").email("disp@fleetops.com").role(Role.DISPATCHER).active(true).build();
        Notification broadcast = Notification.builder()
                .id("NT-B1")
                .type(NotificationType.NEW_SHIPMENT)
                .title("Urgent Shipment")
                .userId(null)
                .read(false)
                .createdAt(LocalDateTime.now())
                .build();

        when(userRepo.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));
        when(userRepo.findByEmailIgnoreCase("disp@fleetops.com")).thenReturn(Optional.of(disp));
        when(notifRepo.findById("NT-B1")).thenReturn(Optional.of(broadcast));
        when(notifRepo.findVisibleToUser(anyString(), anyString())).thenReturn(List.of(broadcast));
        when(receiptRepo.existsByNotificationIdAndUserId("NT-B1", "USR-1")).thenReturn(false);
        when(receiptRepo.findByUserId("USR-1")).thenReturn(List.of(
                NotificationReadReceipt.builder().id("NR-1").notificationId("NT-B1").userId("USR-1").build()
        ));
        when(receiptRepo.findByUserId("USR-2")).thenReturn(List.of());

        Notification adminResult = service.markRead("NT-B1", "admin@fleetops.com");
        assertTrue(adminResult.isRead());
        assertFalse(broadcast.isRead(), "Global broadcast row must remain unread in DB");
        verify(notifRepo, never()).save(any());

        List<Notification> dispList = service.getAll("disp@fleetops.com");
        assertFalse(dispList.get(0).isRead(), "Other users must still see broadcast notification as unread");
    }

    @WebMvcTest(controllers = {
            AuthController.class,
            NotificationController.class,
            WarehouseController.class,
            VehicleController.class,
            DriverPortalController.class,
            DispatcherAiController.class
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
    static class SecurityWebMvcTests {

        @Autowired private MockMvc mockMvc;
        @Autowired private JwtUtil jwtUtil;

        @MockitoBean private UserRepository userRepository;
        @MockitoBean private AuthService authService;
        @MockitoBean private NotificationService notificationService;
        @MockitoBean private WarehouseService warehouseService;
        @MockitoBean private ShipmentRepository shipmentRepository;
        @MockitoBean private VehicleService vehicleService;
        @MockitoBean private RouteService routeService;
        @MockitoBean private DriverService driverService;
        @MockitoBean private DriverOperationsService driverOperationsService;
        @MockitoBean private DeliveryService deliveryService;
        @MockitoBean private DispatcherAiService dispatcherAiService;
        @MockitoBean private OperationsAssistantService operationsAssistantService;

        private User driverUser;
        private User adminUser;
        private String driverTokenV0;

        @BeforeEach
        void setup() {
            driverUser = User.builder()
                    .id("USR-DRV")
                    .email("driver@fleetops.com")
                    .password("x")
                    .role(Role.DRIVER)
                    .approvalStatus(UserApprovalStatus.APPROVED)
                    .active(true)
                    .tokenVersion(0L)
                    .build();
            adminUser = User.builder()
                    .id("USR-ADM")
                    .email("admin@fleetops.com")
                    .password("x")
                    .role(Role.ADMIN)
                    .approvalStatus(UserApprovalStatus.APPROVED)
                    .active(true)
                    .tokenVersion(0L)
                    .build();

            when(userRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(driverUser));
            when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(adminUser));
            driverTokenV0 = jwtUtil.generateToken(driverUser);
        }

        @Test
        void revokedJwtIsRejectedAfterTokenVersionIncrement() throws Exception {
            mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + driverTokenV0))
                    .andExpect(status().isOk());

            driverUser.revokeTokens();
            mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + driverTokenV0))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void unauthenticatedProtectedAuthAndRoleEndpointsReturn401Or403() throws Exception {
            mockMvc.perform(get("/api/auth/me"))
                    .andExpect(status().isUnauthorized());

            mockMvc.perform(get("/api/warehouses").header("Authorization", "Bearer " + driverTokenV0))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/vehicles/available").header("Authorization", "Bearer " + driverTokenV0))
                    .andExpect(status().isForbidden());
        }

        @Test
        void invalidCustomerRatingReturns400InsteadOf500() throws Exception {
            mockMvc.perform(post("/api/driver/deliveries/DL-1/feedback")
                            .header("Authorization", "Bearer " + driverTokenV0)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"customerRating\":\"not-a-number\"}"))
                    .andExpect(status().isBadRequest());
        }
    }
}
