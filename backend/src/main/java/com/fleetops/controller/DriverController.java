package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.CreateDriverRequest;
import com.fleetops.dto.UpdateDriverRequest;
import com.fleetops.dto.UpdateMyProfileRequest;
import com.fleetops.dto.VerifyDriverRequest;
import com.fleetops.model.Driver;
import com.fleetops.model.DriverStatus;
import com.fleetops.model.DriverVerificationStatus;
import com.fleetops.model.Shipment;
import com.fleetops.service.DriverService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/drivers")
@RequiredArgsConstructor
public class DriverController {

    private final DriverService driverService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<Driver>>> getAllDrivers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) DriverStatus status
    ) {
        List<Driver> drivers = driverService.getAll(search, status);
        return ResponseEntity.ok(ApiResponse.ok(drivers));
    }

    @GetMapping("/submissions")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<Driver>>> getVerificationSubmissions(
            @RequestParam(required = false) DriverVerificationStatus status
    ) {
        List<Driver> drivers = driverService.getSubmissions(status);
        return ResponseEntity.ok(ApiResponse.ok(drivers));
    }

    @GetMapping("/available")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<Driver>>> getAvailableDrivers() {
        List<Driver> available = driverService.getAvailable();
        return ResponseEntity.ok(ApiResponse.ok(available));
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Driver>> getMyProfile(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        Driver driver = resolveOrProvisionDriver(userDetails.getUsername());
        if (driver == null) {
            return ResponseEntity.status(404).body(ApiResponse.error("Driver profile not found for this account"));
        }
        return ResponseEntity.ok(ApiResponse.ok(driver));
    }

    @PatchMapping("/me")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Driver>> updateMyProfile(
            @Valid @RequestBody UpdateMyProfileRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        Driver driver = resolveOrProvisionDriver(userDetails.getUsername());
        if (driver == null) {
            return ResponseEntity.status(404).body(ApiResponse.error("Driver profile not found for this account"));
        }
        Driver updated = driverService.updateMyProfile(driver.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Profile updated successfully", updated));
    }

    @PostMapping("/me/credentials")
    @PreAuthorize("hasAnyRole('DRIVER', 'ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Driver>> submitMyCredentials(
            @Valid @RequestBody UpdateMyProfileRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        Driver driver = resolveOrProvisionDriver(userDetails.getUsername());
        if (driver == null) {
            return ResponseEntity.status(404).body(ApiResponse.error("Driver profile not found for this account"));
        }
        request.setSubmitForVerification(true);
        Driver updated = driverService.updateMyProfile(driver.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Credentials submitted for Admin verification", updated));
    }

    private Driver resolveOrProvisionDriver(String username) {
        Driver driver = driverService.findByEmail(username);
        if (driver != null) {
            return driver;
        }
        return driverService.provisionMissingDriverProfile(username);
    }

    @PatchMapping("/{id}/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Driver>> verifyDriver(
            @PathVariable String id,
            @Valid @RequestBody VerifyDriverRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Driver verified = driverService.verifyDriver(id, request, userDetails != null ? userDetails.getUsername() : "admin");
        return ResponseEntity.ok(ApiResponse.ok("Driver verification updated", verified));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Driver>> updateDriverStatus(
            @PathVariable String id,
            @RequestBody java.util.Map<String, String> payload
    ) {
        String raw = payload != null ? payload.get("status") : null;
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Status is required");
        }
        DriverStatus status = DriverStatus.valueOf(raw.trim().toUpperCase());
        Driver updated = driverService.updateStatus(id, status);
        return ResponseEntity.ok(ApiResponse.ok("Driver status updated to " + status, updated));
    }

    @PostMapping("/{id}/assign-vehicle")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Driver>> assignVehicle(
            @PathVariable String id,
            @RequestBody java.util.Map<String, String> payload
    ) {
        String vehicleId = payload != null ? payload.get("vehicleId") : null;
        Driver updated = driverService.assignVehicle(id, vehicleId);
        return ResponseEntity.ok(ApiResponse.ok("Vehicle assignment updated", updated));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<Driver>> getDriverById(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (isDriver(userDetails)) {
            Driver ownDriver = driverService.findByEmail(userDetails.getUsername());
            if (ownDriver == null || !ownDriver.getId().equalsIgnoreCase(id)) {
                throw new AccessDeniedException("Drivers can only view their own profile");
            }
        }
        Driver driver = driverService.getById(id);
        return ResponseEntity.ok(ApiResponse.ok(driver));
    }

    @GetMapping("/{id}/shipments")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<List<Shipment>>> getDriverShipments(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (isDriver(userDetails)) {
            Driver ownDriver = driverService.findByEmail(userDetails.getUsername());
            if (ownDriver == null || !ownDriver.getId().equalsIgnoreCase(id)) {
                throw new AccessDeniedException("Drivers can only view their own shipments");
            }
        }
        List<Shipment> shipments = driverService.getDriverShipments(id);
        return ResponseEntity.ok(ApiResponse.ok(shipments));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Driver>> createDriver(@Valid @RequestBody CreateDriverRequest request) {
        Driver created = driverService.create(request);
        return ResponseEntity.ok(ApiResponse.ok("Driver registered successfully", created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Driver>> updateDriver(
            @PathVariable String id,
            @Valid @RequestBody UpdateDriverRequest request
    ) {
        Driver updated = driverService.update(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Driver updated successfully", updated));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteDriver(@PathVariable String id) {
        driverService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok("Driver deleted successfully", null));
    }

    private boolean isDriver(UserDetails userDetails) {
        return userDetails != null && userDetails.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_DRIVER".equals(authority.getAuthority()));
    }
}
