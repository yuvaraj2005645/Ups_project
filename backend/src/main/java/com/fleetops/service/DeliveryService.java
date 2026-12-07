package com.fleetops.service;

import com.fleetops.dto.CreateDeliveryRequest;
import com.fleetops.dto.ProofOfDeliveryRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.exception.ValidationException;
import com.fleetops.model.*;
import com.fleetops.repository.DeliveryRepository;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.RouteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class DeliveryService {

    private static final int MAX_EVIDENCE_BASE64_LENGTH = 7_500_000;

    private final DeliveryRepository deliveryRepository;
    private final ShipmentRepository shipmentRepository;
    private final DriverRepository driverRepository;
    private final ShipmentService shipmentService;
    private final DriverService driverService;
    private final VehicleService vehicleService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private RouteRepository routeRepository;

    @Autowired(required = false)
    private DashboardEventService dashboardEventService;

    @Autowired(required = false)
    private com.fleetops.repository.ShipmentHistoryRepository shipmentHistoryRepository;

    @Transactional(readOnly = true)
    public List<Delivery> getAll(String driverId, String shipmentId) {
        List<Delivery> deliveries;
        if (shipmentId != null && !shipmentId.isBlank()) {
            deliveries = deliveryRepository.findByShipmentId(shipmentId.trim()).map(List::of).orElse(List.of());
            if (driverId != null && !driverId.isBlank()) {
                String cleanDriverId = driverId.trim();
                deliveries = deliveries.stream().filter(d -> cleanDriverId.equals(d.getDriverId())).toList();
            }
        } else if (driverId != null && !driverId.isBlank()) {
            deliveries = deliveryRepository.findByDriverId(driverId.trim());
        } else {
            deliveries = deliveryRepository.findAll();
        }

        List<String> shipmentIds = deliveries.stream()
                .map(Delivery::getShipmentId)
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .toList();

        Map<String, String> shipmentCustomers = shipmentIds.isEmpty()
                ? Map.of()
                : shipmentRepository.findAllById(shipmentIds).stream()
                        .filter(s -> s.getCustomerName() != null)
                        .collect(Collectors.toMap(Shipment::getId, Shipment::getCustomerName, (a, b) -> a));

        return deliveries.stream()
                .sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .peek(d -> {
                    if (d.getShipmentId() != null) {
                        d.setCustomerName(shipmentCustomers.get(d.getShipmentId()));
                    }
                })
                .collect(Collectors.toList());
    }

    public Delivery getById(String id) {
        Delivery delivery = deliveryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery not found with ID: " + id));
        if (delivery.getShipmentId() != null) {
            shipmentRepository.findById(delivery.getShipmentId())
                    .ifPresent(s -> delivery.setCustomerName(s.getCustomerName()));
        }
        return delivery;
    }

    public Delivery create(CreateDeliveryRequest request) {
        Shipment shipment = shipmentRepository.findById(request.getShipmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with ID: " + request.getShipmentId()));

        if (deliveryRepository.findByShipmentId(shipment.getId()).isPresent()) {
            throw new BusinessRuleException("A delivery record already exists for shipment " + shipment.getId());
        }

        Delivery delivery = Delivery.builder()
                .id("DL-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .shipmentId(shipment.getId())
                .driverId(request.getDriverId() != null ? request.getDriverId() : shipment.getDriverId())
                .vehicleId(request.getVehicleId() != null ? request.getVehicleId() : shipment.getVehicleId())
                .routeId(request.getRouteId() != null ? request.getRouteId() : shipment.getRouteId())
                .destinationAddress(request.getDestinationAddress() != null ? request.getDestinationAddress() : shipment.getDeliveryAddress())
                .destinationCity(request.getDestinationCity())
                .scheduledDate(request.getScheduledDate() != null ? request.getScheduledDate() : shipment.getExpectedDeliveryDate())
                .status(DeliveryStatus.SCHEDULED)
                .receiverName(request.getReceiverName())
                .remarks(request.getRemarks())
                .createdAt(LocalDateTime.now())
                .build();

        Delivery saved = deliveryRepository.save(delivery);
        auditLogService.recordCurrent("DELIVERY_CREATED", "DELIVERY", saved.getId(), "Delivery scheduled for shipment " + shipment.getId());
        return saved;
    }

    public Delivery update(String id, CreateDeliveryRequest request) {
        return update(id, com.fleetops.dto.UpdateDeliveryRequest.builder()
                .driverId(request.getDriverId())
                .vehicleId(request.getVehicleId())
                .routeId(request.getRouteId())
                .destinationAddress(request.getDestinationAddress())
                .destinationCity(request.getDestinationCity())
                .scheduledDate(request.getScheduledDate())
                .receiverName(request.getReceiverName())
                .remarks(request.getRemarks())
                .build());
    }

    public Delivery update(String id, com.fleetops.dto.UpdateDeliveryRequest request) {
        Delivery delivery = getById(id);
        if (request.getDriverId() != null) delivery.setDriverId(request.getDriverId());
        if (request.getVehicleId() != null) delivery.setVehicleId(request.getVehicleId());
        if (request.getRouteId() != null) delivery.setRouteId(request.getRouteId());
        if (request.getDestinationAddress() != null) delivery.setDestinationAddress(request.getDestinationAddress());
        if (request.getDestinationCity() != null) delivery.setDestinationCity(request.getDestinationCity());
        if (request.getScheduledDate() != null) delivery.setScheduledDate(request.getScheduledDate());
        if (request.getReceiverName() != null) delivery.setReceiverName(request.getReceiverName());
        if (request.getRemarks() != null) delivery.setRemarks(request.getRemarks());
        Delivery saved = deliveryRepository.save(delivery);
        auditLogService.recordCurrent("DELIVERY_UPDATED", "DELIVERY", saved.getId(), "Delivery details updated");
        return saved;
    }

    public Delivery updateStatus(String id, DeliveryStatus newStatus, String remarks, String failureReason) {
        if (newStatus == null) {
            throw new ValidationException("Target delivery status is required.");
        }
        Delivery delivery = getById(id);
        DeliveryStatus current = delivery.getStatus();
        if (current == newStatus) {
            return delivery;
        }

        // Strict alignment with ShipmentService.ALLOWED_TRANSITIONS
        boolean validTransition = switch (current) {
            case SCHEDULED -> newStatus == DeliveryStatus.IN_TRANSIT;
            case IN_TRANSIT -> newStatus == DeliveryStatus.OUT_FOR_DELIVERY;
            case OUT_FOR_DELIVERY -> newStatus == DeliveryStatus.DELIVERED || newStatus == DeliveryStatus.FAILED;
            case FAILED -> newStatus == DeliveryStatus.SCHEDULED
                    || newStatus == DeliveryStatus.IN_TRANSIT
                    || newStatus == DeliveryStatus.RETURNED;
            case DELIVERED, RETURNED -> false;
        };
        if (!validTransition) {
            throw new ValidationException("Invalid delivery status transition from " + current + " to " + newStatus);
        }

        String actor = resolveActorUsername("SYSTEM");
        if (newStatus == DeliveryStatus.DELIVERED) {
            // Update shipment status BEFORE marking delivery DELIVERED so ShipmentService releases vehicle & driver cleanly
            shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.DELIVERED, remarks, actor);
            delivery.setStatus(DeliveryStatus.DELIVERED);
            delivery.setDeliveryDate(LocalDateTime.now());
            if (remarks != null) delivery.setRemarks(remarks);
            if (failureReason != null) delivery.setFailureReason(failureReason);
            syncRouteStopOnProof(delivery.getRouteId(), delivery.getShipmentId());
            if (delivery.getDriverId() != null) {
                driverRepository.findById(delivery.getDriverId()).ifPresent(driver -> {
                    driver.setTotalDeliveries(driver.getTotalDeliveries() + 1);
                    driver.setSuccessfulDeliveries(driver.getSuccessfulDeliveries() + 1);
                    recalculateDriverRating(driver);
                    driverRepository.save(driver);
                });
            }
        } else {
            delivery.setStatus(newStatus);
            if (remarks != null) delivery.setRemarks(remarks);
            if (failureReason != null) delivery.setFailureReason(failureReason);
            if (newStatus == DeliveryStatus.IN_TRANSIT) {
                shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.IN_TRANSIT, remarks, actor);
            } else if (newStatus == DeliveryStatus.OUT_FOR_DELIVERY) {
                shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.OUT_FOR_DELIVERY, remarks, actor);
            } else if (newStatus == DeliveryStatus.FAILED) {
                shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.FAILED_DELIVERY,
                        failureReason != null && !failureReason.isBlank() ? failureReason : remarks, actor);
                if (delivery.getDriverId() != null) {
                    driverRepository.findById(delivery.getDriverId()).ifPresent(driver -> {
                        driver.setTotalDeliveries(driver.getTotalDeliveries() + 1);
                        driverRepository.save(driver);
                    });
                }
            } else if (newStatus == DeliveryStatus.RETURNED) {
                shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.RETURNED, remarks, actor);
            } else if (newStatus == DeliveryStatus.SCHEDULED && current == DeliveryStatus.FAILED) {
                shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.PENDING,
                        remarks != null ? remarks : "Delivery rescheduled", actor);
            }
        }

        Delivery saved = deliveryRepository.save(delivery);
        auditLogService.recordCurrent("DELIVERY_STATUS_UPDATED", "DELIVERY", saved.getId(), "Delivery status updated to " + newStatus);
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("DELIVERY_UPDATED", saved.getId());
        }
        return saved;
    }

    public Delivery submitProof(String deliveryId, ProofOfDeliveryRequest request) {
        Delivery delivery = getById(deliveryId);
        Shipment shipment = shipmentRepository.findById(delivery.getShipmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with ID: " + delivery.getShipmentId()));

        if (delivery.getStatus() != DeliveryStatus.OUT_FOR_DELIVERY
                || shipment.getStatus() != ShipmentStatus.OUT_FOR_DELIVERY) {
            throw new BusinessRuleException("Proof can only be submitted for an out-for-delivery shipment");
        }
        if (delivery.getSignatureBase64() != null && !delivery.getSignatureBase64().isBlank()) {
            throw new BusinessRuleException("Proof of delivery has already been submitted for delivery " + deliveryId);
        }
        validateEvidenceImage(request.getSignatureBase64(), "Customer signature");
        if (request.getProofPhotoBase64() != null && !request.getProofPhotoBase64().isBlank()) {
            validateEvidenceImage(request.getProofPhotoBase64(), "Delivery photograph");
        }

        delivery.setReceiverName(request.getReceiverName().trim());
        delivery.setReceiverPhone(request.getReceiverPhone());
        delivery.setReceiverRelationship(request.getReceiverRelationship());
        delivery.setProofPhotoBase64(request.getProofPhotoBase64());
        delivery.setSignatureBase64(request.getSignatureBase64());
        delivery.setGpsLat(request.getGpsLat());
        delivery.setGpsLng(request.getGpsLng());
        if (request.getCustomerRating() != null) {
            delivery.setCustomerRating(Math.max(1, Math.min(5, request.getCustomerRating())));
        }
        if (request.getCustomerFeedback() != null && !request.getCustomerFeedback().isBlank()) {
            delivery.setCustomerFeedback(request.getCustomerFeedback().trim());
        }
        if (request.getCustomerFeedbackRemarks() != null && !request.getCustomerFeedbackRemarks().isBlank()) {
            delivery.setCustomerFeedbackRemarks(request.getCustomerFeedbackRemarks().trim());
        }
        if (request.getRemarks() != null) {
            delivery.setRemarks(request.getRemarks());
        }
        delivery.setStatus(DeliveryStatus.DELIVERED);
        delivery.setDeliveryDate(LocalDateTime.now());

        // Update shipment status cleanly; save delivery first so ShipmentService does not double-release
        Delivery savedDelivery = deliveryRepository.save(delivery);
        String actor = resolveActorUsername("DRIVER");
        shipmentService.updateStatus(shipment.getId(), ShipmentStatus.DELIVERED,
                request.getRemarks() != null ? request.getRemarks() : "Delivered to " + request.getReceiverName(), actor);

        // Release vehicle load
        if (savedDelivery.getVehicleId() != null) {
            vehicleService.releaseShipment(savedDelivery.getVehicleId(), shipment.getWeightKg(), shipment.getVolumeM3());
        }

        // Sync matching RouteStop to COMPLETED and record actual arrival timestamp
        syncRouteStopOnProof(savedDelivery.getRouteId(), shipment.getId());

        // Release driver assignment & update metrics
        if (savedDelivery.getDriverId() != null) {
            driverService.release(savedDelivery.getDriverId(), shipment.getId());
            Driver driver = driverRepository.findById(savedDelivery.getDriverId()).orElse(null);
            if (driver != null) {
                driver.setTotalDeliveries(driver.getTotalDeliveries() + 1);
                driver.setSuccessfulDeliveries(driver.getSuccessfulDeliveries() + 1);
                recalculateDriverRating(driver);
                driverRepository.save(driver);
            }
        }

        notificationService.addNotification(
                NotificationType.DELIVERY_COMPLETED,
                "Delivery Completed",
                "Delivery " + savedDelivery.getId() + " confirmed delivered by receiver " + savedDelivery.getReceiverName(),
                savedDelivery.getId(),
                null
        );

        if (auditLogService != null) {
            auditLogService.recordCurrent("POD_SUBMITTED", "DELIVERY", savedDelivery.getId(),
                    "Proof of delivery submitted for shipment " + shipment.getId() + " received by " + savedDelivery.getReceiverName());
        }
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("POD_SUBMITTED", savedDelivery.getId());
        }

        return savedDelivery;
    }

    private void syncRouteStopOnProof(String routeId, String shipmentId) {
        if (routeRepository == null || shipmentId == null) return;
        if (routeId != null && !routeId.isBlank()) {
            routeRepository.findById(routeId).ifPresent(route -> markMatchingStopCompleted(route, shipmentId));
        }
    }

    private void markMatchingStopCompleted(Route route, String shipmentId) {
        if (route.getStops() == null) return;
        boolean updated = false;
        for (RouteStop stop : route.getStops()) {
            if (shipmentId.equalsIgnoreCase(stop.getShipmentId())
                    && stop.getStatus() != StopStatus.COMPLETED) {
                stop.setStatus(StopStatus.COMPLETED);
                if (stop.getActualArrival() == null) {
                    stop.setActualArrival(LocalDateTime.now());
                }
                updated = true;
            }
        }
        if (updated) {
            route.setUpdatedAt(LocalDateTime.now());
            routeRepository.save(route);
        }
    }

    private void validateEvidenceImage(String dataUri, String label) {
        if (dataUri == null || dataUri.isBlank()) {
            throw new BusinessRuleException(label + " is required.");
        }
        String trimmed = dataUri.trim();
        if (trimmed.length() > MAX_EVIDENCE_BASE64_LENGTH) {
            throw new BusinessRuleException(label + " exceeds the 5 MB limit.");
        }
        if (!trimmed.matches("^data:image/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=\\s]+$")) {
            throw new BusinessRuleException(label + " must be a valid PNG, JPG, WEBP, or GIF image.");
        }
    }

    private String resolveActorUsername(String fallback) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return fallback;
    }

    public Delivery recordCustomerFeedback(String deliveryId, Integer rating, String feedback, String remarks, String actingDriverId) {
        Delivery delivery = getById(deliveryId);
        if (actingDriverId != null && !actingDriverId.equalsIgnoreCase(delivery.getDriverId())) {
            throw new org.springframework.security.access.AccessDeniedException("Drivers can only submit feedback for their own deliveries");
        }
        if (rating == null || rating < 1 || rating > 5) {
            throw new BusinessRuleException("Customer rating must be between 1 and 5");
        }
        delivery.setCustomerRating(rating);
        delivery.setCustomerFeedback(feedback != null ? feedback.trim() : null);
        delivery.setCustomerFeedbackRemarks(remarks != null ? remarks.trim() : null);
        Delivery saved = deliveryRepository.save(delivery);

        if (delivery.getDriverId() != null) {
            driverRepository.findById(delivery.getDriverId()).ifPresent(driver -> {
                recalculateDriverRating(driver);
                driverRepository.save(driver);
            });
        }
        return saved;
    }

    private void recalculateDriverRating(Driver driver) {
        List<Delivery> driverDeliveries = deliveryRepository.findByDriverId(driver.getId());
        List<Integer> ratings = driverDeliveries.stream()
                .map(Delivery::getCustomerRating)
                .filter(r -> r != null && r >= 1 && r <= 5)
                .toList();
        if (!ratings.isEmpty()) {
            double avg = ratings.stream().mapToInt(Integer::intValue).average().orElse(0.0);
            driver.setPerformanceRating(Math.round(avg * 10.0) / 10.0);
        }
    }

    public Delivery recordExceptionAndReassign(String deliveryId, String reason, String notes) {
        Delivery delivery = getById(deliveryId);
        if (delivery.getStatus() == DeliveryStatus.DELIVERED
                || delivery.getStatus() == DeliveryStatus.FAILED
                || delivery.getStatus() == DeliveryStatus.RETURNED) {
            throw new BusinessRuleException("Cannot record exception on delivery already in status: " + delivery.getStatus());
        }
        Shipment shipment = shipmentRepository.findById(delivery.getShipmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found with ID: " + delivery.getShipmentId()));

        delivery.setStatus(DeliveryStatus.FAILED);
        delivery.setFailureReason(reason != null ? reason : "Delivery exception reported");
        if (notes != null) {
            delivery.setRemarks(notes);
        }
        deliveryRepository.save(delivery);

        // 1. Release vehicle load & clear shipment-route links
        if (delivery.getVehicleId() != null) {
            vehicleService.releaseShipment(delivery.getVehicleId(), shipment.getWeightKg(), shipment.getVolumeM3());
        }

        // 2. Release driver assignment & increment failed delivery total
        if (delivery.getDriverId() != null) {
            driverService.release(delivery.getDriverId(), shipment.getId());
            driverRepository.findById(delivery.getDriverId()).ifPresent(driver -> {
                driver.setTotalDeliveries(driver.getTotalDeliveries() + 1);
                driverRepository.save(driver);
            });
        }

        String previousRouteId = shipment.getRouteId() != null ? shipment.getRouteId() : delivery.getRouteId();
        if (routeRepository != null && previousRouteId != null && !previousRouteId.isBlank()) {
            routeRepository.findById(previousRouteId).ifPresent(route -> {
                boolean changed = false;
                if (route.getShipmentIds() != null && route.getShipmentIds().removeIf(sid -> shipment.getId().equalsIgnoreCase(sid))) {
                    changed = true;
                }
                if (route.getStops() != null) {
                    route.getStops().stream()
                            .filter(st -> shipment.getId().equalsIgnoreCase(st.getShipmentId()))
                            .forEach(st -> st.setShipmentId(null));
                    changed = true;
                }
                if (changed) {
                    route.setUpdatedAt(LocalDateTime.now());
                    routeRepository.save(route);
                }
            });
        }

        // 3. Reset shipment assignments & return safely to PENDING even from IN_TRANSIT/OUT_FOR_DELIVERY
        ShipmentStatus oldShipmentStatus = shipment.getStatus();
        shipment.setDriverId(null);
        shipment.setVehicleId(null);
        shipment.setRouteId(null);
        shipment.setStatus(ShipmentStatus.PENDING);
        shipment.setUpdatedAt(LocalDateTime.now());
        shipmentRepository.save(shipment);

        if (shipmentHistoryRepository != null && oldShipmentStatus != ShipmentStatus.PENDING) {
            String histRemarks = "Delivery Exception: " + (reason != null ? reason : "Exception")
                    + (notes != null && !notes.isBlank() ? " (" + notes + ")" : "")
                    + ". Returned to pending queue for reassignment.";
            shipmentHistoryRepository.save(ShipmentHistory.builder()
                    .id("SH-HIST-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                    .shipmentId(shipment.getId())
                    .fromStatus(oldShipmentStatus)
                    .toStatus(ShipmentStatus.PENDING)
                    .remarks(histRemarks)
                    .updatedBy(resolveActorUsername("DISPATCHER"))
                    .timestamp(LocalDateTime.now())
                    .build());
        }

        // 5. Audit log
        auditLogService.recordCurrent("DELIVERY_EXCEPTION_REASSIGNED", "DELIVERY", delivery.getId(),
                "Exception reason: " + reason + ". Shipment " + shipment.getId() + " released to pending queue for reassignment.");

        // 6. Notification
        notificationService.addNotification(
                NotificationType.SHIPMENT_DELAYED,
                "Delivery Exception Recorded",
                "Delivery " + delivery.getId() + " exception recorded: " + reason + ". Shipment " + shipment.getId() + " is ready for reassignment.",
                delivery.getId(),
                null
        );
        if (dashboardEventService != null) {
            dashboardEventService.publishAfterCommit("DELIVERY_EXCEPTION_REASSIGNED", delivery.getId());
        }

        return delivery;
    }

    public void delete(String id) {
        if (!deliveryRepository.existsById(id)) throw new ResourceNotFoundException("Delivery not found with ID: " + id);
        deliveryRepository.deleteById(id);
        auditLogService.recordCurrent("DELIVERY_DELETED", "DELIVERY", id, "Delivery record deleted");
    }
}
