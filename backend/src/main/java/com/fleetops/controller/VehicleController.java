package com.fleetops.controller;

import com.fleetops.dto.*;
import com.fleetops.model.Vehicle;
import com.fleetops.model.VehicleStatus;
import com.fleetops.service.VehicleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    private final VehicleService vehicleService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<Vehicle>>> getAllVehicles(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) com.fleetops.model.VehicleType type
    ) {
        List<Vehicle> vehicles = vehicleService.getAll(search, status, type);
        return ResponseEntity.ok(ApiResponse.ok(vehicles));
    }

    @GetMapping("/available")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<Vehicle>>> getAvailableVehicles() {
        List<Vehicle> available = vehicleService.getAvailableVehicles();
        return ResponseEntity.ok(ApiResponse.ok(available));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<Vehicle>> getVehicleById(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        vehicleService.assertDriverCanAccessVehicle(id, userDetails);
        Vehicle vehicle = vehicleService.getById(id);
        return ResponseEntity.ok(ApiResponse.ok(vehicle));
    }

    @GetMapping("/{id}/capacity")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<VehicleCapacityResponse>> getVehicleCapacity(@PathVariable String id) {
        VehicleCapacityResponse capacity = vehicleService.getCapacity(id);
        return ResponseEntity.ok(ApiResponse.ok(capacity));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Vehicle>> createVehicle(@Valid @RequestBody CreateVehicleRequest request) {
        Vehicle created = vehicleService.create(request);
        return ResponseEntity.ok(ApiResponse.ok("Vehicle created successfully", created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Vehicle>> updateVehicle(
            @PathVariable String id,
            @Valid @RequestBody UpdateVehicleRequest request
    ) {
        Vehicle updated = vehicleService.update(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Vehicle updated successfully", updated));
    }

    @PostMapping("/allocate")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<VehicleRecommendationResponse>>> allocateVehicle(
            @Valid @RequestBody AllocateVehicleRequest request
    ) {
        List<VehicleRecommendationResponse> recommendations = vehicleService.allocateVehicle(request);
        return ResponseEntity.ok(ApiResponse.ok("Vehicle allocation recommendations generated", recommendations));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Vehicle>> updateVehicleStatus(
            @PathVariable String id,
            @RequestBody java.util.Map<String, String> payload
    ) {
        String raw = payload != null ? payload.get("status") : null;
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Status is required");
        }
        VehicleStatus status = VehicleStatus.valueOf(raw.trim().toUpperCase());
        Vehicle updated = vehicleService.updateStatus(id, status);
        return ResponseEntity.ok(ApiResponse.ok("Vehicle status updated to " + status, updated));
    }

    @PostMapping("/confirm-allocation")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<VehicleCapacityResponse>> confirmAllocation(@Valid @RequestBody ConfirmAllocationRequest request) {
        Vehicle vehicle = vehicleService.confirmAllocation(request.getVehicleId(), request.getShipmentId());
        VehicleCapacityResponse capacity = vehicleService.getCapacity(vehicle.getId());
        return ResponseEntity.ok(ApiResponse.ok("Allocation confirmed for vehicle " + vehicle.getRegistrationNumber(), capacity));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteVehicle(@PathVariable String id) {
        vehicleService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok("Vehicle deleted successfully", null));
    }
}
