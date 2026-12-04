package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.dto.CreateCustomerRequest;
import com.fleetops.dto.UpdateCustomerRequest;
import com.fleetops.model.Customer;
import com.fleetops.model.Driver;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.service.CustomerService;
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
@RequestMapping("/api/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final DriverService driverService;
    private final ShipmentRepository shipmentRepository;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<List<Customer>>> getAllCustomers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String city
    ) {
        String q = search != null ? search.trim().toLowerCase() : "";
        List<Customer> customers = customerService.getAll().stream()
                .filter(c -> city == null || city.isBlank() || city.equalsIgnoreCase(c.getCity()))
                .filter(c -> q.isEmpty()
                        || (c.getName() != null && c.getName().toLowerCase().contains(q))
                        || (c.getEmail() != null && c.getEmail().toLowerCase().contains(q))
                        || (c.getPhone() != null && c.getPhone().toLowerCase().contains(q))
                        || (c.getCity() != null && c.getCity().toLowerCase().contains(q)))
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(customers));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<Customer>> getCustomerById(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (isDriver(userDetails)) {
            Driver driver = driverService.findByEmail(userDetails.getUsername());
            boolean hasAssignedShipment = driver != null && shipmentRepository.findByDriverId(driver.getId())
                    .stream()
                    .anyMatch(s -> id.equalsIgnoreCase(s.getCustomerId()));
            if (!hasAssignedShipment) {
                throw new AccessDeniedException("Drivers can only view customer details for their assigned deliveries");
            }
        }
        Customer customer = customerService.getById(id);
        return ResponseEntity.ok(ApiResponse.ok(customer));
    }

    @GetMapping("/{id}/shipments")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'DRIVER')")
    public ResponseEntity<ApiResponse<List<com.fleetops.model.Shipment>>> getCustomerShipments(
            @PathVariable String id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        List<com.fleetops.model.Shipment> list = shipmentRepository.findByCustomerId(id);
        if (isDriver(userDetails)) {
            Driver driver = driverService.findByEmail(userDetails.getUsername());
            String ownDriverId = driver != null ? driver.getId() : "";
            list = list.stream()
                    .filter(s -> ownDriverId.equalsIgnoreCase(s.getDriverId()))
                    .toList();
            if (list.isEmpty()) {
                throw new AccessDeniedException("Drivers can only view shipments assigned to them");
            }
        }
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Customer>> createCustomer(@Valid @RequestBody CreateCustomerRequest request) {
        Customer created = customerService.create(request);
        return ResponseEntity.ok(ApiResponse.ok("Customer registered successfully", created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public ResponseEntity<ApiResponse<Customer>> updateCustomer(
            @PathVariable String id,
            @Valid @RequestBody UpdateCustomerRequest request
    ) {
        Customer updated = customerService.update(id, request);
        return ResponseEntity.ok(ApiResponse.ok("Customer updated successfully", updated));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteCustomer(@PathVariable String id) {
        customerService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok("Customer deleted successfully", null));
    }

    private boolean isDriver(UserDetails userDetails) {
        return userDetails != null && userDetails.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_DRIVER".equals(authority.getAuthority()));
    }
}
