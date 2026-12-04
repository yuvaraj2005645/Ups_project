package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.ai.*;
import com.fleetops.model.Role;
import com.fleetops.model.Shipment;
import com.fleetops.service.DriverAiService;
import com.fleetops.service.OperationsAssistantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/driver")
@RequiredArgsConstructor
public class DriverAiController {

    private final DriverAiService driverAiService;
    private final OperationsAssistantService operationsAssistantService;

    @GetMapping("/day-plan")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<DriverDayPlanResponse>> getDayPlan(
            @RequestParam(required = false) String driverId,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        DriverDayPlanResponse response = driverAiService.getDayPlan(requireEmail(userDetails), driverId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/voice-update/parse")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<VoiceUpdateDtos.ParseResponse>> parseVoiceUpdate(
            @Valid @RequestBody VoiceUpdateDtos.ParseRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        VoiceUpdateDtos.ParseResponse response = driverAiService.parseVoiceUpdate(request, requireEmail(userDetails));
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/voice-update/confirm")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Shipment>> confirmVoiceUpdate(
            @Valid @RequestBody VoiceUpdateDtos.ConfirmRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Shipment updated = driverAiService.confirmVoiceUpdate(request, requireEmail(userDetails));
        return ResponseEntity.ok(ApiResponse.ok("Delivery status successfully updated", updated));
    }

    @PostMapping("/exceptions")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<ExceptionAssistantDtos.ReportResponse>> reportException(
            @Valid @RequestBody ExceptionAssistantDtos.ReportRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        ExceptionAssistantDtos.ReportResponse response = driverAiService.reportException(request, requireEmail(userDetails));
        return ResponseEntity.ok(ApiResponse.ok("Delivery exception logged and dispatch notified", response));
    }

    @PostMapping("/smart-pod/check")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<SmartPodDtos.CheckResponse>> checkSmartPod(
            @Valid @RequestBody SmartPodDtos.CheckRequest request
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
        DriverSafetyFatigueResponse response = driverAiService.getSafetyAndFatigueAlerts(requireEmail(userDetails), driverId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/query")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<NaturalLanguageQueryDtos.Response>> answerQuery(
            @Valid @RequestBody NaturalLanguageQueryDtos.Request request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        requireEmail(userDetails);
        NaturalLanguageQueryDtos.Response response =
                operationsAssistantService.answerAuthenticatedQuery(request, userDetails, Role.DRIVER);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    private String requireEmail(UserDetails userDetails) {
        if (userDetails == null || userDetails.getUsername() == null || userDetails.getUsername().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required.");
        }
        return userDetails.getUsername();
    }
}
