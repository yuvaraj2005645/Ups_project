package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.SystemSettingsDto;
import com.fleetops.service.SystemSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/settings")
@RequiredArgsConstructor
public class SystemSettingsController {

    private final SystemSettingsService systemSettingsService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SystemSettingsDto>> getSettings() {
        return ResponseEntity.ok(ApiResponse.ok(systemSettingsService.getSettings()));
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SystemSettingsDto>> updateSettings(
            @Valid @RequestBody SystemSettingsDto request,
            @AuthenticationPrincipal UserDetails userDetails) {
        String email = userDetails != null ? userDetails.getUsername() : "admin";
        SystemSettingsDto updated = systemSettingsService.updateSettings(request, email);
        return ResponseEntity.ok(ApiResponse.ok("System settings updated", updated));
    }
}
