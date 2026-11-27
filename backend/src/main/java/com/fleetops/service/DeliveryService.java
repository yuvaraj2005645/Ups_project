package com.fleetops.service;

import com.fleetops.dto.CreateDeliveryRequest;
import com.fleetops.dto.ProofOfDeliveryRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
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

    public List<Delivery> getAll(String driverId, String shipmentId) {
        return deliveryRepository.findAll().stream()
                .filter(d -> driverId == null || driverId.equals(d.getDriverId()))
                .filter(d -> shipmentId == null || shipmentId.equals(d.getShipmentId()))
                .sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public Delivery getById(String id) {
        return deliveryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery not found with ID: " + id));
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

        return deliveryRepository.save(delivery);
    }

    public Delivery updateStatus(String id, DeliveryStatus newStatus, String remarks, String failureReason) {
        Delivery delivery = getById(id);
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

        return deliveryRepository.save(delivery);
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

        // Release driver assignment & update metrics
        if (delivery.getDriverId() != null) {
            driverService.release(delivery.getDriverId(), shipment.getId());
            Driver driver = driverRepository.findById(delivery.getDriverId()).orElse(null);
            if (driver != null) {
                driver.setTotalDeliveries(driver.getTotalDeliveries() + 1);
                driver.setSuccessfulDeliveries(driver.getSuccessfulDeliveries() + 1);
                driverRepository.save(driver);
            }
        }

        notificationService.addNotification(
                NotificationType.DELIVERY_COMPLETED,
                "Delivery Completed",
                "Delivery " + delivery.getId() + " confirmed delivered by receiver " + request.getReceiverName(),
                delivery.getId(),
                null
        );

        return deliveryRepository.save(delivery);
    }

    public Delivery recordExceptionAndReassign(String deliveryId, String reason, String notes) {
        Delivery delivery = getById(deliveryId);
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

        // 3. Reset shipment status back to PENDING so dispatcher can reassign
        shipment.setStatus(ShipmentStatus.PENDING);
        shipment.setDriverId(null);
        shipment.setVehicleId(null);
        shipment.setRouteId(null);
        shipmentRepository.save(shipment);

        // 4. Record status history
        shipmentService.updateStatus(shipment.getId(), ShipmentStatus.PENDING,
                "Delivery Exception: " + reason + (notes != null ? " (" + notes + ")" : "") + ". Returned to pending queue for reassignment.", "DISPATCHER");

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
    }
}
