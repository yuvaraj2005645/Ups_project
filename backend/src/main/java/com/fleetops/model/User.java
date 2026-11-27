package com.fleetops.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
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
    @Column(name="created_at")
    private LocalDateTime createdAt;
    @Column(name="last_login")
    private LocalDateTime lastLogin;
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
}
