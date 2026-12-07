package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.ai.*;
import com.fleetops.model.Role;
import com.fleetops.service.AdminAiService;
import com.fleetops.service.OperationsAssistantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai/admin")
@RequiredArgsConstructor
public class AdminAiController {

    private final AdminAiService adminAiService;
    private final OperationsAssistantService operationsAssistantService;

    @GetMapping("/demand-forecast")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<DemandForecastResponse>> getDemandForecast() {
        DemandForecastResponse response = adminAiService.getDemandForecast();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/fleet-utilization")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<FleetUtilizationInsightsResponse>> getFleetUtilization() {
        FleetUtilizationInsightsResponse response = adminAiService.getFleetUtilizationInsights();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/anomalies")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AnomalyDetectionResponse>> getAnomalies() {
        AnomalyDetectionResponse response = adminAiService.detectAnomalies();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/report-summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ReportSummaryDtos.Response>> getReportSummary(
            @RequestBody(required = false) ReportSummaryDtos.Request request
    ) {
        if (request == null) request = new ReportSummaryDtos.Request();
        ReportSummaryDtos.Response response = adminAiService.generateReportSummary(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/query")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<NaturalLanguageQueryDtos.Response>> answerQuery(
            @Valid @RequestBody NaturalLanguageQueryDtos.Request request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        NaturalLanguageQueryDtos.Response response =
                operationsAssistantService.answerAuthenticatedQuery(request, userDetails, Role.ADMIN);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
