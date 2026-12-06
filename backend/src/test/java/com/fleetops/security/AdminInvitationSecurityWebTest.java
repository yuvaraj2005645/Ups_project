package com.fleetops.security;

import com.fleetops.config.CorsConfig;
import com.fleetops.controller.AdminInvitationController;
import com.fleetops.controller.AuthController;
import com.fleetops.controller.PublicAdminInvitationController;
import com.fleetops.controller.UserController;
import com.fleetops.dto.AdminInvitationDtos.*;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.AdminInvitationStatus;
import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.repository.UserSessionRepository;
import com.fleetops.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        AdminInvitationController.class,
        PublicAdminInvitationController.class,
        UserController.class,
        AuthController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthFilter.class,
        JwtUtil.class,
        UserDetailsServiceImpl.class,
        UserService.class,
        GlobalExceptionHandler.class,
        CorsConfig.class
})
@TestPropertySource(properties = {
        "fleetops.jwt.secret=TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!",
        "fleetops.jwt.expiration=3600000"
})
class AdminInvitationSecurityWebTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private AdminInvitationService adminInvitationService;
    @MockitoBean private AuthService authService;
    @MockitoBean private AccountSecurityService accountSecurityService;
    @MockitoBean private AuditLogService auditLogService;
    @MockitoBean private EmailService emailService;
    @MockitoBean private DriverRepository driverRepository;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private UserSessionRepository userSessionRepository;

    private User superAdmin;
    private User standardAdmin;
    private User dispatcher;
    private User driver;

    private String superAdminToken;
    private String adminToken;
    private String dispatcherToken;
    private String driverToken;

    @BeforeEach
    void setUp() {
        superAdmin = User.builder()
                .id("USR-SA-1")
                .name("Super Admin")
                .email("superadmin@fleetops.com")
                .password(passwordEncoder.encode("SuperAdmin#2026"))
                .role(Role.SUPER_ADMIN)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();

        standardAdmin = User.builder()
                .id("USR-ADM-1")
                .name("Standard Admin")
                .email("admin@fleetops.com")
                .password(passwordEncoder.encode("AdminPass#2026"))
                .role(Role.ADMIN)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();

        dispatcher = User.builder()
                .id("USR-DSP-1")
                .name("Dispatcher User")
                .email("dispatcher@fleetops.com")
                .password(passwordEncoder.encode("Dispatcher#2026"))
                .role(Role.DISPATCHER)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();

        driver = User.builder()
                .id("USR-DRV-1")
                .name("Driver User")
                .email("driver@fleetops.com")
                .password(passwordEncoder.encode("Driver#2026"))
                .role(Role.DRIVER)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();

        when(userRepository.findByEmailIgnoreCase("superadmin@fleetops.com")).thenReturn(Optional.of(superAdmin));
        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(standardAdmin));
        when(userRepository.findByEmailIgnoreCase("dispatcher@fleetops.com")).thenReturn(Optional.of(dispatcher));
        when(userRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(driver));
        when(userRepository.findById("USR-SA-1")).thenReturn(Optional.of(superAdmin));
        when(userRepository.findById("USR-ADM-1")).thenReturn(Optional.of(standardAdmin));
        when(userRepository.findById("USR-DSP-1")).thenReturn(Optional.of(dispatcher));
        when(userRepository.findAll()).thenReturn(List.of(superAdmin, standardAdmin, dispatcher, driver));

        superAdminToken = jwtUtil.generateToken(superAdmin);
        adminToken = jwtUtil.generateToken(standardAdmin);
        dispatcherToken = jwtUtil.generateToken(dispatcher);
        driverToken = jwtUtil.generateToken(driver);
    }

    @Test
    void superAdminCanManageInvitationsAndInheritsAdminUserEndpoints() throws Exception {
        AdminInvitationDTO dto = AdminInvitationDTO.builder()
                .id("INV-1001")
                .fullName("Priya Admin")
                .email("priya@fleetops.com")
                .role(Role.ADMIN)
                .status(AdminInvitationStatus.PENDING)
                .emailStatus("SENT")
                .expiresAt(LocalDateTime.now().plusHours(48))
                .build();
        when(adminInvitationService.createInvitation(any(), eq("superadmin@fleetops.com"))).thenReturn(dto);
        when(adminInvitationService.listInvitations(null)).thenReturn(List.of(dto));

        mockMvc.perform(post("/api/admin/invitations")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Priya Admin","email":"priya@fleetops.com","role":"ADMIN"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("INV-1001"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(get("/api/admin/invitations")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].email").value("priya@fleetops.com"));

        // Verify ROLE_SUPER_ADMIN > ROLE_ADMIN hierarchy for standard @PreAuthorize("hasRole('ADMIN')") routes
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk());
    }

    @Test
    void nonSuperAdminUsersAreForbiddenFromInvitationsAndAdminTierManagement() throws Exception {
        // Unauthenticated
        mockMvc.perform(get("/api/admin/invitations"))
                .andExpect(status().isUnauthorized());

        // Standard ADMIN forbidden from /api/admin/invitations
        mockMvc.perform(post("/api/admin/invitations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Attempt","email":"attempt@fleetops.com","role":"ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/invitations")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // DISPATCHER and DRIVER forbidden
        mockMvc.perform(post("/api/admin/invitations")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Attempt","email":"attempt@fleetops.com","role":"ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/invitations")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Attempt","email":"attempt@fleetops.com","role":"ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        // Standard ADMIN blocked from creating SUPER_ADMIN or modifying SUPER_ADMIN via UserController
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Escalated","email":"esc@fleetops.com","password":"Password#123","role":"SUPER_ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/users/USR-DSP-1/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"SUPER_ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/users/USR-SA-1/deactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicInvitationEndpointsWorkWithoutAuthToken() throws Exception {
        when(adminInvitationService.verifyInvitation("valid-token"))
                .thenReturn(InvitationVerificationResponse.builder()
                        .valid(true)
                        .status(AdminInvitationStatus.PENDING)
                        .fullName("Priya Admin")
                        .email("priya@fleetops.com")
                        .role(Role.ADMIN)
                        .invitedByName("Super Admin")
                        .invitedByEmail("superadmin@fleetops.com")
                        .build());
        when(adminInvitationService.acceptInvitation(any()))
                .thenReturn(UserDTO.builder()
                        .id("USR-NEW-1")
                        .name("Priya Admin")
                        .email("priya@fleetops.com")
                        .role(Role.ADMIN)
                        .active(true)
                        .approvalStatus(UserApprovalStatus.APPROVED)
                        .build());

        mockMvc.perform(get("/api/auth/invitations/verify").param("token", "valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.role").value("ADMIN"));

        mockMvc.perform(post("/api/auth/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"valid-token","email":"priya@fleetops.com","password":"StrongPass#2026"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.active").value(true));
    }
}
