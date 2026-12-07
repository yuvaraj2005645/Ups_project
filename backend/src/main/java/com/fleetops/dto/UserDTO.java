package com.fleetops.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fleetops.model.Role;
import com.fleetops.model.UserApprovalStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserDTO {
    private String id;
    private String name;
    private String email;
    private Role role;
    private String phone;
    private String profilePicture;
    private boolean active;
    private UserApprovalStatus approvalStatus;
    private String approvedBy;
    private LocalDateTime approvedAt;
    private String rejectedBy;
    private LocalDateTime rejectedAt;
    private String rejectionReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime lastLogin;
    private String lastLoginIp;
    private String lastLoginDevice;
    private boolean twoFactorEnabled;
    private String twoFactorMethod;
    private LocalDateTime twoFactorEnabledAt;
    private boolean onboardingCompleted;
    private LocalDateTime onboardingCompletedAt;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean confirmationEmailSent;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String confirmationEmailStatus;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String confirmationEmailMessage;
}
