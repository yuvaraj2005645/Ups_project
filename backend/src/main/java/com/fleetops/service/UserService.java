package com.fleetops.service;

import com.fleetops.dto.CreateUserRequest;
import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UpdateUserRequest;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private EmailService emailService;

    @Autowired(required = false)
    private DriverRepository driverRepository;

    @Autowired(required = false)
    private NotificationService notificationService;

    @Autowired(required = false)
    private com.fleetops.repository.UserSessionRepository userSessionRepository;

    public List<UserDTO> getAll() {
        return getAllFiltered(null, null, null);
    }

    @Transactional(readOnly = true)
    public List<UserDTO> getAllFiltered(UserApprovalStatus approvalStatus, Role role, String search) {
        String q = search != null ? search.trim().toLowerCase() : "";
        return userRepository.findAll().stream()
                .filter(u -> approvalStatus == null || effectiveApprovalStatus(u) == approvalStatus)
                .filter(u -> role == null || u.getRole() == role)
                .filter(u -> q.isEmpty()
                        || (u.getName() != null && u.getName().toLowerCase().contains(q))
                        || (u.getEmail() != null && u.getEmail().toLowerCase().contains(q))
                        || (u.getId() != null && u.getId().toLowerCase().contains(q)))
                .sorted(Comparator
                        .comparingInt((User u) -> effectiveApprovalStatus(u) == UserApprovalStatus.PENDING ? 0 : 1)
                        .thenComparing(User::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserDTO> getPendingApprovals() {
        return userRepository.findByApprovalStatusOrderByCreatedAtDesc(UserApprovalStatus.PENDING).stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getUserDetails(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("user", toDTO(user));
        if (user.getRole() == Role.DRIVER && driverRepository != null) {
            Driver driver = driverRepository.findByUserId(user.getId())
                    .or(() -> driverRepository.findByEmailIgnoreCase(user.getEmail()))
                    .orElse(null);
            details.put("driver", driver);
        } else {
            details.put("driver", null);
        }
        return details;
    }

    public UserDTO approveUser(String id, String adminEmail) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        UserApprovalStatus current = effectiveApprovalStatus(user);
        if (current == UserApprovalStatus.APPROVED) {
            throw new BusinessRuleException("User account is already approved.");
        }
        if (current != UserApprovalStatus.PENDING) {
            throw new BusinessRuleException("Only pending registrations can be approved.");
        }

        String reviewer = resolveReviewerLabel(adminEmail);
        LocalDateTime now = LocalDateTime.now();

        user.setApprovalStatus(UserApprovalStatus.APPROVED);
        user.setActive(true);
        user.setApprovedBy(reviewer);
        user.setApprovedAt(now);
        user.setRejectionReason(null);
        user.setUpdatedAt(now);

        User saved = userRepository.save(user);

        if (notificationService != null) {
            notificationService.addNotification(
                    NotificationType.USER_APPROVED,
                    "Account Approved – Welcome to FleetOps",
                    "Your " + saved.getRole().name() + " registration has been approved by the Administrator. Your account is now active.",
                    saved.getId(),
                    saved.getId()
            );
        }

        auditLogService.recordCurrent("USER_APPROVED", "USER", saved.getId(),
                "Registration approved for " + saved.getEmail() + " (" + saved.getRole() + ") by " + reviewer);

        UserDTO dto = toDTO(saved);
        if (emailService != null) {
            RegistrationEmailHelper.dispatchAfterCommit(dto, emailService::sendAccountApprovedEmailAsync);
        }
        return dto;
    }

    public UserDTO rejectUser(String id, String reason, String adminEmail) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("Rejection reason is required.");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        UserApprovalStatus current = effectiveApprovalStatus(user);
        if (current == UserApprovalStatus.REJECTED) {
            throw new BusinessRuleException("User registration is already rejected.");
        }
        if (current != UserApprovalStatus.PENDING) {
            throw new BusinessRuleException("Only pending registrations can be rejected.");
        }

        String reviewer = resolveReviewerLabel(adminEmail);
        String cleanReason = reason.trim();
        LocalDateTime now = LocalDateTime.now();

        user.setApprovalStatus(UserApprovalStatus.REJECTED);
        user.setActive(false);
        user.setRejectedBy(reviewer);
        user.setRejectedAt(now);
        user.setRejectionReason(cleanReason);
        user.setUpdatedAt(now);
        user.revokeTokens();

        User saved = userRepository.save(user);

        if (notificationService != null) {
            notificationService.addNotification(
                    NotificationType.USER_REJECTED,
                    "Registration Review Update",
                    "Your FleetOps registration was not approved. Reason: " + cleanReason,
                    saved.getId(),
                    saved.getId()
            );
        }

        auditLogService.recordCurrent("USER_REJECTED", "USER", saved.getId(),
                "Registration rejected for " + saved.getEmail() + " by " + reviewer + " — Reason: " + cleanReason);

        UserDTO dto = toDTO(saved);
        if (emailService != null) {
            RegistrationEmailHelper.dispatchAfterCommit(dto, u -> emailService.sendAccountRejectedEmailAsync(u, cleanReason));
        }
        return dto;
    }

    public EmailDispatchResult resendNotificationEmail(String id) {
        if (emailService == null) {
            return EmailDispatchResult.unavailable();
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        UserDTO dto = toDTO(user);
        UserApprovalStatus status = effectiveApprovalStatus(user);
        if (status == UserApprovalStatus.PENDING) {
            return emailService.sendRegistrationPendingEmail(dto);
        } else if (status == UserApprovalStatus.REJECTED) {
            return emailService.sendAccountRejectedEmail(dto, user.getRejectionReason());
        } else {
            return emailService.sendAccountApprovedEmail(dto);
        }
    }

    private UserApprovalStatus effectiveApprovalStatus(User u) {
        return u.getApprovalStatus() != null ? u.getApprovalStatus() : UserApprovalStatus.APPROVED;
    }

    private String resolveReviewerLabel(String adminEmail) {
        if (adminEmail == null || adminEmail.isBlank()) return "Administrator";
        return userRepository.findByEmailIgnoreCase(adminEmail.trim())
                .map(a -> a.getName() + " (" + a.getEmail() + ")")
                .orElse(adminEmail.trim());
    }

    public UserDTO getById(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        return toDTO(user);
    }

    public UserDTO create(CreateUserRequest request) {
        if (request.getPassword() == null || request.getPassword().length() < 8) {
            throw new BusinessRuleException("Password must be at least 8 characters long");
        }
        if (userRepository.findByEmailIgnoreCase(request.getEmail()).isPresent()) {
            throw new BusinessRuleException("User with email " + request.getEmail() + " already exists");
        }

        User user = User.builder()
                .id("USR-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(request.getName())
                .email(request.getEmail().toLowerCase().trim())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole() != null ? request.getRole() : Role.DRIVER)
                .phone(request.getPhone())
                .profilePicture(request.getProfilePicture())
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        User saved = userRepository.save(user);
        if (saved.getRole() == Role.DRIVER) {
            ensureLinkedDriverProfile(saved);
        }
        auditLogService.recordCurrent("USER_CREATED", "USER", saved.getId(),
                "User account created for " + saved.getEmail() + " with role " + saved.getRole());
        UserDTO savedDto = toDTO(saved);
        if (emailService != null) {
            RegistrationEmailHelper.dispatchAfterCommit(savedDto, emailService::sendWelcomeEmailAsync);
        }
        return savedDto;
    }

    private void ensureLinkedDriverProfile(User user) {
        if (driverRepository == null || user == null) return;
        Driver existing = driverRepository.findByUserId(user.getId())
                .or(() -> driverRepository.findByEmailIgnoreCase(user.getEmail()))
                .orElse(null);
        if (existing == null) {
            driverRepository.save(Driver.builder()
                    .id("DR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                    .name(user.getName())
                    .email(user.getEmail().toLowerCase())
                    .phone(user.getPhone())
                    .verificationStatus(DriverVerificationStatus.PROFILE_INCOMPLETE)
                    .status(DriverStatus.INACTIVE)
                    .userId(user.getId())
                    .createdAt(LocalDateTime.now())
                    .performanceRating(0.0)
                    .totalDeliveries(0)
                    .successfulDeliveries(0)
                    .build());
        } else if (existing.getUserId() == null || existing.getUserId().isBlank()) {
            existing.setUserId(user.getId());
            driverRepository.save(existing);
        }
    }

    public UserDTO update(String id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));

        if (request.getName() != null) user.setName(request.getName());
        if (request.getPhone() != null) user.setPhone(request.getPhone());
        if (request.getProfilePicture() != null) user.setProfilePicture(request.getProfilePicture());
        if (request.getActive() != null) {
            user.setActive(request.getActive());
            if (!request.getActive()) {
                user.revokeTokens();
                if (userSessionRepository != null) {
                    userSessionRepository.revokeAllSessions(user.getId(), LocalDateTime.now());
                }
            }
        }

        User saved = userRepository.save(user);
        if (saved.getRole() == Role.DRIVER && driverRepository != null) {
            driverRepository.findByUserId(saved.getId())
                    .or(() -> driverRepository.findByEmailIgnoreCase(saved.getEmail()))
                    .ifPresent(d -> {
                        if (saved.getName() != null && !saved.getName().isBlank()) d.setName(saved.getName());
                        if (saved.getPhone() != null && !saved.getPhone().isBlank()) d.setPhone(saved.getPhone());
                        driverRepository.save(d);
                    });
        }
        auditLogService.recordCurrent("USER_UPDATED", "USER", id, "Profile information updated for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO updateRole(String id, Role role) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setRole(role);
        user.revokeTokens();
        if (userSessionRepository != null) {
            userSessionRepository.revokeAllSessions(user.getId(), LocalDateTime.now());
        }
        User saved = userRepository.save(user);
        if (role == Role.DRIVER) {
            ensureLinkedDriverProfile(saved);
        }
        auditLogService.recordCurrent("USER_ROLE_UPDATED", "USER", id, "Role updated to " + role + " for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO activate(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setActive(true);
        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_ACTIVATED", "USER", id, "Account activated for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO deactivate(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setActive(false);
        user.revokeTokens();
        if (userSessionRepository != null) {
            userSessionRepository.revokeAllSessions(user.getId(), LocalDateTime.now());
        }
        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_DEACTIVATED", "USER", id, "Account suspended/deactivated for " + user.getEmail());
        return toDTO(saved);
    }

    public UserDTO resetPassword(String id, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new BusinessRuleException("New password must be at least 8 characters long");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        user.setPassword(passwordEncoder.encode(newPassword));
        user.revokeTokens();
        if (userSessionRepository != null) {
            userSessionRepository.revokeAllSessions(user.getId(), LocalDateTime.now());
        }
        User saved = userRepository.save(user);
        auditLogService.recordCurrent("USER_PASSWORD_RESET", "USER", id, "Password reset by administrator for " + user.getEmail());
        return toDTO(saved);
    }

    public void delete(String id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
        driverRepository.findByUserId(user.getId()).ifPresent(driver -> {
            driver.setUserId(null);
            driver.setStatus(DriverStatus.INACTIVE);
            driverRepository.save(driver);
        });
        auditLogService.recordCurrent("USER_DELETED", "USER", id, "User account deleted: " + user.getEmail());
        userRepository.deleteById(id);
    }

    public UserDTO toDTO(User user) {
        return UserDTO.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .phone(user.getPhone())
                .profilePicture(user.getProfilePicture())
                .active(user.isActive())
                .approvalStatus(effectiveApprovalStatus(user))
                .approvedBy(user.getApprovedBy())
                .approvedAt(user.getApprovedAt())
                .rejectedBy(user.getRejectedBy())
                .rejectedAt(user.getRejectedAt())
                .rejectionReason(user.getRejectionReason())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .lastLogin(user.getLastLogin())
                .lastLoginIp(user.getLastLoginIp())
                .lastLoginDevice(user.getLastLoginDevice())
                .twoFactorEnabled(user.isTwoFactorEnabled())
                .twoFactorMethod(user.getTwoFactorMethod())
                .twoFactorEnabledAt(user.getTwoFactorEnabledAt())
                .build();
    }
}
