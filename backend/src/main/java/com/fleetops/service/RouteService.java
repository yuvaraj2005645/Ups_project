package com.fleetops.service;

import com.fleetops.dto.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class RouteService {

    private final RouteRepository repository;
    private final WarehouseRepository warehouseRepository;
    private final DriverRepository driverRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverService driverService;
    private final VehicleService vehicleService;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private ShipmentRepository shipmentRepository;

    @Autowired(required = false)
    private DeliveryRepository deliveryRepository;

    @Autowired(required = false)
    private UserRepository userRepository;

    @Autowired(required = false)
    private CustomerRepository customerRepository;

    @Autowired(required = false)
    private NotificationService notificationService;

    @Autowired(required = false)
    private VehicleInspectionRepository inspectionRepository;

    public List<Route> getAll(String driverId) {
        return getAll(driverId, null, null);
    }

    @Transactional(readOnly = true)
    public List<Route> getAll(String driverId, String search, RouteStatus status) {
        String query = search != null ? search.trim().toLowerCase() : "";
        List<Route> source = (driverId != null && !driverId.isBlank())
                ? repository.findByDriverId(driverId.trim())
                : repository.findAll();

        List<Route> filtered = source.stream()
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> query.isEmpty()
                        || (r.getName() != null && r.getName().toLowerCase().contains(query))
                        || (r.getId() != null && r.getId().toLowerCase().contains(query))
                        || (r.getOriginName() != null && r.getOriginName().toLowerCase().contains(query))
                        || (r.getOriginAddress() != null && r.getOriginAddress().toLowerCase().contains(query))
                        || (r.getDestinationAddress() != null && r.getDestinationAddress().toLowerCase().contains(query)))
                .sorted(Comparator.comparing(Route::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        Set<String> driverIds = filtered.stream().map(Route::getDriverId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> vehicleIds = filtered.stream().map(Route::getVehicleId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<String, String> driverNames = driverIds.isEmpty() ? Map.of() : driverRepository.findAllById(driverIds).stream()
                .collect(Collectors.toMap(Driver::getId, d -> d.getName() != null ? d.getName() : d.getId(), (a, b) -> a));
        Map<String, String> vehicleRegs = vehicleIds.isEmpty() ? Map.of() : vehicleRepository.findAllById(vehicleIds).stream()
                .collect(Collectors.toMap(Vehicle::getId, v -> v.getRegistrationNumber() != null ? v.getRegistrationNumber() : v.getId(), (a, b) -> a));

        filtered.forEach(r -> {
            if (r.getDriverId() != null) r.setDriverName(driverNames.get(r.getDriverId()));
            if (r.getVehicleId() != null) r.setVehicleRegistrationNumber(vehicleRegs.get(r.getVehicleId()));
        });
        return filtered;
    }

    public Route getById(String id) {
        Route r = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with ID: " + id));
        if (r.getDriverId() != null) {
            driverRepository.findById(r.getDriverId()).ifPresent(d -> r.setDriverName(d.getName()));
        }
        if (r.getVehicleId() != null) {
            vehicleRepository.findById(r.getVehicleId()).ifPresent(v -> r.setVehicleRegistrationNumber(v.getRegistrationNumber()));
        }
        return r;
    }

    public Route create(CreateRouteRequest request) {
        String routeId = "RT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // Resolve origin metadata (warehouse, originName, or originAddress)
        String resolvedOriginName = trimToNull(request.getOriginName());
        String resolvedOriginAddress = trimToNull(request.getOriginAddress());
        double resolvedOriginLat = request.getOriginLat() != null ? request.getOriginLat() : 0.0;
        double resolvedOriginLng = request.getOriginLng() != null ? request.getOriginLng() : 0.0;

        if (request.getWarehouseId() != null && !request.getWarehouseId().isBlank()) {
            Warehouse wh = warehouseRepository.findById(request.getWarehouseId())
                    .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found with ID: " + request.getWarehouseId()));
            if (resolvedOriginName == null) resolvedOriginName = wh.getName();
            if (resolvedOriginAddress == null) resolvedOriginAddress = wh.getAddress();
            if (resolvedOriginLat == 0) resolvedOriginLat = wh.getLat();
            if (resolvedOriginLng == 0) resolvedOriginLng = wh.getLng();
        }
        if (resolvedOriginName == null) {
            resolvedOriginName = resolvedOriginAddress != null ? resolvedOriginAddress : "Origin Hub";
        }
        if (resolvedOriginAddress == null) {
            resolvedOriginAddress = resolvedOriginName;
        }

        // Normalize stops from request.stops or request.waypoints
        List<StopRequest> rawStops = (request.getStops() != null && !request.getStops().isEmpty())
                ? request.getStops()
                : (request.getWaypoints() != null ? request.getWaypoints() : Collections.emptyList());

        List<RouteStop> stops = buildRouteStops(rawStops);

        // Append destination as final stop if destinationAddress was explicitly provided and not already present
        String resolvedDestAddress = trimToNull(request.getDestinationAddress());
        double resolvedDestLat = request.getDestinationLat() != null ? request.getDestinationLat() : 0.0;
        double resolvedDestLng = request.getDestinationLng() != null ? request.getDestinationLng() : 0.0;
        if (resolvedDestAddress != null) {
            boolean alreadyEndsAtDest = !stops.isEmpty() && resolvedDestAddress.equalsIgnoreCase(
                    stops.get(stops.size() - 1).getAddress());
            if (!alreadyEndsAtDest) {
                int nextSeq = stops.stream().mapToInt(RouteStop::getSequence).max().orElse(0) + 1;
                stops.add(RouteStop.builder()
                        .sequence(nextSeq)
                        .address(resolvedDestAddress)
                        .city(extractCity(resolvedDestAddress))
                        .lat(resolvedDestLat)
                        .lng(resolvedDestLng)
                        .status(StopStatus.PENDING)
                        .notes("Final Destination")
                        .build());
            }
        } else if (!stops.isEmpty()) {
            RouteStop last = stops.get(stops.size() - 1);
            resolvedDestAddress = last.getAddress();
            resolvedDestLat = last.getLat();
            resolvedDestLng = last.getLng();
        }

        // Collect all associated shipment IDs (explicit list + stop shipment references)
        List<String> shipmentIds = mergeShipmentIds(request.getShipmentIds(), stops);

        String driverId = trimToNull(request.getDriverId());
        String vehicleId = trimToNull(request.getVehicleId());
        LocalDate scheduledDate = request.getScheduledDate() != null ? request.getScheduledDate() : LocalDate.now();

        Driver driver = validateDriverAssignment(driverId, scheduledDate, null);
        Vehicle vehicle = validateVehicleAssignment(vehicleId, shipmentIds, null);

        double computedDist = calculateRouteDistance(
                resolvedOriginLat, resolvedOriginLng, stops);
        double finalDist = (request.getTotalDistanceKm() != null && request.getTotalDistanceKm() > 0)
                ? request.getTotalDistanceKm()
                : Math.round(computedDist * 100.0) / 100.0;
        double originalDist = (request.getOriginalDistanceKm() != null && request.getOriginalDistanceKm() > 0)
                ? request.getOriginalDistanceKm()
                : finalDist;
        int finalDuration = (request.getEstimatedDurationMin() != null && request.getEstimatedDurationMin() > 0)
                ? request.getEstimatedDurationMin()
                : (int) Math.round((finalDist / 45.0) * 60.0);

        RouteStatus initialStatus = request.getStatus() != null ? request.getStatus() : RouteStatus.PLANNED;
        LocalDateTime now = LocalDateTime.now();

        Route route = Route.builder()
                .id(routeId)
                .name(request.getName().trim())
                .warehouseId(trimToNull(request.getWarehouseId()))
                .originName(resolvedOriginName)
                .originAddress(resolvedOriginAddress)
                .originLat(resolvedOriginLat)
                .originLng(resolvedOriginLng)
                .destinationAddress(resolvedDestAddress)
                .destinationLat(resolvedDestLat)
                .destinationLng(resolvedDestLng)
                .stops(stops)
                .totalDistanceKm(finalDist)
                .originalDistanceKm(originalDist)
                .estimatedDurationMin(finalDuration)
                .status(initialStatus)
                .driverId(driverId)
                .vehicleId(vehicleId)
                .shipmentIds(shipmentIds)
                .scheduledDate(scheduledDate)
                .createdAt(now)
                .updatedAt(now)
                .optimized(Boolean.TRUE.equals(request.getOptimized()))
                .build();

        Route saved = repository.save(route);

        syncAssignmentsOnSave(saved, null, null, Collections.emptyList(), driver, vehicle, true);

        auditLogService.recordCurrent("ROUTE_CREATED", "ROUTE", saved.getId(),
                "Route " + saved.getName() + " created with " + stops.size() + " stops (" + saved.getTotalDistanceKm() + " km)"
                        + (driver != null ? ", assigned to driver " + driver.getName() : ""));
        return saved;
    }

    public Route update(String id, UpdateRouteRequest request) {
        Route route = getById(id);

        String oldDriverId = route.getDriverId();
        String oldVehicleId = route.getVehicleId();
        List<String> oldShipmentIds = route.getShipmentIds() != null ? new ArrayList<>(route.getShipmentIds()) : new ArrayList<>();
        RouteStatus oldStatus = route.getStatus();

        if (request.getName() != null) route.setName(request.getName().trim());
        if (request.getWarehouseId() != null) route.setWarehouseId(trimToNull(request.getWarehouseId()));
        if (request.getOriginName() != null) route.setOriginName(request.getOriginName().trim());
        if (request.getOriginAddress() != null) route.setOriginAddress(request.getOriginAddress().trim());
        if (request.getOriginLat() != null) route.setOriginLat(request.getOriginLat());
        if (request.getOriginLng() != null) route.setOriginLng(request.getOriginLng());
        if (request.getDestinationAddress() != null) route.setDestinationAddress(request.getDestinationAddress().trim());
        if (request.getDestinationLat() != null) route.setDestinationLat(request.getDestinationLat());
        if (request.getDestinationLng() != null) route.setDestinationLng(request.getDestinationLng());
        if (request.getScheduledDate() != null) route.setScheduledDate(request.getScheduledDate());

        List<StopRequest> rawStops = (request.getStops() != null)
                ? request.getStops()
                : request.getWaypoints();

        if (rawStops != null) {
            List<RouteStop> newStops = buildRouteStops(rawStops);
            route.getStops().clear();
            route.getStops().addAll(newStops);
            double dist = calculateRouteDistance(route.getOriginLat(), route.getOriginLng(), newStops);
            route.setTotalDistanceKm(request.getTotalDistanceKm() != null && request.getTotalDistanceKm() > 0
                    ? request.getTotalDistanceKm() : Math.round(dist * 100.0) / 100.0);
            route.setEstimatedDurationMin(request.getEstimatedDurationMin() != null && request.getEstimatedDurationMin() > 0
                    ? request.getEstimatedDurationMin() : (int) Math.round((dist / 45.0) * 60.0));
        } else {
            if (request.getTotalDistanceKm() != null && request.getTotalDistanceKm() > 0) {
                route.setTotalDistanceKm(request.getTotalDistanceKm());
            }
            if (request.getEstimatedDurationMin() != null && request.getEstimatedDurationMin() > 0) {
                route.setEstimatedDurationMin(request.getEstimatedDurationMin());
            }
        }

        if (request.getShipmentIds() != null) {
            route.setShipmentIds(mergeShipmentIds(request.getShipmentIds(), route.getStops()));
        }

        String nextDriverId = request.getDriverId() != null ? trimToNull(request.getDriverId()) : oldDriverId;
        String nextVehicleId = request.getVehicleId() != null ? trimToNull(request.getVehicleId()) : oldVehicleId;
        RouteStatus nextStatus = request.getStatus() != null ? request.getStatus() : oldStatus;

        Driver nextDriver = validateDriverAssignment(nextDriverId, route.getScheduledDate(), route.getId());
        Vehicle nextVehicle = validateVehicleAssignment(nextVehicleId, route.getShipmentIds(), route.getId());

        route.setDriverId(nextDriverId);
        route.setVehicleId(nextVehicleId);
        route.setStatus(nextStatus);
        route.setUpdatedAt(LocalDateTime.now());

        Route saved = repository.save(route);

        if (nextStatus == RouteStatus.CANCELLED || nextStatus == RouteStatus.COMPLETED) {
            releaseResourcesAfterRouteTermination(saved, oldDriverId, oldVehicleId);
        } else {
            syncAssignmentsOnSave(saved, oldDriverId, oldVehicleId, oldShipmentIds, nextDriver, nextVehicle, false);
        }

        auditLogService.recordCurrent("ROUTE_UPDATED", "ROUTE", saved.getId(),
                "Route " + saved.getName() + " updated (Status: " + saved.getStatus() + ")");
        return saved;
    }

    public Route assign(AssignRouteRequest request) {
        if (request == null || request.getRouteId() == null || request.getRouteId().isBlank()) {
            throw new com.fleetops.exception.ValidationException("Route ID is required");
        }
        Route route = getById(request.getRouteId());
        if (route.getStatus() == RouteStatus.CANCELLED || route.getStatus() == RouteStatus.COMPLETED) {
            throw new BusinessRuleException("Cannot assign resources to a " + route.getStatus() + " route.");
        }

        String oldDriverId = route.getDriverId();
        String oldVehicleId = route.getVehicleId();
        List<String> oldShipmentIds = route.getShipmentIds() != null ? new ArrayList<>(route.getShipmentIds()) : new ArrayList<>();

        List<String> nextShipmentIds = (request.getShipmentIds() != null && !request.getShipmentIds().isEmpty())
                ? mergeShipmentIds(request.getShipmentIds(), route.getStops())
                : oldShipmentIds;

        Driver driver = validateDriverAssignment(request.getDriverId(), route.getScheduledDate(), route.getId());
        Vehicle vehicle = validateVehicleAssignment(request.getVehicleId(), nextShipmentIds, route.getId());

        route.setDriverId(driver != null ? driver.getId() : request.getDriverId());
        route.setVehicleId(vehicle != null ? vehicle.getId() : request.getVehicleId());
        route.setShipmentIds(nextShipmentIds);
        if (route.getStatus() == RouteStatus.PLANNED) {
            route.setStatus(RouteStatus.ACTIVE);
        }
        route.setUpdatedAt(LocalDateTime.now());

        Route saved = repository.save(route);
        syncAssignmentsOnSave(saved, oldDriverId, oldVehicleId, oldShipmentIds, driver, vehicle, false);

        auditLogService.recordCurrent("ROUTE_DISPATCHED", "ROUTE", route.getId(),
                "Assigned route " + route.getName() + " to driver "
                        + (driver != null ? driver.getName() : request.getDriverId())
                        + " with vehicle "
                        + (vehicle != null ? vehicle.getRegistrationNumber() : request.getVehicleId()));
        return saved;
    }

    public Route updateStatus(String id, RouteStatus newStatus, String actingDriverEmail) {
        if (newStatus == null) {
            throw new BusinessRuleException("Route status is required.");
        }
        Route route = getById(id);

        if (actingDriverEmail != null && !actingDriverEmail.isBlank()) {
            Driver ownDriver = driverService.findByEmail(actingDriverEmail);
            if (ownDriver == null || route.getDriverId() == null || !ownDriver.getId().equalsIgnoreCase(route.getDriverId())) {
                throw new AccessDeniedException("You are not authorized to update this route.");
            }
            if (newStatus != RouteStatus.ACTIVE && newStatus != RouteStatus.COMPLETED) {
                throw new BusinessRuleException("Drivers can only start (ACTIVE) or complete (COMPLETED) an assigned route.");
            }
        }

        RouteStatus current = route.getStatus();
        if (current == newStatus) {
            return route;
        }
        if (current == RouteStatus.COMPLETED || current == RouteStatus.CANCELLED) {
            throw new BusinessRuleException("Cannot change status of a " + current + " route.");
        }
        if (current == RouteStatus.PLANNED && newStatus == RouteStatus.COMPLETED) {
            throw new BusinessRuleException("Route must be started (ACTIVE) before marking COMPLETED.");
        }

        if (newStatus == RouteStatus.ACTIVE && inspectionRepository != null) {
            inspectionRepository.findByRouteIdOrderByInspectedAtDesc(route.getId()).stream()
                    .findFirst()
                    .ifPresent(latest -> {
                        if (latest.getOverallStatus() == InspectionItemStatus.FAILED) {
                            throw new BusinessRuleException("Pre-trip vehicle inspection failed for this route. Resolve issues or report a breakdown before starting.");
                        }
                    });
        }

        String oldDriverId = route.getDriverId();
        String oldVehicleId = route.getVehicleId();
        route.setStatus(newStatus);
        if (newStatus == RouteStatus.ACTIVE && route.getStartedAt() == null) {
            route.setStartedAt(LocalDateTime.now());
        } else if (newStatus == RouteStatus.COMPLETED && route.getCompletedAt() == null) {
            route.setCompletedAt(LocalDateTime.now());
        }
        route.setUpdatedAt(LocalDateTime.now());
        Route saved = repository.save(route);

        if (newStatus == RouteStatus.ACTIVE) {
            syncRouteActiveState(saved);
        } else if (newStatus == RouteStatus.COMPLETED || newStatus == RouteStatus.CANCELLED) {
            releaseResourcesAfterRouteTermination(saved, oldDriverId, oldVehicleId);
        }

        auditLogService.recordCurrent("ROUTE_STATUS_UPDATED", "ROUTE", saved.getId(),
                "Route " + saved.getName() + " transitioned from " + current + " to " + newStatus);
        return saved;
    }

    public Route updateStopStatus(String routeId, int sequence, StopStatus newStatus, String actingDriverEmail) {
        if (newStatus == null) {
            throw new BusinessRuleException("Stop status is required.");
        }
        Route route = getById(routeId);

        if (actingDriverEmail != null && !actingDriverEmail.isBlank()) {
            Driver ownDriver = driverService.findByEmail(actingDriverEmail);
            if (ownDriver == null || route.getDriverId() == null || !ownDriver.getId().equalsIgnoreCase(route.getDriverId())) {
                throw new AccessDeniedException("You are not authorized to update stops on this route.");
            }
        }

        RouteStop targetStop = route.getStops().stream()
                .filter(s -> s.getSequence() == sequence)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Stop #" + sequence + " not found on route " + routeId));

        targetStop.setStatus(newStatus);
        route.setUpdatedAt(LocalDateTime.now());
        Route saved = repository.save(route);

        auditLogService.recordCurrent("ROUTE_STOP_UPDATED", "ROUTE", routeId,
                "Stop #" + sequence + " marked " + newStatus + " on route " + saved.getName());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<DriverRouteDTO> getDriverRoutes(String userEmail) {
        Driver driver = driverService.findByEmail(userEmail);
        if (driver == null) {
            throw new ResourceNotFoundException("Driver profile not found for this account");
        }
        return repository.findByDriverId(driver.getId()).stream()
                .filter(r -> r.getStatus() != RouteStatus.CANCELLED)
                .sorted(Comparator
                        .comparingInt((Route r) -> routeSortRank(r.getStatus()))
                        .thenComparing(Route::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(r -> toDriverRouteDTO(r, driver))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public DriverRouteDTO getDriverRouteById(String userEmail, String routeId) {
        Driver driver = driverService.findByEmail(userEmail);
        if (driver == null) {
            throw new ResourceNotFoundException("Driver profile not found for this account");
        }
        Route route = getById(routeId);
        if (route.getDriverId() == null || !driver.getId().equalsIgnoreCase(route.getDriverId())) {
            throw new AccessDeniedException("You are not authorized to access route " + routeId);
        }
        return toDriverRouteDTO(route, driver);
    }

    @Transactional(readOnly = true)
    public DriverDashboardResponse getDriverDashboard(String userEmail) {
        Driver driver = driverService.findByEmail(userEmail);
        if (driver == null) {
            throw new ResourceNotFoundException("Driver profile not found for this account");
        }

        List<DriverRouteDTO> assignedRoutes = getDriverRoutes(userEmail);
        DriverRouteDTO activeRoute = assignedRoutes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE)
                .findFirst()
                .orElse(assignedRoutes.stream()
                        .filter(r -> r.getStatus() == RouteStatus.PLANNED)
                        .findFirst()
                        .orElse(assignedRoutes.isEmpty() ? null : assignedRoutes.get(0)));

        Vehicle vehicle = null;
        if (activeRoute != null && activeRoute.getVehicleId() != null) {
            vehicle = vehicleRepository.findById(activeRoute.getVehicleId()).orElse(null);
        } else if (driver.getVehicleId() != null) {
            vehicle = vehicleRepository.findById(driver.getVehicleId()).orElse(null);
        }

        List<Delivery> deliveries = deliveryRepository != null
                ? deliveryRepository.findByDriverId(driver.getId())
                : Collections.emptyList();
        List<Shipment> shipments = shipmentRepository != null
                ? shipmentRepository.findByDriverId(driver.getId())
                : Collections.emptyList();

        long activeRoutesCount = assignedRoutes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                .count();
        long completedDeliveriesCount = deliveries.stream().filter(d -> d.getStatus() == DeliveryStatus.DELIVERED).count();
        long failedDeliveriesCount = deliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED)
                .count();
        long pendingDeliveriesCount = deliveries.stream()
                .filter(d -> d.getStatus() != DeliveryStatus.DELIVERED
                        && d.getStatus() != DeliveryStatus.FAILED
                        && d.getStatus() != DeliveryStatus.RETURNED)
                .count();

        RouteStop nextStop = activeRoute != null && activeRoute.getStops() != null
                ? activeRoute.getStops().stream()
                    .filter(s -> s.getStatus() == StopStatus.ARRIVED || s.getStatus() == StopStatus.PENDING)
                    .findFirst()
                    .orElse(null)
                : null;

        String todaysPriority = shipments.stream()
                .map(Shipment::getPriority)
                .filter(Objects::nonNull)
                .max(Comparator.comparingInt(Enum::ordinal))
                .map(Enum::name)
                .orElse(activeRoute != null && activeRoute.getStatus() == RouteStatus.ACTIVE ? "HIGH" : "STANDARD");

        LocalDate upcomingDeadline = deliveries.stream()
                .filter(d -> d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.FAILED && d.getStatus() != DeliveryStatus.RETURNED)
                .map(Delivery::getScheduledDate)
                .filter(Objects::nonNull)
                .min(LocalDate::compareTo)
                .orElse(activeRoute != null ? activeRoute.getScheduledDate() : null);

        List<Notification> recentUpdates = notificationService != null
                ? notificationService.getAll(userEmail).stream().limit(5).collect(Collectors.toList())
                : Collections.emptyList();

        return DriverDashboardResponse.builder()
                .driver(DriverRouteDTO.DriverSummary.builder()
                        .id(driver.getId())
                        .name(driver.getName())
                        .phone(driver.getPhone())
                        .status(driver.getStatus())
                        .build())
                .verificationStatus(driver.getVerificationStatus())
                .vehicle(vehicle != null ? toVehicleSummary(vehicle) : null)
                .activeRoute(activeRoute)
                .assignedRoutes(assignedRoutes)
                .deliveries(deliveries)
                .recentUpdates(recentUpdates)
                .assignedRoutesCount(activeRoutesCount)
                .assignedShipmentsCount(shipments.size())
                .pendingDeliveriesCount(pendingDeliveriesCount)
                .completedDeliveriesCount(completedDeliveriesCount)
                .failedDeliveriesCount(failedDeliveriesCount)
                .nextStop(nextStop)
                .todaysPriority(todaysPriority)
                .upcomingDeadline(upcomingDeadline)
                .build();
    }

    public void delete(String id) {
        Route route = getById(id);
        releaseResourcesAfterRouteTermination(route, route.getDriverId(), route.getVehicleId());
        auditLogService.recordCurrent("ROUTE_DELETED", "ROUTE", id, "Route deleted by administrator");
        repository.deleteById(id);
    }

    public RouteOptimizationResponse optimize(OptimizeRouteRequest request) {
        if (request.getStops() == null || request.getStops().isEmpty()) {
            throw new BusinessRuleException("Cannot optimize route with no stops");
        }

        RouteStop origin;
        if (request.getWarehouseId() != null && !request.getWarehouseId().isBlank()) {
            Warehouse wh = warehouseRepository.findById(request.getWarehouseId()).orElse(null);
            if (wh != null) {
                origin = RouteStop.builder()
                        .sequence(0)
                        .address(wh.getAddress())
                        .city(wh.getCity())
                        .lat(wh.getLat())
                        .lng(wh.getLng())
                        .notes("Origin Warehouse: " + wh.getName())
                        .build();
            } else {
                StopRequest first = request.getStops().get(0);
                origin = RouteStop.builder()
                        .sequence(0)
                        .address(first.getAddress())
                        .city(first.getCity())
                        .lat(first.getLat())
                        .lng(first.getLng())
                        .build();
            }
        } else {
            StopRequest first = request.getStops().get(0);
            origin = RouteStop.builder()
                    .sequence(0)
                    .address(first.getAddress())
                    .city(first.getCity())
                    .lat(first.getLat())
                    .lng(first.getLng())
                    .build();
        }

        List<RouteStop> inputStops = new ArrayList<>();
        int seq = 1;
        for (StopRequest sr : request.getStops()) {
            inputStops.add(RouteStop.builder()
                    .sequence(seq++)
                    .address(sr.getAddress())
                    .city(sr.getCity())
                    .lat(sr.getLat())
                    .lng(sr.getLng())
                    .shipmentId(sr.getShipmentId())
                    .estimatedArrival(sr.getEstimatedArrival())
                    .status(sr.getStatus() != null ? sr.getStatus() : StopStatus.PENDING)
                    .notes(sr.getNotes())
                    .build());
        }

        double originalDistance = calculateDistanceFromOrigin(origin, inputStops);
        List<RouteStop> optimizedStops = optimizeStops(origin, inputStops);
        double optimizedDistance = calculateDistanceFromOrigin(origin, optimizedStops);

        double distanceSaved = Math.max(0, originalDistance - optimizedDistance);
        int timeSavedMin = (int) Math.round((distanceSaved / 40.0) * 60.0);
        double improvement = (originalDistance > 0) ? ((distanceSaved / originalDistance) * 100.0) : 0;

        return RouteOptimizationResponse.builder()
                .optimizedStops(optimizedStops)
                .originalDistanceKm(Math.round(originalDistance * 100.0) / 100.0)
                .optimizedDistanceKm(Math.round(optimizedDistance * 100.0) / 100.0)
                .distanceSavedKm(Math.round(distanceSaved * 100.0) / 100.0)
                .timeSavedMin(timeSavedMin)
                .improvement(Math.round(improvement * 100.0) / 100.0)
                .build();
    }

    // ==================== Private Helpers ====================

    private Driver validateDriverAssignment(String driverId, LocalDate scheduledDate, String currentRouteId) {
        if (driverId == null || driverId.isBlank()) return null;

        Driver driver = driverService.getById(driverId);
        if (driver == null) return null; // Unit-test mock guard; real DriverService throws ResourceNotFoundException

        if (driver.getVerificationStatus() != null
                && driver.getVerificationStatus() != DriverVerificationStatus.VERIFIED) {
            throw new BusinessRuleException("Driver " + driver.getName() + " is not verified for assignments (status: " + driver.getVerificationStatus() + ").");
        }

        if (driver.getLicenseExpiry() != null && !driver.getLicenseExpiry().isAfter(LocalDate.now())) {
            throw new BusinessRuleException("Driver " + driver.getName() + " has an expired driving license (" + driver.getLicenseExpiry() + ") and cannot be assigned.");
        }

        if (driver.getStatus() == DriverStatus.ON_LEAVE || driver.getStatus() == DriverStatus.INACTIVE) {
            throw new BusinessRuleException("Driver " + driver.getName() + " is not available for assignment (status: " + driver.getStatus() + ").");
        }

        if (userRepository != null && driver.getUserId() != null) {
            User linkedUser = userRepository.findById(driver.getUserId()).orElse(null);
            if (linkedUser != null && !linkedUser.isActive()) {
                throw new BusinessRuleException("Driver account for " + driver.getName() + " is deactivated and cannot be assigned.");
            }
        }

        boolean hasConflictingRoute = repository.findByDriverId(driver.getId()).stream()
                .filter(r -> currentRouteId == null || !currentRouteId.equalsIgnoreCase(r.getId()))
                .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE
                        || (r.getStatus() == RouteStatus.PLANNED && scheduledDate != null && scheduledDate.equals(r.getScheduledDate())));
        if (hasConflictingRoute) {
            throw new BusinessRuleException("Driver " + driver.getName() + " already has a conflicting active or same-day scheduled route.");
        }

        return driver;
    }

    private Vehicle validateVehicleAssignment(String vehicleId, List<String> shipmentIds, String currentRouteId) {
        if (vehicleId == null || vehicleId.isBlank()) return null;

        Vehicle vehicle = vehicleService.getById(vehicleId);
        if (vehicle == null) return null; // Unit-test mock guard

        if (vehicle.getStatus() == VehicleStatus.UNDER_MAINTENANCE || vehicle.getStatus() == VehicleStatus.INACTIVE) {
            throw new BusinessRuleException("Vehicle " + vehicle.getRegistrationNumber() + " is not available for assignment (status: " + vehicle.getStatus() + ").");
        }

        boolean vehicleBusyOnAnotherRoute = repository.findByVehicleId(vehicle.getId()).stream()
                .filter(r -> currentRouteId == null || !currentRouteId.equalsIgnoreCase(r.getId()))
                .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE);
        if (vehicleBusyOnAnotherRoute) {
            throw new BusinessRuleException("Vehicle " + vehicle.getRegistrationNumber() + " is currently assigned to another active route.");
        }

        // Validate payload weight and volume capacity for shipments not already loaded on this vehicle
        if (shipmentRepository != null && shipmentIds != null && !shipmentIds.isEmpty()) {
            double addedWeight = 0;
            double addedVolume = 0;
            for (String sid : shipmentIds) {
                Shipment s = shipmentRepository.findById(sid).orElse(null);
                if (s != null && !vehicle.getId().equalsIgnoreCase(s.getVehicleId())) {
                    addedWeight += s.getWeightKg();
                    addedVolume += s.getVolumeM3();
                }
            }
            if ((vehicle.getCurrentWeightKg() + addedWeight) > vehicle.getMaxWeightKg()) {
                throw new BusinessRuleException("Vehicle weight capacity exceeded for " + vehicle.getRegistrationNumber()
                        + " (" + Math.round(vehicle.getCurrentWeightKg() + addedWeight) + " kg > " + Math.round(vehicle.getMaxWeightKg()) + " kg).");
            }
            if ((vehicle.getCurrentVolumeM3() + addedVolume) > vehicle.getMaxVolumeM3()) {
                throw new BusinessRuleException("Vehicle volume capacity exceeded for " + vehicle.getRegistrationNumber()
                        + " (" + (vehicle.getCurrentVolumeM3() + addedVolume) + " m3 > " + vehicle.getMaxVolumeM3() + " m3).");
            }
        }

        return vehicle;
    }

    private void syncAssignmentsOnSave(
            Route route,
            String oldDriverId,
            String oldVehicleId,
            List<String> oldShipmentIds,
            Driver nextDriver,
            Vehicle nextVehicle,
            boolean isNewRoute
    ) {
        List<String> nextShipmentIds = route.getShipmentIds() != null ? route.getShipmentIds() : Collections.emptyList();
        boolean driverChanged = !Objects.equals(oldDriverId, route.getDriverId());
        boolean vehicleChanged = !Objects.equals(oldVehicleId, route.getVehicleId());

        // 1. Release shipments removed from route
        if (shipmentRepository != null) {
            for (String oldSid : oldShipmentIds) {
                if (!nextShipmentIds.contains(oldSid)) {
                    Shipment removed = shipmentRepository.findById(oldSid).orElse(null);
                    if (removed != null && route.getId().equalsIgnoreCase(removed.getRouteId())) {
                        if (removed.getVehicleId() != null) {
                            vehicleService.releaseShipment(removed.getVehicleId(), removed.getWeightKg(), removed.getVolumeM3());
                        }
                        if (removed.getDriverId() != null) {
                            driverService.release(removed.getDriverId(), removed.getId());
                        }
                        removed.setRouteId(null);
                        removed.setDriverId(null);
                        removed.setVehicleId(null);
                        if (removed.getStatus() == ShipmentStatus.ASSIGNED) {
                            removed.setStatus(ShipmentStatus.PENDING);
                        }
                        removed.setUpdatedAt(LocalDateTime.now());
                        shipmentRepository.save(removed);
                    }
                }
            }
        }

        // 2. Release previous driver if reassigned to someone else
        if (driverChanged && oldDriverId != null && !oldDriverId.isBlank()) {
            Driver oldDriver = driverRepository.findById(oldDriverId).orElse(null);
            if (oldDriver != null) {
                for (String sid : oldShipmentIds) {
                    driverService.release(oldDriverId, sid);
                }
                boolean hasOtherActiveRoutes = repository.findByDriverId(oldDriverId).stream()
                        .filter(r -> !route.getId().equalsIgnoreCase(r.getId()))
                        .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED);
                if (!hasOtherActiveRoutes
                        && oldDriver.getStatus() != DriverStatus.ON_LEAVE
                        && oldDriver.getStatus() != DriverStatus.INACTIVE) {
                    oldDriver.setStatus(DriverStatus.AVAILABLE);
                    if (Objects.equals(oldDriver.getVehicleId(), oldVehicleId)) {
                        oldDriver.setVehicleId(null);
                    }
                    driverRepository.save(oldDriver);
                }
                notifyDriver(oldDriver, NotificationType.ROUTE_UPDATED,
                        "Route Reassigned",
                        "You have been unassigned from route " + route.getName() + " (" + route.getId() + ").",
                        route.getId());
            }
        }

        // 3. Release previous vehicle if vehicle changed
        if (vehicleChanged && oldVehicleId != null && !oldVehicleId.isBlank()) {
            Vehicle oldVehicle = vehicleRepository.findById(oldVehicleId).orElse(null);
            if (oldVehicle != null) {
                if (shipmentRepository != null) {
                    for (String sid : nextShipmentIds) {
                        Shipment s = shipmentRepository.findById(sid).orElse(null);
                        if (s != null && oldVehicleId.equalsIgnoreCase(s.getVehicleId())) {
                            vehicleService.releaseShipment(oldVehicleId, s.getWeightKg(), s.getVolumeM3());
                        }
                    }
                }
                oldVehicle = vehicleRepository.findById(oldVehicleId).orElse(oldVehicle);
                boolean busyElsewhere = repository.findByVehicleId(oldVehicleId).stream()
                        .filter(r -> !route.getId().equalsIgnoreCase(r.getId()))
                        .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED);
                if (!busyElsewhere
                        && oldVehicle.getStatus() != VehicleStatus.UNDER_MAINTENANCE
                        && oldVehicle.getStatus() != VehicleStatus.INACTIVE) {
                    oldVehicle.setStatus(VehicleStatus.AVAILABLE);
                    oldVehicle.setDriverId(null);
                    vehicleRepository.save(oldVehicle);
                }
            }
        }

        // 4. Sync shipments & deliveries to current route/driver/vehicle
        if (shipmentRepository != null) {
            for (String shId : nextShipmentIds) {
                Shipment s = shipmentRepository.findById(shId).orElse(null);
                if (s == null) continue;

                if (route.getDriverId() != null) {
                    driverService.assign(route.getDriverId(), s.getId());
                    s.setDriverId(route.getDriverId());
                }
                if (route.getVehicleId() != null && !route.getVehicleId().equalsIgnoreCase(s.getVehicleId())) {
                    vehicleService.confirmAllocation(route.getVehicleId(), s.getId());
                    s.setVehicleId(route.getVehicleId());
                }
                s.setRouteId(route.getId());
                if (s.getStatus() == ShipmentStatus.PENDING || s.getStatus() == ShipmentStatus.SCHEDULED) {
                    s.setStatus(ShipmentStatus.ASSIGNED);
                }
                s.setUpdatedAt(LocalDateTime.now());
                shipmentRepository.save(s);

                syncDeliveryRecordForRouteShipment(s, route);
            }
        }

        // 5. Update assigned driver & vehicle state
        if (nextDriver != null) {
            Driver freshDriver = driverRepository.findById(nextDriver.getId()).orElse(nextDriver);
            if (route.getStatus() == RouteStatus.ACTIVE) {
                freshDriver.setStatus(DriverStatus.ON_DELIVERY);
            } else if (freshDriver.getStatus() == DriverStatus.AVAILABLE) {
                freshDriver.setStatus(DriverStatus.ASSIGNED);
            }
            if (route.getVehicleId() != null) {
                freshDriver.setVehicleId(route.getVehicleId());
            }
            driverRepository.save(freshDriver);

            if (isNewRoute || driverChanged) {
                notifyDriver(freshDriver, NotificationType.ROUTE_ASSIGNED,
                        "New Route Assigned",
                        "You have been assigned to route " + route.getName() + " (" + route.getId() + ").",
                        route.getId());
            } else if (vehicleChanged) {
                notifyDriver(freshDriver, NotificationType.VEHICLE_ASSIGNED,
                        "Route Vehicle Updated",
                        "Vehicle for route " + route.getName() + " has been updated.",
                        route.getId());
            } else {
                notifyDriver(freshDriver, NotificationType.ROUTE_UPDATED,
                        "Route Details Updated",
                        "Route " + route.getName() + " details or stops were updated by dispatch.",
                        route.getId());
            }
        }

        if (nextVehicle != null) {
            Vehicle freshVehicle = vehicleRepository.findById(nextVehicle.getId()).orElse(nextVehicle);
            freshVehicle.setStatus(route.getStatus() == RouteStatus.ACTIVE ? VehicleStatus.IN_TRANSIT : VehicleStatus.ASSIGNED);
            if (route.getDriverId() != null) {
                freshVehicle.setDriverId(route.getDriverId());
            }
            vehicleRepository.save(freshVehicle);
        }
    }

    private void syncRouteActiveState(Route route) {
        if (route.getDriverId() != null) {
            driverRepository.findById(route.getDriverId()).ifPresent(d -> {
                d.setStatus(DriverStatus.ON_DELIVERY);
                if (route.getVehicleId() != null) d.setVehicleId(route.getVehicleId());
                driverRepository.save(d);
            });
        }
        if (route.getVehicleId() != null) {
            vehicleRepository.findById(route.getVehicleId()).ifPresent(v -> {
                v.setStatus(VehicleStatus.IN_TRANSIT);
                if (route.getDriverId() != null) v.setDriverId(route.getDriverId());
                vehicleRepository.save(v);
            });
        }
    }

    private void releaseResourcesAfterRouteTermination(Route route, String driverId, String vehicleId) {
        if (driverId != null && !driverId.isBlank()) {
            Driver driver = driverRepository.findById(driverId).orElse(null);
            if (driver != null) {
                if (route.getShipmentIds() != null) {
                    for (String sid : route.getShipmentIds()) {
                        driverService.release(driverId, sid);
                    }
                }
                boolean hasOtherRoutes = repository.findByDriverId(driverId).stream()
                        .filter(r -> !route.getId().equalsIgnoreCase(r.getId()))
                        .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED);
                if (!hasOtherRoutes && driver.getStatus() != DriverStatus.ON_LEAVE && driver.getStatus() != DriverStatus.INACTIVE) {
                    driver.setStatus(DriverStatus.AVAILABLE);
                    if (Objects.equals(driver.getVehicleId(), vehicleId)) {
                        driver.setVehicleId(null);
                    }
                    driverRepository.save(driver);
                }
                if (route.getStatus() == RouteStatus.CANCELLED) {
                    notifyDriver(driver, NotificationType.ROUTE_UPDATED,
                            "Route Cancelled",
                            "Route " + route.getName() + " (" + route.getId() + ") has been cancelled.",
                            route.getId());
                }
            }
        }

        if (route.getStatus() == RouteStatus.CANCELLED && shipmentRepository != null && route.getShipmentIds() != null) {
            for (String sid : route.getShipmentIds()) {
                Shipment s = shipmentRepository.findById(sid).orElse(null);
                if (s != null
                        && s.getStatus() != ShipmentStatus.DELIVERED
                        && s.getStatus() != ShipmentStatus.FAILED_DELIVERY
                        && s.getStatus() != ShipmentStatus.RETURNED
                        && s.getStatus() != ShipmentStatus.CANCELLED) {
                    if (s.getVehicleId() != null && !s.getVehicleId().isBlank()) {
                        vehicleService.releaseShipment(s.getVehicleId(), s.getWeightKg(), s.getVolumeM3());
                    }
                    if (s.getDriverId() != null && !s.getDriverId().isBlank()) {
                        driverService.release(s.getDriverId(), s.getId());
                    }
                    s.setRouteId(null);
                    s.setDriverId(null);
                    s.setVehicleId(null);
                    s.setStatus(ShipmentStatus.PENDING);
                    s.setUpdatedAt(LocalDateTime.now());
                    shipmentRepository.save(s);

                    if (deliveryRepository != null) {
                        deliveryRepository.findByShipmentId(s.getId()).ifPresent(d -> {
                            if (d.getStatus() != DeliveryStatus.DELIVERED
                                    && d.getStatus() != DeliveryStatus.FAILED
                                    && d.getStatus() != DeliveryStatus.RETURNED) {
                                d.setDriverId(null);
                                d.setVehicleId(null);
                                d.setRouteId(null);
                                d.setStatus(DeliveryStatus.SCHEDULED);
                                deliveryRepository.save(d);
                            }
                        });
                    }
                }
            }
        }

        if (vehicleId != null && !vehicleId.isBlank()) {
            Vehicle vehicle = vehicleRepository.findById(vehicleId).orElse(null);
            if (vehicle != null && vehicle.getStatus() != VehicleStatus.UNDER_MAINTENANCE && vehicle.getStatus() != VehicleStatus.INACTIVE) {
                boolean hasOtherActive = repository.findByVehicleId(vehicleId).stream()
                        .filter(r -> !route.getId().equalsIgnoreCase(r.getId()))
                        .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE);
                if (!hasOtherActive) {
                    vehicle.setStatus(vehicle.getCurrentWeightKg() > 0 ? VehicleStatus.ASSIGNED : VehicleStatus.AVAILABLE);
                    vehicle.setDriverId(null);
                    vehicleRepository.save(vehicle);
                }
            }
        }
    }

    private void syncDeliveryRecordForRouteShipment(Shipment shipment, Route route) {
        if (deliveryRepository == null || shipment == null) return;
        Delivery delivery = deliveryRepository.findByShipmentId(shipment.getId()).orElse(null);
        if (delivery != null) {
            // Preserve completed/failed/returned delivery history for the original driver
            if (delivery.getStatus() != DeliveryStatus.DELIVERED
                    && delivery.getStatus() != DeliveryStatus.FAILED
                    && delivery.getStatus() != DeliveryStatus.RETURNED) {
                delivery.setDriverId(shipment.getDriverId());
                delivery.setVehicleId(shipment.getVehicleId());
                delivery.setRouteId(route.getId());
                if (shipment.getDeliveryAddress() != null) delivery.setDestinationAddress(shipment.getDeliveryAddress());
                if (route.getScheduledDate() != null) delivery.setScheduledDate(route.getScheduledDate());
                deliveryRepository.save(delivery);
            }
            return;
        }

        Customer customer = (customerRepository != null && shipment.getCustomerId() != null)
                ? customerRepository.findById(shipment.getCustomerId()).orElse(null)
                : null;

        deliveryRepository.save(Delivery.builder()
                .id("DL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .shipmentId(shipment.getId())
                .driverId(shipment.getDriverId())
                .vehicleId(shipment.getVehicleId())
                .routeId(route.getId())
                .destinationAddress(shipment.getDeliveryAddress())
                .destinationCity(customer != null ? customer.getCity() : null)
                .scheduledDate(route.getScheduledDate() != null ? route.getScheduledDate() : shipment.getExpectedDeliveryDate())
                .status(DeliveryStatus.SCHEDULED)
                .receiverName(shipment.getCustomerName())
                .receiverPhone(customer != null ? customer.getPhone() : null)
                .createdAt(LocalDateTime.now())
                .build());
    }

    private void notifyDriver(Driver driver, NotificationType type, String title, String message, String relatedId) {
        if (notificationService == null || driver == null) return;
        String recipientUserId = driver.getUserId() != null && !driver.getUserId().isBlank()
                ? driver.getUserId()
                : driver.getEmail();
        notificationService.addNotification(type, title, message, relatedId, recipientUserId);
    }

    private DriverRouteDTO toDriverRouteDTO(Route route, Driver driver) {
        Vehicle vehicle = route.getVehicleId() != null
                ? vehicleRepository.findById(route.getVehicleId()).orElse(null)
                : null;

        List<DriverRouteDTO.ShipmentSummary> shipmentSummaries = new ArrayList<>();
        if (shipmentRepository != null) {
            Set<String> ids = new LinkedHashSet<>();
            if (route.getShipmentIds() != null) ids.addAll(route.getShipmentIds());
            if (route.getStops() != null) {
                route.getStops().stream()
                        .map(RouteStop::getShipmentId)
                        .filter(Objects::nonNull)
                        .forEach(ids::add);
            }
            for (String sid : ids) {
                Shipment s = shipmentRepository.findById(sid).orElse(null);
                if (s == null) continue;
                Delivery d = deliveryRepository != null ? deliveryRepository.findByShipmentId(s.getId()).orElse(null) : null;
                Customer c = (customerRepository != null && s.getCustomerId() != null)
                        ? customerRepository.findById(s.getCustomerId()).orElse(null) : null;
                shipmentSummaries.add(DriverRouteDTO.ShipmentSummary.builder()
                        .id(s.getId())
                        .customerId(s.getCustomerId())
                        .customerName(s.getCustomerName())
                        .customerPhone(c != null ? c.getPhone() : null)
                        .pickupAddress(s.getPickupAddress())
                        .deliveryAddress(s.getDeliveryAddress())
                        .weightKg(s.getWeightKg())
                        .volumeM3(s.getVolumeM3())
                        .priority(s.getPriority())
                        .status(s.getStatus())
                        .expectedDeliveryDate(s.getExpectedDeliveryDate())
                        .notes(s.getNotes())
                        .deliveryId(d != null ? d.getId() : null)
                        .deliveryStatus(d != null ? d.getStatus() : null)
                        .build());
            }
        }

        String resolvedDest = route.getDestinationAddress();
        if ((resolvedDest == null || resolvedDest.isBlank()) && route.getStops() != null && !route.getStops().isEmpty()) {
            resolvedDest = route.getStops().get(route.getStops().size() - 1).getAddress();
        }
        int resolvedDur = route.getEstimatedDurationMin();
        if (resolvedDur <= 0 && route.getTotalDistanceKm() > 0) {
            resolvedDur = Math.max(15, (int) Math.round(route.getTotalDistanceKm() * 2.2));
        }

        return DriverRouteDTO.builder()
                .id(route.getId())
                .name(route.getName())
                .warehouseId(route.getWarehouseId())
                .originName(route.getOriginName())
                .originAddress(route.getOriginAddress() != null ? route.getOriginAddress() : route.getOriginName())
                .originLat(route.getOriginLat())
                .originLng(route.getOriginLng())
                .destinationAddress(resolvedDest)
                .destinationLat(route.getDestinationLat())
                .destinationLng(route.getDestinationLng())
                .totalDistanceKm(route.getTotalDistanceKm())
                .originalDistanceKm(route.getOriginalDistanceKm())
                .estimatedDurationMin(resolvedDur)
                .status(route.getStatus())
                .driverId(route.getDriverId())
                .vehicleId(route.getVehicleId())
                .scheduledDate(route.getScheduledDate())
                .startedAt(route.getStartedAt())
                .completedAt(route.getCompletedAt())
                .createdAt(route.getCreatedAt())
                .updatedAt(route.getUpdatedAt())
                .optimized(route.isOptimized())
                .stops(route.getStops() != null ? route.getStops() : Collections.emptyList())
                .shipmentIds(route.getShipmentIds() != null ? route.getShipmentIds() : Collections.emptyList())
                .vehicle(vehicle != null ? toVehicleSummary(vehicle) : null)
                .driver(driver != null ? DriverRouteDTO.DriverSummary.builder()
                        .id(driver.getId())
                        .name(driver.getName())
                        .phone(driver.getPhone())
                        .status(driver.getStatus())
                        .build() : null)
                .shipments(shipmentSummaries)
                .build();
    }

    private DriverRouteDTO.VehicleSummary toVehicleSummary(Vehicle v) {
        return DriverRouteDTO.VehicleSummary.builder()
                .id(v.getId())
                .registrationNumber(v.getRegistrationNumber())
                .manufacturer(v.getManufacturer())
                .model(v.getModel())
                .type(v.getType())
                .status(v.getStatus())
                .currentWeightKg(v.getCurrentWeightKg())
                .maxWeightKg(v.getMaxWeightKg())
                .currentVolumeM3(v.getCurrentVolumeM3())
                .maxVolumeM3(v.getMaxVolumeM3())
                .fuelType(v.getFuelType())
                .build();
    }

    private int routeSortRank(RouteStatus status) {
        if (status == null) return 99;
        return switch (status) {
            case ACTIVE -> 0;
            case PLANNED -> 1;
            case COMPLETED -> 2;
            case CANCELLED -> 3;
        };
    }

    private List<RouteStop> buildRouteStops(List<StopRequest> rawStops) {
        List<RouteStop> stops = new ArrayList<>();
        if (rawStops == null) return stops;
        int seq = 1;
        for (StopRequest sr : rawStops) {
            int effectiveSeq = sr.effectiveSequence(seq++);
            String city = trimToNull(sr.getCity());
            if (city == null && sr.getAddress() != null) {
                city = extractCity(sr.getAddress());
            }
            stops.add(RouteStop.builder()
                    .sequence(effectiveSeq)
                    .address(sr.getAddress())
                    .city(city)
                    .lat(sr.getLat())
                    .lng(sr.getLng())
                    .shipmentId(trimToNull(sr.getShipmentId()))
                    .estimatedArrival(sr.getEstimatedArrival())
                    .status(sr.getStatus() != null ? sr.getStatus() : StopStatus.PENDING)
                    .notes(sr.getNotes())
                    .build());
        }
        return stops;
    }

    private List<String> mergeShipmentIds(List<String> explicitIds, List<RouteStop> stops) {
        Set<String> merged = new LinkedHashSet<>();
        if (explicitIds != null) {
            explicitIds.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).forEach(merged::add);
        }
        if (stops != null) {
            stops.stream()
                    .map(RouteStop::getShipmentId)
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .forEach(merged::add);
        }
        return new ArrayList<>(merged);
    }

    private String extractCity(String address) {
        if (address == null || address.isBlank()) return "";
        String[] parts = address.split(",");
        return parts.length > 0 ? parts[parts.length - 1].trim() : "";
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private List<RouteStop> optimizeStops(RouteStop origin, List<RouteStop> stops) {
        List<RouteStop> remaining = new ArrayList<>(stops);
        List<RouteStop> optimized = new ArrayList<>();
        RouteStop current = origin;
        int seq = 1;
        while (!remaining.isEmpty()) {
            RouteStop nearest = null;
            double minDist = Double.MAX_VALUE;
            for (RouteStop stop : remaining) {
                double dist = calculateDistance(current.getLat(), current.getLng(), stop.getLat(), stop.getLng());
                if (dist < minDist) {
                    minDist = dist;
                    nearest = stop;
                }
            }
            if (nearest != null) {
                nearest.setSequence(seq++);
                optimized.add(nearest);
                remaining.remove(nearest);
                current = nearest;
            }
        }
        return optimized;
    }

    private double calculateDistanceFromOrigin(RouteStop origin, List<RouteStop> stops) {
        if (stops == null || stops.isEmpty()) return 0.0;
        double total = 0;
        RouteStop current = origin;
        for (RouteStop s : stops) {
            total += calculateDistance(current.getLat(), current.getLng(), s.getLat(), s.getLng());
            current = s;
        }
        return total;
    }

    private double calculateRouteDistance(double originLat, double originLng, List<RouteStop> stops) {
        if (stops == null || stops.isEmpty()) return 0.0;
        double total = 0;
        if (originLat != 0 || originLng != 0) {
            total += calculateDistance(originLat, originLng, stops.get(0).getLat(), stops.get(0).getLng());
        }
        for (int i = 0; i < stops.size() - 1; i++) {
            total += calculateDistance(
                    stops.get(i).getLat(), stops.get(i).getLng(),
                    stops.get(i + 1).getLat(), stops.get(i + 1).getLng()
            );
        }
        return total;
    }

    private double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        if ((lat1 == 0 && lon1 == 0) || (lat2 == 0 && lon2 == 0)) return 0.0;
        final int R = 6371;
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }
}
