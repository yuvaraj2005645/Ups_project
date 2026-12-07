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

    @Autowired(required = false)
    private jakarta.persistence.EntityManager entityManager;

    public List<Route> getAll(String driverId) {
        return getAll(driverId, null, null);
    }

    @Transactional(readOnly = true)
    public List<Route> getAll(String driverId, String search, RouteStatus status) {
        String query = search != null ? search.trim().toLowerCase() : "";
        List<Route> source;
        if (driverId != null && !driverId.isBlank()) {
            source = repository.findByDriverId(driverId.trim());
        } else {
            List<Route> joined = repository.findAllWithStops();
            source = (joined != null && !joined.isEmpty()) ? joined : repository.findAll();
        }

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

        Map<String, String> driverNames = resolveDriverNames(driverIds);
        Map<String, String> vehicleRegs = resolveVehicleRegistrations(vehicleIds);

        filtered.forEach(r -> {
            if (r.getDriverId() != null) r.setDriverName(driverNames.get(r.getDriverId()));
            if (r.getVehicleId() != null) r.setVehicleRegistrationNumber(vehicleRegs.get(r.getVehicleId()));
        });
        return filtered;
    }

    private Map<String, String> resolveDriverNames(Set<String> driverIds) {
        if (driverIds.isEmpty()) return Map.of();
        List<Object[]> rows = driverRepository.findIdAndNameByIdIn(driverIds);
        if (rows != null && !rows.isEmpty()) {
            Map<String, String> map = new HashMap<>();
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] != null) {
                    map.putIfAbsent(row[0].toString(), row[1] != null ? row[1].toString() : row[0].toString());
                }
            }
            return map;
        }
        return driverRepository.findAllById(driverIds).stream()
                .collect(Collectors.toMap(Driver::getId, d -> d.getName() != null ? d.getName() : d.getId(), (a, b) -> a));
    }

    private Map<String, String> resolveVehicleRegistrations(Set<String> vehicleIds) {
        if (vehicleIds.isEmpty()) return Map.of();
        List<Object[]> rows = vehicleRepository.findIdAndRegistrationByIdIn(vehicleIds);
        if (rows != null && !rows.isEmpty()) {
            Map<String, String> map = new HashMap<>();
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] != null) {
                    map.putIfAbsent(row[0].toString(), row[1] != null ? row[1].toString() : row[0].toString());
                }
            }
            return map;
        }
        return vehicleRepository.findAllById(vehicleIds).stream()
                .collect(Collectors.toMap(Vehicle::getId, v -> v.getRegistrationNumber() != null ? v.getRegistrationNumber() : v.getId(), (a, b) -> a));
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
        String trimmedName = request.getName() != null ? request.getName().trim() : "";
        if (trimmedName.isBlank()) {
            throw new com.fleetops.exception.ValidationException("Route name is required.");
        }
        if (repository.existsByNameIgnoreCaseAndStatusIn(trimmedName, List.of(RouteStatus.PLANNED, RouteStatus.ACTIVE))) {
            throw new BusinessRuleException("An active or planned route named '" + trimmedName + "' already exists. Choose a unique route name.");
        }

        String departureTime = trimToNull(request.getDepartureTime());
        if (departureTime != null && !departureTime.matches("^([01]\\d|2[0-3]):[0-5]\\d$")) {
            throw new com.fleetops.exception.ValidationException("Departure time must be in 24-hour HH:mm format.");
        }

        RouteStatus initialStatus = request.getStatus() != null ? request.getStatus() : RouteStatus.PLANNED;
        if (initialStatus == RouteStatus.COMPLETED || initialStatus == RouteStatus.CANCELLED) {
            throw new BusinessRuleException("New routes must be created in PLANNED or ACTIVE status.");
        }
        if (initialStatus == RouteStatus.ACTIVE) {
            validatePreTripInspectionPassed(null, trimToNull(request.getVehicleId()));
        }
        LocalDate scheduledDate = request.getScheduledDate() != null ? request.getScheduledDate() : LocalDate.now();
        if (initialStatus == RouteStatus.PLANNED && scheduledDate.isBefore(LocalDate.now())) {
            throw new BusinessRuleException("Scheduled departure date cannot be in the past for a newly planned route.");
        }

        String routeId = "RT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // Resolve origin metadata (warehouse, originName, or originAddress)
        String resolvedOriginName = trimToNull(request.getOriginName());
        String resolvedOriginAddress = trimToNull(request.getOriginAddress());
        double resolvedOriginLat = request.getOriginLat() != null ? request.getOriginLat() : 0.0;
        double resolvedOriginLng = request.getOriginLng() != null ? request.getOriginLng() : 0.0;

        if (request.getWarehouseId() != null && !request.getWarehouseId().isBlank()) {
            Warehouse wh = warehouseRepository.findById(request.getWarehouseId())
                    .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found with ID: " + request.getWarehouseId()));
            if (wh.getStatus() != null && wh.getStatus() != WarehouseStatus.ACTIVE) {
                throw new BusinessRuleException("Origin warehouse '" + wh.getName() + "' is not ACTIVE (status: " + wh.getStatus() + ").");
            }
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

        // Normalize stops from request.stops or request.waypoints and reject duplicates/invalid stop locations
        List<StopRequest> rawStops = (request.getStops() != null && !request.getStops().isEmpty())
                ? request.getStops()
                : (request.getWaypoints() != null ? request.getWaypoints() : Collections.emptyList());

        validateCreateStopRequests(rawStops);
        List<RouteStop> stops = buildRouteStops(rawStops);

        // Resolve optional return/destination warehouse or explicit destination
        String returnWarehouseId = trimToNull(request.getReturnWarehouseId());
        String resolvedDestAddress = trimToNull(request.getDestinationAddress());
        double resolvedDestLat = request.getDestinationLat() != null ? request.getDestinationLat() : 0.0;
        double resolvedDestLng = request.getDestinationLng() != null ? request.getDestinationLng() : 0.0;

        if (returnWarehouseId != null) {
            Warehouse returnWh = warehouseRepository.findById(returnWarehouseId)
                    .orElseThrow(() -> new ResourceNotFoundException("Destination/return warehouse not found with ID: " + returnWarehouseId));
            if (returnWh.getStatus() != null && returnWh.getStatus() != WarehouseStatus.ACTIVE) {
                throw new BusinessRuleException("Destination/return warehouse '" + returnWh.getName() + "' is not ACTIVE.");
            }
            resolvedDestAddress = returnWh.getAddress() != null && !returnWh.getAddress().isBlank()
                    ? returnWh.getName() + " — " + returnWh.getAddress()
                    : returnWh.getName();
            resolvedDestLat = returnWh.getLat();
            resolvedDestLng = returnWh.getLng();
        }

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
                        .notes(returnWarehouseId != null ? "Return Warehouse Destination" : "Final Destination")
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
        Map<String, Shipment> lockedShipments = lockShipmentsInOrder(shipmentIds);

        String driverId = trimToNull(request.getDriverId());
        String vehicleId = trimToNull(request.getVehicleId());

        Driver driver = validateDriverAssignment(driverId, scheduledDate, null);
        validateShipmentAssignments(shipmentIds, null, lockedShipments);
        Vehicle vehicle = validateVehicleAssignment(vehicleId, shipmentIds, null, scheduledDate);

        double computedDist = calculateRouteDistance(resolvedOriginLat, resolvedOriginLng, stops);
        double finalDist = (request.getTotalDistanceKm() != null && request.getTotalDistanceKm() > 0)
                ? Math.round(request.getTotalDistanceKm() * 100.0) / 100.0
                : Math.round(computedDist * 100.0) / 100.0;
        double originalDist = (request.getOriginalDistanceKm() != null && request.getOriginalDistanceKm() > 0)
                ? Math.round(request.getOriginalDistanceKm() * 100.0) / 100.0
                : finalDist;

        int deliveryStopCount = (int) stops.stream()
                .filter(s -> s.getShipmentId() != null && !s.getShipmentId().isBlank())
                .count();
        if (deliveryStopCount == 0) {
            deliveryStopCount = stops.size();
        }
        int computedDrivingMin = finalDist > 0 ? Math.max(5, (int) Math.round((finalDist / 45.0) * 60.0)) : 0;
        int drivingDurationMin = (request.getDrivingDurationMin() != null && request.getDrivingDurationMin() > 0)
                ? request.getDrivingDurationMin()
                : computedDrivingMin;
        int serviceDurationMin = (request.getServiceDurationMin() != null && request.getServiceDurationMin() >= 0)
                ? request.getServiceDurationMin()
                : (deliveryStopCount * 15);
        int finalDuration = (request.getEstimatedDurationMin() != null && request.getEstimatedDurationMin() > 0)
                ? request.getEstimatedDurationMin()
                : Math.max(drivingDurationMin + serviceDurationMin, 0);

        String distanceSource = trimToNull(request.getDistanceSource());
        if (distanceSource == null) {
            distanceSource = (request.getTotalDistanceKm() != null && request.getTotalDistanceKm() > 0)
                    ? "CLIENT_OSRM"
                    : "BACKEND_HAVERSINE";
        }

        LocalDateTime now = LocalDateTime.now();

        Route route = Route.builder()
                .id(routeId)
                .name(trimmedName)
                .warehouseId(trimToNull(request.getWarehouseId()))
                .returnWarehouseId(returnWarehouseId)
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
                .drivingDurationMin(drivingDurationMin)
                .serviceDurationMin(serviceDurationMin)
                .departureTime(departureTime)
                .estimatedCompletionTime(trimToNull(request.getEstimatedCompletionTime()))
                .priority(request.getPriority() != null ? request.getPriority() : ShipmentPriority.STANDARD)
                .description(trimToNull(request.getDescription()))
                .distanceSource(distanceSource)
                .calculationMetadata(trimToNull(request.getCalculationMetadata()))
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
                "Route " + saved.getName() + " created with " + stops.size() + " stops (" + saved.getTotalDistanceKm() + " km, " + distanceSource + ")"
                        + (driver != null ? ", assigned to driver " + driver.getName() : ""));
        return saved;
    }

    public Route update(String id, UpdateRouteRequest request) {
        Route route = getById(id);

        String oldDriverId = route.getDriverId();
        String oldVehicleId = route.getVehicleId();
        List<String> oldShipmentIds = route.getShipmentIds() != null ? new ArrayList<>(route.getShipmentIds()) : new ArrayList<>();
        RouteStatus oldStatus = route.getStatus();

        if (request.getName() != null) {
            String trimmedName = request.getName().trim();
            if (trimmedName.isBlank()) {
                throw new com.fleetops.exception.ValidationException("Route name cannot be blank.");
            }
            if ((oldStatus == RouteStatus.PLANNED || oldStatus == RouteStatus.ACTIVE)
                    && repository.existsByNameIgnoreCaseAndStatusInAndIdNot(
                    trimmedName, List.of(RouteStatus.PLANNED, RouteStatus.ACTIVE), route.getId())) {
                throw new BusinessRuleException("An active or planned route named '" + trimmedName + "' already exists. Choose a unique route name.");
            }
            route.setName(trimmedName);
        }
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
            validateCreateStopRequests(rawStops);
            List<RouteStop> newStops = buildRouteStops(rawStops);
            replaceRouteStopsSafely(route, newStops);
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
        } else if (request.getStops() != null) {
            route.setShipmentIds(mergeShipmentIds(route.getShipmentIds(), route.getStops()));
        }

        String nextDriverId = request.getDriverId() != null ? trimToNull(request.getDriverId()) : oldDriverId;
        String nextVehicleId = request.getVehicleId() != null ? trimToNull(request.getVehicleId()) : oldVehicleId;
        RouteStatus nextStatus = request.getStatus() != null ? request.getStatus() : oldStatus;

        if (nextStatus != oldStatus) {
            if (oldStatus == RouteStatus.COMPLETED || oldStatus == RouteStatus.CANCELLED) {
                throw new BusinessRuleException("Cannot change status of a " + oldStatus + " route.");
            }
            if (oldStatus == RouteStatus.PLANNED && nextStatus == RouteStatus.COMPLETED) {
                throw new BusinessRuleException("Route must be started (ACTIVE) before marking COMPLETED.");
            }
            if (nextStatus == RouteStatus.ACTIVE) {
                validatePreTripInspectionPassed(route.getId(), nextVehicleId);
            }
            if (nextStatus == RouteStatus.COMPLETED) {
                validateRouteStopsCompleted(route);
            }
        }

        Driver nextDriver = validateDriverAssignment(nextDriverId, route.getScheduledDate(), route.getId());
        List<String> nextShipmentIds = route.getShipmentIds() != null ? route.getShipmentIds() : Collections.emptyList();
        Set<String> oldShipmentSet = new LinkedHashSet<>(oldShipmentIds);
        List<String> newlyAddedIds = nextShipmentIds.stream()
                .filter(sid -> !oldShipmentSet.contains(sid))
                .collect(Collectors.toList());
        Map<String, Shipment> lockedShipments = shipmentRepository != null ? lockShipmentsInOrder(nextShipmentIds) : Collections.emptyMap();
        validateShipmentAssignments(nextShipmentIds, route.getId(), lockedShipments);
        if (!newlyAddedIds.isEmpty()) {
            validateNewShipmentsCompatibilityForExistingRoute(route, newlyAddedIds, lockedShipments);
        }
        Vehicle nextVehicle = validateVehicleAssignment(nextVehicleId, nextShipmentIds, route.getId(), route.getScheduledDate());

        route.setDriverId(nextDriverId);
        route.setVehicleId(nextVehicleId);
        route.setStatus(nextStatus);
        if (nextStatus == RouteStatus.ACTIVE && route.getStartedAt() == null) {
            route.setStartedAt(LocalDateTime.now());
        } else if (nextStatus == RouteStatus.COMPLETED && route.getCompletedAt() == null) {
            route.setCompletedAt(LocalDateTime.now());
        }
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
        Route route = repository.findByIdWithLock(request.getRouteId())
                .or(() -> repository.findById(request.getRouteId()))
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + request.getRouteId()));

        if (route.getStatus() == RouteStatus.CANCELLED || route.getStatus() == RouteStatus.COMPLETED) {
            throw new BusinessRuleException("Cannot assign resources to a " + route.getStatus() + " route.");
        }

        String oldDriverId = route.getDriverId();
        String oldVehicleId = route.getVehicleId();
        List<String> oldShipmentIds = collectRouteShipmentIds(route);
        Set<String> oldShipmentSet = new LinkedHashSet<>(oldShipmentIds);

        List<String> requestedIds = request.getShipmentIds() != null
                ? request.getShipmentIds().stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .distinct()
                    .collect(Collectors.toList())
                : Collections.emptyList();

        List<String> nextShipmentIds;
        if (Boolean.TRUE.equals(request.getAppendShipments())) {
            Set<String> merged = new LinkedHashSet<>(oldShipmentIds);
            merged.addAll(requestedIds);
            nextShipmentIds = new ArrayList<>(merged);
        } else if (!requestedIds.isEmpty()) {
            nextShipmentIds = mergeShipmentIds(requestedIds, route.getStops());
        } else {
            nextShipmentIds = oldShipmentIds;
        }

        List<String> newlyAddedIds = nextShipmentIds.stream()
                .filter(sid -> !oldShipmentSet.contains(sid))
                .collect(Collectors.toList());

        Map<String, Shipment> lockedShipments = lockShipmentsInOrder(nextShipmentIds);
        LocalDate effectiveScheduledDate = request.getScheduledDate() != null
                ? request.getScheduledDate()
                : route.getScheduledDate();

        Driver driver = validateDriverAssignment(request.getDriverId(), effectiveScheduledDate, route.getId());
        validateShipmentAssignments(nextShipmentIds, route.getId(), lockedShipments);
        validateNewShipmentsCompatibilityForExistingRoute(route, newlyAddedIds, lockedShipments);
        Vehicle vehicle = validateVehicleAssignment(request.getVehicleId(), nextShipmentIds, route.getId(), effectiveScheduledDate);

        route.setDriverId(driver != null ? driver.getId() : request.getDriverId());
        route.setVehicleId(vehicle != null ? vehicle.getId() : request.getVehicleId());
        route.setShipmentIds(nextShipmentIds);
        if (request.getScheduledDate() != null) {
            route.setScheduledDate(request.getScheduledDate());
        }

        mergeAndApplyStopsOnAssign(route, request, nextShipmentIds, lockedShipments);
        recalculateAssignedRouteMetrics(route, request);

        if (route.getStatus() == RouteStatus.PLANNED) {
            validatePreTripInspectionPassed(route.getId(), vehicle != null ? vehicle.getId() : trimToNull(request.getVehicleId()));
            route.setStatus(RouteStatus.ACTIVE);
            if (route.getStartedAt() == null) {
                route.setStartedAt(LocalDateTime.now());
            }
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

        if (newStatus == RouteStatus.ACTIVE) {
            validatePreTripInspectionPassed(route.getId(), route.getVehicleId());
        } else if (newStatus == RouteStatus.COMPLETED) {
            validateRouteStopsCompleted(route);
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
            if (notificationService != null) {
                notificationService.addNotification(
                        NotificationType.ROUTE_UPDATED,
                        "Route Started",
                        "Route " + saved.getName() + " (" + saved.getId() + ") is now ACTIVE.",
                        saved.getId(),
                        null
                );
            }
        } else if (newStatus == RouteStatus.COMPLETED || newStatus == RouteStatus.CANCELLED) {
            releaseResourcesAfterRouteTermination(saved, oldDriverId, oldVehicleId);
            if (notificationService != null && newStatus == RouteStatus.COMPLETED) {
                notificationService.addNotification(
                        NotificationType.ROUTE_UPDATED,
                        "Route Completed",
                        "Route " + saved.getName() + " (" + saved.getId() + ") has been marked COMPLETED.",
                        saved.getId(),
                        null
                );
            }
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

        if (route.getStatus() != RouteStatus.ACTIVE) {
            throw new BusinessRuleException("Route must be started (ACTIVE) before updating delivery stops (current: " + route.getStatus() + ").");
        }

        RouteStop targetStop = route.getStops().stream()
                .filter(s -> s.getSequence() == sequence)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Stop #" + sequence + " not found on route " + routeId));

        StopStatus currentStopStatus = targetStop.getStatus() != null ? targetStop.getStatus() : StopStatus.PENDING;
        if (currentStopStatus != newStatus) {
            boolean allowedStopTransition = switch (currentStopStatus) {
                case PENDING -> newStatus == StopStatus.ARRIVED || newStatus == StopStatus.COMPLETED || newStatus == StopStatus.SKIPPED;
                case ARRIVED -> newStatus == StopStatus.COMPLETED || newStatus == StopStatus.SKIPPED;
                case COMPLETED, SKIPPED -> false;
            };
            if (!allowedStopTransition) {
                throw new BusinessRuleException("Invalid stop status transition from " + currentStopStatus + " to " + newStatus);
            }
        }

        targetStop.setStatus(newStatus);
        if ((newStatus == StopStatus.ARRIVED || newStatus == StopStatus.COMPLETED) && targetStop.getActualArrival() == null) {
            targetStop.setActualArrival(LocalDateTime.now());
        }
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
        List<Route> sortedRoutes = repository.findByDriverId(driver.getId()).stream()
                .filter(r -> r.getStatus() != RouteStatus.CANCELLED)
                .sorted(Comparator
                        .comparingInt((Route r) -> routeSortRank(r.getStatus()))
                        .thenComparing(Route::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
        return toDriverRouteDTOs(sortedRoutes, driver);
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
        return toDriverRouteDTOs(List.of(route), driver).get(0);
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
        releaseResourcesAfterRouteTermination(route, route.getDriverId(), route.getVehicleId(), true);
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

        Set<String> lockedIds = request.getLockedShipmentIds() != null
                ? request.getLockedShipmentIds().stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .collect(Collectors.toSet())
                : Collections.emptySet();

        List<RouteStop> inputStops = new ArrayList<>();
        Set<Integer> pinnedIndices = new HashSet<>();
        int seq = 1;
        for (int i = 0; i < request.getStops().size(); i++) {
            StopRequest sr = request.getStops().get(i);
            RouteStop stop = RouteStop.builder()
                    .sequence(seq++)
                    .address(sr.getAddress())
                    .city(sr.getCity())
                    .lat(sr.getLat())
                    .lng(sr.getLng())
                    .shipmentId(sr.getShipmentId())
                    .estimatedArrival(sr.getEstimatedArrival())
                    .status(sr.getStatus() != null ? sr.getStatus() : StopStatus.PENDING)
                    .notes(sr.getNotes())
                    .build();
            inputStops.add(stop);
            boolean isPinned = Boolean.TRUE.equals(sr.getPinned())
                    || (sr.getShipmentId() != null && lockedIds.contains(sr.getShipmentId().trim()));
            if (isPinned) {
                pinnedIndices.add(i);
            }
        }

        RouteStop returnTerminal = null;
        if (request.getReturnWarehouseId() != null && !request.getReturnWarehouseId().isBlank()) {
            Warehouse retWh = warehouseRepository.findById(request.getReturnWarehouseId()).orElse(null);
            if (retWh != null && hasValidCoords(retWh.getLat(), retWh.getLng())) {
                returnTerminal = RouteStop.builder().lat(retWh.getLat()).lng(retWh.getLng()).build();
            }
        }

        double originalDistance = calculateDistanceWithReturn(origin, inputStops, returnTerminal);
        List<RouteStop> optimizedStops = optimizeStopsConstrained(origin, inputStops, pinnedIndices, returnTerminal);
        double optimizedDistance = calculateDistanceWithReturn(origin, optimizedStops, returnTerminal);

        double distanceSaved = Math.max(0, originalDistance - optimizedDistance);
        int estimatedDrivingMin = optimizedDistance > 0 ? Math.max(5, (int) Math.round((optimizedDistance / 45.0) * 60.0)) : 0;
        int perStopMin = (request.getServiceMinutesPerStop() != null && request.getServiceMinutesPerStop() >= 0)
                ? request.getServiceMinutesPerStop() : 15;
        int estimatedServiceMin = optimizedStops.size() * perStopMin;
        int totalOperationalMin = estimatedDrivingMin + estimatedServiceMin;
        int timeSavedMin = (int) Math.round((distanceSaved / 45.0) * 60.0);
        double improvement = (originalDistance > 0) ? ((distanceSaved / originalDistance) * 100.0) : 0;

        return RouteOptimizationResponse.builder()
                .optimizedStops(optimizedStops)
                .originalDistanceKm(Math.round(originalDistance * 100.0) / 100.0)
                .optimizedDistanceKm(Math.round(optimizedDistance * 100.0) / 100.0)
                .distanceSavedKm(Math.round(distanceSaved * 100.0) / 100.0)
                .timeSavedMin(timeSavedMin)
                .improvement(Math.round(improvement * 100.0) / 100.0)
                .estimatedDrivingMin(estimatedDrivingMin)
                .estimatedServiceMin(estimatedServiceMin)
                .totalOperationalMin(totalOperationalMin)
                .algorithm("Nearest-Neighbor + 2-opt heuristic (distance-based)")
                .constraintsPreserved(true)
                .build();
    }

    @Transactional(readOnly = true)
    public List<RouteCompatibilityDtos.RouteCompatibilityItem> evaluateCompatibility(
            RouteCompatibilityDtos.CompatibilityRequest request
    ) {
        List<String> requestedShipmentIds = (request != null && request.getShipmentIds() != null)
                ? request.getShipmentIds().stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .distinct()
                    .collect(Collectors.toList())
                : Collections.emptyList();

        List<Shipment> selectedShipments = (!requestedShipmentIds.isEmpty() && shipmentRepository != null)
                ? shipmentRepository.findAllById(requestedShipmentIds)
                : Collections.emptyList();

        List<Route> routes = (request != null && request.getRouteIds() != null && !request.getRouteIds().isEmpty())
                ? repository.findAllById(request.getRouteIds())
                : repository.findAll();

        Set<String> vehicleIds = routes.stream()
                .map(Route::getVehicleId)
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toSet());
        Map<String, Vehicle> vehiclesById = (!vehicleIds.isEmpty() && vehicleRepository != null)
                ? vehicleRepository.findAllById(vehicleIds).stream()
                    .collect(Collectors.toMap(Vehicle::getId, v -> v, (a, b) -> a))
                : Collections.emptyMap();

        LocalDate today = LocalDate.now();
        return routes.stream()
                .sorted(Comparator
                        .comparingInt((Route r) -> routeSortRank(r.getStatus()))
                        .thenComparing(Route::getScheduledDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Route::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(route -> evaluateSingleRouteCompatibility(route, selectedShipments, vehiclesById, today))
                .collect(Collectors.toList());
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

    private void validateShipmentAssignments(List<String> shipmentIds, String currentRouteId) {
        validateShipmentAssignments(shipmentIds, currentRouteId, Collections.emptyMap());
    }

    private void validateShipmentAssignments(
            List<String> shipmentIds,
            String currentRouteId,
            Map<String, Shipment> preloadedShipments
    ) {
        if (shipmentRepository == null || shipmentIds == null || shipmentIds.isEmpty()) {
            return;
        }
        for (String sid : shipmentIds) {
            if (sid == null || sid.isBlank()) continue;
            Shipment s = preloadedShipments.containsKey(sid)
                    ? preloadedShipments.get(sid)
                    : shipmentRepository.findById(sid).orElse(null);
            if (s == null) continue;
            if (s.getStatus() == ShipmentStatus.DELIVERED
                    || s.getStatus() == ShipmentStatus.CANCELLED
                    || s.getStatus() == ShipmentStatus.RETURNED) {
                throw new BusinessRuleException("Shipment " + s.getId() + " cannot be assigned because its status is " + s.getStatus() + ".");
            }
            if (s.getRouteId() != null && !s.getRouteId().isBlank()
                    && (currentRouteId == null || !currentRouteId.equalsIgnoreCase(s.getRouteId()))) {
                Route existingRoute = repository.findById(s.getRouteId()).orElse(null);
                if (existingRoute != null
                        && (existingRoute.getStatus() == RouteStatus.ACTIVE || existingRoute.getStatus() == RouteStatus.PLANNED)) {
                    throw new BusinessRuleException("Shipment " + s.getId() + " is already assigned to active/planned route " + existingRoute.getId() + ".");
                }
            }
        }
    }

    private Vehicle validateVehicleAssignment(String vehicleId, List<String> shipmentIds, String currentRouteId, LocalDate scheduledDate) {
        if (vehicleId == null || vehicleId.isBlank()) return null;

        Vehicle vehicle = vehicleService.getById(vehicleId);
        if (vehicle == null) return null; // Unit-test mock guard

        if (vehicle.getStatus() == VehicleStatus.UNDER_MAINTENANCE || vehicle.getStatus() == VehicleStatus.INACTIVE) {
            throw new BusinessRuleException("Vehicle " + vehicle.getRegistrationNumber() + " is not available for assignment (status: " + vehicle.getStatus() + ").");
        }

        boolean vehicleBusyOnAnotherRoute = repository.findByVehicleId(vehicle.getId()).stream()
                .filter(r -> currentRouteId == null || !currentRouteId.equalsIgnoreCase(r.getId()))
                .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE
                        || (r.getStatus() == RouteStatus.PLANNED && scheduledDate != null && scheduledDate.equals(r.getScheduledDate())));
        if (vehicleBusyOnAnotherRoute) {
            throw new BusinessRuleException("Vehicle " + vehicle.getRegistrationNumber() + " is currently assigned to another active or scheduled route.");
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

        // 1. Release shipments removed from route (and sync their Delivery records)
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

                        if (deliveryRepository != null) {
                            deliveryRepository.findByShipmentId(removed.getId()).ifPresent(d -> {
                                if (d.getStatus() != DeliveryStatus.DELIVERED
                                        && d.getStatus() != DeliveryStatus.FAILED
                                        && d.getStatus() != DeliveryStatus.RETURNED) {
                                    d.setRouteId(null);
                                    d.setDriverId(null);
                                    d.setVehicleId(null);
                                    d.setStatus(DeliveryStatus.SCHEDULED);
                                    deliveryRepository.save(d);
                                }
                            });
                        }
                    }
                }
            }
        }

        // 2. Release previous driver if reassigned or cleared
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

        // 3. Release previous vehicle if vehicle changed or cleared
        if (vehicleChanged && oldVehicleId != null && !oldVehicleId.isBlank()) {
            Vehicle oldVehicle = vehicleRepository.findById(oldVehicleId).orElse(null);
            if (oldVehicle != null) {
                if (shipmentRepository != null) {
                    for (String sid : nextShipmentIds) {
                        Shipment s = shipmentRepository.findById(sid).orElse(null);
                        if (s != null && oldVehicleId.equalsIgnoreCase(s.getVehicleId())) {
                            vehicleService.releaseShipment(oldVehicleId, s.getWeightKg(), s.getVolumeM3());
                            // Clear stale vehicleId before confirmAllocation so it never double-releases
                            s.setVehicleId(null);
                            shipmentRepository.save(s);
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

        // 4. Sync shipments & deliveries to current route/driver/vehicle (including clearing removed driver/vehicle)
        if (shipmentRepository != null) {
            for (String shId : nextShipmentIds) {
                Shipment s = shipmentRepository.findById(shId).orElse(null);
                if (s == null) continue;

                if (route.getDriverId() != null) {
                    if (s.getDriverId() != null && !route.getDriverId().equalsIgnoreCase(s.getDriverId())) {
                        driverService.release(s.getDriverId(), s.getId());
                    }
                    driverService.assign(route.getDriverId(), s.getId());
                    s.setDriverId(route.getDriverId());
                } else if (driverChanged) {
                    if (s.getDriverId() != null) {
                        driverService.release(s.getDriverId(), s.getId());
                    }
                    s.setDriverId(null);
                }

                if (route.getVehicleId() != null && !route.getVehicleId().equalsIgnoreCase(s.getVehicleId())) {
                    vehicleService.confirmAllocation(route.getVehicleId(), s.getId());
                    s.setVehicleId(route.getVehicleId());
                } else if (route.getVehicleId() == null && vehicleChanged) {
                    s.setVehicleId(null);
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
        releaseResourcesAfterRouteTermination(route, driverId, vehicleId,
                route.getStatus() == RouteStatus.CANCELLED || route.getStatus() == RouteStatus.COMPLETED);
    }

    private void releaseResourcesAfterRouteTermination(Route route, String driverId, String vehicleId, boolean releaseUnfinishedShipments) {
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

        if (releaseUnfinishedShipments && shipmentRepository != null && route.getShipmentIds() != null) {
            for (String sid : route.getShipmentIds()) {
                Shipment s = shipmentRepository.findById(sid).orElse(null);
                if (s != null
                        && s.getStatus() != ShipmentStatus.DELIVERED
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
                    if (s.getStatus() != ShipmentStatus.FAILED_DELIVERY) {
                        s.setStatus(ShipmentStatus.PENDING);
                    }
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
                boolean hasOtherRoutes = repository.findByVehicleId(vehicleId).stream()
                        .filter(r -> !route.getId().equalsIgnoreCase(r.getId()))
                        .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED);
                if (!hasOtherRoutes) {
                    vehicle.setStatus(vehicle.getCurrentWeightKg() > 0.001 || vehicle.getCurrentVolumeM3() > 0.001
                            ? VehicleStatus.ASSIGNED
                            : VehicleStatus.AVAILABLE);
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
            boolean canReassignFailedAttempt = delivery.getStatus() == DeliveryStatus.FAILED
                    && shipment.getStatus() == ShipmentStatus.ASSIGNED;
            // Preserve delivered/returned history; allow reassigned failed attempts to re-enter SCHEDULED
            if ((delivery.getStatus() != DeliveryStatus.DELIVERED
                    && delivery.getStatus() != DeliveryStatus.FAILED
                    && delivery.getStatus() != DeliveryStatus.RETURNED)
                    || canReassignFailedAttempt) {
                if (canReassignFailedAttempt) {
                    delivery.setStatus(DeliveryStatus.SCHEDULED);
                    delivery.setFailureReason(null);
                    delivery.setDeliveryDate(null);
                }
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
                : null;
        if (recipientUserId == null) return;
        notificationService.addNotification(type, title, message, relatedId, recipientUserId);
    }

    private void validatePreTripInspectionPassed(String routeId, String vehicleId) {
        if (inspectionRepository == null) return;
        if (routeId != null && !routeId.isBlank()) {
            inspectionRepository.findByRouteIdOrderByInspectedAtDesc(routeId).stream()
                    .findFirst()
                    .ifPresent(latest -> {
                        if (latest.getOverallStatus() == InspectionItemStatus.FAILED) {
                            throw new BusinessRuleException("Pre-trip vehicle inspection failed for this route. Resolve issues or report a breakdown before starting.");
                        }
                    });
        }
        if (vehicleId != null && !vehicleId.isBlank()) {
            inspectionRepository.findByVehicleIdOrderByInspectedAtDesc(vehicleId).stream()
                    .findFirst()
                    .ifPresent(latest -> {
                        if (latest.getOverallStatus() == InspectionItemStatus.FAILED) {
                            throw new BusinessRuleException("Latest pre-trip inspection failed for vehicle " + vehicleId + ". Resolve issues before starting route.");
                        }
                    });
        }
    }

    private void validateRouteStopsCompleted(Route route) {
        if (route.getStops() == null || route.getStops().isEmpty()) {
            return;
        }
        long incompleteStops = route.getStops().stream()
                .filter(s -> s.getStatus() != StopStatus.COMPLETED && s.getStatus() != StopStatus.SKIPPED)
                .count();
        if (incompleteStops > 0) {
            throw new BusinessRuleException("Cannot complete route while " + incompleteStops + " stop(s) remain incomplete. Complete or skip stops first.");
        }
    }

    private List<DriverRouteDTO> toDriverRouteDTOs(List<Route> routes, Driver driver) {
        if (routes == null || routes.isEmpty()) {
            return Collections.emptyList();
        }

        // Batch-load vehicles, shipments, deliveries, and customers to eliminate N+1 queries
        Set<String> vehicleIds = routes.stream()
                .map(Route::getVehicleId)
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toSet());
        Map<String, Vehicle> vehiclesById = vehicleIds.isEmpty() || vehicleRepository == null
                ? Collections.emptyMap()
                : vehicleRepository.findAllById(vehicleIds).stream()
                        .collect(Collectors.toMap(Vehicle::getId, v -> v, (a, b) -> a));

        Set<String> allShipmentIds = new LinkedHashSet<>();
        for (Route route : routes) {
            if (route.getShipmentIds() != null) allShipmentIds.addAll(route.getShipmentIds());
            if (route.getStops() != null) {
                route.getStops().stream()
                        .map(RouteStop::getShipmentId)
                        .filter(Objects::nonNull)
                        .forEach(allShipmentIds::add);
            }
        }

        Map<String, Shipment> shipmentsById = (!allShipmentIds.isEmpty() && shipmentRepository != null)
                ? shipmentRepository.findAllById(allShipmentIds).stream()
                        .collect(Collectors.toMap(Shipment::getId, s -> s, (a, b) -> a))
                : Collections.emptyMap();

        Map<String, Delivery> deliveriesByShipmentId = (!allShipmentIds.isEmpty() && deliveryRepository != null)
                ? deliveryRepository.findByShipmentIdIn(allShipmentIds).stream()
                        .filter(d -> d.getShipmentId() != null)
                        .collect(Collectors.toMap(Delivery::getShipmentId, d -> d, (a, b) -> a))
                : Collections.emptyMap();

        Set<String> customerIds = shipmentsById.values().stream()
                .map(Shipment::getCustomerId)
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toSet());
        Map<String, Customer> customersById = (!customerIds.isEmpty() && customerRepository != null)
                ? customerRepository.findAllById(customerIds).stream()
                        .collect(Collectors.toMap(Customer::getId, c -> c, (a, b) -> a))
                : Collections.emptyMap();

        return routes.stream()
                .map(route -> toDriverRouteDTO(route, driver, vehiclesById, shipmentsById, deliveriesByShipmentId, customersById))
                .collect(Collectors.toList());
    }

    private DriverRouteDTO toDriverRouteDTO(
            Route route,
            Driver driver,
            Map<String, Vehicle> vehiclesById,
            Map<String, Shipment> shipmentsById,
            Map<String, Delivery> deliveriesByShipmentId,
            Map<String, Customer> customersById
    ) {
        Vehicle vehicle = route.getVehicleId() != null ? vehiclesById.get(route.getVehicleId()) : null;

        List<DriverRouteDTO.ShipmentSummary> shipmentSummaries = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        if (route.getShipmentIds() != null) ids.addAll(route.getShipmentIds());
        if (route.getStops() != null) {
            route.getStops().stream()
                    .map(RouteStop::getShipmentId)
                    .filter(Objects::nonNull)
                    .forEach(ids::add);
        }
        for (String sid : ids) {
            Shipment s = shipmentsById.get(sid);
            if (s == null) continue;
            Delivery d = deliveriesByShipmentId.get(s.getId());
            Customer c = s.getCustomerId() != null ? customersById.get(s.getCustomerId()) : null;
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

    private void validateCreateStopRequests(List<StopRequest> rawStops) {
        if (rawStops == null) return;
        Set<String> seenShipmentIds = new HashSet<>();
        Set<Integer> seenSequences = new HashSet<>();
        for (int i = 0; i < rawStops.size(); i++) {
            StopRequest sr = rawStops.get(i);
            if (sr.getSequence() > 0 && !seenSequences.add(sr.getSequence())) {
                throw new com.fleetops.exception.ValidationException("Duplicate stop sequence number " + sr.getSequence() + " is not allowed.");
            }
            String sid = trimToNull(sr.getShipmentId());
            if (sid != null && !seenShipmentIds.add(sid.toUpperCase(Locale.ROOT))) {
                throw new BusinessRuleException("Duplicate shipment stop detected for shipment " + sid + ".");
            }
            boolean hasAddr = trimToNull(sr.getAddress()) != null;
            boolean hasCoords = hasValidCoords(sr.getLat(), sr.getLng());
            if (!hasAddr && !hasCoords) {
                throw new com.fleetops.exception.ValidationException("Delivery stop #" + (i + 1) + " must include a valid address or coordinates.");
            }
        }
    }

    private double calculateDistanceWithReturn(RouteStop origin, List<RouteStop> stops, RouteStop returnTerminal) {
        double d = calculateDistanceFromOrigin(origin, stops);
        if (returnTerminal != null && stops != null && !stops.isEmpty()) {
            RouteStop last = stops.get(stops.size() - 1);
            d += calculateDistance(last.getLat(), last.getLng(), returnTerminal.getLat(), returnTerminal.getLng());
        }
        return d;
    }

    /**
     * Nearest-Neighbor seed followed by 2-opt local swaps while preserving any pinned stop positions.
     */
    private List<RouteStop> optimizeStopsConstrained(
            RouteStop origin,
            List<RouteStop> stops,
            Set<Integer> pinnedIndices,
            RouteStop returnTerminal
    ) {
        if (stops.size() <= 2) {
            List<RouteStop> copy = new ArrayList<>(stops);
            for (int i = 0; i < copy.size(); i++) copy.get(i).setSequence(i + 1);
            return copy;
        }

        // Partition free stops and place them via nearest-neighbor while keeping pinned stops anchored at exact indices
        List<RouteStop> result = new ArrayList<>(Collections.nCopies(stops.size(), null));
        List<RouteStop> freePool = new ArrayList<>();
        for (int i = 0; i < stops.size(); i++) {
            if (pinnedIndices.contains(i)) {
                result.set(i, stops.get(i));
            } else {
                freePool.add(stops.get(i));
            }
        }

        RouteStop current = origin;
        for (int i = 0; i < result.size(); i++) {
            if (result.get(i) != null) {
                current = result.get(i);
                continue;
            }
            RouteStop nearest = null;
            double bestDist = Double.MAX_VALUE;
            for (RouteStop cand : freePool) {
                double d = calculateDistance(current.getLat(), current.getLng(), cand.getLat(), cand.getLng());
                if (d < bestDist) {
                    bestDist = d;
                    nearest = cand;
                }
            }
            if (nearest != null) {
                result.set(i, nearest);
                freePool.remove(nearest);
                current = nearest;
            }
        }

        // 2-opt pairwise swap improvement between non-pinned stop indices
        boolean improved = true;
        int guard = 0;
        double currentTotal = calculateDistanceWithReturn(origin, result, returnTerminal);
        while (improved && guard++ < 40) {
            improved = false;
            for (int i = 0; i < result.size() - 1; i++) {
                if (pinnedIndices.contains(i)) continue;
                for (int j = i + 1; j < result.size(); j++) {
                    if (pinnedIndices.contains(j)) continue;
                    // Only swap positions if no pinned index sits strictly inside (or swap elements directly if reversal crosses pin)
                    boolean hasPinnedBetween = false;
                    for (int k = i; k <= j; k++) {
                        if (pinnedIndices.contains(k)) {
                            hasPinnedBetween = true;
                            break;
                        }
                    }
                    List<RouteStop> candidate = new ArrayList<>(result);
                    if (hasPinnedBetween) {
                        Collections.swap(candidate, i, j);
                    } else {
                        for (int l = i, r = j; l < r; l++, r--) {
                            Collections.swap(candidate, l, r);
                        }
                    }
                    double candDist = calculateDistanceWithReturn(origin, candidate, returnTerminal);
                    if (candDist + 0.05 < currentTotal) {
                        result = candidate;
                        currentTotal = candDist;
                        improved = true;
                    }
                }
            }
        }

        for (int i = 0; i < result.size(); i++) {
            result.get(i).setSequence(i + 1);
        }
        return result;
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

    private record Coord(double lat, double lng) {}

    private boolean hasValidCoords(double lat, double lng) {
        return Double.isFinite(lat)
                && Double.isFinite(lng)
                && !(lat == 0.0 && lng == 0.0)
                && lat >= -90.0 && lat <= 90.0
                && lng >= -180.0 && lng <= 180.0;
    }

    private List<String> collectRouteShipmentIds(Route route) {
        Set<String> ids = new LinkedHashSet<>();
        if (route.getShipmentIds() != null) {
            route.getShipmentIds().stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .forEach(ids::add);
        }
        if (route.getStops() != null) {
            route.getStops().stream()
                    .map(RouteStop::getShipmentId)
                    .filter(s -> s != null && !s.isBlank())
                    .map(String::trim)
                    .forEach(ids::add);
        }
        return new ArrayList<>(ids);
    }

    private Map<String, Shipment> lockShipmentsInOrder(List<String> shipmentIds) {
        Map<String, Shipment> locked = new LinkedHashMap<>();
        if (shipmentRepository == null || shipmentIds == null || shipmentIds.isEmpty()) {
            return locked;
        }
        List<String> sortedIds = shipmentIds.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        for (String sid : sortedIds) {
            Shipment s = shipmentRepository.findByIdWithLock(sid)
                    .or(() -> shipmentRepository.findById(sid))
                    .orElse(null);
            if (s != null) {
                locked.put(sid, s);
            }
        }
        return locked;
    }

    private List<Coord> buildBaselineWaypoints(Route route) {
        List<Coord> points = new ArrayList<>();
        if (hasValidCoords(route.getOriginLat(), route.getOriginLng())) {
            points.add(new Coord(route.getOriginLat(), route.getOriginLng()));
        }
        boolean addedStopCoord = false;
        if (route.getStops() != null) {
            List<RouteStop> sortedStops = route.getStops().stream()
                    .sorted(Comparator.comparingInt(RouteStop::getSequence))
                    .collect(Collectors.toList());
            for (RouteStop stop : sortedStops) {
                if (hasValidCoords(stop.getLat(), stop.getLng())) {
                    points.add(new Coord(stop.getLat(), stop.getLng()));
                    addedStopCoord = true;
                }
            }
        }
        if (!addedStopCoord && hasValidCoords(route.getDestinationLat(), route.getDestinationLng())) {
            points.add(new Coord(route.getDestinationLat(), route.getDestinationLng()));
        }
        return points;
    }

    private void insertAtBestPosition(List<Coord> routePoints, Coord candidate) {
        if (routePoints.size() <= 1) {
            routePoints.add(candidate);
            return;
        }
        int bestIdx = routePoints.size();
        double bestDelta = Double.MAX_VALUE;
        for (int i = 1; i <= routePoints.size(); i++) {
            Coord prev = routePoints.get(i - 1);
            double delta;
            if (i < routePoints.size()) {
                Coord next = routePoints.get(i);
                delta = calculateDistance(prev.lat(), prev.lng(), candidate.lat(), candidate.lng())
                        + calculateDistance(candidate.lat(), candidate.lng(), next.lat(), next.lng())
                        - calculateDistance(prev.lat(), prev.lng(), next.lat(), next.lng());
            } else {
                delta = calculateDistance(prev.lat(), prev.lng(), candidate.lat(), candidate.lng());
            }
            if (delta < bestDelta) {
                bestDelta = delta;
                bestIdx = i;
            }
        }
        routePoints.add(bestIdx, candidate);
    }

    private double computePolylineDistanceKm(List<Coord> points) {
        if (points == null || points.size() < 2) return 0.0;
        double sum = 0.0;
        for (int i = 0; i < points.size() - 1; i++) {
            sum += calculateDistance(points.get(i).lat(), points.get(i).lng(), points.get(i + 1).lat(), points.get(i + 1).lng());
        }
        return Math.round(sum * 100.0) / 100.0;
    }

    private double pointToSegmentDistanceKm(double pLat, double pLng, double aLat, double aLng, double bLat, double bLng) {
        if (aLat == bLat && aLng == bLng) {
            return calculateDistance(pLat, pLng, aLat, aLng);
        }
        double cosLat = Math.cos(Math.toRadians((aLat + bLat) / 2.0));
        double ax = aLng * cosLat;
        double ay = aLat;
        double bx = bLng * cosLat;
        double by = bLat;
        double px = pLng * cosLat;
        double py = pLat;
        double dx = bx - ax;
        double dy = by - ay;
        double lenSq = dx * dx + dy * dy;
        double t = lenSq > 0.0 ? Math.max(0.0, Math.min(1.0, ((px - ax) * dx + (py - ay) * dy) / lenSq)) : 0.0;
        double projLat = aLat + t * (bLat - aLat);
        double projLng = aLng + t * (bLng - aLng);
        return calculateDistance(pLat, pLng, projLat, projLng);
    }

    private double minCorridorDeviationKm(List<Coord> baseline, double pLat, double pLng) {
        if (baseline == null || baseline.isEmpty()) return Double.MAX_VALUE;
        if (baseline.size() == 1) {
            return calculateDistance(pLat, pLng, baseline.get(0).lat(), baseline.get(0).lng());
        }
        double minDist = Double.MAX_VALUE;
        for (int i = 0; i < baseline.size() - 1; i++) {
            double dist = pointToSegmentDistanceKm(
                    pLat, pLng,
                    baseline.get(i).lat(), baseline.get(i).lng(),
                    baseline.get(i + 1).lat(), baseline.get(i + 1).lng()
            );
            if (dist < minDist) {
                minDist = dist;
            }
        }
        return minDist;
    }

    private RouteCompatibilityDtos.RouteCompatibilityItem evaluateSingleRouteCompatibility(
            Route route,
            List<Shipment> selectedShipments,
            Map<String, Vehicle> vehiclesById,
            LocalDate today
    ) {
        List<String> existingIds = collectRouteShipmentIds(route);
        Set<String> existingSet = new HashSet<>(existingIds);
        List<Shipment> addedShipments = selectedShipments.stream()
                .filter(s -> s != null && !existingSet.contains(s.getId()))
                .collect(Collectors.toList());

        List<Coord> baseline = buildBaselineWaypoints(route);
        double existingDist = computePolylineDistanceKm(baseline);
        if (existingDist <= 0.0 && route.getTotalDistanceKm() > 0.0) {
            existingDist = Math.round(route.getTotalDistanceKm() * 100.0) / 100.0;
        }

        boolean hasInvalidShipmentCoord = false;
        double maxDeviationKm = 0.0;
        List<Coord> validAddedCoords = new ArrayList<>();
        for (Shipment s : addedShipments) {
            if (!hasValidCoords(s.getDeliveryLat(), s.getDeliveryLng())) {
                hasInvalidShipmentCoord = true;
            } else {
                validAddedCoords.add(new Coord(s.getDeliveryLat(), s.getDeliveryLng()));
                if (!baseline.isEmpty()) {
                    double dev = minCorridorDeviationKm(baseline, s.getDeliveryLat(), s.getDeliveryLng());
                    if (dev > maxDeviationKm) {
                        maxDeviationKm = dev;
                    }
                }
            }
        }

        double updatedDist = existingDist;
        double additionalDist = 0.0;
        if (!baseline.isEmpty() && !validAddedCoords.isEmpty()) {
            List<Coord> combined = new ArrayList<>(baseline);
            for (Coord nextCoord : validAddedCoords) {
                insertAtBestPosition(combined, nextCoord);
            }
            updatedDist = computePolylineDistanceKm(combined);
            additionalDist = Math.max(0.0, Math.round((updatedDist - existingDist) * 100.0) / 100.0);
        }

        double addedWeightKg = addedShipments.stream().mapToDouble(Shipment::getWeightKg).sum();
        double addedVolumeM3 = addedShipments.stream().mapToDouble(Shipment::getVolumeM3).sum();
        Vehicle v = route.getVehicleId() != null ? vehiclesById.get(route.getVehicleId()) : null;
        Double remainingWeightKg = null;
        Double remainingVolumeM3 = null;
        boolean weightExceeded = false;
        boolean volumeExceeded = false;
        if (v != null) {
            double projectedW = v.getCurrentWeightKg() + addedWeightKg;
            double projectedV = v.getCurrentVolumeM3() + addedVolumeM3;
            remainingWeightKg = v.getMaxWeightKg() > 0 ? Math.max(0.0, Math.round((v.getMaxWeightKg() - projectedW) * 10.0) / 10.0) : null;
            remainingVolumeM3 = v.getMaxVolumeM3() > 0 ? Math.max(0.0, Math.round((v.getMaxVolumeM3() - projectedV) * 100.0) / 100.0) : null;
            weightExceeded = v.getMaxWeightKg() > 0 && projectedW > v.getMaxWeightKg();
            volumeExceeded = v.getMaxVolumeM3() > 0 && projectedV > v.getMaxVolumeM3();
        }

        List<String> reasons = new ArrayList<>();
        RouteCompatibilityDtos.CompatibilityStatus compatStatus;
        boolean compatible = true;
        boolean selectable = true;

        if (route.getStatus() == RouteStatus.COMPLETED) {
            compatStatus = RouteCompatibilityDtos.CompatibilityStatus.ROUTE_COMPLETED;
            compatible = false;
            selectable = false;
            reasons.add("Route is COMPLETED and locked from further shipment assignments.");
        } else if (route.getStatus() == RouteStatus.CANCELLED) {
            compatStatus = RouteCompatibilityDtos.CompatibilityStatus.ROUTE_CANCELLED;
            compatible = false;
            selectable = false;
            reasons.add("Route is CANCELLED and cannot be modified.");
        } else if (weightExceeded || volumeExceeded) {
            compatStatus = RouteCompatibilityDtos.CompatibilityStatus.FULL_CAPACITY;
            compatible = false;
            selectable = false;
            if (weightExceeded) {
                reasons.add(String.format(Locale.ROOT, "Exceeds %s weight capacity (%.1f kg > %.1f kg).",
                        v.getRegistrationNumber(), v.getCurrentWeightKg() + addedWeightKg, v.getMaxWeightKg()));
            }
            if (volumeExceeded) {
                reasons.add(String.format(Locale.ROOT, "Exceeds %s volume capacity (%.2f m3 > %.2f m3).",
                        v.getRegistrationNumber(), v.getCurrentVolumeM3() + addedVolumeM3, v.getMaxVolumeM3()));
            }
        } else if (baseline.isEmpty()) {
            compatStatus = RouteCompatibilityDtos.CompatibilityStatus.INVALID_LOCATION_DATA;
            compatible = false;
            selectable = false;
            reasons.add("Route has missing or invalid (0, 0) origin/stop coordinates.");
        } else if (hasInvalidShipmentCoord) {
            compatStatus = RouteCompatibilityDtos.CompatibilityStatus.INVALID_LOCATION_DATA;
            compatible = false;
            selectable = false;
            reasons.add("One or more selected shipments lack valid delivery coordinates (0, 0).");
        } else if (!addedShipments.isEmpty()
                && (maxDeviationKm > 120.0 || (existingDist > 20.0 && additionalDist > Math.max(180.0, existingDist * 0.85)))) {
            compatStatus = RouteCompatibilityDtos.CompatibilityStatus.INCOMPATIBLE;
            compatible = false;
            selectable = false;
            reasons.add(String.format(Locale.ROOT,
                    "Selected stops deviate %.0f km from this corridor (+%.0f km added travel). Create a new route or select a corridor near these drops.",
                    maxDeviationKm, additionalDist));
        } else {
            boolean geoWarn = !addedShipments.isEmpty()
                    && (maxDeviationKm > 55.0 || (existingDist > 20.0 && additionalDist > Math.max(75.0, existingDist * 0.35)));
            boolean pastPlanned = route.getStatus() == RouteStatus.PLANNED
                    && route.getScheduledDate() != null
                    && route.getScheduledDate().isBefore(today);

            if (route.getStatus() == RouteStatus.ACTIVE
                    && route.getScheduledDate() != null
                    && route.getScheduledDate().isBefore(today)) {
                reasons.add("Active route in progress (started " + route.getScheduledDate() + ").");
            }
            if (geoWarn) {
                reasons.add(String.format(Locale.ROOT,
                        "Adds ~%.0f km extra travel (%.0f km off baseline corridor).",
                        additionalDist, maxDeviationKm));
            }
            if (pastPlanned) {
                compatStatus = RouteCompatibilityDtos.CompatibilityStatus.PAST_SCHEDULED_DATE;
                reasons.add(0, "Scheduled date (" + route.getScheduledDate() + ") is in the past; dispatching reschedules it to today (" + today + ").");
            } else if (geoWarn) {
                compatStatus = RouteCompatibilityDtos.CompatibilityStatus.COMPATIBLE_WITH_WARNING;
            } else {
                compatStatus = RouteCompatibilityDtos.CompatibilityStatus.COMPATIBLE;
                reasons.add(addedShipments.isEmpty()
                        ? "Selected shipments are already assigned to this route."
                        : String.format(Locale.ROOT,
                                "Aligns with corridor within %.0f km (+%.0f km estimated distance).",
                                maxDeviationKm, additionalDist));
            }
        }

        String resolvedDest = trimToNull(route.getDestinationAddress());
        if (resolvedDest == null && route.getStops() != null && !route.getStops().isEmpty()) {
            resolvedDest = route.getStops().get(route.getStops().size() - 1).getAddress();
        }

        return RouteCompatibilityDtos.RouteCompatibilityItem.builder()
                .routeId(route.getId())
                .routeName(route.getName())
                .routeStatus(route.getStatus() != null ? route.getStatus().name() : null)
                .originName(route.getOriginName())
                .originAddress(route.getOriginAddress() != null ? route.getOriginAddress() : route.getOriginName())
                .destinationAddress(resolvedDest)
                .scheduledDate(route.getScheduledDate())
                .compatibilityStatus(compatStatus)
                .compatible(compatible)
                .selectable(selectable)
                .summaryReason(reasons.isEmpty() ? "" : reasons.get(0))
                .reasons(reasons)
                .existingShipmentCount(existingIds.size())
                .additionalShipmentCount(addedShipments.size())
                .existingStopCount(route.getStops() != null ? route.getStops().size() : 0)
                .existingDistanceKm(Math.round(existingDist * 100.0) / 100.0)
                .additionalDistanceKm(additionalDist)
                .updatedTotalDistanceKm(Math.round(updatedDist * 100.0) / 100.0)
                .maxCorridorDeviationKm(Math.round(maxDeviationKm * 10.0) / 10.0)
                .remainingWeightKg(remainingWeightKg)
                .remainingVolumeM3(remainingVolumeM3)
                .build();
    }

    private void validateNewShipmentsCompatibilityForExistingRoute(
            Route route,
            List<String> newlyAddedIds,
            Map<String, Shipment> lockedShipments
    ) {
        if (newlyAddedIds == null || newlyAddedIds.isEmpty()) {
            return;
        }
        List<Coord> baseline = buildBaselineWaypoints(route);
        if (baseline.isEmpty()) {
            return;
        }
        List<Shipment> newlyAdded = newlyAddedIds.stream()
                .map(lockedShipments::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (newlyAdded.isEmpty()) {
            return;
        }

        RouteCompatibilityDtos.RouteCompatibilityItem check = evaluateSingleRouteCompatibility(
                route, newlyAdded, Collections.emptyMap(), LocalDate.now()
        );
        if (check.getCompatibilityStatus() == RouteCompatibilityDtos.CompatibilityStatus.INVALID_LOCATION_DATA
                || check.getCompatibilityStatus() == RouteCompatibilityDtos.CompatibilityStatus.INCOMPATIBLE) {
            throw new BusinessRuleException(
                    "Cannot attach shipments to route \"" + (route.getName() != null ? route.getName() : route.getId())
                            + "\": " + check.getSummaryReason()
            );
        }
    }

    private void mergeAndApplyStopsOnAssign(
            Route route,
            AssignRouteRequest request,
            List<String> nextShipmentIds,
            Map<String, Shipment> lockedShipments
    ) {
        List<RouteStop> existingStops = route.getStops() != null ? new ArrayList<>(route.getStops()) : new ArrayList<>();
        Map<String, RouteStop> existingStopByShipmentId = new LinkedHashMap<>();
        for (RouteStop stop : existingStops) {
            if (stop.getShipmentId() != null && !stop.getShipmentId().isBlank()) {
                existingStopByShipmentId.putIfAbsent(stop.getShipmentId().trim(), stop);
            }
        }

        List<RouteStop> resolvedStops;
        if (request.getStops() != null && !request.getStops().isEmpty()) {
            resolvedStops = new ArrayList<>();
            Set<String> seenStopShipmentIds = new LinkedHashSet<>();
            int seq = 1;
            for (StopRequest sr : request.getStops()) {
                String sid = trimToNull(sr.getShipmentId());
                if (sid != null && !seenStopShipmentIds.add(sid)) {
                    continue;
                }
                RouteStop prior = sid != null ? existingStopByShipmentId.get(sid) : null;
                String city = trimToNull(sr.getCity());
                if (city == null && sr.getAddress() != null) {
                    city = extractCity(sr.getAddress());
                }
                resolvedStops.add(RouteStop.builder()
                        .sequence(seq++)
                        .address(sr.getAddress() != null ? sr.getAddress() : (prior != null ? prior.getAddress() : null))
                        .city(city != null ? city : (prior != null ? prior.getCity() : null))
                        .lat(hasValidCoords(sr.getLat(), sr.getLng()) ? sr.getLat() : (prior != null ? prior.getLat() : 0.0))
                        .lng(hasValidCoords(sr.getLat(), sr.getLng()) ? sr.getLng() : (prior != null ? prior.getLng() : 0.0))
                        .shipmentId(sid)
                        .estimatedArrival(sr.getEstimatedArrival() != null ? sr.getEstimatedArrival() : (prior != null ? prior.getEstimatedArrival() : null))
                        .actualArrival(prior != null ? prior.getActualArrival() : null)
                        .status(prior != null && prior.getStatus() != null ? prior.getStatus() : (sr.getStatus() != null ? sr.getStatus() : StopStatus.PENDING))
                        .notes(sr.getNotes() != null ? sr.getNotes() : (prior != null ? prior.getNotes() : null))
                        .build());
            }
            for (String sid : nextShipmentIds) {
                if (!seenStopShipmentIds.contains(sid)) {
                    RouteStop extra = buildStopFromExistingOrShipment(seq, sid, existingStopByShipmentId.get(sid), lockedShipments.get(sid));
                    if (extra != null) {
                        resolvedStops.add(extra);
                        seenStopShipmentIds.add(sid);
                        seq++;
                    }
                }
            }
        } else {
            resolvedStops = new ArrayList<>(existingStops);
            Set<String> seenStopShipmentIds = new LinkedHashSet<>(existingStopByShipmentId.keySet());
            int seq = resolvedStops.size() + 1;
            for (String sid : nextShipmentIds) {
                if (!seenStopShipmentIds.contains(sid)) {
                    RouteStop appended = buildStopFromExistingOrShipment(seq, sid, null, lockedShipments.get(sid));
                    if (appended != null) {
                        resolvedStops.add(appended);
                        seenStopShipmentIds.add(sid);
                        seq++;
                    }
                }
            }
            for (int i = 0; i < resolvedStops.size(); i++) {
                resolvedStops.get(i).setSequence(i + 1);
            }
        }

        if (!resolvedStops.isEmpty()) {
            replaceRouteStopsSafely(route, resolvedStops);
            RouteStop lastStop = resolvedStops.get(resolvedStops.size() - 1);
            if (lastStop.getAddress() != null && !lastStop.getAddress().isBlank()) {
                route.setDestinationAddress(lastStop.getAddress());
            }
            if (hasValidCoords(lastStop.getLat(), lastStop.getLng())) {
                route.setDestinationLat(lastStop.getLat());
                route.setDestinationLng(lastStop.getLng());
            }
        }
    }

    private void replaceRouteStopsSafely(Route route, List<RouteStop> newStops) {
        if (route.getStops() == null) {
            route.setStops(new ArrayList<>(newStops));
            return;
        }
        route.getStops().clear();
        if (entityManager != null) {
            // Execute orphan DELETEs before INSERTing new stops so UNIQUE(route_id, sequence) is never violated
            entityManager.flush();
        }
        route.getStops().addAll(newStops);
    }

    private RouteStop buildStopFromExistingOrShipment(int sequence, String sid, RouteStop prior, Shipment shipment) {
        if (prior != null) {
            return RouteStop.builder()
                    .sequence(sequence)
                    .address(prior.getAddress())
                    .city(prior.getCity())
                    .lat(prior.getLat())
                    .lng(prior.getLng())
                    .shipmentId(sid)
                    .estimatedArrival(prior.getEstimatedArrival())
                    .actualArrival(prior.getActualArrival())
                    .status(prior.getStatus() != null ? prior.getStatus() : StopStatus.PENDING)
                    .notes(prior.getNotes())
                    .build();
        }
        if (shipment == null || (trimToNull(shipment.getDeliveryAddress()) == null
                && !hasValidCoords(shipment.getDeliveryLat(), shipment.getDeliveryLng()))) {
            return null;
        }
        return RouteStop.builder()
                .sequence(sequence)
                .address(shipment.getDeliveryAddress())
                .city(extractCity(shipment.getDeliveryAddress()))
                .lat(shipment.getDeliveryLat())
                .lng(shipment.getDeliveryLng())
                .shipmentId(sid)
                .status(StopStatus.PENDING)
                .notes(shipment.getCustomerName() != null ? "Drop for " + shipment.getCustomerName() : null)
                .build();
    }

    private void recalculateAssignedRouteMetrics(Route route, AssignRouteRequest request) {
        if (request.getTotalDistanceKm() != null && request.getTotalDistanceKm() > 0) {
            route.setTotalDistanceKm(Math.round(request.getTotalDistanceKm() * 100.0) / 100.0);
        } else {
            double computed = calculateRouteDistance(route.getOriginLat(), route.getOriginLng(), route.getStops());
            if (computed > 0) {
                route.setTotalDistanceKm(Math.round(computed * 100.0) / 100.0);
            }
        }
        if (request.getEstimatedDurationMin() != null && request.getEstimatedDurationMin() > 0) {
            route.setEstimatedDurationMin(request.getEstimatedDurationMin());
        } else if (route.getTotalDistanceKm() > 0) {
            route.setEstimatedDurationMin(Math.max(15, (int) Math.round(route.getTotalDistanceKm() * 1.6)));
        }
    }
}
