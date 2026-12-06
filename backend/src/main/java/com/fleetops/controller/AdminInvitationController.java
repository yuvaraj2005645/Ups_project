package com.fleetops.controller;

import com.fleetops.dto.AdminInvitationDtos.AdminInvitationDTO;
import com.fleetops.dto.AdminInvitationDtos.CreateInvitationRequest;
import com.fleetops.dto.ApiResponse;
import com.fleetops.model.AdminInvitationStatus;
import com.fleetops.service.AdminInvitationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/invitations")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminInvitationController {

    private final AdminInvitationService adminInvitationService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<AdminInvitationDTO>>> listInvitations(
            @RequestParam(required = false) AdminInvitationStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(adminInvitationService.listInvitations(status)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminInvitationDTO>> createInvitation(
            @Valid @RequestBody CreateInvitationRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String actorEmail = userDetails != null ? userDetails.getUsername() : null;
        AdminInvitationDTO created = adminInvitationService.createInvitation(request, actorEmail);
        String msg = "SENT".equalsIgnoreCase(created.getEmailStatus())
                ? "Administrator invitation sent to " + created.getEmail()
                : "Administrator invitation created for " + created.getEmail() + " (email dispatch status: " + created.getEmailStatus() + ")";
        return ResponseEntity.ok(ApiResponse.ok(msg, created));
    }

    @PostMapping("/{id}/resend")
    public ResponseEntity<ApiResponse<AdminInvitationDTO>> resendInvitation(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String actorEmail = userDetails != null ? userDetails.getUsername() : null;
        AdminInvitationDTO updated = adminInvitationService.resendInvitation(id, actorEmail);
        return ResponseEntity.ok(ApiResponse.ok("Administrator invitation resent to " + updated.getEmail(), updated));
    }

    @PostMapping("/{id}/revoke")
    public ResponseEntity<ApiResponse<AdminInvitationDTO>> revokeInvitation(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String actorEmail = userDetails != null ? userDetails.getUsername() : null;
        AdminInvitationDTO updated = adminInvitationService.revokeInvitation(id, actorEmail);
        return ResponseEntity.ok(ApiResponse.ok("Administrator invitation revoked", updated));
    }
}
