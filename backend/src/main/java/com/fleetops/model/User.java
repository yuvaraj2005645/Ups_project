package com.fleetops.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "users")
public class User {
    @Id
    private String id; // USR-001
    private String name;
    @Column(unique = true, nullable = false)
    private String email;
    @Column(name = "password_hash", nullable = false)
    private String password;
    @Enumerated(EnumType.STRING)
    private Role role; // enum: ADMIN, DISPATCHER, DRIVER
    private String phone;
    @Column(name="profile_picture")
    private String profilePicture;
    private boolean active;
    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false)
    @Builder.Default
    private UserApprovalStatus approvalStatus = UserApprovalStatus.APPROVED;
    @Column(name = "approved_by")
    private String approvedBy;
    @Column(name = "approved_at")
    private LocalDateTime approvedAt;
    @Column(name = "rejected_by")
    private String rejectedBy;
    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;
    @Column(name = "rejection_reason")
    private String rejectionReason;
    @Column(name="created_at")
    private LocalDateTime createdAt;
    @Column(name="updated_at")
    private LocalDateTime updatedAt;
    @Column(name="last_login")
    private LocalDateTime lastLogin;
    @Column(name = "last_login_ip", length = 64)
    private String lastLoginIp;
    @Column(name = "last_login_device", length = 255)
    private String lastLoginDevice;
    @Column(name="reset_password_token")
    private String resetPasswordToken;
    @Column(name="reset_password_expires_at")
    private LocalDateTime resetPasswordExpiresAt;
    @Column(name = "otp_code")
    private String otpCode;
    @Column(name = "otp_expires_at")
    private LocalDateTime otpExpiresAt;
    @Column(name = "otp_last_requested_at")
    private LocalDateTime otpLastRequestedAt;
    @Column(name = "otp_verified")
    private Boolean otpVerified;

    @Column(name = "two_factor_enabled", nullable = false)
    @Builder.Default
    private boolean twoFactorEnabled = false;
    @Column(name = "two_factor_method", length = 30)
    private String twoFactorMethod;
    @Column(name = "two_factor_enabled_at")
    private LocalDateTime twoFactorEnabledAt;
    @Column(name = "two_factor_otp_hash")
    private String twoFactorOtpHash;
    @Column(name = "two_factor_otp_expires_at")
    private LocalDateTime twoFactorOtpExpiresAt;
    @Column(name = "two_factor_otp_attempts", nullable = false)
    @Builder.Default
    private int twoFactorOtpAttempts = 0;
    @Column(name = "two_factor_otp_last_sent_at")
    private LocalDateTime twoFactorOtpLastSentAt;

    @Column(name = "token_version", nullable = false)
    @Builder.Default
    private long tokenVersion = 0L;

    @Version
    @Builder.Default
    private Long version = 0L;

    public void revokeTokens() {
        this.tokenVersion = this.tokenVersion + 1L;
    }
}
