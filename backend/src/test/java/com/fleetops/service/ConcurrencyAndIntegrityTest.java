package com.fleetops.service;

import com.fleetops.dto.ai.DeliveryRecoveryDtos;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ValidationException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ConcurrencyAndIntegrityTest {

    @Test
    void confirmAllocationIsIdempotentAndReassignmentReleasesPreviousVehicle() {
        VehicleRepository vehicleRepo = mock(VehicleRepository.class);
        ShipmentRepository shipmentRepo = mock(ShipmentRepository.class);
        AuditLogService auditLogService = mock(AuditLogService.class);
        VehicleService vehicleService = new VehicleService(vehicleRepo, shipmentRepo, auditLogService);

        Vehicle v1 = Vehicle.builder().id("VH-1").registrationNumber("TN01A").maxWeightKg(1000).maxVolumeM3(10)
                .currentWeightKg(100).currentVolumeM3(1).status(VehicleStatus.AVAILABLE).build();
        Vehicle v2 = Vehicle.builder().id("VH-2").registrationNumber("TN02B").maxWeightKg(1000).maxVolumeM3(10)
                .currentWeightKg(0).currentVolumeM3(0).status(VehicleStatus.AVAILABLE).build();
        Shipment s1 = Shipment.builder().id("SH-1").weightKg(250).volumeM3(2.5).build();

        when(shipmentRepo.findById("SH-1")).thenReturn(Optional.of(s1));
        when(vehicleRepo.findByIdWithLock("VH-1")).thenReturn(Optional.of(v1));
        when(vehicleRepo.findByIdWithLock("VH-2")).thenReturn(Optional.of(v2));
        when(vehicleRepo.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Initial allocation
        vehicleService.confirmAllocation("VH-1", "SH-1");
        assertEquals(350.0, v1.getCurrentWeightKg());
        assertEquals(3.5, v1.getCurrentVolumeM3());
        assertEquals("VH-1", s1.getVehicleId());

        // 2. Duplicate confirmation on same vehicle -> NO double counting
        vehicleService.confirmAllocation("VH-1", "SH-1");
        assertEquals(350.0, v1.getCurrentWeightKg());
        assertEquals(3.5, v1.getCurrentVolumeM3());

        // 3. Reassign to VH-2 -> releases VH-1 cleanly and adds to VH-2
        vehicleService.confirmAllocation("VH-2", "SH-1");
        assertEquals(100.0, v1.getCurrentWeightKg());
        assertEquals(1.0, v1.getCurrentVolumeM3());
        assertEquals(250.0, v2.getCurrentWeightKg());
        assertEquals(2.5, v2.getCurrentVolumeM3());
        assertEquals("VH-2", s1.getVehicleId());
    }

    @Test
    void deliveryRejectsInvalidTransitionAndDuplicateExceptionReassign() {
        DeliveryRepository deliveryRepo = mock(DeliveryRepository.class);
        ShipmentRepository shipmentRepo = mock(ShipmentRepository.class);
        DriverRepository driverRepo = mock(DriverRepository.class);
        ShipmentService shipmentService = mock(ShipmentService.class);
        DriverService driverService = mock(DriverService.class);
        VehicleService vehicleService = mock(VehicleService.class);
        NotificationService notificationService = mock(NotificationService.class);
        AuditLogService auditLogService = mock(AuditLogService.class);

        DeliveryService service = new DeliveryService(
                deliveryRepo, shipmentRepo, driverRepo,
                shipmentService, driverService, vehicleService,
                notificationService, auditLogService
        );

        Delivery delivered = Delivery.builder().id("DL-1").shipmentId("SH-1").status(DeliveryStatus.DELIVERED).build();
        when(deliveryRepo.findById("DL-1")).thenReturn(Optional.of(delivered));

        assertThrows(ValidationException.class, () ->
                service.updateStatus("DL-1", DeliveryStatus.SCHEDULED, "revert", null));
        assertThrows(BusinessRuleException.class, () ->
                service.recordExceptionAndReassign("DL-1", "Customer unavailable", null));
    }

    @Test
    void shipmentDeleteBlocksActiveInTransitAndReleasesPendingAssignedResources() {
        ShipmentRepository repo = mock(ShipmentRepository.class);
        CustomerRepository custRepo = mock(CustomerRepository.class);
        DeliveryRepository delRepo = mock(DeliveryRepository.class);
        RouteRepository routeRepo = mock(RouteRepository.class);
        ShipmentHistoryRepository histRepo = mock(ShipmentHistoryRepository.class);
        NotificationService notif = mock(NotificationService.class);
        VehicleService vehSvc = mock(VehicleService.class);
        DriverService drvSvc = mock(DriverService.class);
        AuditLogService auditSvc = mock(AuditLogService.class);

        ShipmentService service = new ShipmentService(repo, custRepo, delRepo, routeRepo, histRepo, notif, vehSvc, drvSvc, auditSvc);

        Shipment inTransit = Shipment.builder().id("SH-ACTIVE").status(ShipmentStatus.IN_TRANSIT).build();
        when(repo.findById("SH-ACTIVE")).thenReturn(Optional.of(inTransit));
        assertThrows(BusinessRuleException.class, () -> service.delete("SH-ACTIVE"));
        verify(repo, never()).delete(any(Shipment.class));

        Shipment assigned = Shipment.builder()
                .id("SH-ASSIGNED").status(ShipmentStatus.ASSIGNED)
                .weightKg(120).volumeM3(1.5).vehicleId("VH-1").driverId("DR-1").routeId("RT-1").build();
        Delivery scheduledDelivery = Delivery.builder().id("DL-1").shipmentId("SH-ASSIGNED").status(DeliveryStatus.SCHEDULED).build();
        Route route = Route.builder().id("RT-1").shipmentIds(new java.util.ArrayList<>(List.of("SH-ASSIGNED"))).build();

        when(repo.findById("SH-ASSIGNED")).thenReturn(Optional.of(assigned));
        when(delRepo.findByShipmentId("SH-ASSIGNED")).thenReturn(Optional.of(scheduledDelivery));
        when(routeRepo.findById("RT-1")).thenReturn(Optional.of(route));

        service.delete("SH-ASSIGNED");
        verify(delRepo).delete(scheduledDelivery);
        verify(vehSvc).releaseShipment("VH-1", 120, 1.5);
        verify(drvSvc).release("DR-1", "SH-ASSIGNED");
        assertTrue(route.getShipmentIds().isEmpty());
        verify(repo).delete(assigned);
    }
}
