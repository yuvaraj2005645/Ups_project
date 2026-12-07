package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.DriverDashboardResponse;
import com.fleetops.dto.DriverOperationsDtos.*;
import com.fleetops.dto.DriverRouteDTO;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.exception.ValidationException;
import com.fleetops.model.*;
import com.fleetops.service.DeliveryService;
import com.fleetops.service.DriverOperationsService;
import com.fleetops.service.DriverService;
import com.fleetops.service.RouteService;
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
@RequestMapping("/api/driver")
@RequiredArgsConstructor
public class DriverPortalController {

    private final RouteService routeService;
    private final DriverService driverService;
    private final DriverOperationsService driverOperationsService;
    private final DeliveryService deliveryService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.fleetops.service.DashboardEventService dashboardEventService;

    @GetMapping(value = "/stream", produces = org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter streamDriverEvents() {
        return dashboardEventService != null
                ? dashboardEventService.subscribeDriverStream()
                : new org.springframework.web.servlet.mvc.method.annotation.SseEmitter(1000L);
    }

    @GetMapping("/inspections/all")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<VehicleInspection>>> getAllInspections() {
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getAllInspections()));
    }

    @GetMapping("/trip-logs/all")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<TripLog>>> getAllTripLogs() {
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getAllTripLogs()));
    }

    @GetMapping("/profile-activity")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<AuditLog>>> getMyProfileActivity(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getMyProfileActivity(userDetails.getUsername())));
    }

    @PostMapping("/deliveries/{deliveryId}/exception")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Delivery>> reportDeliveryException(
            @PathVariable String deliveryId,
            @RequestBody Map<String, String> payload,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        String reason = payload != null ? payload.get("reason") : null;
        String notes = payload != null ? payload.get("notes") : null;
        Delivery updated = driverOperationsService.reportDeliveryException(deliveryId, reason, notes, userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok("Delivery exception recorded", updated));
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<DriverDashboardResponse>> getDriverDashboard(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        DriverDashboardResponse dashboard = routeService.getDriverDashboard(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok(dashboard));
    }

    @GetMapping("/routes")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<DriverRouteDTO>>> getAssignedRoutes(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        List<DriverRouteDTO> routes = routeService.getDriverRoutes(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok(routes));
    }

    @GetMapping("/routes/{routeId}")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<DriverRouteDTO>> getAssignedRouteDetails(
            @PathVariable String routeId,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        DriverRouteDTO route = routeService.getDriverRouteById(userDetails.getUsername(), routeId);
        return ResponseEntity.ok(ApiResponse.ok(route));
    }

    @PatchMapping("/routes/{routeId}/status")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Route>> updateOwnRouteStatus(
            @PathVariable String routeId,
            @RequestBody Map<String, String> payload,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        String rawStatus = payload != null ? payload.get("status") : null;
        if (rawStatus == null || rawStatus.isBlank()) {
            throw new IllegalArgumentException("Route status is required");
        }
        RouteStatus newStatus = RouteStatus.valueOf(rawStatus.trim().toUpperCase());
        String actingDriverEmail = isDriver(userDetails) ? userDetails.getUsername() : null;
        Route updated = routeService.updateStatus(routeId, newStatus, actingDriverEmail);
        return ResponseEntity.ok(ApiResponse.ok("Route status updated to " + newStatus, updated));
    }

    @PatchMapping("/routes/{routeId}/stops/{sequence}/status")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Route>> updateOwnStopStatus(
            @PathVariable String routeId,
            @PathVariable int sequence,
            @RequestBody Map<String, String> payload,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        String rawStatus = payload != null ? payload.get("status") : null;
        if (rawStatus == null || rawStatus.isBlank()) {
            throw new IllegalArgumentException("Stop status is required");
        }
        StopStatus newStatus = StopStatus.valueOf(rawStatus.trim().toUpperCase());
        String actingDriverEmail = isDriver(userDetails) ? userDetails.getUsername() : null;
        Route updated = routeService.updateStopStatus(routeId, sequence, newStatus, actingDriverEmail);
        return ResponseEntity.ok(ApiResponse.ok("Stop #" + sequence + " updated to " + newStatus, updated));
    }

    @GetMapping("/shipments")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<DriverShipmentItem>>> getMyShipments(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        Driver driver = driverService.findByEmail(userDetails.getUsername());
        if (driver == null) {
            throw new ResourceNotFoundException("Driver profile not found for this account");
        }
        return ResponseEntity.ok(ApiResponse.ok(driverService.getEnrichedDriverShipments(driver.getId())));
    }

    @GetMapping("/deliveries")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<Delivery>>> getMyDeliveries(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getMyDeliveries(userDetails.getUsername())));
    }

    @PostMapping("/deliveries/{deliveryId}/feedback")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<Delivery>> submitCustomerFeedback(
            @PathVariable String deliveryId,
            @RequestBody Map<String, Object> payload,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        Driver driver = driverService.findByEmail(userDetails.getUsername());
        boolean isAdmin = userDetails.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        Object rawRating = payload != null ? payload.get("customerRating") : null;
        Integer rating = null;
        if (rawRating != null && !String.valueOf(rawRating).isBlank()) {
            if (rawRating instanceof Number num) {
                rating = num.intValue();
            } else {
                try {
                    rating = Integer.parseInt(String.valueOf(rawRating).trim());
                } catch (NumberFormatException ex) {
                    throw new ValidationException("customerRating must be a valid integer between 1 and 5.");
                }
            }
            if (rating < 1 || rating > 5) {
                throw new ValidationException("customerRating must be between 1 and 5.");
            }
        }
        String feedback = payload != null && payload.get("customerFeedback") != null ? String.valueOf(payload.get("customerFeedback")) : null;
        String remarks = payload != null && payload.get("customerFeedbackRemarks") != null ? String.valueOf(payload.get("customerFeedbackRemarks")) : null;
        Delivery updated = deliveryService.recordCustomerFeedback(
                deliveryId, rating, feedback, remarks, isAdmin ? null : (driver != null ? driver.getId() : ""));
        return ResponseEntity.ok(ApiResponse.ok("Customer feedback saved", updated));
    }

    @GetMapping("/inspections")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<VehicleInspection>>> getMyInspections(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getMyInspections(userDetails.getUsername())));
    }

    @PostMapping("/inspections")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<VehicleInspection>> submitInspection(
            @Valid @RequestBody CreateInspectionRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        VehicleInspection saved = driverOperationsService.submitInspection(userDetails.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.ok("Pre-trip vehicle inspection submitted", saved));
    }

    @GetMapping("/breakdowns")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<BreakdownReport>>> getMyBreakdowns(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getMyBreakdowns(userDetails.getUsername())));
    }

    @PostMapping("/breakdowns")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<BreakdownReport>> reportBreakdown(
            @Valid @RequestBody CreateBreakdownRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        BreakdownReport saved = driverOperationsService.reportBreakdown(userDetails.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.ok("Breakdown alert sent to Dispatch & Admin", saved));
    }

    @GetMapping("/breakdowns/all")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<BreakdownReport>>> getAllBreakdowns() {
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getAllBreakdowns()));
    }

    @PatchMapping("/breakdowns/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<BreakdownReport>> updateBreakdownStatus(
            @PathVariable String id,
            @Valid @RequestBody UpdateBreakdownStatusRequest request
    ) {
        BreakdownReport updated = driverOperationsService.updateBreakdownStatus(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Breakdown status updated", updated));
    }

    @GetMapping("/trip-logs")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<TripLog>>> getMyTripLogs(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        return ResponseEntity.ok(ApiResponse.ok(driverOperationsService.getMyTripLogs(userDetails.getUsername())));
    }

    @PostMapping("/trip-logs")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN')")
    public ResponseEntity<ApiResponse<TripLog>> createTripLog(
            @Valid @RequestBody CreateTripLogRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        TripLog saved = driverOperationsService.createTripLog(userDetails.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.ok("Trip log recorded successfully", saved));
    }

    private boolean isDriver(UserDetails userDetails) {
        return userDetails != null && userDetails.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_DRIVER".equals(authority.getAuthority()));
    }
}
