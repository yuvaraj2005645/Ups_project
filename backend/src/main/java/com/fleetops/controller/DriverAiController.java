package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.ai.*;
import com.fleetops.model.Shipment;
import com.fleetops.service.DriverAiService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/driver")
@RequiredArgsConstructor
public class DriverAiController {

    private final DriverAiService driverAiService;

    @GetMapping("/day-plan")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<DriverDayPlanResponse>> getDayPlan(
            @RequestParam(required = false) String driverId,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String email = userDetails != null ? userDetails.getUsername() : null;
        DriverDayPlanResponse response = driverAiService.getDayPlan(email, driverId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/voice-update/parse")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<VoiceUpdateDtos.ParseResponse>> parseVoiceUpdate(
            @Valid @RequestBody VoiceUpdateDtos.ParseRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String email = userDetails != null ? userDetails.getUsername() : null;
        VoiceUpdateDtos.ParseResponse response = driverAiService.parseVoiceUpdate(request, email);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/voice-update/confirm")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Shipment>> confirmVoiceUpdate(
            @Valid @RequestBody VoiceUpdateDtos.ConfirmRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String email = userDetails != null ? userDetails.getUsername() : null;
        Shipment updated = driverAiService.confirmVoiceUpdate(request, email);
        return ResponseEntity.ok(ApiResponse.ok("Delivery status successfully updated", updated));
    }

    @PostMapping("/exceptions")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<ExceptionAssistantDtos.ReportResponse>> reportException(
            @Valid @RequestBody ExceptionAssistantDtos.ReportRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String email = userDetails != null ? userDetails.getUsername() : null;
        ExceptionAssistantDtos.ReportResponse response = driverAiService.reportException(request, email);
        return ResponseEntity.ok(ApiResponse.ok("Delivery exception logged and dispatch notified", response));
    }

    @PostMapping("/smart-pod/check")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<SmartPodDtos.CheckResponse>> checkSmartPod(
            @RequestBody SmartPodDtos.CheckRequest request
    ) {
        SmartPodDtos.CheckResponse response = driverAiService.checkProofOfDelivery(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/safety-alerts")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<DriverSafetyFatigueResponse>> getSafetyAlerts(
            @RequestParam(required = false) String driverId,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String email = userDetails != null ? userDetails.getUsername() : null;
        DriverSafetyFatigueResponse response = driverAiService.getSafetyAndFatigueAlerts(email, driverId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
