package com.fleetops.service;

import com.fleetops.dto.AdminInvitationDtos.*;
import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.LoginRequest;
import com.fleetops.dto.LoginResponse;
import com.fleetops.dto.RegisterRequest;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.AdminInvitationRepository;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.PasswordResetVerificationRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminInvitationServiceTest {

    private AdminInvitationRepository invitationRepository;
    private UserRepository userRepository;
    private DriverRepository driverRepository;
    private PasswordResetVerificationRepository verificationRepository;
    private PasswordEncoder passwordEncoder;
    private AuditLogService auditLogService;
    private EmailService emailService;
    private NotificationService notificationService;
    private UserService userService;
    private AuthService authService;
    private AdminInvitationService invitationService;
    private JwtUtil jwtUtil;

    private final Map<String, User> usersById = new LinkedHashMap<>();
    private final Map<String, AdminInvitation> invitationsById = new LinkedHashMap<>();
    private final List<String> capturedLinks = new ArrayList<>();

    private User superAdmin;
    private User standardAdmin;

    @BeforeEach
    void setUp() {
        invitationRepository = mock(AdminInvitationRepository.class);
        userRepository = mock(UserRepository.class);
        driverRepository = mock(DriverRepository.class);
        verificationRepository = mock(PasswordResetVerificationRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        auditLogService = mock(AuditLogService.class);
        emailService = mock(EmailService.class);
        notificationService = mock(NotificationService.class);
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret",
                "TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);

        userService = new UserService(userRepository, passwordEncoder, auditLogService);
        ReflectionTestUtils.setField(userService, "driverRepository", driverRepository);
        ReflectionTestUtils.setField(userService, "emailService", emailService);
        ReflectionTestUtils.setField(userService, "notificationService", notificationService);

        authService = new AuthService(
                userRepository, driverRepository, verificationRepository,
                passwordEncoder, jwtUtil, userService, emailService
        );
        ReflectionTestUtils.setField(authService, "auditLogService", auditLogService);
        ReflectionTestUtils.setField(authService, "notificationService", notificationService);

        invitationService = new AdminInvitationService(
                invitationRepository, userRepository, userService, passwordEncoder, auditLogService
        );
        ReflectionTestUtils.setField(invitationService, "emailService", emailService);
        ReflectionTestUtils.setField(invitationService, "notificationService", notificationService);

        superAdmin = User.builder()
                .id("USR-SA-1")
                .name("Primary Super Admin")
                .email("admin@fleetops.com")
                .password(passwordEncoder.encode("SuperAdmin#2026"))
                .role(Role.SUPER_ADMIN)
                .active(true)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .tokenVersion(0L)
                .createdAt(LocalDateTime.now().minusDays(10))
                .build();

        standardAdmin = User.builder()
                .id("USR-ADM-1")
                .name("Ops Admin")
                .email("opsadmin@fleetops.com")
                .password(passwordEncoder.encode("OpsAdmin#2026"))
                .role(Role.ADMIN)
                .active(true)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .tokenVersion(0L)
                .createdAt(LocalDateTime.now().minusDays(2))
                .build();

        usersById.put(superAdmin.getId(), superAdmin);
        usersById.put(standardAdmin.getId(), standardAdmin);

        when(userRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(usersById.get(inv.getArgument(0))));
        when(userRepository.findByEmailIgnoreCase(anyString())).thenAnswer(inv -> {
            String target = inv.<String>getArgument(0).trim().toLowerCase();
            return usersById.values().stream()
                    .filter(u -> u.getEmail().equalsIgnoreCase(target))
                    .findFirst();
        });
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenAnswer(inv -> {
            String target = inv.<String>getArgument(0).trim().toLowerCase();
            return usersById.values().stream().anyMatch(u -> u.getEmail().equalsIgnoreCase(target));
        });
        when(userRepository.findByRole(any(Role.class))).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            return usersById.values().stream().filter(u -> u.getRole() == role).toList();
        });
        when(userRepository.countByRoleAndActiveTrue(any(Role.class))).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            return usersById.values().stream().filter(u -> u.getRole() == role && u.isActive()).count();
        });
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            usersById.put(u.getId(), u);
            return u;
        });

        when(invitationRepository.save(any(AdminInvitation.class))).thenAnswer(inv -> {
            AdminInvitation ai = inv.getArgument(0);
            invitationsById.put(ai.getId(), ai);
            return ai;
        });
        when(invitationRepository.saveAndFlush(any(AdminInvitation.class))).thenAnswer(inv -> {
            AdminInvitation ai = inv.getArgument(0);
            invitationsById.put(ai.getId(), ai);
            return ai;
        });
        when(invitationRepository.findById(anyString())).thenAnswer(inv ->
                Optional.ofNullable(invitationsById.get(inv.getArgument(0))));
        when(invitationRepository.findByTokenHash(anyString())).thenAnswer(inv -> {
            String hash = inv.getArgument(0);
            return invitationsById.values().stream()
                    .filter(ai -> hash.equals(ai.getTokenHash()))
                    .findFirst();
        });
        when(invitationRepository.findFirstByEmailIgnoreCaseAndStatus(anyString(), any(AdminInvitationStatus.class)))
                .thenAnswer(inv -> {
                    String email = inv.<String>getArgument(0).trim().toLowerCase();
                    AdminInvitationStatus status = inv.getArgument(1);
                    return invitationsById.values().stream()
                            .filter(ai -> ai.getEmail().equalsIgnoreCase(email) && ai.getStatus() == status)
                            .findFirst();
                });
        when(invitationRepository.markExpiredPendingInvitations(any(LocalDateTime.class))).thenAnswer(inv -> {
            LocalDateTime now = inv.getArgument(0);
            int count = 0;
            for (AdminInvitation ai : invitationsById.values()) {
                if (ai.getStatus() == AdminInvitationStatus.PENDING && ai.getExpiresAt().isBefore(now)) {
                    ai.setStatus(AdminInvitationStatus.EXPIRED);
                    ai.setUpdatedAt(now);
                    count++;
                }
            }
            return count;
        });
        when(invitationRepository.findAllByOrderByCreatedAtDesc()).thenAnswer(inv -> new ArrayList<>(invitationsById.values()));

        when(emailService.resolveInvitationUrl(anyString())).thenAnswer(inv ->
                "http://localhost:5173/accept-invitation?token=" + inv.<String>getArgument(0));
        when(emailService.sendAdminInvitationEmail(
                anyString(), anyString(), any(Role.class), anyString(), anyString(), anyString(), any(LocalDateTime.class)))
                .thenAnswer(inv -> {
                    capturedLinks.add(inv.getArgument(5));
                    return EmailDispatchResult.sent();
                });
        when(emailService.sendWelcomeEmailAsync(any(UserDTO.class))).thenReturn(
                java.util.concurrent.CompletableFuture.completedFuture(EmailDispatchResult.sent()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private String extractLatestToken() {
        assertFalse(capturedLinks.isEmpty(), "Expected an invitation link to be dispatched via email");
        String link = capturedLinks.get(capturedLinks.size() - 1);
        return link.substring(link.indexOf("token=") + "token=".length());
    }

    @Test
    void superAdminInviteAcceptAndIndependentLoginFlowSucceeds() {
        CreateInvitationRequest request = new CreateInvitationRequest(
                "Friend Admin", "friend@fleetops.com", "+91 9876500001", Role.ADMIN
        );

        AdminInvitationDTO created = invitationService.createInvitation(request, superAdmin.getEmail());
        assertEquals(AdminInvitationStatus.PENDING, created.getStatus());
        assertEquals(Role.ADMIN, created.getRole());
        assertEquals("SENT", created.getEmailStatus());

        String rawToken = extractLatestToken();
        AdminInvitation stored = invitationsById.get(created.getId());
        assertNotEquals(rawToken, stored.getTokenHash(), "Token must never be stored in plaintext");
        assertEquals(AdminInvitationService.hashToken(rawToken), stored.getTokenHash());

        verify(auditLogService).record(
                eq(superAdmin.getId()), eq(superAdmin.getName()), eq("SUPER_ADMIN"),
                eq("ADMIN_INVITATION_SENT"), eq("ADMIN_INVITATION"), eq(created.getId()), anyString()
        );

        InvitationVerificationResponse verified = invitationService.verifyInvitation(rawToken);
        assertTrue(verified.isValid());
        assertEquals("friend@fleetops.com", verified.getEmail());
        assertEquals(Role.ADMIN, verified.getRole());

        AcceptInvitationRequest acceptReq = new AcceptInvitationRequest(
                rawToken, "FRIEND@FLEETOPS.COM", "FriendPass@2026"
        );
        UserDTO activated = invitationService.acceptInvitation(acceptReq);
        assertEquals(Role.ADMIN, activated.getRole());
        assertTrue(activated.isActive());
        assertEquals(UserApprovalStatus.APPROVED, activated.getApprovalStatus());
        assertEquals(AdminInvitationStatus.ACCEPTED, stored.getStatus());
        assertNotNull(stored.getAcceptedAt());

        verify(auditLogService).record(
                eq(activated.getId()), eq("Friend Admin"), eq("ADMIN"),
                eq("ADMIN_INVITATION_ACCEPTED"), eq("ADMIN_INVITATION"), eq(created.getId()), anyString()
        );
        verify(auditLogService).record(
                eq(activated.getId()), eq("Friend Admin"), eq("ADMIN"),
                eq("ADMIN_ACCOUNT_ACTIVATED"), eq("USER"), eq(activated.getId()), anyString()
        );

        // New admin logs in independently
        LoginResponse friendLogin = authService.login(new LoginRequest("friend@fleetops.com", "FriendPass@2026"));
        assertNotNull(friendLogin.getToken());
        assertEquals(Role.ADMIN, friendLogin.getUser().getRole());

        // Existing super admin continues logging in seamlessly
        LoginResponse existingLogin = authService.login(new LoginRequest("admin@fleetops.com", "SuperAdmin#2026"));
        assertNotNull(existingLogin.getToken());
        assertEquals(Role.SUPER_ADMIN, existingLogin.getUser().getRole());
    }

    @Test
    void reusedAndExpiredInvitationsAreRejectedAndAudited() {
        AdminInvitationDTO created = invitationService.createInvitation(
                new CreateInvitationRequest("Second Admin", "second@fleetops.com", null, Role.SUPER_ADMIN),
                superAdmin.getEmail()
        );
        String rawToken = extractLatestToken();

        invitationService.acceptInvitation(new AcceptInvitationRequest(
                rawToken, "second@fleetops.com", "StrongPass#2026"
        ));

        // Reuse attempt fails cleanly
        BusinessRuleException reuseEx = assertThrows(BusinessRuleException.class, () ->
                invitationService.acceptInvitation(new AcceptInvitationRequest(
                        rawToken, "second@fleetops.com", "StrongPass#2026"
                )));
        assertTrue(reuseEx.getMessage().toLowerCase().contains("already been accepted"));
        verify(auditLogService).recordIndependent(
                isNull(), eq("second@fleetops.com"), eq("PUBLIC"),
                eq("ADMIN_INVITATION_REUSE_ATTEMPT"), eq("ADMIN_INVITATION"), eq(created.getId()), anyString()
        );

        // Expired token test
        AdminInvitationDTO expiring = invitationService.createInvitation(
                new CreateInvitationRequest("Expired Invite", "expired@fleetops.com", null, Role.ADMIN),
                superAdmin.getEmail()
        );
        String expiringToken = extractLatestToken();
        invitationsById.get(expiring.getId()).setExpiresAt(LocalDateTime.now().minusMinutes(5));

        InvitationVerificationResponse verifyExpired = invitationService.verifyInvitation(expiringToken);
        assertFalse(verifyExpired.isValid());
        assertEquals(AdminInvitationStatus.EXPIRED, verifyExpired.getStatus());

        assertThrows(BusinessRuleException.class, () ->
                invitationService.acceptInvitation(new AcceptInvitationRequest(
                        expiringToken, "expired@fleetops.com", "StrongPass#2026"
                )));
        verify(auditLogService).recordIndependent(
                isNull(), eq("expired@fleetops.com"), eq("PUBLIC"),
                eq("ADMIN_INVITATION_EXPIRED_ATTEMPT"), eq("ADMIN_INVITATION"), eq(expiring.getId()), anyString()
        );
    }

    @Test
    void duplicateInvitationsExistingEmailResendRevokeAndRejectWorkCorrectly() {
        assertThrows(BusinessRuleException.class, () ->
                invitationService.createInvitation(
                        new CreateInvitationRequest("Duplicate User", standardAdmin.getEmail(), null, Role.ADMIN),
                        superAdmin.getEmail()
                ));

        AdminInvitationDTO first = invitationService.createInvitation(
                new CreateInvitationRequest("Candidate", "candidate@fleetops.com", null, Role.ADMIN),
                superAdmin.getEmail()
        );
        String firstToken = extractLatestToken();

        // Duplicate pending invitation blocked
        assertThrows(BusinessRuleException.class, () ->
                invitationService.createInvitation(
                        new CreateInvitationRequest("Candidate Again", "CANDIDATE@FLEETOPS.COM", null, Role.ADMIN),
                        superAdmin.getEmail()
                ));

        // Resend rotates token and invalidates old token
        AdminInvitationDTO resent = invitationService.resendInvitation(first.getId(), superAdmin.getEmail());
        assertEquals(1, resent.getResendCount());
        String rotatedToken = extractLatestToken();
        assertNotEquals(firstToken, rotatedToken);
        assertFalse(invitationService.verifyInvitation(firstToken).isValid());
        assertTrue(invitationService.verifyInvitation(rotatedToken).isValid());

        // Revoke invalidates token
        AdminInvitationDTO revoked = invitationService.revokeInvitation(first.getId(), superAdmin.getEmail());
        assertEquals(AdminInvitationStatus.REVOKED, revoked.getStatus());
        assertFalse(invitationService.verifyInvitation(rotatedToken).isValid());

        // Recipient rejection flow
        AdminInvitationDTO declineTarget = invitationService.createInvitation(
                new CreateInvitationRequest("Decliner", "decliner@fleetops.com", null, Role.ADMIN),
                superAdmin.getEmail()
        );
        String declineToken = extractLatestToken();
        AdminInvitationDTO rejected = invitationService.rejectInvitation(new RejectInvitationRequest(declineToken));
        assertEquals(AdminInvitationStatus.REJECTED, rejected.getStatus());
        assertFalse(invitationService.verifyInvitation(declineToken).isValid());
        verify(auditLogService).record(
                isNull(), eq("Decliner"), eq("INVITEE"),
                eq("ADMIN_INVITATION_REJECTED"), eq("ADMIN_INVITATION"), eq(declineTarget.getId()), anyString()
        );
    }

    @Test
    void standardAdminAndPublicRegisterCannotCreateOrModifyPrivilegedAdmins() {
        // Non-SUPER_ADMIN cannot invite admins
        assertThrows(AccessDeniedException.class, () ->
                invitationService.createInvitation(
                        new CreateInvitationRequest("Blocked", "blocked@fleetops.com", null, Role.ADMIN),
                        standardAdmin.getEmail()
                ));

        // Public self-registration rejects both ADMIN and SUPER_ADMIN
        assertThrows(BusinessRuleException.class, () -> authService.register(RegisterRequest.builder()
                .name("Hacker Admin")
                .email("hacker1@fleetops.com")
                .password("StrongPass#2026")
                .role(Role.ADMIN)
                .build()));

        assertThrows(BusinessRuleException.class, () -> authService.register(RegisterRequest.builder()
                .name("Hacker SuperAdmin")
                .email("hacker2@fleetops.com")
                .password("StrongPass#2026")
                .role(Role.SUPER_ADMIN)
                .build()));

        // Standard ADMIN authenticated in SecurityContext cannot promote/demote/deactivate admin accounts
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        standardAdmin.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                )
        );
        assertThrows(AccessDeniedException.class, () ->
                userService.updateRole(superAdmin.getId(), Role.DRIVER));
        assertThrows(AccessDeniedException.class, () ->
                userService.deactivate(superAdmin.getId()));

        // Super Admin cannot deactivate self or demote last active SUPER_ADMIN
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        superAdmin.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
                )
        );
        assertThrows(BusinessRuleException.class, () -> userService.deactivate(superAdmin.getId()));
        assertThrows(BusinessRuleException.class, () -> userService.updateRole(superAdmin.getId(), Role.ADMIN));
        // But CAN manage standard ADMIN accounts
        UserDTO deactivatedOps = userService.deactivate(standardAdmin.getId());
        assertFalse(deactivatedOps.isActive());
    }
}
