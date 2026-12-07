package com.fleetops.service;

import com.fleetops.dto.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.Route;
import com.fleetops.model.RouteStatus;
import com.fleetops.model.Shipment;
import com.fleetops.model.ShipmentStatus;
import com.fleetops.model.Vehicle;
import com.fleetops.model.VehicleStatus;
import com.fleetops.model.VehicleType;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.RouteRepository;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final ShipmentRepository shipmentRepository;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private RouteRepository routeRepository;

    @Autowired(required = false)
    private DriverRepository driverRepository;

    @Autowired(required = false)
    private PerformanceQuerySupport performanceQuerySupport;

    public void assertDriverCanAccessVehicle(String vehicleId, UserDetails userDetails) {
        if (userDetails == null) return;
        boolean isDriver = userDetails.getAuthorities().stream()
                .anyMatch(a -> "ROLE_DRIVER".equals(a.getAuthority()));
        if (!isDriver) return;

        com.fleetops.model.Driver driver = driverRepository != null
                ? driverRepository.findByEmailIgnoreCase(userDetails.getUsername()).orElse(null)
                : null;
        if (driver == null) {
            throw new AccessDeniedException("No driver profile linked to this account.");
        }
        Vehicle vehicle = getById(vehicleId);
        boolean ownsByVehicle = driver.getId().equalsIgnoreCase(vehicle.getDriverId())
                || vehicleId.equalsIgnoreCase(driver.getVehicleId());
        boolean ownsByRoute = routeRepository != null && routeRepository.findByDriverId(driver.getId()).stream()
                .anyMatch(r -> vehicleId.equalsIgnoreCase(r.getVehicleId()));
        boolean ownsByShipment = shipmentRepository.findByDriverId(driver.getId()).stream()
                .anyMatch(s -> vehicleId.equalsIgnoreCase(s.getVehicleId()));
        if (!ownsByVehicle && !ownsByRoute && !ownsByShipment) {
            throw new AccessDeniedException("Drivers can only view vehicles assigned to them.");
        }
    }

    @Transactional(readOnly = true)
    public List<Vehicle> getAll() {
        return vehicleRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Vehicle> getAll(String search, VehicleStatus status) {
        return getAll(search, status, null);
    }

    @Transactional(readOnly = true)
    public List<Vehicle> getAll(String search, VehicleStatus status, VehicleType type) {
        String query = search != null ? search.trim().toLowerCase() : "";
        return vehicleRepository.findAll().stream()
                .filter(v -> status == null || v.getStatus() == status)
                .filter(v -> type == null || v.getType() == type)
                .filter(v -> query.isEmpty()
                        || (v.getRegistrationNumber() != null && v.getRegistrationNumber().toLowerCase().contains(query))
                        || (v.getManufacturer() != null && v.getManufacturer().toLowerCase().contains(query))
                        || (v.getModel() != null && v.getModel().toLowerCase().contains(query)))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Vehicle getById(String id) {
        return vehicleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with ID: " + id));
    }

    public Vehicle create(CreateVehicleRequest request) {
        Vehicle vehicle = Vehicle.builder()
                .id("VH-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .registrationNumber(request.getRegistrationNumber())
                .manufacturer(request.getManufacturer())
                .model(request.getModel())
                .type(request.getType())
                .maxWeightKg(request.getMaxWeightKg())
                .maxVolumeM3(request.getMaxVolumeM3())
                .currentWeightKg(0)
                .currentVolumeM3(0)
                .fuelType(request.getFuelType())
                .fuelTankCapacityL(request.getFuelTankCapacityL())
                .status(VehicleStatus.AVAILABLE)
                .driverId(request.getDriverId())
                .maintenanceDue(request.getMaintenanceDue())
                .lastMaintenance(request.getLastMaintenance())
                .year(request.getYear())
                .color(request.getColor())
                .build();
        Vehicle saved = vehicleRepository.save(vehicle);
        auditLogService.recordCurrent("VEHICLE_CREATED", "VEHICLE", saved.getId(),
                "Vehicle " + saved.getRegistrationNumber() + " (" + saved.getType() + ") enrolled in fleet");
        return saved;
    }

    public Vehicle update(String id, UpdateVehicleRequest request) {
        Vehicle vehicle = getById(id);

        if (request.getRegistrationNumber() != null) vehicle.setRegistrationNumber(request.getRegistrationNumber());
        if (request.getManufacturer() != null) vehicle.setManufacturer(request.getManufacturer());
        if (request.getModel() != null) vehicle.setModel(request.getModel());
        if (request.getType() != null) vehicle.setType(request.getType());
        if (request.getMaxWeightKg() > 0) {
            if (request.getMaxWeightKg() < vehicle.getCurrentWeightKg()) {
                throw new BusinessRuleException("Max weight capacity (" + request.getMaxWeightKg()
                        + " kg) cannot be lower than current allocated load (" + vehicle.getCurrentWeightKg() + " kg).");
            }
            vehicle.setMaxWeightKg(request.getMaxWeightKg());
        }
        if (request.getMaxVolumeM3() > 0) {
            if (request.getMaxVolumeM3() < vehicle.getCurrentVolumeM3()) {
                throw new BusinessRuleException("Max volume capacity (" + request.getMaxVolumeM3()
                        + " m3) cannot be lower than current allocated volume (" + vehicle.getCurrentVolumeM3() + " m3).");
            }
            vehicle.setMaxVolumeM3(request.getMaxVolumeM3());
        }
        if (request.getFuelType() != null) vehicle.setFuelType(request.getFuelType());
        if (request.getFuelTankCapacityL() > 0) vehicle.setFuelTankCapacityL(request.getFuelTankCapacityL());
        if (request.getStatus() != null) vehicle.setStatus(request.getStatus());
        if (request.getDriverId() != null) vehicle.setDriverId(request.getDriverId());
        if (request.getMaintenanceDue() != null) vehicle.setMaintenanceDue(request.getMaintenanceDue());
        if (request.getLastMaintenance() != null) vehicle.setLastMaintenance(request.getLastMaintenance());
        if (request.getYear() > 0) vehicle.setYear(request.getYear());
        if (request.getColor() != null) vehicle.setColor(request.getColor());

        Vehicle updated = vehicleRepository.save(vehicle);
        auditLogService.recordCurrent("VEHICLE_UPDATED", "VEHICLE", id, "Vehicle specs or status updated");
        return updated;
    }

    public Vehicle updateStatus(String id, VehicleStatus status) {
        if (status == null) {
            throw new BusinessRuleException("Vehicle status is required");
        }
        Vehicle vehicle = getById(id);
        vehicle.setStatus(status);
        Vehicle updated = vehicleRepository.save(vehicle);
        auditLogService.recordCurrent("VEHICLE_STATUS_UPDATED", "VEHICLE", id, "Vehicle status updated to " + status);
        return updated;
    }

    public void delete(String id) {
        if (!vehicleRepository.existsById(id)) throw new ResourceNotFoundException("Vehicle not found with ID: " + id);
        if (routeRepository != null && routeRepository.findByVehicleId(id).stream()
                .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)) {
            throw new BusinessRuleException("Cannot delete vehicle while assigned to an active or planned route.");
        }
        if (shipmentRepository != null && shipmentRepository.findByVehicleId(id).stream()
                .anyMatch(s -> s.getStatus() != ShipmentStatus.DELIVERED
                        && s.getStatus() != ShipmentStatus.CANCELLED
                        && s.getStatus() != ShipmentStatus.RETURNED)) {
            throw new BusinessRuleException("Cannot delete vehicle with active assigned shipments.");
        }
        auditLogService.recordCurrent("VEHICLE_DELETED", "VEHICLE", id, "Vehicle deleted from fleet by administrator");
        vehicleRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public VehicleCapacityResponse getCapacity(String vehicleId) {
        Vehicle vehicle = getById(vehicleId);
        double remainingWeight = Math.max(0, vehicle.getMaxWeightKg() - vehicle.getCurrentWeightKg());
        double remainingVolume = Math.max(0, vehicle.getMaxVolumeM3() - vehicle.getCurrentVolumeM3());
        double weightUtil = vehicle.getMaxWeightKg() > 0 ? (vehicle.getCurrentWeightKg() / vehicle.getMaxWeightKg() * 100.0) : 0;
        double volumeUtil = vehicle.getMaxVolumeM3() > 0 ? (vehicle.getCurrentVolumeM3() / vehicle.getMaxVolumeM3() * 100.0) : 0;

        return VehicleCapacityResponse.builder()
                .vehicleId(vehicle.getId())
                .maxWeightKg(vehicle.getMaxWeightKg())
                .maxVolumeM3(vehicle.getMaxVolumeM3())
                .currentWeightKg(vehicle.getCurrentWeightKg())
                .currentVolumeM3(vehicle.getCurrentVolumeM3())
                .remainingWeightKg(remainingWeight)
                .remainingVolumeM3(remainingVolume)
                .weightUtilizationPct(Math.round(weightUtil * 100.0) / 100.0)
                .volumeUtilizationPct(Math.round(volumeUtil * 100.0) / 100.0)
                .build();
    }

    @Transactional(readOnly = true)
    public List<Vehicle> getAvailableVehicles() {
        List<RouteStatus> openStatuses = List.of(RouteStatus.ACTIVE, RouteStatus.PLANNED);
        final Set<String> busyVehicleIds;
        final List<Vehicle> available;

        if (performanceQuerySupport != null && routeRepository != null) {
            var busyFuture = performanceQuerySupport.supplyAsync(
                    () -> routeRepository.findDistinctVehicleIdsByStatusIn(openStatuses));
            var availFuture = performanceQuerySupport.supplyAsync(
                    () -> vehicleRepository.findByStatus(VehicleStatus.AVAILABLE));
            Set<String> resolvedBusy = busyFuture.join();
            busyVehicleIds = resolvedBusy != null ? resolvedBusy : Set.of();
            available = availFuture.join();
        } else {
            Set<String> resolvedBusy = routeRepository == null
                    ? Set.of()
                    : routeRepository.findDistinctVehicleIdsByStatusIn(openStatuses);
            busyVehicleIds = resolvedBusy != null ? resolvedBusy : Set.of();
            available = vehicleRepository.findByStatus(VehicleStatus.AVAILABLE);
        }

        return available.stream()
                .filter(v -> !busyVehicleIds.contains(v.getId()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<VehicleRecommendationResponse> allocateVehicle(AllocateVehicleRequest request) {
        double reqWeight = request.getWeightKg();
        double reqVolume = request.getVolumeM3();

        if (request.getShipmentId() != null && !request.getShipmentId().isBlank() && (reqWeight <= 0 || reqVolume <= 0)) {
            Shipment shipment = shipmentRepository.findById(request.getShipmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with ID: " + request.getShipmentId()));
            if (reqWeight <= 0) reqWeight = shipment.getWeightKg();
            if (reqVolume <= 0) reqVolume = shipment.getVolumeM3();
        }

        if (reqWeight <= 0 || reqVolume <= 0) {
            throw new com.fleetops.exception.ValidationException("Weight and volume must be greater than zero");
        }

        final double finalReqWeight = reqWeight;
        final double finalReqVolume = reqVolume;

        return vehicleRepository.findAll().stream()
                .filter(v -> v.getStatus() != VehicleStatus.UNDER_MAINTENANCE && v.getStatus() != VehicleStatus.INACTIVE)
                .filter(v -> (v.getCurrentWeightKg() + finalReqWeight) <= v.getMaxWeightKg())
                .filter(v -> (v.getCurrentVolumeM3() + finalReqVolume) <= v.getMaxVolumeM3())
                .filter(v -> request.getVehicleType() == null || v.getType() == request.getVehicleType())
                .map(v -> {
                    double remWeight = v.getMaxWeightKg() - v.getCurrentWeightKg() - finalReqWeight;
                    double remVolume = v.getMaxVolumeM3() - v.getCurrentVolumeM3() - finalReqVolume;
                    double weightUtil = (v.getCurrentWeightKg() + finalReqWeight) / v.getMaxWeightKg() * 100.0;
                    double volumeUtil = (v.getCurrentVolumeM3() + finalReqVolume) / v.getMaxVolumeM3() * 100.0;
                    double score = (weightUtil + volumeUtil) / 2.0;
                    String label = score > 85 ? "Tight Fit" : (score > 60 ? "Good Fit" : "Optimal");

                    return VehicleRecommendationResponse.builder()
                            .vehicle(v)
                            .remainingWeight(Math.round(remWeight * 100.0) / 100.0)
                            .remainingVolume(Math.round(remVolume * 100.0) / 100.0)
                            .weightUtilizationPct(Math.round(weightUtil * 100.0) / 100.0)
                            .volumeUtilizationPct(Math.round(volumeUtil * 100.0) / 100.0)
                            .recommendationScore(Math.round(score * 100.0) / 100.0)
                            .recommendationLabel(label)
                            .canAccommodate(true)
                            .build();
                })
                .sorted(Comparator.comparingDouble(VehicleRecommendationResponse::getRecommendationScore).reversed())
                .collect(Collectors.toList());
    }

    public Vehicle confirmAllocation(String vehicleId, String shipmentId) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with ID: " + shipmentId));

        if (shipment.getStatus() == ShipmentStatus.DELIVERED
                || shipment.getStatus() == ShipmentStatus.CANCELLED
                || shipment.getStatus() == ShipmentStatus.RETURNED) {
            throw new BusinessRuleException("Cannot allocate a shipment with terminal status: " + shipment.getStatus());
        }

        String previousVehicleId = shipment.getVehicleId();
        if (previousVehicleId != null && !previousVehicleId.isBlank()) {
            if (previousVehicleId.equalsIgnoreCase(vehicleId)) {
                Vehicle currentVehicle = vehicleRepository.findByIdWithLock(vehicleId)
                        .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with ID: " + vehicleId));
                if (currentVehicle.getStatus() == VehicleStatus.AVAILABLE) {
                    currentVehicle.setStatus(VehicleStatus.ASSIGNED);
                    return vehicleRepository.save(currentVehicle);
                }
                return currentVehicle;
            }
            releaseShipment(previousVehicleId, shipment.getWeightKg(), shipment.getVolumeM3());
        }

        // Acquire pessimistic row-level write lock to prevent race conditions during concurrent allocation
        Vehicle vehicle = vehicleRepository.findByIdWithLock(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with ID: " + vehicleId));

        if (vehicle.getStatus() == VehicleStatus.UNDER_MAINTENANCE || vehicle.getStatus() == VehicleStatus.INACTIVE) {
            throw new BusinessRuleException("Cannot allocate to vehicle with status: " + vehicle.getStatus());
        }

        if ((vehicle.getCurrentWeightKg() + shipment.getWeightKg()) > vehicle.getMaxWeightKg()) {
            throw new BusinessRuleException("Vehicle weight capacity exceeded");
        }
        if ((vehicle.getCurrentVolumeM3() + shipment.getVolumeM3()) > vehicle.getMaxVolumeM3()) {
            throw new BusinessRuleException("Vehicle volume capacity exceeded");
        }

        vehicle.setCurrentWeightKg(vehicle.getCurrentWeightKg() + shipment.getWeightKg());
        vehicle.setCurrentVolumeM3(vehicle.getCurrentVolumeM3() + shipment.getVolumeM3());

        if (vehicle.getStatus() == VehicleStatus.AVAILABLE) {
            vehicle.setStatus(VehicleStatus.ASSIGNED);
        }

        shipment.setVehicleId(vehicle.getId());
        shipmentRepository.save(shipment);
        Vehicle allocated = vehicleRepository.save(vehicle);
        auditLogService.recordCurrent("VEHICLE_CAPACITY_ALLOCATED", "VEHICLE", vehicle.getId(),
                "Allocated shipment " + shipment.getId() + " (" + shipment.getWeightKg() + " kg, " + shipment.getVolumeM3() + " m3). Current load: " + vehicle.getCurrentWeightKg() + "/" + vehicle.getMaxWeightKg() + " kg");
        return allocated;
    }

    public void releaseShipment(String vehicleId, double weightKg, double volumeM3) {
        Vehicle vehicle = vehicleRepository.findByIdWithLock(vehicleId).orElse(null);
        if (vehicle != null) {
            double nextWeight = Math.max(0, vehicle.getCurrentWeightKg() - weightKg);
            double nextVolume = Math.max(0, vehicle.getCurrentVolumeM3() - volumeM3);
            vehicle.setCurrentWeightKg(nextWeight < 0.001 ? 0.0 : nextWeight);
            vehicle.setCurrentVolumeM3(nextVolume < 0.001 ? 0.0 : nextVolume);
            if (vehicle.getCurrentWeightKg() == 0.0 && vehicle.getCurrentVolumeM3() == 0.0
                    && (vehicle.getStatus() == VehicleStatus.ASSIGNED || vehicle.getStatus() == VehicleStatus.IN_TRANSIT)) {
                vehicle.setStatus(VehicleStatus.AVAILABLE);
            }
            vehicleRepository.save(vehicle);
        }
    }

    public void adjustAllocatedLoad(String vehicleId, double deltaWeightKg, double deltaVolumeM3) {
        if (vehicleId == null || vehicleId.isBlank()) return;
        if (Double.compare(deltaWeightKg, 0.0) == 0 && Double.compare(deltaVolumeM3, 0.0) == 0) return;

        Vehicle vehicle = vehicleRepository.findByIdWithLock(vehicleId)
                .orElseGet(() -> vehicleRepository.findById(vehicleId).orElse(null));
        if (vehicle == null) return;

        double updatedWeight = vehicle.getCurrentWeightKg() + deltaWeightKg;
        double updatedVolume = vehicle.getCurrentVolumeM3() + deltaVolumeM3;
        if (deltaWeightKg > 0 && updatedWeight > vehicle.getMaxWeightKg()) {
            throw new BusinessRuleException("Updated shipment weight exceeds assigned vehicle capacity (" + vehicle.getRegistrationNumber() + ").");
        }
        if (deltaVolumeM3 > 0 && updatedVolume > vehicle.getMaxVolumeM3()) {
            throw new BusinessRuleException("Updated shipment volume exceeds assigned vehicle capacity (" + vehicle.getRegistrationNumber() + ").");
        }
        double cleanWeight = Math.max(0, updatedWeight);
        double cleanVolume = Math.max(0, updatedVolume);
        vehicle.setCurrentWeightKg(cleanWeight < 0.001 ? 0.0 : cleanWeight);
        vehicle.setCurrentVolumeM3(cleanVolume < 0.001 ? 0.0 : cleanVolume);
        vehicleRepository.save(vehicle);
    }
}
