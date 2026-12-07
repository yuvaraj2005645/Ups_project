package com.fleetops.service;

import com.fleetops.ai.AiClient;
import com.fleetops.ai.AiMetadata;
import com.fleetops.dto.ai.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class DispatcherAiService {

    private final ShipmentRepository shipmentRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final RouteRepository routeRepository;
    private final DeliveryRepository deliveryRepository;
    private final ShipmentService shipmentService;
    private final VehicleService vehicleService;
    private final DriverService driverService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final AiClient aiClient;

    @Autowired(required = false)
    private ShipmentHistoryRepository shipmentHistoryRepository;

    @Autowired(required = false)
    private PerformanceQuerySupport performanceQuerySupport;

    // ========================================================
    // A. AI Delivery Recovery Copilot
    // ========================================================
    @Transactional(readOnly = true)
    public DeliveryRecoveryDtos.RecoveryResponse getRecoveryRecommendations(DeliveryRecoveryDtos.RecoveryRequest request) {
        String shipmentId = request.getShipmentId();
        Shipment shipment = null;
        if (shipmentId != null && !shipmentId.isBlank()) {
            shipment = shipmentRepository.findById(shipmentId).orElse(null);
        }

        // If no specific shipment provided, look for the first delayed or failed shipment
        if (shipment == null) {
            shipment = shipmentRepository.findAll().stream()
                    .filter(s -> s.getStatus() == ShipmentStatus.DELAYED || s.getStatus() == ShipmentStatus.FAILED_DELIVERY)
                    .findFirst()
                    .orElse(null);
        }

        if (shipment == null) {
            return DeliveryRecoveryDtos.RecoveryResponse.builder()
                    .targetEntityId("NONE")
                    .issueDescription("No delayed or distressed shipments requiring immediate recovery at this time.")
                    .rankedSuggestions(Collections.emptyList())
                    .requiresDispatcherApproval(true)
                    .metadata(AiMetadata.builder()
                            .provider("FleetOps Recovery Copilot")
                            .model("recovery-ranking-v1")
                            .executionMode("DETERMINISTIC_ENGINE")
                            .dataBasis("Live fleet telemetry & capacity matrices")
                            .prototypeEstimate(false)
                            .generatedAt(LocalDateTime.now())
                            .build())
                    .build();
        }

        double neededWeight = shipment.getWeightKg();
        double neededVolume = shipment.getVolumeM3();

        // Find candidate vehicles that have available capacity
        List<Vehicle> availableVehicles = vehicleRepository.findAll().stream()
                .filter(v -> v.getStatus() == VehicleStatus.AVAILABLE || v.getStatus() == VehicleStatus.ASSIGNED)
                .filter(v -> (v.getMaxWeightKg() - v.getCurrentWeightKg()) >= neededWeight)
                .filter(v -> (v.getMaxVolumeM3() - v.getCurrentVolumeM3()) >= neededVolume)
                .sorted(Comparator.comparingDouble(v -> (v.getMaxWeightKg() - v.getCurrentWeightKg()) - neededWeight))
                .collect(Collectors.toList());

        // Find candidate verified drivers
        LocalDate today = LocalDate.now();
        List<Driver> availableDrivers = driverRepository.findAll().stream()
                .filter(d -> d.getStatus() == DriverStatus.AVAILABLE || d.getStatus() == DriverStatus.ASSIGNED)
                .filter(d -> d.getVerificationStatus() == null || d.getVerificationStatus() == DriverVerificationStatus.VERIFIED)
                .filter(d -> d.getLicenseExpiry() == null || d.getLicenseExpiry().isAfter(today))
                .collect(Collectors.toList());

        List<DeliveryRecoveryDtos.RecoverySuggestion> suggestions = new ArrayList<>();
        int rank = 1;

        for (Vehicle v : availableVehicles) {
            double spareWeight = Math.max(0, v.getMaxWeightKg() - v.getCurrentWeightKg());
            double spareVolume = Math.max(0, v.getMaxVolumeM3() - v.getCurrentVolumeM3());

            // Try pairing with driver
            Driver pairedDriver = null;
            if (v.getDriverId() != null) {
                pairedDriver = driverRepository.findById(v.getDriverId()).orElse(null);
            }
            if (pairedDriver == null && !availableDrivers.isEmpty()) {
                pairedDriver = availableDrivers.get(0);
            }

            String dId = pairedDriver != null ? pairedDriver.getId() : "DR-PENDING";
            String dName = pairedDriver != null ? pairedDriver.getName() : "Next Available Driver";

            int delayMitigation = 45; // Estimated 45 min delay savings via direct vehicle hot-swap
            String reason = "Vehicle " + v.getRegistrationNumber() + " (" + v.getType() + ") has " +
                    Math.round(spareWeight) + " kg spare weight & " + String.format("%.1f", spareVolume) + " m³ spare volume.";

            suggestions.add(DeliveryRecoveryDtos.RecoverySuggestion.builder()
                    .rank(rank++)
                    .actionType("REASSIGN_VEHICLE_AND_DRIVER")
                    .targetDriverId(dId)
                    .targetDriverName(dName)
                    .targetVehicleId(v.getId())
                    .targetVehicleRegistration(v.getRegistrationNumber())
                    .availableWeightCapacityKg(spareWeight)
                    .availableVolumeCapacityM3(spareVolume)
                    .reason(reason)
                    .estimatedDelayMitigationMin(delayMitigation)
                    .status("PENDING_APPROVAL")
                    .build());

            if (suggestions.size() >= 3) break;
        }

        // Add a reschedule fallback suggestion
        suggestions.add(DeliveryRecoveryDtos.RecoverySuggestion.builder()
                .rank(rank)
                .actionType("RESCHEDULE_NEXT_AVAILABLE_SLOT")
                .targetDriverId(shipment.getDriverId())
                .targetDriverName("Keep Assigned Driver")
                .targetVehicleId(shipment.getVehicleId())
                .targetVehicleRegistration("Same Vehicle")
                .availableWeightCapacityKg(0)
                .availableVolumeCapacityM3(0)
                .reason("Postpone drop to the next morning dispatch window to prevent night route fatigue.")
                .estimatedDelayMitigationMin(null)
                .status("PENDING_APPROVAL")
                .build());

        String problemDesc = "Shipment " + shipment.getId() + " (" + shipment.getPriority() + " priority, " +
                shipment.getWeightKg() + " kg) is currently " + shipment.getStatus() +
                (request.getReason() != null ? ". Reason: " + request.getReason() : ".");

        return DeliveryRecoveryDtos.RecoveryResponse.builder()
                .targetEntityId(shipment.getId())
                .issueDescription(problemDesc)
                .rankedSuggestions(suggestions)
                .requiresDispatcherApproval(true)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Recovery Copilot")
                        .model("capacity-aware-recovery-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Real-time spare payload capacity and driver availability")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    public Shipment applyRecoveryAction(DeliveryRecoveryDtos.ApplyRecoveryRequest request, String dispatcherEmail) {
        Shipment shipment = shipmentService.getById(request.getShipmentId());
        if (shipment.getStatus() == ShipmentStatus.DELIVERED
                || shipment.getStatus() == ShipmentStatus.CANCELLED
                || shipment.getStatus() == ShipmentStatus.RETURNED) {
            throw new BusinessRuleException("Cannot apply recovery action to shipment with terminal status: " + shipment.getStatus());
        }

        String oldDriverId = shipment.getDriverId();
        String oldVehicleId = shipment.getVehicleId();
        ShipmentStatus oldStatus = shipment.getStatus();

        // Validate vehicle capacity if new vehicle requested
        if (request.getNewVehicleId() != null && !request.getNewVehicleId().isBlank()) {
            boolean alreadyOnTargetVehicle = oldVehicleId != null && oldVehicleId.equalsIgnoreCase(request.getNewVehicleId());
            if (!alreadyOnTargetVehicle && oldVehicleId != null && !oldVehicleId.isBlank()
                    && oldVehicleId.compareTo(request.getNewVehicleId()) < 0) {
                vehicleRepository.findByIdWithLock(oldVehicleId);
            }
            Vehicle newVehicle = vehicleRepository.findByIdWithLock(request.getNewVehicleId())
                    .orElseGet(() -> vehicleService.getById(request.getNewVehicleId()));

            if (newVehicle.getStatus() == VehicleStatus.UNDER_MAINTENANCE || newVehicle.getStatus() == VehicleStatus.INACTIVE) {
                throw new BusinessRuleException("Target recovery vehicle " + newVehicle.getRegistrationNumber() + " is currently " + newVehicle.getStatus());
            }

            if (!alreadyOnTargetVehicle) {
                double remainingWeight = newVehicle.getMaxWeightKg() - newVehicle.getCurrentWeightKg();
                double remainingVol = newVehicle.getMaxVolumeM3() - newVehicle.getCurrentVolumeM3();
                if (shipment.getWeightKg() > remainingWeight || shipment.getVolumeM3() > remainingVol) {
                    throw new BusinessRuleException("Target vehicle " + newVehicle.getRegistrationNumber() + " cannot accommodate shipment weight/volume.");
                }

                if (oldVehicleId != null && !oldVehicleId.isBlank()) {
                    vehicleService.releaseShipment(oldVehicleId, shipment.getWeightKg(), shipment.getVolumeM3());
                }

                newVehicle.setCurrentWeightKg(newVehicle.getCurrentWeightKg() + shipment.getWeightKg());
                newVehicle.setCurrentVolumeM3(newVehicle.getCurrentVolumeM3() + shipment.getVolumeM3());
                if (newVehicle.getStatus() == VehicleStatus.AVAILABLE) {
                    newVehicle.setStatus(VehicleStatus.ASSIGNED);
                }
                vehicleRepository.save(newVehicle);
            }
            shipment.setVehicleId(newVehicle.getId());
        }

        if (request.getNewDriverId() != null && !request.getNewDriverId().isBlank()) {
            Driver newDriver = driverRepository.findById(request.getNewDriverId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target recovery driver not found with ID: " + request.getNewDriverId()));

            if (newDriver.getVerificationStatus() != null
                    && newDriver.getVerificationStatus() != DriverVerificationStatus.VERIFIED) {
                throw new BusinessRuleException("Target recovery driver " + newDriver.getName() + " is not verified (" + newDriver.getVerificationStatus() + ")");
            }
            if (newDriver.getLicenseExpiry() != null && !newDriver.getLicenseExpiry().isAfter(LocalDate.now())) {
                throw new BusinessRuleException("Target recovery driver " + newDriver.getName() + " has an expired license");
            }
            if (newDriver.getStatus() == DriverStatus.ON_LEAVE || newDriver.getStatus() == DriverStatus.INACTIVE) {
                throw new BusinessRuleException("Target recovery driver " + newDriver.getName() + " is currently " + newDriver.getStatus());
            }

            if (oldDriverId != null && !oldDriverId.equalsIgnoreCase(newDriver.getId())) {
                driverService.release(oldDriverId, shipment.getId());
            }

            driverService.assign(newDriver.getId(), shipment.getId());
            shipment.setDriverId(newDriver.getId());
        }

        // Detach stale route linkage when recovery changes the shipment's driver/vehicle off the old route
        if (shipment.getRouteId() != null && !shipment.getRouteId().isBlank() && routeRepository != null) {
            routeRepository.findById(shipment.getRouteId()).ifPresent(oldRoute -> {
                boolean driverMatches = shipment.getDriverId() == null || oldRoute.getDriverId() == null
                        || shipment.getDriverId().equalsIgnoreCase(oldRoute.getDriverId());
                boolean vehicleMatches = shipment.getVehicleId() == null || oldRoute.getVehicleId() == null
                        || shipment.getVehicleId().equalsIgnoreCase(oldRoute.getVehicleId());
                if (!driverMatches || !vehicleMatches) {
                    if (oldRoute.getShipmentIds() != null) {
                        oldRoute.getShipmentIds().removeIf(sid -> shipment.getId().equalsIgnoreCase(sid));
                    }
                    if (oldRoute.getStops() != null) {
                        oldRoute.getStops().removeIf(stop -> shipment.getId().equalsIgnoreCase(stop.getShipmentId()));
                        for (int i = 0; i < oldRoute.getStops().size(); i++) {
                            oldRoute.getStops().get(i).setSequence(i + 1);
                        }
                    }
                    oldRoute.setUpdatedAt(LocalDateTime.now());
                    routeRepository.save(oldRoute);
                    shipment.setRouteId(null);
                }
            });
        }

        if (shipment.getStatus() == ShipmentStatus.PENDING || shipment.getStatus() == ShipmentStatus.SCHEDULED
                || shipment.getStatus() == ShipmentStatus.DELAYED || shipment.getStatus() == ShipmentStatus.FAILED_DELIVERY) {
            shipment.setStatus(ShipmentStatus.ASSIGNED);
        }
        shipment.setUpdatedAt(LocalDateTime.now());
        shipmentRepository.save(shipment);

        if (deliveryRepository != null) {
            deliveryRepository.findByShipmentId(shipment.getId()).ifPresent(d -> {
                if (d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.RETURNED) {
                    if (d.getStatus() == DeliveryStatus.FAILED && shipment.getStatus() == ShipmentStatus.ASSIGNED) {
                        d.setStatus(DeliveryStatus.SCHEDULED);
                        d.setFailureReason(null);
                        d.setDeliveryDate(null);
                    }
                    d.setDriverId(shipment.getDriverId());
                    d.setVehicleId(shipment.getVehicleId());
                    d.setRouteId(shipment.getRouteId());
                    deliveryRepository.save(d);
                }
            });
        }

        if (shipmentHistoryRepository != null && oldStatus != shipment.getStatus()) {
            shipmentHistoryRepository.save(ShipmentHistory.builder()
                    .id("SH-HIST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                    .shipmentId(shipment.getId())
                    .fromStatus(oldStatus)
                    .toStatus(shipment.getStatus())
                    .remarks("AI Recovery plan applied by " + dispatcherEmail)
                    .updatedBy(dispatcherEmail)
                    .timestamp(LocalDateTime.now())
                    .build());
        }

        auditLogService.recordCurrent(
                "APPLY_AI_RECOVERY",
                "SHIPMENT",
                shipment.getId(),
                "Dispatcher " + dispatcherEmail + " approved AI recovery plan: reassigned to Driver " +
                        request.getNewDriverId() + ", Vehicle " + request.getNewVehicleId() +
                        (request.getRemarks() != null ? ". Remarks: " + request.getRemarks() : "")
        );

        String targetDriverUserId = null;
        if (shipment.getDriverId() != null) {
            targetDriverUserId = driverRepository.findById(shipment.getDriverId())
                    .map(Driver::getUserId)
                    .filter(uid -> uid != null && !uid.isBlank())
                    .orElse(null);
        }

        notificationService.addNotification(
                NotificationType.DRIVER_ASSIGNED,
                "Recovery Action Approved",
                "Shipment " + shipment.getId() + " reassigned to Driver " + request.getNewDriverId() + " following recovery approval.",
                shipment.getId(),
                targetDriverUserId
        );

        return shipment;
    }

    // ========================================================
    // B. Assignment Conflict Detector
    // ========================================================
    @Transactional(readOnly = true)
    public AssignmentConflictDtos.CheckResponse detectAssignmentConflicts(AssignmentConflictDtos.CheckRequest request) {
        List<AssignmentConflictDtos.ConflictDetail> conflicts = new ArrayList<>();
        boolean isBlocking = false;

        Vehicle vehicle = null;
        if (request.getVehicleId() != null && !request.getVehicleId().isBlank()) {
            vehicle = vehicleRepository.findById(request.getVehicleId()).orElse(null);
        }

        Driver driver = null;
        if (request.getDriverId() != null && !request.getDriverId().isBlank()) {
            driver = driverRepository.findById(request.getDriverId()).orElse(null);
        }

        // Check 1: Vehicle availability & capacity
        if (vehicle != null) {
            if (vehicle.getStatus() == VehicleStatus.UNDER_MAINTENANCE) {
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("VEHICLE_UNAVAILABLE")
                        .severity("HARD_BLOCK")
                        .message("Vehicle " + vehicle.getRegistrationNumber() + " is UNDER_MAINTENANCE.")
                        .suggestedAlternative("Choose an AVAILABLE vehicle from the fleet.")
                        .build());
                isBlocking = true;
            } else if (vehicle.getStatus() == VehicleStatus.INACTIVE) {
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("VEHICLE_UNAVAILABLE")
                        .severity("HARD_BLOCK")
                        .message("Vehicle " + vehicle.getRegistrationNumber() + " is marked INACTIVE.")
                        .suggestedAlternative("Re-activate vehicle in Fleet Management or select an active asset.")
                        .build());
                isBlocking = true;
            }

            // Calculate candidate shipments payload
            double addedWeight = request.getWeightKg() != null ? request.getWeightKg() : 0;
            double addedVolume = request.getVolumeM3() != null ? request.getVolumeM3() : 0;
            if (request.getShipmentIds() != null) {
                for (String sid : request.getShipmentIds()) {
                    Shipment s = shipmentRepository.findById(sid).orElse(null);
                    if (s != null) {
                        addedWeight += s.getWeightKg();
                        addedVolume += s.getVolumeM3();
                    }
                }
            }

            double totalProjectedWeight = vehicle.getCurrentWeightKg() + addedWeight;
            double totalProjectedVolume = vehicle.getCurrentVolumeM3() + addedVolume;

            if (totalProjectedWeight > vehicle.getMaxWeightKg()) {
                double overage = totalProjectedWeight - vehicle.getMaxWeightKg();
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("WEIGHT_CAPACITY_EXCEEDED")
                        .severity("HARD_BLOCK")
                        .message("Adding " + Math.round(addedWeight) + " kg exceeds maximum payload by " + Math.round(overage) + " kg (" + Math.round(totalProjectedWeight) + " / " + Math.round(vehicle.getMaxWeightKg()) + " kg).")
                        .suggestedAlternative("Remove high-weight consignments or allocate a heavier class vehicle.")
                        .build());
                isBlocking = true;
            }

            if (totalProjectedVolume > vehicle.getMaxVolumeM3()) {
                double overage = totalProjectedVolume - vehicle.getMaxVolumeM3();
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("VOLUME_CAPACITY_EXCEEDED")
                        .severity("HARD_BLOCK")
                        .message("Adding " + String.format("%.1f", addedVolume) + " m³ exceeds cubic capacity by " + String.format("%.1f", overage) + " m³ (" + String.format("%.1f", totalProjectedVolume) + " / " + String.format("%.1f", vehicle.getMaxVolumeM3()) + " m³).")
                        .suggestedAlternative("Split cargo across multiple delivery vans.")
                        .build());
                isBlocking = true;
            }
        }

        // Check 2: Driver availability
        if (driver != null) {
            if (driver.getStatus() == DriverStatus.ON_LEAVE) {
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("DRIVER_UNAVAILABLE")
                        .severity("HARD_BLOCK")
                        .message("Driver " + driver.getName() + " is currently ON_LEAVE.")
                        .suggestedAlternative("Assign an active AVAILABLE driver from the personnel pool.")
                        .build());
                isBlocking = true;
            } else if (driver.getStatus() == DriverStatus.INACTIVE) {
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("DRIVER_UNAVAILABLE")
                        .severity("HARD_BLOCK")
                        .message("Driver " + driver.getName() + " profile is INACTIVE.")
                        .suggestedAlternative("Verify driver license renewal or reassign.")
                        .build());
                isBlocking = true;
            }

            if (driver.getVerificationStatus() != null
                    && driver.getVerificationStatus() != DriverVerificationStatus.VERIFIED) {
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("DRIVER_UNVERIFIED")
                        .severity("HARD_BLOCK")
                        .message("Driver " + driver.getName() + " is not verified for dispatch (" + driver.getVerificationStatus() + ").")
                        .suggestedAlternative("Complete Admin license and credential verification before assigning.")
                        .build());
                isBlocking = true;
            }

            if (driver.getLicenseExpiry() != null && !driver.getLicenseExpiry().isAfter(LocalDate.now())) {
                conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("DRIVER_LICENSE_EXPIRED")
                        .severity("HARD_BLOCK")
                        .message("Driver " + driver.getName() + "'s commercial license expired on " + driver.getLicenseExpiry() + ".")
                        .suggestedAlternative("Do not dispatch until license verification is updated.")
                        .build());
                isBlocking = true;
            }

            final Driver targetDriver = driver;
            final String targetDriverId = driver.getId();
            // Check if driver has active route scheduled on same date
            if (request.getScheduledDate() != null) {
                List<Route> existingRoutes = routeRepository.findByDriverId(targetDriverId).stream()
                        .filter(r -> request.getScheduledDate().equals(r.getScheduledDate()))
                        .filter(r -> r.getStatus() == RouteStatus.PLANNED || r.getStatus() == RouteStatus.ACTIVE)
                        .filter(r -> request.getRouteId() == null || !r.getId().equalsIgnoreCase(request.getRouteId()))
                        .collect(Collectors.toList());

                if (!existingRoutes.isEmpty()) {
                    conflicts.add(AssignmentConflictDtos.ConflictDetail.builder()
                        .type("DRIVER_ALREADY_ASSIGNED")
                        .severity("WARNING")
                        .message("Driver " + targetDriver.getName() + " already has active route (" + existingRoutes.get(0).getId() + ") scheduled for " + request.getScheduledDate() + ".")
                        .suggestedAlternative("Consolidate drops onto the existing route or select an alternate driver.")
                        .build());
                }
            }
        }

        String summary = conflicts.isEmpty()
                ? "No capacity or scheduling conflicts detected. Assignment is compliant."
                : (isBlocking
                ? "Encountered " + conflicts.size() + " blocking conflict(s). Hard constraints must be resolved before assignment."
                : "Found " + conflicts.size() + " scheduling warning(s). Review recommended.");

        return AssignmentConflictDtos.CheckResponse.builder()
                .hasConflict(!conflicts.isEmpty())
                .blocking(isBlocking)
                .conflicts(conflicts)
                .summary(summary)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Constraint Engine")
                        .model("assignment-validator-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Vehicle physical ratings, driver licenses, and active schedules")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // C. Delivery Delay-Risk Prediction
    // ========================================================
    @Transactional(readOnly = true)
    public DelayRiskPredictionResponse predictDelayRisk(String shipmentId) {
        Shipment shipment = shipmentService.getById(shipmentId);

        int riskScore = 15; // Baseline low risk
        List<String> factors = new ArrayList<>();

        LocalDate today = LocalDate.now();
        LocalDate expected = shipment.getExpectedDeliveryDate();

        if (expected != null) {
            if (expected.isBefore(today)) {
                riskScore += 50;
                factors.add("Expected delivery date (" + expected + ") has already passed.");
            } else if (expected.isEqual(today)) {
                if (shipment.getStatus() == ShipmentStatus.PENDING || shipment.getStatus() == ShipmentStatus.SCHEDULED) {
                    riskScore += 35;
                    factors.add("Scheduled for today but still in " + shipment.getStatus() + " status.");
                }
            }
        }

        if (shipment.getStatus() == ShipmentStatus.DELAYED) {
            riskScore += 50;
            factors.add("Shipment has already been flagged as DELAYED in telemetry.");
        } else if (shipment.getStatus() == ShipmentStatus.FAILED_DELIVERY) {
            riskScore += 50;
            factors.add("Previous drop attempt failed.");
        }

        if (shipment.getPriority() == ShipmentPriority.URGENT) {
            riskScore += 15;
            factors.add("URGENT priority leaves tight buffer for transit anomalies.");
        }

        // Vehicle condition check
        if (shipment.getVehicleId() != null) {
            Vehicle v = vehicleRepository.findById(shipment.getVehicleId()).orElse(null);
            if (v != null && v.getStatus() == VehicleStatus.UNDER_MAINTENANCE) {
                riskScore += 30;
                factors.add("Assigned vehicle " + v.getRegistrationNumber() + " is currently UNDER_MAINTENANCE.");
            }
        }

        riskScore = Math.min(100, Math.max(0, riskScore));
        String riskLevel = riskScore >= 70 ? "HIGH" : (riskScore >= 40 ? "MEDIUM" : "LOW");

        String suggestedAction = "HIGH".equals(riskLevel)
                ? "Prioritize dispatch dispatch intervention or hot-swap vehicle immediately."
                : ("MEDIUM".equals(riskLevel)
                ? "Monitor corridor progress and verify driver dispatch before mid-day."
                : "On track for scheduled delivery window.");

        return DelayRiskPredictionResponse.builder()
                .shipmentId(shipment.getId())
                .customerName(shipment.getCustomerName())
                .destinationAddress(shipment.getDeliveryAddress())
                .expectedDeliveryDate(expected)
                .currentStatus(shipment.getStatus() != null ? shipment.getStatus().name() : "UNKNOWN")
                .riskLevel(riskLevel)
                .riskScorePercent(riskScore)
                .ruleBasedEstimate(true)
                .evaluationLabel("Rule-based Prototype Risk Score")
                .contributingFactors(factors.isEmpty() ? List.of("Standard corridor transit parameters") : factors)
                .suggestedAction(suggestedAction)
                .outcomeRecorded(shipment.getStatus() == ShipmentStatus.DELIVERED)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Risk Model")
                        .model("delay-risk-heuristic-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Expected delivery window, current shipment status, and vehicle condition")
                        .prototypeEstimate(true)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // D. Smart Shipment Prioritization
    // ========================================================
    @Transactional(readOnly = true)
    public ShipmentPriorityResponse getPrioritizedShipments() {
        List<Shipment> activeShipments = shipmentRepository.findAll().stream()
                .filter(s -> s.getStatus() != ShipmentStatus.DELIVERED && s.getStatus() != ShipmentStatus.CANCELLED && s.getStatus() != ShipmentStatus.RETURNED)
                .collect(Collectors.toList());

        LocalDate today = LocalDate.now();

        List<ShipmentPriorityResponse.PrioritizedShipment> ranked = new ArrayList<>();

        for (Shipment s : activeShipments) {
            int score = 0;
            List<String> reasons = new ArrayList<>();

            // Priority
            if (s.getPriority() == ShipmentPriority.URGENT) {
                score += 40;
                reasons.add("URGENT priority tier");
            } else if (s.getPriority() == ShipmentPriority.HIGH) {
                score += 25;
                reasons.add("HIGH priority tier");
            } else {
                score += 10;
            }

            // Deadline
            if (s.getExpectedDeliveryDate() != null) {
                if (s.getExpectedDeliveryDate().isBefore(today)) {
                    score += 35;
                    reasons.add("OVERDUE by " + java.time.temporal.ChronoUnit.DAYS.between(s.getExpectedDeliveryDate(), today) + " day(s)");
                } else if (s.getExpectedDeliveryDate().isEqual(today)) {
                    score += 25;
                    reasons.add("Due TODAY");
                }
            }

            // Distressed status
            if (s.getStatus() == ShipmentStatus.DELAYED) {
                score += 25;
                reasons.add("Currently in DELAYED status");
            } else if (s.getStatus() == ShipmentStatus.FAILED_DELIVERY) {
                score += 20;
                reasons.add("Previous delivery attempt FAILED");
            } else if (s.getStatus() == ShipmentStatus.PENDING) {
                score += 15;
                reasons.add("Awaiting initial vehicle assignment");
            }

            String reasonText = String.join(", ", reasons);
            if (reasonText.isBlank()) reasonText = "Standard delivery sequence";

            String delayRisk = score >= 65 ? "HIGH" : (score >= 40 ? "MEDIUM" : "LOW");

            String action = s.getStatus() == ShipmentStatus.PENDING
                    ? "Assign available vehicle and driver"
                    : (s.getStatus() == ShipmentStatus.DELAYED
                    ? "Trigger recovery copilot for immediate rerouting"
                    : "Proceed along planned corridor sequence");

            ranked.add(ShipmentPriorityResponse.PrioritizedShipment.builder()
                    .shipmentId(s.getId())
                    .customerName(s.getCustomerName())
                    .destinationAddress(s.getDeliveryAddress())
                    .priority(s.getPriority())
                    .status(s.getStatus())
                    .expectedDeliveryDate(s.getExpectedDeliveryDate())
                    .delayRiskLevel(delayRisk)
                    .urgencyScore(score)
                    .reasonForRanking(reasonText)
                    .recommendedNextAction(action)
                    .build());
        }

        // Sort descending by urgency score
        ranked.sort(Comparator.comparingInt(ShipmentPriorityResponse.PrioritizedShipment::getUrgencyScore).reversed());

        for (int i = 0; i < ranked.size(); i++) {
            ranked.get(i).setRank(i + 1);
        }

        return ShipmentPriorityResponse.builder()
                .totalEvaluated(ranked.size())
                .prioritizedShipments(ranked)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Smart Prioritizer")
                        .model("multi-factor-urgency-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Delivery deadlines, SLA priority tags, and distressed status indicators")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // E. Dispatcher Workload Assistant
    // ========================================================
    @Transactional(readOnly = true)
    public DispatcherWorkloadSummaryResponse getWorkloadSummary() {
        final List<Shipment> shipments;
        final List<Vehicle> vehicles;
        final List<Delivery> deliveries;
        if (performanceQuerySupport != null) {
            var shipmentsFuture = performanceQuerySupport.supplyAsync(shipmentRepository::findAll);
            var vehiclesFuture = performanceQuerySupport.supplyAsync(vehicleRepository::findAll);
            var deliveriesFuture = performanceQuerySupport.supplyAsync(performanceQuerySupport::findAllDeliverySummaries);
            shipments = shipmentsFuture.join();
            vehicles = vehiclesFuture.join();
            deliveries = deliveriesFuture.join();
        } else {
            shipments = shipmentRepository.findAll();
            vehicles = vehicleRepository.findAll();
            deliveries = deliveryRepository.findAll();
        }

        List<DispatcherWorkloadSummaryResponse.WorkloadItem> items = new ArrayList<>();

        // 1. Delayed shipments
        List<Shipment> delayed = shipments.stream()
                .filter(s -> s.getStatus() == ShipmentStatus.DELAYED)
                .collect(Collectors.toList());

        for (Shipment s : delayed) {
            items.add(DispatcherWorkloadSummaryResponse.WorkloadItem.builder()
                    .id("ITEM-DEL-" + s.getId())
                    .type("DELAYED_SHIPMENT")
                    .title("Delayed Shipment: " + s.getId())
                    .description("Shipment to " + s.getCustomerName() + " (" + s.getDeliveryAddress() + ") is currently delayed.")
                    .severity("HIGH")
                    .entityType("SHIPMENT")
                    .entityId(s.getId())
                    .targetUrl("/shipments/" + s.getId())
                    .build());
        }

        // 2. Unavailable vehicles
        List<Vehicle> underMaintenance = vehicles.stream()
                .filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE)
                .collect(Collectors.toList());

        for (Vehicle v : underMaintenance) {
            items.add(DispatcherWorkloadSummaryResponse.WorkloadItem.builder()
                    .id("ITEM-VEH-" + v.getId())
                    .type("VEHICLE_MAINTENANCE")
                    .title("Vehicle Under Maintenance: " + v.getRegistrationNumber())
                    .description(v.getManufacturer() + " " + v.getModel() + " (" + v.getType() + ") is flagged UNDER_MAINTENANCE.")
                    .severity("MEDIUM")
                    .entityType("VEHICLE")
                    .entityId(v.getId())
                    .targetUrl("/fleet/" + v.getId())
                    .build());
        }

        // 3. Incomplete proof-of-delivery on out-for-delivery shipments
        List<Delivery> stalledDeliveries = deliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.OUT_FOR_DELIVERY)
                .filter(d -> d.getCreatedAt() != null && d.getCreatedAt().isBefore(LocalDateTime.now().minusHours(12)))
                .collect(Collectors.toList());

        for (Delivery d : stalledDeliveries) {
            items.add(DispatcherWorkloadSummaryResponse.WorkloadItem.builder()
                    .id("ITEM-POD-" + d.getId())
                    .type("INCOMPLETE_POD")
                    .title("Pending Proof of Delivery: " + d.getId())
                    .description("Delivery to " + (d.getReceiverName() != null ? d.getReceiverName() : "Receiver") + " has been OUT_FOR_DELIVERY without submitted POD.")
                    .severity("MEDIUM")
                    .entityType("DELIVERY")
                    .entityId(d.getId())
                    .targetUrl("/deliveries/" + d.getId())
                    .build());
        }

        // 4. Unassigned pending shipments with urgent/high priority
        List<Shipment> urgentPending = shipments.stream()
                .filter(s -> s.getStatus() == ShipmentStatus.PENDING)
                .filter(s -> s.getPriority() == ShipmentPriority.URGENT || s.getPriority() == ShipmentPriority.HIGH)
                .collect(Collectors.toList());

        for (Shipment s : urgentPending) {
            items.add(DispatcherWorkloadSummaryResponse.WorkloadItem.builder()
                    .id("ITEM-PEND-" + s.getId())
                    .type("ASSIGNMENT_CONFLICT")
                    .title("Unassigned " + s.getPriority() + " Shipment: " + s.getId())
                    .description("Shipment for " + s.getCustomerName() + " (" + Math.round(s.getWeightKg()) + " kg) requires urgent vehicle allocation.")
                    .severity("HIGH")
                    .entityType("SHIPMENT")
                    .entityId(s.getId())
                    .targetUrl("/fleet/allocation")
                    .build());
        }

        String execSummary = "Operational workload review: " + delayed.size() + " delayed consignment(s), " +
                underMaintenance.size() + " vehicle(s) under maintenance, and " + urgentPending.size() +
                " high-priority shipment(s) awaiting dispatch allocation.";

        return DispatcherWorkloadSummaryResponse.builder()
                .delayedShipmentsCount(delayed.size())
                .unavailableVehiclesCount(underMaintenance.size())
                .unresolvedConflictsCount(urgentPending.size())
                .incompletePodDeliveriesCount(stalledDeliveries.size())
                .urgentActionItems(items)
                .executiveSummary(execSummary)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Workload Assistant")
                        .model("workload-synthesizer-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Real-time operational databases (shipments, fleet, and delivery POD logs)")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }
}
