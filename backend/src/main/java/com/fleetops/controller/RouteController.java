package com.fleetops.controller;

import com.fleetops.dto.*;
import com.fleetops.exception.ValidationException;
import com.fleetops.model.Driver;
import com.fleetops.model.Route;
import com.fleetops.model.RouteStatus;
import com.fleetops.model.StopStatus;
import com.fleetops.service.DriverService;
import com.fleetops.service.RouteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
public class RouteController {

    private final RouteService routeService;
    private final DriverService driverService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<List<Route>>> getAllRoutes(
            @RequestParam(required = false) String driverId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RouteStatus status,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (isDriver(userDetails)) {
            Driver ownDriver = requireDriver(userDetails);
            if (driverId != null && !driverId.isBlank() && !ownDriver.getId().equalsIgnoreCase(driverId)) {
                throw new AccessDeniedException("Drivers can only view their own assigned routes");
            }
            driverId = ownDriver.getId();
        }
        List<Route> routes = routeService.getAll(driverId, search, status);
        return ResponseEntity.ok(ApiResponse.ok(routes));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<Route>> getRouteById(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Route route = routeService.getById(id);
        if (isDriver(userDetails)) {
            Driver ownDriver = requireDriver(userDetails);
            if (route.getDriverId() == null || !ownDriver.getId().equalsIgnoreCase(route.getDriverId())) {
                throw new AccessDeniedException("Drivers can only access routes assigned to them");
            }
        }
        return ResponseEntity.ok(ApiResponse.ok(route));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Route>> createRoute(@Valid @RequestBody CreateRouteRequest request) {
        Route created = routeService.create(request);
        return ResponseEntity.ok(ApiResponse.ok("Route created successfully", created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Route>> updateRoute(
            @PathVariable String id,
            @Valid @RequestBody UpdateRouteRequest request
    ) {
        Route updated = routeService.update(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Route updated successfully", updated));
    }

    @PostMapping("/optimize")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<RouteOptimizationResponse>> optimizeRoute(
            @Valid @RequestBody OptimizeRouteRequest request
    ) {
        RouteOptimizationResponse response = routeService.optimize(request);
        return ResponseEntity.ok(ApiResponse.ok("Route optimized successfully", response));
    }

    @PostMapping("/compatibility")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<RouteCompatibilityDtos.RouteCompatibilityItem>>> evaluateRouteCompatibility(
            @RequestBody RouteCompatibilityDtos.CompatibilityRequest request
    ) {
        List<RouteCompatibilityDtos.RouteCompatibilityItem> report = routeService.evaluateCompatibility(request);
        return ResponseEntity.ok(ApiResponse.ok("Route compatibility evaluated", report));
    }

    @PostMapping("/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Route>> assignRoute(@Valid @RequestBody AssignRouteRequest request) {
        if (request.getRouteId() == null || request.getRouteId().isBlank()) {
            throw new ValidationException("Route ID is required");
        }
        Route route = routeService.assign(request);
        return ResponseEntity.ok(ApiResponse.ok("Route assigned successfully", route));
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Route>> assignRouteById(
            @PathVariable String id,
            @Valid @RequestBody AssignRouteRequest request
    ) {
        request.setRouteId(id);
        Route route = routeService.assign(request);
        return ResponseEntity.ok(ApiResponse.ok("Route assigned successfully", route));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<Route>> updateRouteStatus(
            @PathVariable String id,
            @RequestBody Map<String, String> payload,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String rawStatus = payload != null ? payload.get("status") : null;
        if (rawStatus == null || rawStatus.isBlank()) {
            throw new IllegalArgumentException("Route status is required");
        }
        RouteStatus newStatus = RouteStatus.valueOf(rawStatus.trim().toUpperCase());
        String actingDriverEmail = isDriver(userDetails) ? userDetails.getUsername() : null;
        Route updated = routeService.updateStatus(id, newStatus, actingDriverEmail);
        return ResponseEntity.ok(ApiResponse.ok("Route status updated to " + newStatus, updated));
    }

    @PatchMapping("/{id}/stops/{sequence}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<Route>> updateStopStatus(
            @PathVariable String id,
            @PathVariable int sequence,
            @RequestBody Map<String, String> payload,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String rawStatus = payload != null ? payload.get("status") : null;
        if (rawStatus == null || rawStatus.isBlank()) {
            throw new IllegalArgumentException("Stop status is required");
        }
        StopStatus newStatus = StopStatus.valueOf(rawStatus.trim().toUpperCase());
        String actingDriverEmail = isDriver(userDetails) ? userDetails.getUsername() : null;
        Route updated = routeService.updateStopStatus(id, sequence, newStatus, actingDriverEmail);
        return ResponseEntity.ok(ApiResponse.ok("Stop status updated to " + newStatus, updated));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteRoute(@PathVariable String id) {
        routeService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok("Route deleted successfully", null));
    }

    private Driver requireDriver(UserDetails userDetails) {
        Driver driver = driverService.findByEmail(userDetails.getUsername());
        if (driver == null) {
            throw new AccessDeniedException("No driver profile is linked to this account");
        }
        return driver;
    }

    private boolean isDriver(UserDetails userDetails) {
        return userDetails != null && userDetails.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_DRIVER".equals(authority.getAuthority()));
    }
}
