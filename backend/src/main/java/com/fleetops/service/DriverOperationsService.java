package com.fleetops.service;

import com.fleetops.dto.DriverOperationsDtos.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.BreakdownReportRepository;
import com.fleetops.repository.DeliveryRepository;
import com.fleetops.repository.TripLogRepository;
import com.fleetops.repository.VehicleInspectionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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

    public VehicleInspection submitInspection(String userEmail, CreateInspectionRequest request) {
        Driver driver = requireDriver(userEmail);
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
                .vehicleId(request.getVehicleId() != null ? request.getVehicleId() : driver.getVehicleId())
                .routeId(request.getRouteId())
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

        return saved;
    }

    @Transactional(readOnly = true)
    public List<VehicleInspection> getMyInspections(String userEmail) {
        Driver driver = requireDriver(userEmail);
        return inspectionRepository.findByDriverIdOrderByInspectedAtDesc(driver.getId());
    }

    public BreakdownReport reportBreakdown(String userEmail, CreateBreakdownRequest request) {
        Driver driver = requireDriver(userEmail);
        if (request.getPhotoData() != null && !request.getPhotoData().isBlank()) {
            if (request.getPhotoData().length() > MAX_PHOTO_BASE64_LENGTH) {
                throw new BusinessRuleException("Uploaded photo exceeds the 5 MB limit");
            }
            String lower = request.getPhotoData().toLowerCase(Locale.ROOT);
            if (!lower.startsWith("data:image/")) {
                throw new BusinessRuleException("Breakdown evidence must be an image file");
            }
        }

        LocalDateTime now = LocalDateTime.now();
        BreakdownReport report = BreakdownReport.builder()
                .id("BRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .driverId(driver.getId())
                .vehicleId(request.getVehicleId() != null ? request.getVehicleId() : driver.getVehicleId())
                .routeId(request.getRouteId())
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
        report.setStatus(request.getStatus());
        if (request.getDispatcherNotes() != null) {
            report.setDispatcherNotes(request.getDispatcherNotes().trim());
        }
        report.setUpdatedAt(LocalDateTime.now());
        BreakdownReport saved = breakdownRepository.save(report);

        if (saved.getDriverId() != null) {
            Driver driver = driverService.getById(saved.getDriverId());
            String recipient = driver.getUserId() != null && !driver.getUserId().isBlank() ? driver.getUserId() : driver.getEmail();
            notificationService.addNotification(
                    NotificationType.BREAKDOWN_REPORT,
                    "Breakdown Alert Update",
                    "Your breakdown report " + saved.getId() + " is now " + saved.getStatus().name().replace('_', ' ')
                            + (saved.getDispatcherNotes() != null && !saved.getDispatcherNotes().isBlank() ? " — " + saved.getDispatcherNotes() : ""),
                    saved.getId(),
                    recipient
            );
        }

        auditLogService.recordCurrent("BREAKDOWN_STATUS_UPDATED", "BREAKDOWN", saved.getId(),
                "Breakdown " + saved.getId() + " updated to " + saved.getStatus());
        return saved;
    }

    public TripLog createTripLog(String userEmail, CreateTripLogRequest request) {
        Driver driver = requireDriver(userEmail);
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
                .routeId(request.getRouteId())
                .vehicleId(request.getVehicleId() != null ? request.getVehicleId() : driver.getVehicleId())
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
    public List<Delivery> getMyDeliveries(String userEmail) {
        Driver driver = requireDriver(userEmail);
        return deliveryRepository.findByDriverId(driver.getId()).stream()
                .sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    private Driver requireDriver(String userEmail) {
        Driver driver = driverService.findByEmail(userEmail);
        if (driver == null) {
            throw new ResourceNotFoundException("Driver profile not found for this account");
        }
        return driver;
    }
}
