package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.CreateUserRequest;
import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UpdateRoleRequest;
import com.fleetops.dto.UpdateUserRequest;
import com.fleetops.dto.UserDTO;
import com.fleetops.model.Role;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<UserDTO>>> getAllUsers(
            @RequestParam(required = false) UserApprovalStatus approvalStatus,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) String search
    ) {
        List<UserDTO> users = userService.getAllFiltered(approvalStatus, role, search);
        return ResponseEntity.ok(ApiResponse.ok(users));
    }

    @GetMapping("/pending")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<UserDTO>>> getPendingApprovals() {
        return ResponseEntity.ok(ApiResponse.ok(userService.getPendingApprovals()));
    }

    @GetMapping("/{id}/details")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getUserDetails(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.ok(userService.getUserDetails(id)));
    }

    @RequestMapping(value = "/{id}/approve", method = {RequestMethod.POST, RequestMethod.PATCH})
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> approveUser(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails adminDetails
    ) {
        String adminEmail = adminDetails != null ? adminDetails.getUsername() : "admin";
        UserDTO approved = userService.approveUser(id, adminEmail);
        String msg = buildEmailActionMessage("User account approved and activated.", approved);
        return ResponseEntity.ok(ApiResponse.ok(msg, approved));
    }

    @RequestMapping(value = "/{id}/reject", method = {RequestMethod.POST, RequestMethod.PATCH})
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> rejectUser(
            @PathVariable String id,
            @RequestBody(required = false) Map<String, String> payload,
            @AuthenticationPrincipal UserDetails adminDetails
    ) {
        String reason = payload != null ? payload.get("reason") : null;
        if (reason == null || reason.isBlank()) {
            reason = payload != null ? payload.get("rejectionReason") : null;
        }
        String adminEmail = adminDetails != null ? adminDetails.getUsername() : "admin";
        UserDTO rejected = userService.rejectUser(id, reason, adminEmail);
        String msg = buildEmailActionMessage("User registration rejected.", rejected);
        return ResponseEntity.ok(ApiResponse.ok(msg, rejected));
    }

    @PostMapping("/{id}/resend-email")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<EmailDispatchResult>> resendNotificationEmail(@PathVariable String id) {
        EmailDispatchResult result = userService.resendNotificationEmail(id);
        String msg = result.isSent()
                ? "Notification email dispatched successfully."
                : "Email could not be delivered (" + result.getStatus() + ").";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    private String buildEmailActionMessage(String base, UserDTO dto) {
        if (dto == null || dto.getConfirmationEmailStatus() == null) return base;
        return switch (dto.getConfirmationEmailStatus()) {
            case "SENT" -> base + " Notification email sent.";
            case "QUEUED" -> base + " Notification email queued.";
            default -> base + " Note: email could not be sent right now.";
        };
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> getUserById(@PathVariable String id) {
        UserDTO user = userService.getById(id);
        return ResponseEntity.ok(ApiResponse.ok(user));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserDTO created = userService.create(request);
        return ResponseEntity.ok(ApiResponse.ok("User created successfully", created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> updateUser(
            @PathVariable String id,
            @Valid @RequestBody UpdateUserRequest request
    ) {
        UserDTO updated = userService.update(id, request);
        return ResponseEntity.ok(ApiResponse.ok("User updated successfully", updated));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> updateRole(
            @PathVariable String id,
            @Valid @RequestBody UpdateRoleRequest request
    ) {
        UserDTO updated = userService.updateRole(id, request.getRole());
        return ResponseEntity.ok(ApiResponse.ok("User role updated successfully", updated));
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> activateUser(@PathVariable String id) {
        UserDTO updated = userService.activate(id);
        return ResponseEntity.ok(ApiResponse.ok("User account activated", updated));
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> deactivateUser(@PathVariable String id) {
        UserDTO updated = userService.deactivate(id);
        return ResponseEntity.ok(ApiResponse.ok("User account deactivated", updated));
    }

    @PatchMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDTO>> resetPassword(
            @PathVariable String id,
            @Valid @RequestBody com.fleetops.dto.ResetUserPasswordRequest request
    ) {
        UserDTO updated = userService.resetPassword(id, request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.ok("User password reset successfully", updated));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteUser(@PathVariable String id) {
        userService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok("User deleted successfully", null));
    }
}
