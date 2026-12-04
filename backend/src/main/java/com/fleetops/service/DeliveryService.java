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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class DeliveryService {

    private final DeliveryRepository deliveryRepository;
    private final ShipmentRepository shipmentRepository;
    private final DriverRepository driverRepository;
    private final ShipmentService shipmentService;
    private final DriverService driverService;
    private final VehicleService vehicleService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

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

        boolean validTransition = switch (current) {
            case SCHEDULED -> newStatus == DeliveryStatus.IN_TRANSIT
                    || newStatus == DeliveryStatus.OUT_FOR_DELIVERY
                    || newStatus == DeliveryStatus.FAILED
                    || newStatus == DeliveryStatus.RETURNED;
            case IN_TRANSIT -> newStatus == DeliveryStatus.OUT_FOR_DELIVERY
                    || newStatus == DeliveryStatus.DELIVERED
                    || newStatus == DeliveryStatus.FAILED
                    || newStatus == DeliveryStatus.RETURNED;
            case OUT_FOR_DELIVERY -> newStatus == DeliveryStatus.DELIVERED
                    || newStatus == DeliveryStatus.FAILED
                    || newStatus == DeliveryStatus.RETURNED;
            case FAILED -> newStatus == DeliveryStatus.SCHEDULED
                    || newStatus == DeliveryStatus.IN_TRANSIT
                    || newStatus == DeliveryStatus.RETURNED;
            case DELIVERED, RETURNED -> false;
        };
        if (!validTransition) {
            throw new ValidationException("Invalid delivery status transition from " + current + " to " + newStatus);
        }

        delivery.setStatus(newStatus);
        if (remarks != null) delivery.setRemarks(remarks);
        if (failureReason != null) delivery.setFailureReason(failureReason);

        if (newStatus == DeliveryStatus.DELIVERED) {
            delivery.setDeliveryDate(LocalDateTime.now());
            // Sync with shipment
            shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.DELIVERED, remarks, "SYSTEM");
        } else if (newStatus == DeliveryStatus.IN_TRANSIT) {
            shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.IN_TRANSIT, remarks, "SYSTEM");
        } else if (newStatus == DeliveryStatus.OUT_FOR_DELIVERY) {
            shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.OUT_FOR_DELIVERY, remarks, "SYSTEM");
        } else if (newStatus == DeliveryStatus.FAILED) {
            shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.FAILED_DELIVERY, failureReason, "SYSTEM");
        } else if (newStatus == DeliveryStatus.RETURNED) {
            shipmentService.updateStatus(delivery.getShipmentId(), ShipmentStatus.RETURNED, remarks, "SYSTEM");
        }

        Delivery saved = deliveryRepository.save(delivery);
        auditLogService.recordCurrent("DELIVERY_STATUS_UPDATED", "DELIVERY", saved.getId(), "Delivery status updated to " + newStatus);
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

        delivery.setReceiverName(request.getReceiverName());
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

        // Update shipment status
        shipmentService.updateStatus(shipment.getId(), ShipmentStatus.DELIVERED,
                request.getRemarks() != null ? request.getRemarks() : "Delivered to " + request.getReceiverName(), "DRIVER");

        // Release vehicle load
        if (delivery.getVehicleId() != null) {
            vehicleService.releaseShipment(delivery.getVehicleId(), shipment.getWeightKg(), shipment.getVolumeM3());
        }

        Delivery savedDelivery = deliveryRepository.save(delivery);

        // Release driver assignment & update metrics
        if (delivery.getDriverId() != null) {
            driverService.release(delivery.getDriverId(), shipment.getId());
            Driver driver = driverRepository.findById(delivery.getDriverId()).orElse(null);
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
                "Delivery " + savedDelivery.getId() + " confirmed delivered by receiver " + request.getReceiverName(),
                savedDelivery.getId(),
                null
        );

        if (auditLogService != null) {
            auditLogService.recordCurrent("POD_SUBMITTED", "DELIVERY", savedDelivery.getId(),
                    "Proof of delivery submitted for shipment " + shipment.getId() + " received by " + request.getReceiverName());
        }

        return savedDelivery;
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

        // 1. Release vehicle load
        if (delivery.getVehicleId() != null) {
            vehicleService.releaseShipment(delivery.getVehicleId(), shipment.getWeightKg(), shipment.getVolumeM3());
        }

        // 2. Release driver assignment
        if (delivery.getDriverId() != null) {
            driverService.release(delivery.getDriverId(), shipment.getId());
        }

        // 3. Reset shipment assignments & record transition back to PENDING so dispatcher can reassign
        shipment.setDriverId(null);
        shipment.setVehicleId(null);
        shipment.setRouteId(null);
        if (shipment.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY) {
            shipment.setStatus(ShipmentStatus.FAILED_DELIVERY);
        }
        shipmentRepository.save(shipment);

        // 4. Record status transition & history cleanly (FAILED_DELIVERY/DELAYED -> PENDING)
        if (shipment.getStatus() == ShipmentStatus.PENDING) {
            shipmentRepository.save(shipment);
        } else {
            shipmentService.updateStatus(shipment.getId(), ShipmentStatus.PENDING,
                    "Delivery Exception: " + reason + (notes != null ? " (" + notes + ")" : "") + ". Returned to pending queue for reassignment.", "DISPATCHER");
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

        return delivery;
    }

    public void delete(String id) {
        if (!deliveryRepository.existsById(id)) throw new ResourceNotFoundException("Delivery not found with ID: " + id);
        deliveryRepository.deleteById(id);
        auditLogService.recordCurrent("DELIVERY_DELETED", "DELIVERY", id, "Delivery record deleted");
    }
}
