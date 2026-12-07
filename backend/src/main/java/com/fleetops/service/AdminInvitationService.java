package com.fleetops.service;

import com.fleetops.dto.AdminInvitationDtos.*;
import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.AdminInvitationRepository;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(noRollbackFor = BusinessRuleException.class)
public class AdminInvitationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final long DEFAULT_EXPIRY_HOURS = 48L;

    private final AdminInvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired(required = false)
    private NotificationService notificationService;

    @Value("${fleetops.invitations.expiry-hours:48}")
    private long invitationExpiryHours = DEFAULT_EXPIRY_HOURS;

    public AdminInvitationDTO createInvitation(CreateInvitationRequest request, String actorEmail) {
        User inviter = requireActiveSuperAdmin(actorEmail);

        if (request.getRole() == null || !request.getRole().isAdminLevel()) {
            throw new BusinessRuleException("Administrator invitations only support ADMIN or SUPER_ADMIN roles.");
        }
        String normalizedEmail = normalizeEmail(request.getEmail());
        if (normalizedEmail.isBlank() || !normalizedEmail.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new BusinessRuleException("Please provide a valid email address.");
        }
        String fullName = request.getFullName() != null ? request.getFullName().trim() : "";
        if (fullName.isBlank()) {
            throw new BusinessRuleException("Full name is required.");
        }
        String phone = request.getPhone() != null && !request.getPhone().isBlank()
                ? request.getPhone().trim()
                : null;

        LocalDateTime now = LocalDateTime.now();
        invitationRepository.markExpiredPendingInvitations(now);

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessRuleException("An active or existing account already uses " + normalizedEmail + ".");
        }
        if (invitationRepository.findFirstByEmailIgnoreCaseAndStatus(normalizedEmail, AdminInvitationStatus.PENDING).isPresent()) {
            throw new BusinessRuleException("An active pending invitation already exists for " + normalizedEmail + ". Resend or revoke the existing invitation instead.");
        }

        String rawToken = generateRawToken();
        String tokenHash = hashToken(rawToken);
        LocalDateTime expiresAt = now.plusHours(effectiveExpiryHours());

        AdminInvitation invitation = AdminInvitation.builder()
                .id("INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .fullName(fullName)
                .email(normalizedEmail)
                .phone(phone)
                .role(request.getRole())
                .tokenHash(tokenHash)
                .status(AdminInvitationStatus.PENDING)
                .invitedByUserId(inviter.getId())
                .invitedByName(inviter.getName())
                .invitedByEmail(inviter.getEmail())
                .expiresAt(expiresAt)
                .resendCount(0)
                .createdAt(now)
                .updatedAt(now)
                .build();

        EmailDispatchResult emailResult = sendInvitationEmail(invitation, rawToken);
        invitation.setLastSentAt(now);
        invitation.setEmailStatus(emailResult.getStatus() != null ? emailResult.getStatus().name() : null);

        AdminInvitation saved = invitationRepository.save(invitation);

        auditLogService.record(
                inviter.getId(),
                inviter.getName(),
                inviter.getRole().name(),
                "ADMIN_INVITATION_SENT",
                "ADMIN_INVITATION",
                saved.getId(),
                "Invited " + saved.getEmail() + " as " + saved.getRole() + " (expires " + saved.getExpiresAt() + ", emailStatus=" + saved.getEmailStatus() + ")"
        );

        return toDTO(saved);
    }

    public List<AdminInvitationDTO> listInvitations(AdminInvitationStatus status) {
        invitationRepository.markExpiredPendingInvitations(LocalDateTime.now());
        List<AdminInvitation> list = status != null
                ? invitationRepository.findByStatusOrderByCreatedAtDesc(status)
                : invitationRepository.findAllByOrderByCreatedAtDesc();
        return list.stream().map(this::toDTO).toList();
    }

    public AdminInvitationDTO resendInvitation(String invitationId, String actorEmail) {
        User inviter = requireActiveSuperAdmin(actorEmail);
        AdminInvitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found with ID: " + invitationId));

        if (invitation.getStatus() == AdminInvitationStatus.ACCEPTED
                || invitation.getStatus() == AdminInvitationStatus.REVOKED
                || invitation.getStatus() == AdminInvitationStatus.REJECTED) {
            throw new BusinessRuleException("Cannot resend an invitation with status " + invitation.getStatus() + ".");
        }
        if (userRepository.existsByEmailIgnoreCase(invitation.getEmail())) {
            throw new BusinessRuleException("An account with email " + invitation.getEmail() + " already exists.");
        }

        LocalDateTime now = LocalDateTime.now();
        String freshRawToken = generateRawToken();
        invitation.setTokenHash(hashToken(freshRawToken));
        invitation.setStatus(AdminInvitationStatus.PENDING);
        invitation.setExpiresAt(now.plusHours(effectiveExpiryHours()));
        invitation.setResendCount((invitation.getResendCount() != null ? invitation.getResendCount() : 0) + 1);
        invitation.setUpdatedAt(now);
        invitation.setLastSentAt(now);

        EmailDispatchResult emailResult = sendInvitationEmail(invitation, freshRawToken);
        invitation.setEmailStatus(emailResult.getStatus() != null ? emailResult.getStatus().name() : null);

        AdminInvitation saved = invitationRepository.save(invitation);

        auditLogService.record(
                inviter.getId(),
                inviter.getName(),
                inviter.getRole().name(),
                "ADMIN_INVITATION_RESENT",
                "ADMIN_INVITATION",
                saved.getId(),
                "Resent administrator invitation to " + saved.getEmail() + " (attempt #" + saved.getResendCount() + ", emailStatus=" + saved.getEmailStatus() + ")"
        );

        return toDTO(saved);
    }

    public AdminInvitationDTO revokeInvitation(String invitationId, String actorEmail) {
        User inviter = requireActiveSuperAdmin(actorEmail);
        AdminInvitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found with ID: " + invitationId));

        if (invitation.getStatus() != AdminInvitationStatus.PENDING && invitation.getStatus() != AdminInvitationStatus.EXPIRED) {
            throw new BusinessRuleException("Only pending or expired invitations can be revoked.");
        }

        LocalDateTime now = LocalDateTime.now();
        invitation.setStatus(AdminInvitationStatus.REVOKED);
        invitation.setRevokedAt(now);
        invitation.setRevokedBy(inviter.getName() + " (" + inviter.getEmail() + ")");
        invitation.setUpdatedAt(now);

        AdminInvitation saved = invitationRepository.save(invitation);

        auditLogService.record(
                inviter.getId(),
                inviter.getName(),
                inviter.getRole().name(),
                "ADMIN_INVITATION_REVOKED",
                "ADMIN_INVITATION",
                saved.getId(),
                "Revoked administrator invitation for " + saved.getEmail()
        );

        return toDTO(saved);
    }

    public InvitationVerificationResponse verifyInvitation(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            recordFailureAudit(null, null, "ADMIN_INVITATION_VERIFY_FAILED", "Missing invitation token");
            return InvitationVerificationResponse.builder()
                    .valid(false)
                    .message("Invitation token is missing or invalid.")
                    .build();
        }

        AdminInvitation invitation = invitationRepository.findByTokenHash(hashToken(rawToken)).orElse(null);
        if (invitation == null) {
            recordFailureAudit(null, null, "ADMIN_INVITATION_VERIFY_FAILED", "Invalid or unrecognized invitation token");
            return InvitationVerificationResponse.builder()
                    .valid(false)
                    .message("Invitation link is invalid or unrecognized.")
                    .build();
        }

        syncExpiredIfPastDeadline(invitation);

        if (invitation.getStatus() != AdminInvitationStatus.PENDING) {
            String statusMessage = buildUnavailableMessage(invitation.getStatus());
            recordFailureAudit(invitation.getId(), invitation.getEmail(), "ADMIN_INVITATION_VERIFY_FAILED",
                    "Invitation status is " + invitation.getStatus());
            return InvitationVerificationResponse.builder()
                    .valid(false)
                    .status(invitation.getStatus())
                    .message(statusMessage)
                    .email(invitation.getEmail())
                    .role(invitation.getRole())
                    .expiresAt(invitation.getExpiresAt())
                    .build();
        }

        return InvitationVerificationResponse.builder()
                .valid(true)
                .status(AdminInvitationStatus.PENDING)
                .message("Invitation is valid and awaiting acceptance.")
                .fullName(invitation.getFullName())
                .email(invitation.getEmail())
                .phone(invitation.getPhone())
                .role(invitation.getRole())
                .invitedByName(invitation.getInvitedByName())
                .invitedByEmail(invitation.getInvitedByEmail())
                .expiresAt(invitation.getExpiresAt())
                .build();
    }

    public UserDTO acceptInvitation(AcceptInvitationRequest request) {
        if (request.getToken() == null || request.getToken().isBlank()) {
            recordFailureAudit(null, request.getEmail(), "ADMIN_INVITATION_ACCEPT_FAILED", "Missing invitation token");
            throw new BusinessRuleException("Invitation token is missing or invalid.");
        }

        AdminInvitation invitation = invitationRepository.findByTokenHash(hashToken(request.getToken())).orElse(null);
        if (invitation == null) {
            recordFailureAudit(null, request.getEmail(), "ADMIN_INVITATION_ACCEPT_FAILED", "Invalid or unrecognized invitation token");
            throw new BusinessRuleException("Invitation link is invalid or unrecognized.");
        }

        LocalDateTime now = LocalDateTime.now();
        if (invitation.getStatus() == AdminInvitationStatus.PENDING
                && invitation.getExpiresAt() != null
                && invitation.getExpiresAt().isBefore(now)) {
            invitation.setStatus(AdminInvitationStatus.EXPIRED);
            invitation.setUpdatedAt(now);
            invitationRepository.saveAndFlush(invitation);
            recordFailureAudit(invitation.getId(), invitation.getEmail(), "ADMIN_INVITATION_EXPIRED_ATTEMPT",
                    "Attempted to accept expired invitation for " + invitation.getEmail());
            throw new BusinessRuleException("This invitation link has expired. Ask a Super Administrator to resend it.");
        }

        if (invitation.getStatus() != AdminInvitationStatus.PENDING) {
            String action = switch (invitation.getStatus()) {
                case ACCEPTED -> "ADMIN_INVITATION_REUSE_ATTEMPT";
                case EXPIRED -> "ADMIN_INVITATION_EXPIRED_ATTEMPT";
                default -> "ADMIN_INVITATION_ACCEPT_FAILED";
            };
            recordFailureAudit(invitation.getId(), invitation.getEmail(), action,
                    "Attempted to accept invitation in status " + invitation.getStatus());
            throw new BusinessRuleException(buildUnavailableMessage(invitation.getStatus()));
        }

        String submittedEmail = normalizeEmail(request.getEmail());
        if (!submittedEmail.equalsIgnoreCase(invitation.getEmail())) {
            recordFailureAudit(invitation.getId(), invitation.getEmail(), "ADMIN_INVITATION_ACCEPT_FAILED",
                    "Email confirmation mismatch during invitation acceptance");
            throw new BusinessRuleException("Email confirmation must match the invited address (" + invitation.getEmail() + ").");
        }

        AuthService.validateStrongPassword(request.getPassword());

        if (userRepository.existsByEmailIgnoreCase(invitation.getEmail())) {
            recordFailureAudit(invitation.getId(), invitation.getEmail(), "ADMIN_INVITATION_ACCEPT_FAILED",
                    "Account already exists for invited email");
            throw new BusinessRuleException("An account with email " + invitation.getEmail() + " already exists.");
        }

        Role assignedRole = invitation.getRole();
        if (assignedRole == null || !assignedRole.isAdminLevel()) {
            throw new BusinessRuleException("Invitation does not carry a valid administrator role.");
        }

        String invitedByLabel = invitation.getInvitedByName() + " (" + invitation.getInvitedByEmail() + ")";
        if (invitedByLabel.length() > 100) {
            invitedByLabel = invitedByLabel.substring(0, 100);
        }

        User newAdmin = User.builder()
                .id("USR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(invitation.getFullName())
                .email(invitation.getEmail().toLowerCase().trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(assignedRole)
                .phone(invitation.getPhone())
                .active(true)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .approvedBy(invitedByLabel)
                .approvedAt(now)
                .tokenVersion(0L)
                .createdAt(now)
                .updatedAt(now)
                .build();

        User savedUser = userRepository.save(newAdmin);

        invitation.setStatus(AdminInvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(now);
        invitation.setAcceptedUserId(savedUser.getId());
        invitation.setUpdatedAt(now);
        invitationRepository.save(invitation);

        auditLogService.record(
                savedUser.getId(),
                savedUser.getName(),
                savedUser.getRole().name(),
                "ADMIN_INVITATION_ACCEPTED",
                "ADMIN_INVITATION",
                invitation.getId(),
                "Administrator invitation accepted by " + savedUser.getEmail() + " (role=" + savedUser.getRole() + ", invitedBy=" + invitation.getInvitedByEmail() + ")"
        );
        auditLogService.record(
                savedUser.getId(),
                savedUser.getName(),
                savedUser.getRole().name(),
                "ADMIN_ACCOUNT_ACTIVATED",
                "USER",
                savedUser.getId(),
                "Activated " + savedUser.getRole() + " account for " + savedUser.getEmail()
        );

        UserDTO dto = userService.toDTO(savedUser);
        if (emailService != null) {
            RegistrationEmailHelper.dispatchAfterCommit(dto, emailService::sendWelcomeEmailAsync);
        }
        if (notificationService != null && invitation.getInvitedByUserId() != null) {
            notificationService.addNotification(
                    NotificationType.USER_APPROVED,
                    "Administrator Invitation Accepted",
                    savedUser.getName() + " (" + savedUser.getEmail() + ") accepted your " + savedUser.getRole() + " invitation and activated their account.",
                    savedUser.getId(),
                    invitation.getInvitedByUserId()
            );
        }

        return dto;
    }

    public AdminInvitationDTO rejectInvitation(RejectInvitationRequest request) {
        if (request.getToken() == null || request.getToken().isBlank()) {
            recordFailureAudit(null, null, "ADMIN_INVITATION_REJECT_FAILED", "Missing invitation token");
            throw new BusinessRuleException("Invitation token is missing or invalid.");
        }

        AdminInvitation invitation = invitationRepository.findByTokenHash(hashToken(request.getToken()))
                .orElseThrow(() -> {
                    recordFailureAudit(null, null, "ADMIN_INVITATION_REJECT_FAILED", "Invalid or unrecognized invitation token");
                    return new BusinessRuleException("Invitation link is invalid or unrecognized.");
                });

        LocalDateTime now = LocalDateTime.now();
        if (invitation.getStatus() == AdminInvitationStatus.PENDING
                && invitation.getExpiresAt() != null
                && invitation.getExpiresAt().isBefore(now)) {
            invitation.setStatus(AdminInvitationStatus.EXPIRED);
            invitation.setUpdatedAt(now);
            invitationRepository.saveAndFlush(invitation);
            throw new BusinessRuleException("This invitation has already expired.");
        }

        if (invitation.getStatus() != AdminInvitationStatus.PENDING) {
            throw new BusinessRuleException(buildUnavailableMessage(invitation.getStatus()));
        }

        invitation.setStatus(AdminInvitationStatus.REJECTED);
        invitation.setRejectedAt(now);
        invitation.setUpdatedAt(now);
        AdminInvitation saved = invitationRepository.save(invitation);

        auditLogService.record(
                null,
                saved.getFullName(),
                "INVITEE",
                "ADMIN_INVITATION_REJECTED",
                "ADMIN_INVITATION",
                saved.getId(),
                "Administrator invitation declined by recipient " + saved.getEmail()
        );

        return toDTO(saved);
    }

    private void syncExpiredIfPastDeadline(AdminInvitation invitation) {
        LocalDateTime now = LocalDateTime.now();
        if (invitation.getStatus() == AdminInvitationStatus.PENDING
                && invitation.getExpiresAt() != null
                && invitation.getExpiresAt().isBefore(now)) {
            invitation.setStatus(AdminInvitationStatus.EXPIRED);
            invitation.setUpdatedAt(now);
            invitationRepository.save(invitation);
        }
    }

    private String buildUnavailableMessage(AdminInvitationStatus status) {
        return switch (status) {
            case ACCEPTED -> "This invitation has already been accepted and cannot be reused.";
            case EXPIRED -> "This invitation link has expired. Ask a Super Administrator to resend it.";
            case REVOKED -> "This invitation has been revoked by an administrator.";
            case REJECTED -> "This invitation has already been declined.";
            case PENDING -> "Invitation is active.";
        };
    }

    private EmailDispatchResult sendInvitationEmail(AdminInvitation invitation, String rawToken) {
        if (emailService == null) {
            return EmailDispatchResult.unavailable();
        }
        String link = emailService.resolveInvitationUrl(rawToken);
        return emailService.sendAdminInvitationEmail(
                invitation.getEmail(),
                invitation.getFullName(),
                invitation.getRole(),
                invitation.getInvitedByName(),
                invitation.getInvitedByEmail(),
                link,
                invitation.getExpiresAt()
        );
    }

    private User requireActiveSuperAdmin(String actorEmail) {
        if (actorEmail == null || actorEmail.isBlank()) {
            throw new AccessDeniedException("Super Administrator authentication is required.");
        }
        User actor = userRepository.findByEmailIgnoreCase(actorEmail.trim())
                .orElseThrow(() -> new AccessDeniedException("Authenticated administrator account not found."));
        if (!actor.isActive() || actor.getRole() != Role.SUPER_ADMIN) {
            throw new AccessDeniedException("Only an active Super Administrator can manage administrator invitations.");
        }
        return actor;
    }

    private long effectiveExpiryHours() {
        return invitationExpiryHours > 0 ? invitationExpiryHours : DEFAULT_EXPIRY_HOURS;
    }

    private String normalizeEmail(String email) {
        return email != null ? email.trim().toLowerCase() : "";
    }

    private void recordFailureAudit(String invitationId, String email, String action, String reason) {
        if (auditLogService == null) {
            return;
        }
        String targetDetails = (email != null && !email.isBlank() ? "[" + email + "] " : "") + reason;
        auditLogService.recordIndependent(
                null,
                email != null && !email.isBlank() ? email : "Anonymous",
                "PUBLIC",
                action,
                "ADMIN_INVITATION",
                invitationId != null ? invitationId : "UNKNOWN",
                targetDetails
        );
    }

    public static String generateRawToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hashToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawToken.trim().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hashBytes.length * 2);
            for (byte b : hashBytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    public AdminInvitationDTO toDTO(AdminInvitation invitation) {
        return AdminInvitationDTO.builder()
                .id(invitation.getId())
                .fullName(invitation.getFullName())
                .email(invitation.getEmail())
                .phone(invitation.getPhone())
                .role(invitation.getRole())
                .status(invitation.getStatus())
                .invitedByUserId(invitation.getInvitedByUserId())
                .invitedByName(invitation.getInvitedByName())
                .invitedByEmail(invitation.getInvitedByEmail())
                .expiresAt(invitation.getExpiresAt())
                .acceptedAt(invitation.getAcceptedAt())
                .acceptedUserId(invitation.getAcceptedUserId())
                .rejectedAt(invitation.getRejectedAt())
                .revokedAt(invitation.getRevokedAt())
                .revokedBy(invitation.getRevokedBy())
                .resendCount(invitation.getResendCount())
                .lastSentAt(invitation.getLastSentAt())
                .emailStatus(invitation.getEmailStatus())
                .createdAt(invitation.getCreatedAt())
                .updatedAt(invitation.getUpdatedAt())
                .build();
    }
}
