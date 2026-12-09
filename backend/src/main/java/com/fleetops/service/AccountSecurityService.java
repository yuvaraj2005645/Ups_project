package com.fleetops.service;

import com.fleetops.dto.AccountSecurityDtos.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.exception.ValidationException;
import com.fleetops.model.User;
import com.fleetops.model.UserLoginHistory;
import com.fleetops.model.UserNotificationPreference;
import com.fleetops.model.UserSession;
import com.fleetops.repository.UserLoginHistoryRepository;
import com.fleetops.repository.UserNotificationPreferenceRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.repository.UserSessionRepository;
import com.fleetops.security.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(noRollbackFor = BusinessRuleException.class)
public class AccountSecurityService {

    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private final UserRepository userRepository;
    private final UserLoginHistoryRepository loginHistoryRepository;
    private final UserSessionRepository sessionRepository;
    private final UserNotificationPreferenceRepository preferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final EmailService emailService;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    @Autowired(required = false)
    private com.fleetops.security.AuthLookupCache authLookupCache;

    @Value("${fleetops.auth.otp-expiry-minutes:5}")
    private int otpExpiryMinutes = 5;

    public record ClientMetadata(String ipAddress, String userAgent, String deviceLabel, String location) {}

    public ClientMetadata extractClientMetadata(HttpServletRequest request) {
        if (request == null) {
            return new ClientMetadata("Unknown", "", "API Client", null);
        }
        String ip = firstHeader(request, "X-Forwarded-For");
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        if (ip == null || ip.isBlank()) {
            ip = firstHeader(request, "X-Real-IP");
        }
        if (ip == null || ip.isBlank()) {
            ip = request.getRemoteAddr();
        }
        if (ip == null || ip.isBlank()) {
            ip = "Unknown";
        }
        String ua = request.getHeader("User-Agent");
        String device = parseDeviceLabel(ua);
        String geo = trimToNull(firstHeader(request, "X-Geo-Location"));
        if (geo == null) {
            String city = trimToNull(firstHeader(request, "CF-IPCity"));
            String country = trimToNull(firstHeader(request, "CF-IPCountry"));
            if (city != null && country != null) geo = city + ", " + country;
            else if (country != null) geo = country;
        }
        return new ClientMetadata(ip.trim(), ua != null ? ua : "", device, geo);
    }

    public String parseDeviceLabel(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "Unknown Browser";
        }
        String ua = userAgent;
        String browser = "Browser";
        if (ua.contains("Edg/")) browser = "Microsoft Edge";
        else if (ua.contains("OPR/") || ua.contains("Opera")) browser = "Opera";
        else if (ua.contains("Chrome/") && !ua.contains("Edg/")) browser = "Google Chrome";
        else if (ua.contains("Firefox/")) browser = "Mozilla Firefox";
        else if (ua.contains("Safari/") && !ua.contains("Chrome/")) browser = "Safari";
        else if (ua.toLowerCase().contains("postman")) browser = "Postman Client";
        else if (ua.toLowerCase().contains("curl")) browser = "cURL Client";

        String os = "Unknown OS";
        if (ua.contains("Windows NT")) os = "Windows";
        else if (ua.contains("Mac OS X") && !ua.contains("iPhone") && !ua.contains("iPad")) os = "macOS";
        else if (ua.contains("Android")) os = "Android";
        else if (ua.contains("iPhone") || ua.contains("iPad")) os = "iOS";
        else if (ua.contains("Linux")) os = "Linux";

        return browser + " on " + os;
    }

    public void recordFailedLogin(User user, ClientMetadata meta, String reason) {
        if (user == null) return;
        ClientMetadata safe = meta != null ? meta : new ClientMetadata("Unknown", "", "Unknown Browser", null);
        loginHistoryRepository.save(UserLoginHistory.builder()
                .id("LH-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .userId(user.getId())
                .loginAt(LocalDateTime.now())
                .ipAddress(safe.ipAddress())
                .userAgent(safe.userAgent())
                .deviceLabel(safe.deviceLabel())
                .location(safe.location())
                .status("FAILED")
                .failureReason(reason)
                .build());
    }

    public String startSessionAndRecordSuccess(User user, ClientMetadata meta) {
        ClientMetadata safe = meta != null ? meta : new ClientMetadata("Unknown", "", "Unknown Browser", null);
        LocalDateTime now = LocalDateTime.now();
        long expMs = Math.max(60_000L, jwtUtil.getExpirationMs());
        String sessionId = "SES-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();

        sessionRepository.save(UserSession.builder()
                .id(sessionId)
                .userId(user.getId())
                .tokenVersionSnapshot(user.getTokenVersion())
                .ipAddress(safe.ipAddress())
                .userAgent(safe.userAgent())
                .deviceLabel(safe.deviceLabel())
                .location(safe.location())
                .createdAt(now)
                .lastActivityAt(now)
                .expiresAt(now.plusSeconds(expMs / 1000L))
                .revoked(false)
                .build());

        loginHistoryRepository.save(UserLoginHistory.builder()
                .id("LH-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase())
                .userId(user.getId())
                .loginAt(now)
                .ipAddress(safe.ipAddress())
                .userAgent(safe.userAgent())
                .deviceLabel(safe.deviceLabel())
                .location(safe.location())
                .status("SUCCESS")
                .build());

        user.setLastLogin(now);
        user.setLastLoginIp(safe.ipAddress());
        user.setLastLoginDevice(safe.deviceLabel());
        userRepository.save(user);

        auditLogService.record(
                user.getId(),
                user.getName(),
                user.getRole() != null ? user.getRole().name() : "USER",
                "USER_LOGIN",
                "USER",
                user.getId(),
                "Successful sign-in from " + safe.deviceLabel() + " (" + safe.ipAddress() + ")"
        );
        return sessionId;
    }

    public void revokeAllUserSessions(String userId) {
        if (userId == null || userId.isBlank()) return;
        sessionRepository.revokeAllSessions(userId, LocalDateTime.now());
        if (authLookupCache != null) {
            authLookupCache.evictUserId(userId);
        }
    }

    @Transactional(readOnly = true)
    public SessionActivityResponse getSessionActivity(String email, String currentSessionId) {
        User user = getUserByEmail(email);
        LocalDateTime now = LocalDateTime.now();
        List<UserSession> active = sessionRepository
                .findByUserIdAndRevokedFalseAndExpiresAtAfterOrderByLastActivityAtDesc(user.getId(), now);

        List<ActiveSessionDto> sessionDtos = active.stream()
                .map(s -> ActiveSessionDto.builder()
                        .id(s.getId())
                        .device(s.getDeviceLabel())
                        .ipAddress(s.getIpAddress())
                        .location(s.getLocation())
                        .createdAt(s.getCreatedAt())
                        .lastActivityAt(s.getLastActivityAt())
                        .expiresAt(s.getExpiresAt())
                        .current(currentSessionId != null && currentSessionId.equals(s.getId()))
                        .build())
                .toList();

        List<LoginHistoryItemDto> historyDtos = loginHistoryRepository
                .findTop25ByUserIdOrderByLoginAtDesc(user.getId())
                .stream()
                .map(h -> LoginHistoryItemDto.builder()
                        .id(h.getId())
                        .loginAt(h.getLoginAt())
                        .device(h.getDeviceLabel())
                        .ipAddress(h.getIpAddress())
                        .location(h.getLocation())
                        .status(h.getStatus())
                        .failureReason(h.getFailureReason())
                        .build())
                .toList();

        return SessionActivityResponse.builder()
                .lastSuccessfulLogin(user.getLastLogin())
                .lastLoginDevice(user.getLastLoginDevice())
                .lastLoginIp(user.getLastLoginIp())
                .activeSessionCount(sessionDtos.size())
                .currentSessionId(currentSessionId)
                .activeSessions(sessionDtos)
                .recentLoginHistory(historyDtos)
                .build();
    }

    public void logoutCurrentSession(String email, String sessionId) {
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if (sessionId != null && !sessionId.isBlank()) {
            sessionRepository.findByIdAndRevokedFalse(sessionId).ifPresent(session -> {
                if (user.getId().equals(session.getUserId())) {
                    session.setRevoked(true);
                    session.setRevokedAt(now);
                    sessionRepository.save(session);
                }
            });
            if (authLookupCache != null) {
                authLookupCache.evictSession(sessionId);
            }
        } else {
            user.revokeTokens();
            userRepository.save(user);
            sessionRepository.revokeAllSessions(user.getId(), now);
            if (authLookupCache != null) {
                authLookupCache.evictUser(user.getId(), user.getEmail());
            }
        }
    }

    public LogoutOtherSessionsResponse logoutOtherSessions(String email, String currentSessionId) {
        User user = getUserByEmail(email);
        LocalDateTime now = LocalDateTime.now();
        int revokedCount;
        boolean preserved;
        if (currentSessionId != null && !currentSessionId.isBlank()) {
            revokedCount = sessionRepository.revokeOtherSessions(user.getId(), currentSessionId, now);
            preserved = true;
        } else {
            revokedCount = sessionRepository.revokeAllSessions(user.getId(), now);
            user.revokeTokens();
            userRepository.save(user);
            preserved = false;
        }
        if (authLookupCache != null) {
            authLookupCache.evictUser(user.getId(), user.getEmail());
        }

        long remaining = sessionRepository.countByUserIdAndRevokedFalseAndExpiresAtAfter(user.getId(), now);
        auditLogService.recordCurrent("OTHER_SESSIONS_REVOKED", "USER", user.getId(),
                "Revoked " + revokedCount + " other active session(s) for " + user.getEmail());

        notifySecurityEmailIfEnabled(user, "Other Active Sessions Signed Out",
                revokedCount + " other active session(s) were signed out from your account.");

        String msg = revokedCount > 0
                ? revokedCount + " other session(s) signed out successfully."
                : "No other active sessions were found.";

        return LogoutOtherSessionsResponse.builder()
                .revokedCount(revokedCount)
                .activeSessionCount(remaining)
                .currentSessionPreserved(preserved)
                .message(msg)
                .build();
    }

    @Transactional(readOnly = true)
    public NotificationPreferencesDto getNotificationPreferences(String email) {
        User user = getUserByEmail(email);
        UserNotificationPreference pref = preferenceRepository.findById(user.getId())
                .orElseGet(() -> UserNotificationPreference.builder()
                        .userId(user.getId())
                        .emailSecurityAlerts(true)
                        .accountActivityNotifications(true)
                        .systemNotifications(true)
                        .operationalNotifications(true)
                        .updatedAt(user.getCreatedAt())
                        .build());
        return NotificationPreferencesDto.builder()
                .emailSecurityAlerts(pref.isEmailSecurityAlerts())
                .accountActivityNotifications(pref.isAccountActivityNotifications())
                .systemNotifications(pref.isSystemNotifications())
                .operationalNotifications(pref.isOperationalNotifications())
                .emailDeliveryConfigured(emailService.isConfigured())
                .updatedAt(pref.getUpdatedAt())
                .build();
    }

    public NotificationPreferencesDto updateNotificationPreferences(String email, NotificationPreferencesDto dto) {
        if (dto == null) {
            throw new ValidationException("Notification preferences payload is required.");
        }
        User user = getUserByEmail(email);
        UserNotificationPreference entity = UserNotificationPreference.builder()
                .userId(user.getId())
                .emailSecurityAlerts(dto.isEmailSecurityAlerts())
                .accountActivityNotifications(dto.isAccountActivityNotifications())
                .systemNotifications(dto.isSystemNotifications())
                .operationalNotifications(dto.isOperationalNotifications())
                .updatedAt(LocalDateTime.now())
                .build();
        UserNotificationPreference saved = preferenceRepository.save(entity);
        auditLogService.recordCurrent("NOTIFICATION_PREFERENCES_UPDATED", "USER", user.getId(),
                "Updated notification preferences for " + user.getEmail());

        return NotificationPreferencesDto.builder()
                .emailSecurityAlerts(saved.isEmailSecurityAlerts())
                .accountActivityNotifications(saved.isAccountActivityNotifications())
                .systemNotifications(saved.isSystemNotifications())
                .operationalNotifications(saved.isOperationalNotifications())
                .emailDeliveryConfigured(emailService.isConfigured())
                .updatedAt(saved.getUpdatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public TwoFactorStatusDto getTwoFactorStatus(String email) {
        User user = getUserByEmail(email);
        LocalDateTime now = LocalDateTime.now();
        boolean otpPending = user.getTwoFactorOtpHash() != null
                && user.getTwoFactorOtpExpiresAt() != null
                && user.getTwoFactorOtpExpiresAt().isAfter(now);
        return TwoFactorStatusDto.builder()
                .enabled(user.isTwoFactorEnabled())
                .method(user.getTwoFactorMethod())
                .enabledAt(user.getTwoFactorEnabledAt())
                .emailConfigured(emailService.isConfigured())
                .otpPending(otpPending)
                .lastOtpSentAt(user.getTwoFactorOtpLastSentAt())
                .build();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TwoFactorSetupResponse initiateTwoFactorSetup(String email) {
        User user = getUserByEmail(email);
        if (user.isTwoFactorEnabled()) {
            throw new BusinessRuleException("Two-Factor Authentication is already enabled on your account.");
        }
        if (!emailService.isConfigured()) {
            throw new BusinessRuleException("Email delivery (Gmail API) is not configured on the server, so Email OTP 2FA cannot be activated.");
        }
        LocalDateTime now = LocalDateTime.now();
        enforceOtpCooldown(user.getTwoFactorOtpLastSentAt(), now);

        String rawOtp = generateSixDigitOtp();
        emailService.sendTwoFactorOtpEmail(user.getEmail(), rawOtp, "Enable Two-Factor Authentication");

        int expiry = otpExpiryMinutes > 0 ? otpExpiryMinutes : 5;
        String encodedOtp = passwordEncoder.encode(rawOtp);
        Runnable persist = () -> {
            User fresh = getUserByEmail(email);
            fresh.setTwoFactorOtpHash(encodedOtp);
            fresh.setTwoFactorOtpExpiresAt(LocalDateTime.now().plusMinutes(expiry));
            fresh.setTwoFactorOtpAttempts(0);
            fresh.setTwoFactorOtpLastSentAt(LocalDateTime.now());
            userRepository.save(fresh);
            auditLogService.recordCurrent("TWO_FACTOR_SETUP_INITIATED", "USER", fresh.getId(),
                    "Initiated Email OTP 2FA verification for " + fresh.getEmail());
        };
        runInTx(persist);

        return TwoFactorSetupResponse.builder()
                .method("EMAIL_OTP")
                .expiryMinutes(expiry)
                .resendCooldownSeconds(RESEND_COOLDOWN_SECONDS)
                .message("Verification code sent to " + user.getEmail() + ". Enter the 6-digit code to enable 2FA.")
                .build();
    }

    public TwoFactorStatusDto verifyAndEnableTwoFactor(String email, String otp) {
        User user = getUserByEmail(email);
        validateTwoFactorOtp(user, otp);

        LocalDateTime now = LocalDateTime.now();
        user.setTwoFactorEnabled(true);
        user.setTwoFactorMethod("EMAIL_OTP");
        user.setTwoFactorEnabledAt(now);
        clearTwoFactorOtpFields(user);
        userRepository.save(user);

        auditLogService.recordCurrent("TWO_FACTOR_ENABLED", "USER", user.getId(),
                "Enabled Email OTP Two-Factor Authentication for " + user.getEmail());
        notifySecurityEmailIfEnabled(user, "Two-Factor Authentication Enabled",
                "Email OTP Two-Factor Authentication is now active on your FleetOps account.");

        return getTwoFactorStatus(email);
    }

    public TwoFactorStatusDto disableTwoFactor(String email, String currentPassword) {
        User user = getUserByEmail(email);
        if (!user.isTwoFactorEnabled()) {
            throw new BusinessRuleException("Two-Factor Authentication is not currently enabled.");
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BusinessRuleException("Current password is incorrect.");
        }

        user.setTwoFactorEnabled(false);
        user.setTwoFactorMethod(null);
        user.setTwoFactorEnabledAt(null);
        clearTwoFactorOtpFields(user);
        userRepository.save(user);

        auditLogService.recordCurrent("TWO_FACTOR_DISABLED", "USER", user.getId(),
                "Disabled Two-Factor Authentication for " + user.getEmail());
        notifySecurityEmailIfEnabled(user, "Two-Factor Authentication Disabled",
                "Two-Factor Authentication has been disabled on your FleetOps account.");

        return getTwoFactorStatus(email);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void issueLoginTwoFactorChallenge(User user) {
        if (!emailService.isConfigured()) {
            throw new BusinessRuleException("Email delivery (Gmail API) is unavailable to dispatch your 2FA verification code.");
        }
        LocalDateTime now = LocalDateTime.now();
        if (user.getTwoFactorOtpHash() != null
                && user.getTwoFactorOtpExpiresAt() != null
                && user.getTwoFactorOtpExpiresAt().isAfter(now)
                && user.getTwoFactorOtpLastSentAt() != null
                && user.getTwoFactorOtpLastSentAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            return;
        }
        String rawOtp = generateSixDigitOtp();
        emailService.sendTwoFactorOtpEmail(user.getEmail(), rawOtp, "FleetOps Sign-In Verification");
        int expiry = otpExpiryMinutes > 0 ? otpExpiryMinutes : 5;
        String encodedOtp = passwordEncoder.encode(rawOtp);
        runInTx(() -> {
            user.setTwoFactorOtpHash(encodedOtp);
            user.setTwoFactorOtpExpiresAt(now.plusMinutes(expiry));
            user.setTwoFactorOtpAttempts(0);
            user.setTwoFactorOtpLastSentAt(now);
            userRepository.save(user);
        });
    }

    public boolean verifyLoginTwoFactorOtp(User user, String otp) {
        try {
            validateTwoFactorOtp(user, otp);
            clearTwoFactorOtpFields(user);
            userRepository.save(user);
            return true;
        } catch (BusinessRuleException ex) {
            userRepository.save(user);
            throw ex;
        }
    }

    public void notifySecurityEmailIfEnabled(User user, String title, String summary) {
        if (user == null || user.getEmail() == null) return;
        boolean enabled = preferenceRepository.findById(user.getId())
                .map(UserNotificationPreference::isEmailSecurityAlerts)
                .orElse(true);
        if (enabled) {
            emailService.sendSecurityAlertEmailAsync(user.getEmail(), user.getName(), title, summary);
        }
    }

    private void validateTwoFactorOtp(User user, String rawOtp) {
        String cleanOtp = rawOtp != null ? rawOtp.trim() : "";
        if (cleanOtp.isEmpty()) {
            throw new BusinessRuleException("Verification code is required.");
        }
        if (user.getTwoFactorOtpHash() == null || user.getTwoFactorOtpExpiresAt() == null) {
            throw new BusinessRuleException("No active verification code was found. Please request a new code.");
        }
        if (LocalDateTime.now().isAfter(user.getTwoFactorOtpExpiresAt())) {
            clearTwoFactorOtpFields(user);
            throw new BusinessRuleException("Verification code has expired. Please request a new code.");
        }
        if (user.getTwoFactorOtpAttempts() >= MAX_OTP_ATTEMPTS) {
            clearTwoFactorOtpFields(user);
            throw new BusinessRuleException("Too many failed attempts. Please request a new verification code.");
        }
        if (!passwordEncoder.matches(cleanOtp, user.getTwoFactorOtpHash())) {
            user.setTwoFactorOtpAttempts(user.getTwoFactorOtpAttempts() + 1);
            if (user.getTwoFactorOtpAttempts() >= MAX_OTP_ATTEMPTS) {
                clearTwoFactorOtpFields(user);
                throw new BusinessRuleException("Too many failed attempts. Please request a new verification code.");
            }
            int remaining = MAX_OTP_ATTEMPTS - user.getTwoFactorOtpAttempts();
            throw new BusinessRuleException("Invalid verification code. " + remaining + " attempt(s) remaining.");
        }
    }

    private void clearTwoFactorOtpFields(User user) {
        user.setTwoFactorOtpHash(null);
        user.setTwoFactorOtpExpiresAt(null);
        user.setTwoFactorOtpAttempts(0);
    }

    private void enforceOtpCooldown(LocalDateTime lastSentAt, LocalDateTime now) {
        if (lastSentAt != null && lastSentAt.plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            long wait = Math.max(1L, Duration.between(now, lastSentAt.plusSeconds(RESEND_COOLDOWN_SECONDS)).getSeconds());
            throw new BusinessRuleException("Please wait " + wait + " seconds before requesting another verification code.");
        }
    }

    private String generateSixDigitOtp() {
        return String.format("%06d", new SecureRandom().nextInt(1_000_000));
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
    }

    private void runInTx(Runnable action) {
        if (transactionTemplate != null) {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } else {
            action.run();
        }
    }

    private String firstHeader(HttpServletRequest req, String name) {
        String value = req.getHeader(name);
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }

    private String trimToNull(String val) {
        return (val != null && !val.isBlank()) ? val.trim() : null;
    }
}
