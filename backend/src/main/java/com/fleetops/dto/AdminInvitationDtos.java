package com.fleetops.dto;

import com.fleetops.model.AdminInvitationStatus;
import com.fleetops.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

public final class AdminInvitationDtos {

    private AdminInvitationDtos() {
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateInvitationRequest {
        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name cannot exceed 100 characters")
        private String fullName;

        @NotBlank(message = "Email address is required")
        @Email(message = "Valid email address is required")
        @Size(max = 150, message = "Email cannot exceed 150 characters")
        private String email;

        @Size(max = 30, message = "Phone number cannot exceed 30 characters")
        private String phone;

        @NotNull(message = "Administrator role is required")
        private Role role;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AcceptInvitationRequest {
        @NotBlank(message = "Invitation token is required")
        private String token;

        @NotBlank(message = "Email address confirmation is required")
        @Email(message = "Valid email address is required")
        private String email;

        @NotBlank(message = "Password is required")
        private String password;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RejectInvitationRequest {
        @NotBlank(message = "Invitation token is required")
        private String token;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvitationVerificationResponse {
        private boolean valid;
        private AdminInvitationStatus status;
        private String message;
        private String fullName;
        private String email;
        private String phone;
        private Role role;
        private String invitedByName;
        private String invitedByEmail;
        private LocalDateTime expiresAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AdminInvitationDTO {
        private String id;
        private String fullName;
        private String email;
        private String phone;
        private Role role;
        private AdminInvitationStatus status;
        private String invitedByUserId;
        private String invitedByName;
        private String invitedByEmail;
        private LocalDateTime expiresAt;
        private LocalDateTime acceptedAt;
        private String acceptedUserId;
        private LocalDateTime rejectedAt;
        private LocalDateTime revokedAt;
        private String revokedBy;
        private Integer resendCount;
        private LocalDateTime lastSentAt;
        private String emailStatus;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }
}
