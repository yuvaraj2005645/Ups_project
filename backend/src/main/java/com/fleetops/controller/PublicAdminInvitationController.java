package com.fleetops.controller;

import com.fleetops.dto.AdminInvitationDtos.AcceptInvitationRequest;
import com.fleetops.dto.AdminInvitationDtos.AdminInvitationDTO;
import com.fleetops.dto.AdminInvitationDtos.InvitationVerificationResponse;
import com.fleetops.dto.AdminInvitationDtos.RejectInvitationRequest;
import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.UserDTO;
import com.fleetops.service.AdminInvitationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/invitations")
@RequiredArgsConstructor
public class PublicAdminInvitationController {

    private final AdminInvitationService adminInvitationService;

    @GetMapping("/verify")
    public ResponseEntity<ApiResponse<InvitationVerificationResponse>> verifyInvitation(
            @RequestParam("token") String token
    ) {
        InvitationVerificationResponse result = adminInvitationService.verifyInvitation(token);
        return ResponseEntity.ok(ApiResponse.ok(result.getMessage(), result));
    }

    @PostMapping("/accept")
    public ResponseEntity<ApiResponse<UserDTO>> acceptInvitation(
            @Valid @RequestBody AcceptInvitationRequest request
    ) {
        UserDTO createdAdmin = adminInvitationService.acceptInvitation(request);
        return ResponseEntity.ok(ApiResponse.ok(
                "Administrator account activated successfully. You can now sign in with your credentials.",
                createdAdmin
        ));
    }

    @PostMapping("/reject")
    public ResponseEntity<ApiResponse<AdminInvitationDTO>> rejectInvitation(
            @Valid @RequestBody RejectInvitationRequest request
    ) {
        AdminInvitationDTO rejected = adminInvitationService.rejectInvitation(request);
        return ResponseEntity.ok(ApiResponse.ok("Invitation declined.", rejected));
    }
}
