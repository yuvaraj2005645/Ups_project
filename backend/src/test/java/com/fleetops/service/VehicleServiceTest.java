package com.fleetops.service;

import com.fleetops.dto.AllocateVehicleRequest;
import com.fleetops.dto.VehicleRecommendationResponse;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.Shipment;
import com.fleetops.model.ShipmentStatus;
import com.fleetops.model.Vehicle;
import com.fleetops.model.VehicleStatus;
import com.fleetops.model.VehicleType;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class VehicleServiceTest {

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private VehicleService vehicleService;

    private Vehicle vehicle;
    private Shipment shipment;

    @BeforeEach
    void setUp() {
        vehicle = Vehicle.builder()
                .id("VH-001")
                .registrationNumber("TN01AB1234")
                .type(VehicleType.DELIVERY_VAN)
                .maxWeightKg(1000.0)
                .maxVolumeM3(10.0)
                .currentWeightKg(200.0)
                .currentVolumeM3(2.0)
                .status(VehicleStatus.AVAILABLE)
                .build();

        shipment = Shipment.builder()
                .id("SH-1001")
                .weightKg(300.0)
                .volumeM3(3.0)
                .build();
    }

    @Test
    @DisplayName("AllocateVehicle should return feasible vehicle recommendations with scores")
    void allocateVehicleRecommendations() {
        when(vehicleRepository.findAll()).thenReturn(List.of(vehicle));

        AllocateVehicleRequest req = AllocateVehicleRequest.builder()
                .weightKg(300.0)
                .volumeM3(3.0)
                .build();

        List<VehicleRecommendationResponse> recommendations = vehicleService.allocateVehicle(req);

        assertNotNull(recommendations);
        assertEquals(1, recommendations.size());
        assertTrue(recommendations.get(0).isCanAccommodate());
        assertEquals(500.0, recommendations.get(0).getRemainingWeight());
        assertEquals(5.0, recommendations.get(0).getRemainingVolume());
    }

    @Test
    @DisplayName("ConfirmAllocation should lock vehicle, update weight and volume, and mark status ASSIGNED")
    void confirmAllocationSuccess() {
        when(vehicleRepository.findByIdWithLock("VH-001")).thenReturn(Optional.of(vehicle));
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Vehicle updated = vehicleService.confirmAllocation("VH-001", "SH-1001");

        assertNotNull(updated);
        assertEquals(500.0, updated.getCurrentWeightKg());
        assertEquals(5.0, updated.getCurrentVolumeM3());
        assertEquals(VehicleStatus.ASSIGNED, updated.getStatus());
        assertEquals("VH-001", shipment.getVehicleId());
        verify(vehicleRepository).findByIdWithLock("VH-001");
        verify(shipmentRepository).save(shipment);
    }

    @Test
    @DisplayName("ConfirmAllocation should reject if weight capacity is exceeded")
    void confirmAllocationExceedWeight() {
        shipment.setWeightKg(900.0); // 200 + 900 > 1000 max

        when(vehicleRepository.findByIdWithLock("VH-001")).thenReturn(Optional.of(vehicle));
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> vehicleService.confirmAllocation("VH-001", "SH-1001"));

        assertTrue(ex.getMessage().contains("weight capacity exceeded"));
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    @DisplayName("ConfirmAllocation should reject if volume capacity is exceeded")
    void confirmAllocationExceedVolume() {
        shipment.setVolumeM3(9.0); // 2 + 9 > 10 max

        when(vehicleRepository.findByIdWithLock("VH-001")).thenReturn(Optional.of(vehicle));
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> vehicleService.confirmAllocation("VH-001", "SH-1001"));

        assertTrue(ex.getMessage().contains("volume capacity exceeded"));
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    @DisplayName("ConfirmAllocation should reject if vehicle is under maintenance")
    void confirmAllocationUnderMaintenance() {
        vehicle.setStatus(VehicleStatus.UNDER_MAINTENANCE);

        when(vehicleRepository.findByIdWithLock("VH-001")).thenReturn(Optional.of(vehicle));
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));

        assertThrows(BusinessRuleException.class,
                () -> vehicleService.confirmAllocation("VH-001", "SH-1001"));
    }

    @Test
    @DisplayName("ReleaseShipment should decrease load and revert status to AVAILABLE when empty")
    void releaseShipmentSuccess() {
        vehicle.setCurrentWeightKg(300.0);
        vehicle.setCurrentVolumeM3(3.0);
        vehicle.setStatus(VehicleStatus.ASSIGNED);

        when(vehicleRepository.findByIdWithLock("VH-001")).thenReturn(Optional.of(vehicle));

        vehicleService.releaseShipment("VH-001", 300.0, 3.0);

        assertEquals(0.0, vehicle.getCurrentWeightKg());
        assertEquals(0.0, vehicle.getCurrentVolumeM3());
        assertEquals(VehicleStatus.AVAILABLE, vehicle.getStatus());
        verify(vehicleRepository).save(vehicle);
    }

    @Test
    @DisplayName("ConfirmAllocation should reject terminal shipments")
    void confirmAllocationRejectsTerminalShipment() {
        shipment.setStatus(ShipmentStatus.DELIVERED);
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));

        assertThrows(BusinessRuleException.class,
                () -> vehicleService.confirmAllocation("VH-001", "SH-1001"));
        verify(vehicleRepository, never()).save(any());
    }

    @Test
    @DisplayName("AdjustAllocatedLoad enforces vehicle max capacity and updates current load")
    void adjustAllocatedLoadChecksCapacity() {
        vehicle.setCurrentWeightKg(900.0);
        vehicle.setCurrentVolumeM3(9.0);
        when(vehicleRepository.findByIdWithLock("VH-001")).thenReturn(Optional.of(vehicle));

        assertThrows(BusinessRuleException.class,
                () -> vehicleService.adjustAllocatedLoad("VH-001", 200.0, 0.0));

        vehicleService.adjustAllocatedLoad("VH-001", 50.0, 0.5);
        assertEquals(950.0, vehicle.getCurrentWeightKg());
        assertEquals(9.5, vehicle.getCurrentVolumeM3());
        verify(vehicleRepository).save(vehicle);
    }
}
