package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.ChartAnalyticsResponse;
import com.fleetops.dto.DashboardOverviewResponse;
import com.fleetops.service.DashboardEventService;
import com.fleetops.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @Autowired(required = false)
    private DashboardEventService dashboardEventService;

    @GetMapping("/overview")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<DashboardOverviewResponse>> getOverview(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        boolean isAdmin = userDetails != null && userDetails.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        DashboardOverviewResponse response = (from != null || to != null)
                ? dashboardService.getOverview(range, from, to, isAdmin)
                : dashboardService.getOverview(range, isAdmin);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public SseEmitter streamDashboardEvents() {
        return dashboardEventService != null
                ? dashboardEventService.subscribe()
                : new SseEmitter(1000L);
    }

    @GetMapping("/analytics/{chartId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<ChartAnalyticsResponse>> getChartAnalytics(
            @PathVariable String chartId,
            @RequestParam(required = false) String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String driverId,
            @RequestParam(required = false) String routeId,
            @RequestParam(required = false) String search
    ) {
        ChartAnalyticsResponse analytics = dashboardService.getChartAnalytics(
                chartId, range, from, to, status, category, driverId, routeId, search
        );
        return ResponseEntity.ok(ApiResponse.ok(analytics));
    }
}
