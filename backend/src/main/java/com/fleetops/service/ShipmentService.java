package com.fleetops.service;

import com.fleetops.dto.CreateShipmentRequest;
import com.fleetops.dto.UpdateShipmentRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.CustomerRepository;
import com.fleetops.repository.DeliveryRepository;
import com.fleetops.repository.RouteRepository;
import com.fleetops.repository.ShipmentHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ShipmentService {

    private final ShipmentRepository repository;
    private final CustomerRepository customerRepository;
    private final DeliveryRepository deliveryRepository;
    private final RouteRepository routeRepository;
    private final ShipmentHistoryRepository historyRepository;
    private final NotificationService notificationService;
    private final VehicleService vehicleService;
    private final DriverService driverService;
    private final AuditLogService auditLogService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private DashboardEventService dashboardEventService;

    private static final Map<ShipmentStatus, Set<ShipmentStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(ShipmentStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(ShipmentStatus.PENDING, EnumSet.of(ShipmentStatus.SCHEDULED, ShipmentStatus.ASSIGNED, ShipmentStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.SCHEDULED, EnumSet.of(ShipmentStatus.ASSIGNED, ShipmentStatus.PENDING, ShipmentStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.ASSIGNED, EnumSet.of(ShipmentStatus.IN_TRANSIT, ShipmentStatus.PENDING, ShipmentStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.IN_TRANSIT, EnumSet.of(ShipmentStatus.OUT_FOR_DELIVERY, ShipmentStatus.DELAYED));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.OUT_FOR_DELIVERY, EnumSet.of(ShipmentStatus.DELIVERED, ShipmentStatus.FAILED_DELIVERY));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.DELAYED, EnumSet.of(ShipmentStatus.IN_TRANSIT, ShipmentStatus.PENDING, ShipmentStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.FAILED_DELIVERY, EnumSet.of(ShipmentStatus.RETURNED, ShipmentStatus.IN_TRANSIT, ShipmentStatus.PENDING));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.DELIVERED, EnumSet.noneOf(ShipmentStatus.class));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.CANCELLED, EnumSet.noneOf(ShipmentStatus.class));
        ALLOWED_TRANSITIONS.put(ShipmentStatus.RETURNED, EnumSet.noneOf(ShipmentStatus.class));
    }

    public Set<ShipmentStatus> getAllowedTransitions(ShipmentStatus currentStatus) {
        if (currentStatus == null) return Collections.emptySet();
        return ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Collections.emptySet());
    }

    @Transactional(readOnly = true)
    public List<Shipment> getAll(ShipmentStatus status, String driverId, String vehicleId, String customerId, ShipmentPriority priority) {
        Specification<Shipment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (driverId != null && !driverId.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("driverId")), driverId.trim().toLowerCase()));
            }
            if (vehicleId != null && !vehicleId.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("vehicleId")), vehicleId.trim().toLowerCase()));
            }
            if (customerId != null && !customerId.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("customerId")), customerId.trim().toLowerCase()));
            }
            if (priority != null) {
                predicates.add(cb.equal(root.get("priority"), priority));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return repository.findAll(spec, Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    public Shipment getById(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with ID: " + id));
    }

    public Shipment create(CreateShipmentRequest request, String createdBy) {
        String custName = request.getCustomerName();
        if ((custName == null || custName.isBlank()) && request.getCustomerId() != null) {
            Customer c = customerRepository.findById(request.getCustomerId()).orElse(null);
            if (c != null) {
                custName = c.getName();
            }
        }

        Shipment shipment = Shipment.builder()
                .id("SH-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .customerId(request.getCustomerId())
                .customerName(custName != null ? custName : "Walk-in Customer")
                .pickupAddress(request.getPickupAddress())
                .pickupLat(request.getPickupLat())
                .pickupLng(request.getPickupLng())
                .deliveryAddress(request.getDeliveryAddress())
                .deliveryLat(request.getDeliveryLat())
                .deliveryLng(request.getDeliveryLng())
                .packageDescription(request.getPackageDescription())
                .weightKg(request.getWeightKg())
                .volumeM3(request.getVolumeM3())
                .quantity(request.getQuantity() > 0 ? request.getQuantity() : 1)
                .priority(request.getPriority() != null ? request.getPriority() : ShipmentPriority.STANDARD)
                .status(ShipmentStatus.PENDING)
                .expectedDeliveryDate(request.getExpectedDeliveryDate())
                .warehouseId(request.getWarehouseId())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .createdBy(createdBy != null ? createdBy : "SYSTEM")
                .notes(request.getNotes())
                .build();

        Shipment saved = repository.save(shipment);

        // Record initial history
        recordHistory(saved.getId(), null, ShipmentStatus.PENDING, "Shipment created", createdBy);

        // Create notification
        notificationService.addNotification(
                NotificationType.NEW_SHIPMENT,
                "New Shipment Created",
                "Shipment " + saved.getId() + " created for " + saved.getCustomerName(),
                saved.getId(),
                null
        );

        auditLogService.recordCurrent("SHIPMENT_CREATED", "SHIPMENT", saved.getId(),
                "Shipment created for customer " + saved.getCustomerName() + " (" + saved.getWeightKg() + " kg, " + saved.getVolumeM3() + " m3)");

        return saved;
    }

    public Shipment update(String id, UpdateShipmentRequest request) {
        Shipment shipment = getById(id);

        double oldWeight = shipment.getWeightKg();
        double oldVolume = shipment.getVolumeM3();
        double nextWeight = request.getWeightKg() > 0 ? request.getWeightKg() : oldWeight;
        double nextVolume = request.getVolumeM3() > 0 ? request.getVolumeM3() : oldVolume;

        if (shipment.getVehicleId() != null && !shipment.getVehicleId().isBlank()
                && shipment.getStatus() != ShipmentStatus.DELIVERED
                && shipment.getStatus() != ShipmentStatus.CANCELLED
                && shipment.getStatus() != ShipmentStatus.RETURNED
                && (Double.compare(nextWeight, oldWeight) != 0 || Double.compare(nextVolume, oldVolume) != 0)) {
            vehicleService.adjustAllocatedLoad(
                    shipment.getVehicleId(),
                    nextWeight - oldWeight,
                    nextVolume - oldVolume
            );
        }

        if (request.getCustomerId() != null) shipment.setCustomerId(request.getCustomerId());
        if (request.getCustomerName() != null) shipment.setCustomerName(request.getCustomerName());
        if (request.getPickupAddress() != null) shipment.setPickupAddress(request.getPickupAddress());
        if (request.getPickupLat() != 0) shipment.setPickupLat(request.getPickupLat());
        if (request.getPickupLng() != 0) shipment.setPickupLng(request.getPickupLng());
        if (request.getDeliveryAddress() != null) shipment.setDeliveryAddress(request.getDeliveryAddress());
        if (request.getDeliveryLat() != 0) shipment.setDeliveryLat(request.getDeliveryLat());
        if (request.getDeliveryLng() != 0) shipment.setDeliveryLng(request.getDeliveryLng());
        if (request.getPackageDescription() != null) shipment.setPackageDescription(request.getPackageDescription());
        if (request.getWeightKg() > 0) shipment.setWeightKg(request.getWeightKg());
        if (request.getVolumeM3() > 0) shipment.setVolumeM3(request.getVolumeM3());
        if (request.getQuantity() > 0) shipment.setQuantity(request.getQuantity());
        if (request.getPriority() != null) shipment.setPriority(request.getPriority());
        if (request.getExpectedDeliveryDate() != null) shipment.setExpectedDeliveryDate(request.getExpectedDeliveryDate());
        if (request.getWarehouseId() != null) shipment.setWarehouseId(request.getWarehouseId());
        if (request.getNotes() != null) shipment.setNotes(request.getNotes());

        shipment.setUpdatedAt(LocalDateTime.now());
        Shipment saved = repository.save(shipment);
        auditLogService.recordCurrent("SHIPMENT_UPDATED", "SHIPMENT", saved.getId(), "Shipment details updated");
        return saved;
    }

    public Shipment updateStatus(String id, ShipmentStatus newStatus, String remarks, String updatedBy) {
        Shipment shipment = getById(id);
        ShipmentStatus currentStatus = shipment.getStatus();

        if (currentStatus == newStatus) {
            return shipment;
        }

        Set<ShipmentStatus> allowed = ALLOWED_TRANSITIONS.get(currentStatus);
        if (allowed == null || !allowed.contains(newStatus)) {
            throw new BusinessRuleException("Invalid status transition from " + currentStatus + " to " + newStatus);
        }

        String previousVehicleId = shipment.getVehicleId();
        String previousDriverId = shipment.getDriverId();
        String previousRouteId = shipment.getRouteId();

        shipment.setStatus(newStatus);
        shipment.setUpdatedAt(LocalDateTime.now());
        if (newStatus == ShipmentStatus.CANCELLED || newStatus == ShipmentStatus.PENDING || newStatus == ShipmentStatus.RETURNED) {
            shipment.setDriverId(null);
            shipment.setVehicleId(null);
            shipment.setRouteId(null);
        }
        repository.save(shipment);

        Delivery linkedDelivery = deliveryRepository.findByShipmentId(shipment.getId()).orElse(null);
        boolean alreadyReleasedByProof = linkedDelivery != null
                && linkedDelivery.getStatus() == DeliveryStatus.DELIVERED
                && newStatus == ShipmentStatus.DELIVERED;

        syncDeliveryStatus(shipment, newStatus, remarks, linkedDelivery);
        recordHistory(shipment.getId(), currentStatus, newStatus, remarks, updatedBy);

        // Release vehicle & driver capacity cleanly when cancelled, returned, returned to queue, or directly completed outside POD
        if ((newStatus == ShipmentStatus.CANCELLED || newStatus == ShipmentStatus.PENDING || newStatus == ShipmentStatus.RETURNED)
                || (newStatus == ShipmentStatus.DELIVERED && !alreadyReleasedByProof)) {
            if (previousVehicleId != null && !previousVehicleId.isBlank()) {
                vehicleService.releaseShipment(previousVehicleId, shipment.getWeightKg(), shipment.getVolumeM3());
            }
            if (previousDriverId != null && !previousDriverId.isBlank()) {
                driverService.release(previousDriverId, shipment.getId());
            }
            if (newStatus != ShipmentStatus.DELIVERED && previousRouteId != null && !previousRouteId.isBlank()) {
                routeRepository.findById(previousRouteId).ifPresent(route -> {
                    boolean changed = false;
                    if (route.getShipmentIds() != null && route.getShipmentIds().removeIf(sid -> shipment.getId().equalsIgnoreCase(sid))) {
                        changed = true;
                    }
                    if (route.getStops() != null) {
                        for (RouteStop st : route.getStops()) {
                            if (shipment.getId().equalsIgnoreCase(st.getShipmentId())) {
                                st.setShipmentId(null);
                                changed = true;
                            }
                        }
                    }
                    if (changed) {
                        route.setUpdatedAt(LocalDateTime.now());
                        routeRepository.save(route);
                    }
                });
            }
        }

        if (newStatus == ShipmentStatus.DELAYED) {
            notificationService.addNotification(
                    NotificationType.SHIPMENT_DELAYED,
                    "Shipment Delayed",
                    "Shipment " + shipment.getId() + " is delayed. Reason: " + (remarks != null ? remarks : "Unforeseen traffic"),
                    shipment.getId(),
                    null
            );
        } else if (newStatus == ShipmentStatus.FAILED_DELIVERY) {
            notificationService.addNotification(
                    NotificationType.SHIPMENT_DELAYED,
                    "Delivery Failed",
                    "Shipment " + shipment.getId() + " delivery failed. Reason: " + (remarks != null && !remarks.isBlank() ? remarks : "Driver reported failed delivery"),
                    shipment.getId(),
                    null
            );
        } else if (newStatus == ShipmentStatus.IN_TRANSIT || newStatus == ShipmentStatus.OUT_FOR_DELIVERY) {
            notificationService.addNotification(
                    NotificationType.SHIPMENT_STATUS_UPDATED,
                    "Shipment Status Updated",
                    "Shipment " + shipment.getId() + " is now " + newStatus.name().replace('_', ' '),
                    shipment.getId(),
                    null
            );
        } else if (newStatus == ShipmentStatus.DELIVERED) {
            notificationService.addNotification(
                    NotificationType.DELIVERY_COMPLETED,
                    "Delivery Completed",
                    "Shipment " + shipment.getId() + " has been successfully delivered",
                    shipment.getId(),
                    null
            );
        }

        if (auditLogService != null) {
            auditLogService.recordCurrent("SHIPMENT_STATUS_UPDATED", "SHIPMENT", shipment.getId(),
                    "Status changed from " + currentStatus + " to " + newStatus + (remarks != null && !remarks.isBlank() ? " (" + remarks + ")" : ""));
        }
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("SHIPMENT_UPDATED", shipment.getId());
        }

        return shipment;
    }

    private void syncDeliveryStatus(Shipment shipment, ShipmentStatus status, String remarks, Delivery existingDelivery) {
        Delivery delivery = existingDelivery != null
                ? existingDelivery
                : deliveryRepository.findByShipmentId(shipment.getId()).orElse(null);
        if (delivery == null) {
            return;
        }
        if (status == ShipmentStatus.CANCELLED || status == ShipmentStatus.PENDING) {
            if (delivery.getStatus() != DeliveryStatus.DELIVERED
                    && delivery.getStatus() != DeliveryStatus.FAILED
                    && delivery.getStatus() != DeliveryStatus.RETURNED) {
                delivery.setDriverId(null);
                delivery.setVehicleId(null);
                delivery.setRouteId(null);
                delivery.setStatus(status == ShipmentStatus.CANCELLED ? DeliveryStatus.RETURNED : DeliveryStatus.SCHEDULED);
                if (remarks != null && !remarks.isBlank()) {
                    delivery.setRemarks(remarks);
                }
                deliveryRepository.save(delivery);
            }
            return;
        }

        DeliveryStatus deliveryStatus = switch (status) {
            case IN_TRANSIT -> DeliveryStatus.IN_TRANSIT;
            case OUT_FOR_DELIVERY -> DeliveryStatus.OUT_FOR_DELIVERY;
            case DELIVERED -> DeliveryStatus.DELIVERED;
            case FAILED_DELIVERY -> DeliveryStatus.FAILED;
            case RETURNED -> DeliveryStatus.RETURNED;
            default -> null;
        };
        if (deliveryStatus == null) {
            return;
        }

        delivery.setStatus(deliveryStatus);
        if (remarks != null && !remarks.isBlank()) {
            delivery.setRemarks(remarks);
        }
        if (deliveryStatus == DeliveryStatus.FAILED) {
            delivery.setFailureReason(remarks != null && !remarks.isBlank() ? remarks : "Delivery failed");
        }
        if (deliveryStatus == DeliveryStatus.DELIVERED && delivery.getDeliveryDate() == null) {
            delivery.setDeliveryDate(LocalDateTime.now());
        }
        deliveryRepository.save(delivery);
    }

    public Shipment assign(String shipmentId, String driverId, String vehicleId, String routeId) {
        Shipment shipment = getById(shipmentId);
        if (shipment.getStatus() == ShipmentStatus.DELIVERED
                || shipment.getStatus() == ShipmentStatus.CANCELLED
                || shipment.getStatus() == ShipmentStatus.RETURNED) {
            throw new BusinessRuleException("Cannot assign resources to shipment in terminal status: " + shipment.getStatus());
        }
        Driver driver = driverService.getById(driverId);
        Vehicle vehicle = vehicleService.getById(vehicleId);

        if (driver.getVerificationStatus() != null
                && driver.getVerificationStatus() != DriverVerificationStatus.VERIFIED) {
            throw new BusinessRuleException("Driver " + driver.getName() + " is not verified for assignments (" + driver.getVerificationStatus() + ").");
        }
        if (driver.getLicenseExpiry() != null && !driver.getLicenseExpiry().isAfter(java.time.LocalDate.now())) {
            throw new BusinessRuleException("Driver " + driver.getName() + " has an expired license (" + driver.getLicenseExpiry() + ").");
        }
        if (driver.getStatus() == DriverStatus.ON_LEAVE || driver.getStatus() == DriverStatus.INACTIVE) {
            throw new BusinessRuleException("Driver " + driver.getName() + " is currently " + driver.getStatus() + " and cannot be assigned.");
        }

        // If reassigning from an old driver or vehicle, release previous allocations cleanly
        String oldDriverId = shipment.getDriverId();
        String oldVehicleId = shipment.getVehicleId();

        if (oldVehicleId != null && !oldVehicleId.equalsIgnoreCase(vehicle.getId())) {
            vehicleService.releaseShipment(oldVehicleId, shipment.getWeightKg(), shipment.getVolumeM3());
            // Clear stale vehicleId before confirmAllocation so capacity is never released twice
            shipment.setVehicleId(null);
        }
        if (oldDriverId != null && !oldDriverId.equalsIgnoreCase(driver.getId())) {
            driverService.release(oldDriverId, shipment.getId());
        }

        // Check vehicle capacity only if not already allocated to this exact vehicle
        boolean alreadyOnVehicle = oldVehicleId != null && oldVehicleId.equalsIgnoreCase(vehicle.getId());
        if (!alreadyOnVehicle) {
            if (vehicle.getStatus() == VehicleStatus.UNDER_MAINTENANCE || vehicle.getStatus() == VehicleStatus.INACTIVE) {
                throw new BusinessRuleException("Cannot assign to vehicle with status: " + vehicle.getStatus());
            }
            if ((vehicle.getCurrentWeightKg() + shipment.getWeightKg()) > vehicle.getMaxWeightKg()) {
                throw new BusinessRuleException("Cannot assign: Vehicle weight capacity exceeded (" +
                        (vehicle.getCurrentWeightKg() + shipment.getWeightKg()) + "kg > " + vehicle.getMaxWeightKg() + "kg)");
            }
            if ((vehicle.getCurrentVolumeM3() + shipment.getVolumeM3()) > vehicle.getMaxVolumeM3()) {
                throw new BusinessRuleException("Cannot assign: Vehicle volume capacity exceeded (" +
                        (vehicle.getCurrentVolumeM3() + shipment.getVolumeM3()) + "m3 > " + vehicle.getMaxVolumeM3() + "m3)");
            }
        }

        shipment.setDriverId(driver.getId());
        if (routeId != null && !routeId.isBlank()) {
            Route route = routeRepository.findById(routeId)
                    .orElseThrow(() -> new ResourceNotFoundException("Route not found with ID: " + routeId));
            if (route.getStatus() == RouteStatus.CANCELLED || route.getStatus() == RouteStatus.COMPLETED) {
                throw new BusinessRuleException("Cannot assign shipment to a " + route.getStatus() + " route.");
            }
            shipment.setRouteId(route.getId());
            boolean routeChanged = false;
            if (route.getShipmentIds() == null) {
                route.setShipmentIds(new ArrayList<>());
            }
            if (!route.getShipmentIds().contains(shipment.getId())) {
                route.getShipmentIds().add(shipment.getId());
                routeChanged = true;
            }
            boolean hasStopForShipment = route.getStops() != null && route.getStops().stream()
                    .anyMatch(st -> shipment.getId().equalsIgnoreCase(st.getShipmentId()));
            if (!hasStopForShipment && shipment.getDeliveryAddress() != null && !shipment.getDeliveryAddress().isBlank()) {
                int nextSeq = route.getStops().stream().mapToInt(RouteStop::getSequence).max().orElse(0) + 1;
                route.getStops().add(RouteStop.builder()
                        .sequence(nextSeq)
                        .address(shipment.getDeliveryAddress())
                        .lat(shipment.getDeliveryLat())
                        .lng(shipment.getDeliveryLng())
                        .shipmentId(shipment.getId())
                        .status(StopStatus.PENDING)
                        .notes(shipment.getNotes())
                        .build());
                routeChanged = true;
            }
            if (routeChanged) {
                route.setUpdatedAt(LocalDateTime.now());
                routeRepository.save(route);
            }
        }

        // Update driver
        driverService.assign(driver.getId(), shipment.getId());

        // Update vehicle capacity if moving onto a new vehicle (confirmAllocation persists shipment.vehicleId)
        if (!alreadyOnVehicle) {
            vehicleService.confirmAllocation(vehicle.getId(), shipment.getId());
            shipment.setVehicleId(vehicle.getId());
        }

        // Update status when assigning from queue or re-dispatching a delayed/failed shipment
        if (shipment.getStatus() == ShipmentStatus.PENDING
                || shipment.getStatus() == ShipmentStatus.SCHEDULED
                || shipment.getStatus() == ShipmentStatus.DELAYED
                || shipment.getStatus() == ShipmentStatus.FAILED_DELIVERY) {
            ShipmentStatus oldStatus = shipment.getStatus();
            shipment.setStatus(ShipmentStatus.ASSIGNED);
            recordHistory(shipment.getId(), oldStatus, ShipmentStatus.ASSIGNED, "Assigned to driver " + driver.getName() + " and vehicle " + vehicle.getRegistrationNumber(), "SYSTEM");
        }

        shipment.setUpdatedAt(LocalDateTime.now());
        Shipment saved = repository.save(shipment);

        // Ensure a synchronized Delivery record exists for Driver Portal & Deliveries Registry
        syncOrCreateDeliveryForShipment(saved);

        notificationService.addNotification(
                NotificationType.DRIVER_ASSIGNED,
                "New Shipment Assigned",
                "You have been assigned shipment " + shipment.getId() + " (" + shipment.getDeliveryAddress() + ").",
                shipment.getId(),
                driver.getUserId()
        );

        notificationService.addNotification(
                NotificationType.VEHICLE_ASSIGNED,
                "Vehicle Assigned",
                "Vehicle " + vehicle.getRegistrationNumber() + " assigned to shipment " + shipment.getId(),
                shipment.getId(),
                null
        );

        auditLogService.recordCurrent("SHIPMENT_RESOURCES_ASSIGNED", "SHIPMENT", shipment.getId(),
                "Assigned driver " + driver.getName() + " and vehicle " + vehicle.getRegistrationNumber() + (routeId != null ? " on route " + routeId : ""));
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("SHIPMENT_ASSIGNED", saved.getId());
        }

        return saved;
    }

    private void syncOrCreateDeliveryForShipment(Shipment shipment) {
        if (shipment == null) return;
        Delivery existing = deliveryRepository.findByShipmentId(shipment.getId()).orElse(null);
        if (existing != null) {
            if (existing.getStatus() == DeliveryStatus.FAILED && shipment.getStatus() == ShipmentStatus.ASSIGNED) {
                existing.setStatus(DeliveryStatus.SCHEDULED);
                existing.setFailureReason(null);
                existing.setDeliveryDate(null);
            }
            existing.setDriverId(shipment.getDriverId());
            existing.setVehicleId(shipment.getVehicleId());
            existing.setRouteId(shipment.getRouteId());
            if (shipment.getDeliveryAddress() != null) {
                existing.setDestinationAddress(shipment.getDeliveryAddress());
            }
            if (shipment.getExpectedDeliveryDate() != null) {
                existing.setScheduledDate(shipment.getExpectedDeliveryDate());
            }
            deliveryRepository.save(existing);
            return;
        }

        Customer customer = shipment.getCustomerId() != null
                ? customerRepository.findById(shipment.getCustomerId()).orElse(null)
                : null;

        Delivery delivery = Delivery.builder()
                .id("DL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .shipmentId(shipment.getId())
                .driverId(shipment.getDriverId())
                .vehicleId(shipment.getVehicleId())
                .routeId(shipment.getRouteId())
                .destinationAddress(shipment.getDeliveryAddress())
                .destinationCity(customer != null ? customer.getCity() : null)
                .scheduledDate(shipment.getExpectedDeliveryDate())
                .status(DeliveryStatus.SCHEDULED)
                .receiverName(shipment.getCustomerName())
                .receiverPhone(customer != null ? customer.getPhone() : null)
                .createdAt(LocalDateTime.now())
                .build();
        deliveryRepository.save(delivery);
    }

    @Transactional(readOnly = true)
    public List<ShipmentHistory> getHistory(String shipmentId) {
        return historyRepository.findByShipmentIdOrderByTimestampDesc(shipmentId);
    }

    public void delete(String id) {
        Shipment shipment = getById(id);
        if (shipment.getStatus() == ShipmentStatus.IN_TRANSIT || shipment.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY) {
            throw new BusinessRuleException("Cannot delete shipment " + id + " while it is actively " + shipment.getStatus());
        }

        Delivery linkedDelivery = deliveryRepository.findByShipmentId(id).orElse(null);
        if (linkedDelivery != null) {
            if (linkedDelivery.getStatus() == DeliveryStatus.DELIVERED
                    || linkedDelivery.getStatus() == DeliveryStatus.FAILED
                    || linkedDelivery.getStatus() == DeliveryStatus.RETURNED) {
                throw new BusinessRuleException("Cannot delete shipment " + id + " because finalized delivery record " + linkedDelivery.getId() + " exists.");
            }
            deliveryRepository.delete(linkedDelivery);
        }

        if (shipment.getVehicleId() != null && !shipment.getVehicleId().isBlank()) {
            vehicleService.releaseShipment(shipment.getVehicleId(), shipment.getWeightKg(), shipment.getVolumeM3());
        }
        if (shipment.getDriverId() != null && !shipment.getDriverId().isBlank()) {
            driverService.release(shipment.getDriverId(), shipment.getId());
        }
        if (shipment.getRouteId() != null && !shipment.getRouteId().isBlank()) {
            routeRepository.findById(shipment.getRouteId()).ifPresent(route -> {
                boolean changed = false;
                if (route.getShipmentIds() != null && route.getShipmentIds().removeIf(sid -> id.equalsIgnoreCase(sid))) {
                    changed = true;
                }
                if (route.getStops() != null) {
                    for (RouteStop st : route.getStops()) {
                        if (id.equalsIgnoreCase(st.getShipmentId())) {
                            st.setShipmentId(null);
                            changed = true;
                        }
                    }
                }
                if (changed) {
                    route.setUpdatedAt(LocalDateTime.now());
                    routeRepository.save(route);
                }
            });
        }

        auditLogService.recordCurrent("SHIPMENT_DELETED", "SHIPMENT", id, "Shipment deleted and assigned resources released");
        repository.delete(shipment);
    }

    private void recordHistory(String shipmentId, ShipmentStatus fromStatus, ShipmentStatus toStatus, String remarks, String updatedBy) {
        ShipmentHistory history = ShipmentHistory.builder()
                .id("SH-HIST-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .shipmentId(shipmentId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .remarks(remarks != null ? remarks : "Status updated to " + toStatus)
                .updatedBy(updatedBy != null ? updatedBy : "SYSTEM")
                .timestamp(LocalDateTime.now())
                .build();
        historyRepository.save(history);
    }
}
