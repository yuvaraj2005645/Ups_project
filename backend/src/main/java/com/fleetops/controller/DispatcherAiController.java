package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.ai.*;
import com.fleetops.model.Role;
import com.fleetops.model.Shipment;
import com.fleetops.service.DispatcherAiService;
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
@RequestMapping("/api/ai/dispatcher")
@RequiredArgsConstructor
public class DispatcherAiController {

    private final DispatcherAiService dispatcherAiService;
    private final OperationsAssistantService operationsAssistantService;

    @PostMapping("/recovery/recommendations")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<DeliveryRecoveryDtos.RecoveryResponse>> getRecoveryRecommendations(
            @RequestBody(required = false) DeliveryRecoveryDtos.RecoveryRequest request
    ) {
        if (request == null) request = new DeliveryRecoveryDtos.RecoveryRequest();
        DeliveryRecoveryDtos.RecoveryResponse response = dispatcherAiService.getRecoveryRecommendations(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/recovery/apply")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Shipment>> applyRecoveryAction(
            @Valid @RequestBody DeliveryRecoveryDtos.ApplyRecoveryRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null || userDetails.getUsername() == null || userDetails.getUsername().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required to apply recovery actions.");
        }
        Shipment updated = dispatcherAiService.applyRecoveryAction(request, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Recovery action successfully applied", updated));
    }

    @PostMapping("/conflicts/check")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<AssignmentConflictDtos.CheckResponse>> checkConflicts(
            @Valid @RequestBody AssignmentConflictDtos.CheckRequest request
    ) {
        AssignmentConflictDtos.CheckResponse response = dispatcherAiService.detectAssignmentConflicts(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/delay-risk/{shipmentId}")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<DelayRiskPredictionResponse>> getDelayRisk(
            @PathVariable String shipmentId
    ) {
        DelayRiskPredictionResponse response = dispatcherAiService.predictDelayRisk(shipmentId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/prioritization")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<ShipmentPriorityResponse>> getPrioritization() {
        ShipmentPriorityResponse response = dispatcherAiService.getPrioritizedShipments();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/workload-summary")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<DispatcherWorkloadSummaryResponse>> getWorkloadSummary() {
        DispatcherWorkloadSummaryResponse response = dispatcherAiService.getWorkloadSummary();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/query")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<NaturalLanguageQueryDtos.Response>> answerQuery(
            @Valid @RequestBody NaturalLanguageQueryDtos.Request request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        NaturalLanguageQueryDtos.Response response =
                operationsAssistantService.answerAuthenticatedQuery(request, userDetails, Role.DISPATCHER);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
