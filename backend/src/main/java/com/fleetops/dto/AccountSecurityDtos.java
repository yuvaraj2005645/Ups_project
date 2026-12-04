package com.fleetops.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public class AccountSecurityDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginHistoryItemDto {
        private String id;
        private LocalDateTime loginAt;
        private String device;
        private String ipAddress;
        private String location;
        private String status;
        private String failureReason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActiveSessionDto {
        private String id;
        private String device;
        private String ipAddress;
        private String location;
        private LocalDateTime createdAt;
        private LocalDateTime lastActivityAt;
        private LocalDateTime expiresAt;
        private boolean current;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SessionActivityResponse {
        private LocalDateTime lastSuccessfulLogin;
        private String lastLoginDevice;
        private String lastLoginIp;
        private long activeSessionCount;
        private String currentSessionId;
        private List<ActiveSessionDto> activeSessions;
        private List<LoginHistoryItemDto> recentLoginHistory;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LogoutOtherSessionsResponse {
        private int revokedCount;
        private long activeSessionCount;
        private boolean currentSessionPreserved;
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationPreferencesDto {
        private boolean emailSecurityAlerts;
        private boolean accountActivityNotifications;
        private boolean systemNotifications;
        private boolean operationalNotifications;
        private boolean emailDeliveryConfigured;
        private LocalDateTime updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TwoFactorStatusDto {
        private boolean enabled;
        private String method;
        private LocalDateTime enabledAt;
        private boolean emailConfigured;
        private boolean otpPending;
        private LocalDateTime lastOtpSentAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TwoFactorSetupResponse {
        private String method;
        private int expiryMinutes;
        private int resendCooldownSeconds;
        private String message;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TwoFactorVerifyRequest {
        @NotBlank(message = "Verification OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "Verification code must be a 6-digit number")
        private String otp;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TwoFactorDisableRequest {
        @NotBlank(message = "Current password is required to disable 2FA")
        private String currentPassword;
    }
}
