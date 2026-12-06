package com.fleetops.service;

import com.fleetops.dto.DriverOperationsDtos.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.BreakdownReportRepository;
import com.fleetops.repository.DeliveryRepository;
import com.fleetops.repository.RouteRepository;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.TripLogRepository;
import com.fleetops.repository.VehicleInspectionRepository;
import com.fleetops.repository.VehicleRepository;
import com.fleetops.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class DriverOperationsService {

    private static final int MAX_PHOTO_BASE64_LENGTH = 7_500_000;

    private final DriverService driverService;
    private final VehicleInspectionRepository inspectionRepository;
    private final BreakdownReportRepository breakdownRepository;
    private final TripLogRepository tripLogRepository;
    private final DeliveryRepository deliveryRepository;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private RouteRepository routeRepository;

    @Autowired(required = false)
    private VehicleRepository vehicleRepository;

    @Autowired(required = false)
    private ShipmentRepository shipmentRepository;

    @Autowired(required = false)
    private AuditLogRepository auditLogRepository;

    @Autowired(required = false)
    private DashboardEventService dashboardEventService;

    @Autowired(required = false)
    private com.fleetops.repository.ShipmentHistoryRepository shipmentHistoryRepository;

    @Autowired(required = false)
    private DeliveryService deliveryService;

    public VehicleInspection submitInspection(String userEmail, CreateInspectionRequest request) {
        Driver driver = requireDriver(userEmail);
        String resolvedRouteId = trimToNull(request.getRouteId());
        String resolvedVehicleId = trimToNull(request.getVehicleId()) != null
                ? trimToNull(request.getVehicleId())
                : driver.getVehicleId();

        validateRouteAndVehicleOwnership(driver, resolvedRouteId, resolvedVehicleId);

        boolean anyFailed = request.getTyresStatus() == InspectionItemStatus.FAILED
                || request.getBrakesStatus() == InspectionItemStatus.FAILED
                || request.getHeadlightsStatus() == InspectionItemStatus.FAILED
                || request.getIndicatorsStatus() == InspectionItemStatus.FAILED
                || request.getFuelLevelStatus() == InspectionItemStatus.FAILED
                || request.getMirrorsStatus() == InspectionItemStatus.FAILED
                || request.getVehicleConditionStatus() == InspectionItemStatus.FAILED
                || request.getDocumentsStatus() == InspectionItemStatus.FAILED;

        boolean anyAttention = request.getTyresStatus() == InspectionItemStatus.NEEDS_ATTENTION
                || request.getBrakesStatus() == InspectionItemStatus.NEEDS_ATTENTION
                || request.getHeadlightsStatus() == InspectionItemStatus.NEEDS_ATTENTION
                || request.getIndicatorsStatus() == InspectionItemStatus.NEEDS_ATTENTION
                || request.getFuelLevelStatus() == InspectionItemStatus.NEEDS_ATTENTION
                || request.getMirrorsStatus() == InspectionItemStatus.NEEDS_ATTENTION
                || request.getVehicleConditionStatus() == InspectionItemStatus.NEEDS_ATTENTION
                || request.getDocumentsStatus() == InspectionItemStatus.NEEDS_ATTENTION;

        InspectionItemStatus overall = anyFailed
                ? InspectionItemStatus.FAILED
                : (anyAttention ? InspectionItemStatus.NEEDS_ATTENTION : InspectionItemStatus.PASS);

        VehicleInspection inspection = VehicleInspection.builder()
                .id("INSP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .driverId(driver.getId())
                .vehicleId(resolvedVehicleId)
                .routeId(resolvedRouteId)
                .tyresStatus(request.getTyresStatus())
                .brakesStatus(request.getBrakesStatus())
                .headlightsStatus(request.getHeadlightsStatus())
                .indicatorsStatus(request.getIndicatorsStatus())
                .fuelLevelStatus(request.getFuelLevelStatus())
                .mirrorsStatus(request.getMirrorsStatus())
                .vehicleConditionStatus(request.getVehicleConditionStatus())
                .documentsStatus(request.getDocumentsStatus())
                .overallStatus(overall)
                .notes(request.getNotes())
                .inspectedAt(LocalDateTime.now())
                .build();

        VehicleInspection saved = inspectionRepository.save(inspection);

        if (anyFailed) {
            notificationService.addNotification(
                    NotificationType.INSPECTION_FAILED,
                    "Pre-Trip Vehicle Inspection Failed",
                    "Driver " + driver.getName() + " reported a FAILED vehicle inspection"
                            + (saved.getVehicleId() != null ? " for vehicle " + saved.getVehicleId() : "")
                            + (saved.getRouteId() != null ? " (Route " + saved.getRouteId() + ")" : "") + ".",
                    saved.getId(),
                    null
            );
        }

        auditLogService.recordCurrent("VEHICLE_INSPECTION_" + overall.name(), "INSPECTION", saved.getId(),
                "Driver " + driver.getId() + " submitted pre-trip inspection: " + overall);
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("INSPECTION_SUBMITTED", saved.getId());
        }

        return saved;
    }

    @Transactional(readOnly = true)
    public List<VehicleInspection> getMyInspections(String userEmail) {
        Driver driver = requireDriver(userEmail);
        return inspectionRepository.findByDriverIdOrderByInspectedAtDesc(driver.getId());
    }

    @Transactional(readOnly = true)
    public List<VehicleInspection> getAllInspections() {
        return inspectionRepository.findAll().stream()
                .sorted(Comparator.comparing(VehicleInspection::getInspectedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public BreakdownReport reportBreakdown(String userEmail, CreateBreakdownRequest request) {
        Driver driver = requireDriver(userEmail);
        String resolvedRouteId = trimToNull(request.getRouteId());
        String resolvedVehicleId = trimToNull(request.getVehicleId()) != null
                ? trimToNull(request.getVehicleId())
                : driver.getVehicleId();

        validateRouteAndVehicleOwnership(driver, resolvedRouteId, resolvedVehicleId);

        if (request.getPhotoData() != null && !request.getPhotoData().isBlank()) {
            String photo = request.getPhotoData().trim();
            if (photo.length() > MAX_PHOTO_BASE64_LENGTH) {
                throw new BusinessRuleException("Uploaded photo exceeds the 5 MB limit");
            }
            if (!photo.matches("^data:image/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=\\s]+$")) {
                throw new BusinessRuleException("Breakdown evidence must be a valid PNG, JPG, WEBP, or GIF image");
            }
        }

        LocalDateTime now = LocalDateTime.now();
        BreakdownReport report = BreakdownReport.builder()
                .id("BRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .driverId(driver.getId())
                .vehicleId(resolvedVehicleId)
                .routeId(resolvedRouteId)
                .issueType(request.getIssueType())
                .description(request.getDescription().trim())
                .locationText(request.getLocationText())
                .lat(request.getLat())
                .lng(request.getLng())
                .photoData(request.getPhotoData())
                .status(BreakdownStatus.OPEN)
                .reportedAt(now)
                .updatedAt(now)
                .build();

        BreakdownReport saved = breakdownRepository.save(report);

        notificationService.addNotification(
                NotificationType.BREAKDOWN_REPORT,
                "Emergency / Breakdown Alert: " + request.getIssueType().name().replace('_', ' '),
                "Driver " + driver.getName() + " reported " + request.getIssueType().name().replace('_', ' ')
                        + (saved.getVehicleId() != null ? " on vehicle " + saved.getVehicleId() : "")
                        + ": " + saved.getDescription(),
                saved.getId(),
                null
        );

        auditLogService.recordCurrent("BREAKDOWN_REPORTED", "BREAKDOWN", saved.getId(),
                "Driver " + driver.getId() + " reported " + saved.getIssueType() + ": " + saved.getDescription());
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("BREAKDOWN_REPORTED", saved.getId());
        }

        return saved;
    }

    @Transactional(readOnly = true)
    public List<BreakdownReport> getMyBreakdowns(String userEmail) {
        Driver driver = requireDriver(userEmail);
        return breakdownRepository.findByDriverIdOrderByReportedAtDesc(driver.getId());
    }

    @Transactional(readOnly = true)
    public List<BreakdownReport> getAllBreakdowns() {
        return breakdownRepository.findAllByOrderByReportedAtDesc();
    }

    public BreakdownReport updateBreakdownStatus(String id, UpdateBreakdownStatusRequest request) {
        BreakdownReport report = breakdownRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Breakdown report not found with ID: " + id));

        BreakdownStatus current = report.getStatus();
        BreakdownStatus next = request.getStatus();
        if (next == null) {
            throw new BusinessRuleException("Target breakdown status is required");
        }
        if (current != next) {
            boolean allowed = switch (current) {
                case OPEN -> next == BreakdownStatus.ACKNOWLEDGED || next == BreakdownStatus.IN_PROGRESS || next == BreakdownStatus.RESOLVED;
                case ACKNOWLEDGED -> next == BreakdownStatus.IN_PROGRESS || next == BreakdownStatus.RESOLVED;
                case IN_PROGRESS -> next == BreakdownStatus.RESOLVED;
                case RESOLVED -> false;
            };
            if (!allowed) {
                throw new BusinessRuleException("Invalid breakdown status transition from " + current + " to " + next);
            }
        }

        report.setStatus(next);
        if (request.getDispatcherNotes() != null) {
            report.setDispatcherNotes(request.getDispatcherNotes().trim());
        }
        report.setUpdatedAt(LocalDateTime.now());
        BreakdownReport saved = breakdownRepository.save(report);

        if (saved.getDriverId() != null) {
            Driver driver = driverService.getById(saved.getDriverId());
            if (driver.getUserId() != null && !driver.getUserId().isBlank()) {
                notificationService.addNotification(
                        NotificationType.BREAKDOWN_REPORT,
                        "Breakdown Alert Update",
                        "Your breakdown report " + saved.getId() + " is now " + saved.getStatus().name().replace('_', ' ')
                                + (saved.getDispatcherNotes() != null && !saved.getDispatcherNotes().isBlank() ? " — " + saved.getDispatcherNotes() : ""),
                        saved.getId(),
                        driver.getUserId()
                );
            }
        }

        auditLogService.recordCurrent("BREAKDOWN_STATUS_UPDATED", "BREAKDOWN", saved.getId(),
                "Breakdown " + saved.getId() + " updated to " + saved.getStatus());
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("BREAKDOWN_UPDATED", saved.getId());
        }
        return saved;
    }

    public TripLog createTripLog(String userEmail, CreateTripLogRequest request) {
        Driver driver = requireDriver(userEmail);
        String resolvedRouteId = trimToNull(request.getRouteId());
        String resolvedVehicleId = trimToNull(request.getVehicleId()) != null
                ? trimToNull(request.getVehicleId())
                : driver.getVehicleId();

        validateRouteAndVehicleOwnership(driver, resolvedRouteId, resolvedVehicleId);

        if (request.getStartOdometerKm() < 0 || request.getEndOdometerKm() < 0) {
            throw new BusinessRuleException("Odometer readings must be non-negative");
        }
        if (request.getEndOdometerKm() < request.getStartOdometerKm()) {
            throw new BusinessRuleException("Ending odometer reading cannot be less than starting odometer reading");
        }
        if (request.getFuelQuantityLiters() != null && request.getFuelQuantityLiters() < 0) {
            throw new BusinessRuleException("Fuel quantity cannot be negative");
        }
        if (request.getFuelExpense() != null && request.getFuelExpense() < 0) {
            throw new BusinessRuleException("Fuel expense cannot be negative");
        }

        double distance = Math.round((request.getEndOdometerKm() - request.getStartOdometerKm()) * 100.0) / 100.0;
        TripLog logEntry = TripLog.builder()
                .id("TRP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .driverId(driver.getId())
                .routeId(resolvedRouteId)
                .vehicleId(resolvedVehicleId)
                .startOdometerKm(request.getStartOdometerKm())
                .endOdometerKm(request.getEndOdometerKm())
                .distanceTravelledKm(distance)
                .fuelQuantityLiters(request.getFuelQuantityLiters() != null ? request.getFuelQuantityLiters() : 0.0)
                .fuelExpense(request.getFuelExpense() != null ? request.getFuelExpense() : 0.0)
                .remarks(request.getRemarks())
                .loggedAt(LocalDateTime.now())
                .build();

        TripLog saved = tripLogRepository.save(logEntry);
        auditLogService.recordCurrent("TRIP_LOG_CREATED", "TRIP_LOG", saved.getId(),
                "Logged " + saved.getDistanceTravelledKm() + " km for driver " + driver.getId());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<TripLog> getMyTripLogs(String userEmail) {
        Driver driver = requireDriver(userEmail);
        return tripLogRepository.findByDriverIdOrderByLoggedAtDesc(driver.getId());
    }

    @Transactional(readOnly = true)
    public List<TripLog> getAllTripLogs() {
        return tripLogRepository.findAll().stream()
                .sorted(Comparator.comparing(TripLog::getLoggedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Delivery> getMyDeliveries(String userEmail) {
        Driver driver = requireDriver(userEmail);
        List<Delivery> list = deliveryRepository.findByDriverId(driver.getId()).stream()
                .sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        if (shipmentRepository != null && !list.isEmpty()) {
            List<String> shipmentIds = list.stream()
                    .map(Delivery::getShipmentId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            if (!shipmentIds.isEmpty()) {
                Map<String, String> customerNames = shipmentRepository.findAllById(shipmentIds).stream()
                        .filter(s -> s.getCustomerName() != null)
                        .collect(Collectors.toMap(Shipment::getId, Shipment::getCustomerName, (a, b) -> a));
                list.forEach(d -> {
                    if (d.getShipmentId() != null) {
                        d.setCustomerName(customerNames.get(d.getShipmentId()));
                    }
                });
            }
        }
        return list;
    }

    public Delivery reportDeliveryException(String deliveryId, String reason, String notes, String userEmail) {
        Driver driver = requireDriver(userEmail);
        Delivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery not found with ID: " + deliveryId));
        if (delivery.getDriverId() == null || !driver.getId().equalsIgnoreCase(delivery.getDriverId())) {
            throw new AccessDeniedException("Drivers can only report exceptions on their own deliveries");
        }
        String cleanReason = reason != null && !reason.isBlank() ? reason.trim() : "Delivery exception reported by driver";
        String cleanNotes = notes != null && !notes.isBlank() ? notes.trim() : null;
        String combinedRemarks = cleanNotes != null ? cleanReason + " — " + cleanNotes : cleanReason;

        if (delivery.getStatus() == DeliveryStatus.DELIVERED
                || delivery.getStatus() == DeliveryStatus.FAILED
                || delivery.getStatus() == DeliveryStatus.RETURNED) {
            throw new BusinessRuleException("Cannot report exception on closed delivery (" + delivery.getStatus() + ")");
        }

        if (deliveryService != null && delivery.getStatus() == DeliveryStatus.OUT_FOR_DELIVERY) {
            return deliveryService.updateStatus(delivery.getId(), DeliveryStatus.FAILED, combinedRemarks, cleanReason);
        }

        // For SCHEDULED/IN_TRANSIT where shipment cannot directly become FAILED_DELIVERY, mark DELAYED & notify dispatch
        if (shipmentRepository != null && delivery.getShipmentId() != null) {
            shipmentRepository.findById(delivery.getShipmentId()).ifPresent(s -> {
                if (s.getStatus() == ShipmentStatus.IN_TRANSIT) {
                    ShipmentStatus prevStatus = s.getStatus();
                    s.setStatus(ShipmentStatus.DELAYED);
                    s.setUpdatedAt(LocalDateTime.now());
                    shipmentRepository.save(s);
                    if (shipmentHistoryRepository != null) {
                        shipmentHistoryRepository.save(ShipmentHistory.builder()
                                .id("SH-HIST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                                .shipmentId(s.getId())
                                .fromStatus(prevStatus)
                                .toStatus(ShipmentStatus.DELAYED)
                                .remarks(combinedRemarks)
                                .updatedBy(driver.getEmail() != null ? driver.getEmail() : driver.getName())
                                .timestamp(LocalDateTime.now())
                                .build());
                    }
                }
            });
        }
        delivery.setFailureReason(cleanReason);
        delivery.setRemarks(combinedRemarks);
        Delivery saved = deliveryRepository.save(delivery);

        notificationService.addNotification(
                NotificationType.DELIVERY_EXCEPTION,
                "Driver Reported Delivery Exception",
                "Driver " + driver.getName() + " reported an exception on delivery " + saved.getId()
                        + (saved.getShipmentId() != null ? " (Shipment " + saved.getShipmentId() + ")" : "")
                        + ": " + combinedRemarks,
                saved.getId(),
                null
        );
        auditLogService.recordCurrent("DELIVERY_EXCEPTION_REPORTED", "DELIVERY", saved.getId(),
                "Driver " + driver.getId() + " reported exception: " + combinedRemarks);
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("DELIVERY_EXCEPTION", saved.getId());
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getMyProfileActivity(String userEmail) {
        Driver driver = requireDriver(userEmail);
        if (auditLogRepository == null) {
            return List.of();
        }
        String emailLower = userEmail != null ? userEmail.trim().toLowerCase(Locale.ROOT) : "";
        String driverId = driver.getId();
        String userId = driver.getUserId();

        return auditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(log -> (log.getEntityId() != null && log.getEntityId().equalsIgnoreCase(driverId))
                        || (userId != null && userId.equalsIgnoreCase(log.getUserId()))
                        || (!emailLower.isEmpty() && emailLower.equalsIgnoreCase(log.getUserName())))
                .limit(25)
                .collect(Collectors.toList());
    }

    private void validateRouteAndVehicleOwnership(Driver driver, String routeId, String vehicleId) {
        if (routeId != null && routeRepository != null) {
            Route route = routeRepository.findById(routeId)
                    .orElseThrow(() -> new ResourceNotFoundException("Route not found with ID: " + routeId));
            if (route.getDriverId() == null || !driver.getId().equalsIgnoreCase(route.getDriverId())) {
                throw new AccessDeniedException("You are not assigned to route " + routeId);
            }
        }
        if (vehicleId != null && vehicleRepository != null) {
            Vehicle vehicle = vehicleRepository.findById(vehicleId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with ID: " + vehicleId));
            boolean ownsVehicle = driver.getId().equalsIgnoreCase(vehicle.getDriverId())
                    || vehicle.getId().equalsIgnoreCase(driver.getVehicleId())
                    || (routeRepository != null && routeRepository.findByDriverId(driver.getId()).stream()
                            .anyMatch(r -> (r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                                    && vehicle.getId().equalsIgnoreCase(r.getVehicleId())));
            if (!ownsVehicle) {
                throw new AccessDeniedException("Vehicle " + vehicleId + " is not assigned to your driver profile or active routes");
            }
        }
    }

    private String trimToNull(String val) {
        if (val == null) return null;
        String trimmed = val.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Driver requireDriver(String userEmail) {
        Driver driver = driverService.findByEmail(userEmail);
        if (driver == null) {
            throw new ResourceNotFoundException("Driver profile not found for this account");
        }
        return driver;
    }
}
