package com.fleetops.service;

import com.fleetops.dto.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.PasswordResetVerificationRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(noRollbackFor = BusinessRuleException.class)
public class AuthService {

    private static final DateTimeFormatter ADMIN_NOTIF_DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    private final UserRepository userRepository;
    private final DriverRepository driverRepository;
    private final PasswordResetVerificationRepository verificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UserService userService;
    private final EmailService emailService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private NotificationService notificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AuditLogService auditLogService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AccountSecurityService accountSecurityService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.fleetops.security.AuthLookupCache authLookupCache;

    @Value("${fleetops.auth.otp-expiry-minutes:5}")
    private int otpExpiryMinutes = 5;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public LoginResponse login(LoginRequest request) {
        return login(request, null);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public LoginResponse login(LoginRequest request, HttpServletRequest httpRequest) {
        User user = userRepository.findByEmailIgnoreCase(request.getEmail())
                .orElseThrow(() -> new BusinessRuleException("Invalid email or password"));

        AccountSecurityService.ClientMetadata meta = accountSecurityService != null
                ? accountSecurityService.extractClientMetadata(httpRequest)
                : null;

        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), user.getPassword());
        if (!passwordMatches) {
            if (accountSecurityService != null) {
                accountSecurityService.recordFailedLogin(user, meta, "Invalid password");
            }
            throw new BusinessRuleException("Invalid email or password");
        }

        if (user.getApprovalStatus() == UserApprovalStatus.PENDING) {
            if (accountSecurityService != null) {
                accountSecurityService.recordFailedLogin(user, meta, "Account awaiting approval");
            }
            throw new BusinessRuleException(
                    "Your registration was successful and is currently awaiting Admin approval. You will receive an email once your account has been approved.");
        }

        if (user.getApprovalStatus() == UserApprovalStatus.REJECTED) {
            if (accountSecurityService != null) {
                accountSecurityService.recordFailedLogin(user, meta, "Registration rejected");
            }
            throw new BusinessRuleException(
                    "Your registration has not been approved. Please check your registered email for further information or contact the FleetOps Administrator.");
        }

        if (!user.isActive()) {
            if (accountSecurityService != null) {
                accountSecurityService.recordFailedLogin(user, meta, "Account disabled");
            }
            throw new BusinessRuleException("Account is disabled. Please contact administrator.");
        }

        if (user.isTwoFactorEnabled() && accountSecurityService != null) {
            String otp = request.getOtp();
            if (otp == null || otp.isBlank()) {
                accountSecurityService.issueLoginTwoFactorChallenge(user);
                return LoginResponse.builder()
                        .twoFactorRequired(true)
                        .twoFactorMethod(user.getTwoFactorMethod() != null ? user.getTwoFactorMethod() : "EMAIL_OTP")
                        .message("Two-factor verification code sent to your registered email address.")
                        .build();
            }
            try {
                accountSecurityService.verifyLoginTwoFactorOtp(user, otp);
            } catch (BusinessRuleException ex) {
                accountSecurityService.recordFailedLogin(user, meta, "Invalid 2FA verification code");
                throw ex;
            }
        }

        String sessionId = null;
        if (accountSecurityService != null) {
            sessionId = accountSecurityService.startSessionAndRecordSuccess(user, meta);
        } else if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> {
                user.setLastLogin(LocalDateTime.now());
                userRepository.save(user);
            });
        } else {
            user.setLastLogin(LocalDateTime.now());
            userRepository.save(user);
        }

        String token = (sessionId != null)
                ? jwtUtil.generateToken(user, sessionId)
                : jwtUtil.generateToken(user);
        return LoginResponse.builder()
                .token(token)
                .user(userService.toDTO(user))
                .sessionId(sessionId)
                .build();
    }

    public UserDTO register(RegisterRequest request) {
        if (request.getRole() == null || request.getRole().isAdminLevel()) {
            throw new BusinessRuleException("Admin registration is not permitted.");
        }

        if (request.getRole() != Role.DISPATCHER && request.getRole() != Role.DRIVER) {
            throw new BusinessRuleException("Registration is only permitted for Dispatcher and Driver roles.");
        }

        if (request.getName() == null || request.getName().isBlank()) {
            throw new BusinessRuleException("Full name is required.");
        }

        String email = request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        if (email.isBlank() || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new BusinessRuleException("Please provide a valid email address.");
        }

        if (request.getPassword() == null || request.getPassword().length() < 8) {
            throw new BusinessRuleException("Password must be at least 8 characters long.");
        }

        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BusinessRuleException("Passwords do not match.");
        }

        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new BusinessRuleException("An account with this email already exists. Please sign in or reset your password.");
        }

        LocalDateTime now = LocalDateTime.now();
        User user = User.builder()
                .id("USR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(request.getName().trim())
                .email(email)
                .phone(request.getPhone() != null && !request.getPhone().isBlank() ? request.getPhone().trim() : null)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .approvalStatus(UserApprovalStatus.PENDING)
                .active(false)
                .createdAt(now)
                .updatedAt(now)
                .build();

        User savedUser = userRepository.save(user);
        log.info("Registered new {} user pending Admin approval: {}", savedUser.getRole(), savedUser.getEmail());

        if (request.getRole() == Role.DRIVER) {
            if (driverRepository.findByEmailIgnoreCase(email).isEmpty()) {
                Driver driver = Driver.builder()
                        .id("DR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                        .name(savedUser.getName())
                        .email(email)
                        .phone(savedUser.getPhone())
                        .verificationStatus(DriverVerificationStatus.PROFILE_INCOMPLETE)
                        .status(DriverStatus.INACTIVE)
                        .userId(savedUser.getId())
                        .createdAt(now)
                        .performanceRating(0.0)
                        .totalDeliveries(0)
                        .successfulDeliveries(0)
                        .build();
                driverRepository.save(driver);
                log.info("Created incomplete driver profile for {} awaiting approval & credential verification", email);
            }
        }

        // Notify active Administrators (ADMIN and SUPER_ADMIN) in-app and trigger post-commit emails
        java.util.LinkedHashMap<String, User> adminMap = new java.util.LinkedHashMap<>();
        userRepository.findByRole(Role.SUPER_ADMIN).stream()
                .filter(User::isActive)
                .forEach(a -> adminMap.put(a.getId(), a));
        userRepository.findByRole(Role.ADMIN).stream()
                .filter(User::isActive)
                .forEach(a -> adminMap.put(a.getId(), a));
        List<User> admins = new java.util.ArrayList<>(adminMap.values());

        if (notificationService != null) {
            String roleSentence = savedUser.getRole() == Role.DISPATCHER
                    ? "A new Dispatcher has registered and is waiting for approval."
                    : "A new Driver has registered and is waiting for approval.";
            String notifMsg = roleSentence
                    + "\nName: " + savedUser.getName()
                    + "\nEmail: " + savedUser.getEmail()
                    + "\nRole: " + savedUser.getRole().name()
                    + "\nRegistration Date: " + ADMIN_NOTIF_DATE_FMT.format(now)
                    + "\nStatus: Pending Approval";
            for (User admin : admins) {
                notificationService.addNotification(
                        NotificationType.USER_APPROVAL_REQUIRED,
                        "New User Registration – Approval Required",
                        notifMsg,
                        savedUser.getId(),
                        admin.getId()
                );
            }
        }

        if (auditLogService != null) {
            auditLogService.record(
                    savedUser.getId(), savedUser.getName(), savedUser.getRole().name(),
                    "USER_REGISTERED_PENDING", "USER", savedUser.getId(),
                    "New " + savedUser.getRole().name() + " registration awaiting Admin approval");
        }

        UserDTO savedDto = userService.toDTO(savedUser);
        // Ensure DTO preserves actual PENDING state even when userService is mocked in tests
        savedDto.setApprovalStatus(UserApprovalStatus.PENDING);
        savedDto.setActive(false);

        RegistrationEmailHelper.dispatchAfterCommit(savedDto, emailService::sendRegistrationPendingEmailAsync);
        for (User admin : admins) {
            if (admin.getEmail() != null && !admin.getEmail().isBlank()) {
                RegistrationEmailHelper.runAfterCommit(() ->
                        emailService.sendAdminNewUserNotificationEmailAsync(admin.getEmail(), savedDto));
            }
        }
        return savedDto;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String forgotPassword(String email) {
        return sendOtp(email);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public String sendOtp(String email) {
        String normalizedEmail = email != null ? email.trim().toLowerCase() : "";
        if (normalizedEmail.isBlank() || !normalizedEmail.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            log.warn("[FleetOps Auth] Forgot-password OTP requested with invalid email format.");
            throw new BusinessRuleException("Please provide a valid email address.");
        }

        if (!emailService.isConfigured()) {
            log.error("[FleetOps Email Service] Gmail API OAuth2 delivery is disabled or not configured ({}).",
                    emailService.describeConfigurationIssue());
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);

        // Account enumeration prevention: return identical message if email not found
        if (userOpt.isEmpty()) {
            return "If an account exists with this email address, a verification code will be sent.";
        }

        User user = userOpt.get();

        // Enforce 60-second rate-limiting between OTP requests
        Optional<PasswordResetVerification> latestOpt =
                verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(normalizedEmail);
        if (latestOpt.isPresent()) {
            PasswordResetVerification latest = latestOpt.get();
            if (latest.getCreatedAt() != null && latest.getCreatedAt().plusSeconds(60).isAfter(LocalDateTime.now())) {
                long remainingSeconds = Duration.between(LocalDateTime.now(), latest.getCreatedAt().plusSeconds(60)).getSeconds();
                throw new BusinessRuleException("Please wait " + Math.max(1, remainingSeconds) + " seconds before requesting another OTP.");
            }
        }

        // Generate cryptographically secure 6-digit OTP and dispatch email outside open DB transaction
        SecureRandom random = new SecureRandom();
        String rawOtp = String.format("%06d", random.nextInt(1_000_000));
        emailService.sendOtpEmail(user.getEmail(), rawOtp);

        int validMinutes = otpExpiryMinutes > 0 ? otpExpiryMinutes : 5;
        PasswordResetVerification verification = PasswordResetVerification.builder()
                .id("PRV-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .userId(user.getId())
                .email(user.getEmail())
                .otpHash(passwordEncoder.encode(rawOtp))
                .expiresAt(LocalDateTime.now().plusMinutes(validMinutes))
                .failedAttempts(0)
                .verified(false)
                .used(false)
                .createdAt(LocalDateTime.now())
                .build();

        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> {
                verificationRepository.invalidateAllPendingByEmail(normalizedEmail);
                verificationRepository.save(verification);
            });
        } else {
            verificationRepository.invalidateAllPendingByEmail(normalizedEmail);
            verificationRepository.save(verification);
        }

        return "If an account exists with this email address, a verification code will be sent.";
    }

    public VerifyOtpResponse verifyOtp(VerifyOtpRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        PasswordResetVerification verification = verificationRepository
                .findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(email)
                .orElseThrow(() -> new BusinessRuleException("No active OTP request found for this email. Please request a new OTP."));

        if (verification.isVerified()) {
            throw new BusinessRuleException("OTP already verified. Please proceed to set a new password.");
        }

        if (LocalDateTime.now().isAfter(verification.getExpiresAt())) {
            verification.setUsed(true);
            verificationRepository.save(verification);
            throw new BusinessRuleException("OTP expired. Please request a new OTP.");
        }

        if (verification.getFailedAttempts() >= 5) {
            verification.setUsed(true);
            verificationRepository.save(verification);
            throw new BusinessRuleException("Too many incorrect attempts. This OTP has been invalidated. Please request a new OTP.");
        }

        boolean matches = passwordEncoder.matches(request.getOtp().trim(), verification.getOtpHash());
        if (!matches) {
            verification.setFailedAttempts(verification.getFailedAttempts() + 1);
            if (verification.getFailedAttempts() >= 5) {
                verification.setUsed(true);
                verificationRepository.save(verification);
                throw new BusinessRuleException("Too many incorrect attempts. This OTP has been invalidated. Please request a new OTP.");
            }
            verificationRepository.save(verification);
            int remaining = 5 - verification.getFailedAttempts();
            throw new BusinessRuleException("Invalid OTP. " + remaining + " attempt(s) remaining.");
        }

        // OTP matches: generate single-use reset authorization token
        String rawResetToken = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        verification.setVerified(true);
        verification.setResetTokenHash(passwordEncoder.encode(rawResetToken));
        verification.setResetTokenExpiresAt(LocalDateTime.now().plusMinutes(10));
        verificationRepository.save(verification);

        return VerifyOtpResponse.builder()
                .email(verification.getEmail())
                .resetToken(rawResetToken)
                .message("OTP verified successfully. Please proceed to set a new password.")
                .build();
    }

    public String resetPassword(ResetPasswordRequest request) {
        String token = request.getEffectiveToken();
        if (token == null || token.isBlank()) {
            throw new BusinessRuleException("Reset authorization token is required.");
        }

        if (request.getNewPassword() == null || request.getNewPassword().length() < 8) {
            throw new BusinessRuleException("Password must be at least 8 characters long.");
        }

        if (request.getConfirmPassword() != null && !request.getConfirmPassword().isBlank()) {
            if (!request.getNewPassword().equals(request.getConfirmPassword())) {
                throw new BusinessRuleException("Passwords do not match.");
            }
        }

        String email = request.getEmail().trim().toLowerCase();
        PasswordResetVerification verification = verificationRepository
                .findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc(email)
                .orElseThrow(() -> new BusinessRuleException("Invalid or expired password reset session. Please request a new OTP."));

        if (!verification.isVerified()) {
            throw new BusinessRuleException("OTP verification is required before resetting password.");
        }

        if (verification.getResetTokenExpiresAt() == null || LocalDateTime.now().isAfter(verification.getResetTokenExpiresAt())) {
            verification.setUsed(true);
            verificationRepository.save(verification);
            throw new BusinessRuleException("Reset authorization token has expired. Please request a new OTP.");
        }

        if (verification.getResetTokenHash() == null || !passwordEncoder.matches(token, verification.getResetTokenHash())) {
            throw new BusinessRuleException("Invalid reset authorization token.");
        }

        User user = userRepository.findByEmailIgnoreCase(verification.getEmail())
                .orElseThrow(() -> new BusinessRuleException("User account not found."));

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setResetPasswordToken(null);
        user.setResetPasswordExpiresAt(null);
        user.revokeTokens();
        userRepository.save(user);
        if (authLookupCache != null) {
            authLookupCache.evictUser(user.getId(), user.getEmail());
        }

        if (accountSecurityService != null) {
            accountSecurityService.revokeAllUserSessions(user.getId());
            accountSecurityService.notifySecurityEmailIfEnabled(user, "Password Reset Completed",
                    "Your FleetOps account password was reset via email OTP verification and active sessions were signed out.");
        }

        // Invalidate verification record so token can never be reused
        verification.setUsed(true);
        verificationRepository.save(verification);

        log.info("Password successfully updated for user: {}", user.getEmail());
        return "Password updated successfully. Please sign in using your new password.";
    }

    @Transactional(readOnly = true)
    public UserDTO getCurrentUser(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
        return userService.toDTO(user);
    }

    public void changePassword(String email, String currentPassword, String newPassword) {
        if (currentPassword == null || currentPassword.isBlank()) {
            throw new BusinessRuleException("Current password is required.");
        }
        validateStrongPassword(newPassword);

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BusinessRuleException("Current password is incorrect.");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new BusinessRuleException("New password must be different from your current password.");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(LocalDateTime.now());
        user.revokeTokens();
        userRepository.save(user);
        if (authLookupCache != null) {
            authLookupCache.evictUser(user.getId(), user.getEmail());
        }

        if (accountSecurityService != null) {
            accountSecurityService.revokeAllUserSessions(user.getId());
            accountSecurityService.notifySecurityEmailIfEnabled(user, "Password Changed",
                    "Your FleetOps account password was changed and active sessions were signed out.");
        }
        if (auditLogService != null) {
            auditLogService.recordCurrent("PASSWORD_CHANGED", "USER", user.getId(),
                    "Password changed and active JWT sessions revoked for " + user.getEmail());
        }
        log.info("User changed password: {}", user.getEmail());
    }

    public UserDTO updateProfile(String email, UpdateUserRequest request) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));

        if (request.getName() != null) {
            String trimmedName = request.getName().trim();
            if (trimmedName.length() < 2 || trimmedName.length() > 100) {
                throw new BusinessRuleException("Full name must be between 2 and 100 characters.");
            }
            user.setName(trimmedName);
        }
        if (request.getPhone() != null) {
            String trimmedPhone = request.getPhone().trim();
            if (trimmedPhone.isEmpty()) {
                user.setPhone(null);
            } else if (!trimmedPhone.matches("^\\+?[0-9()\\s-]{7,20}$")) {
                throw new BusinessRuleException("Please provide a valid phone number.");
            } else {
                user.setPhone(trimmedPhone);
            }
        }
        if (Boolean.TRUE.equals(request.getClearProfilePicture())) {
            user.setProfilePicture(null);
        } else if (request.getProfilePicture() != null) {
            String pic = request.getProfilePicture().trim();
            if (pic.isEmpty()) {
                user.setProfilePicture(null);
            } else {
                if (!pic.matches("^data:image/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=\\s]+$")) {
                    throw new BusinessRuleException("Profile photo must be a valid PNG, JPG, WEBP, or GIF image.");
                }
                if (pic.length() > 2_800_000) {
                    throw new BusinessRuleException("Profile photo must not exceed 2 MB.");
                }
                user.setProfilePicture(pic);
            }
        }

        user.setUpdatedAt(LocalDateTime.now());
        User saved = userRepository.save(user);

        if (saved.getRole() == Role.DRIVER) {
            driverRepository.findByUserId(saved.getId())
                    .or(() -> driverRepository.findByEmailIgnoreCase(saved.getEmail()))
                    .ifPresent(d -> {
                        d.setName(saved.getName());
                        if (saved.getPhone() != null && !saved.getPhone().isBlank()) {
                            d.setPhone(saved.getPhone());
                        }
                        driverRepository.save(d);
                    });
        }
        if (auditLogService != null) {
            auditLogService.recordCurrent("PROFILE_UPDATED", "USER", saved.getId(),
                    "Profile information updated for " + saved.getEmail());
        }
        return userService.toDTO(saved);
    }

    public UserDTO updateOnboardingStatus(String email, boolean completed) {
        return userService.updateOnboardingStatus(email, completed);
    }

    public static void validateStrongPassword(String password) {
        if (password == null || password.length() < 8) {
            throw new BusinessRuleException("Password must be at least 8 characters long.");
        }
        if (!password.matches(".*[A-Z].*")
                || !password.matches(".*[a-z].*")
                || !password.matches(".*[0-9].*")
                || !password.matches(".*[^A-Za-z0-9].*")) {
            throw new BusinessRuleException("New password must include uppercase, lowercase, number, and special character.");
        }
    }
}
