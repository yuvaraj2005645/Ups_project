package com.fleetops.service;

import com.fleetops.ai.AiClient;
import com.fleetops.dto.ai.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class DispatcherAiServiceTest {

    @Mock
    private ShipmentRepository shipmentRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private DriverRepository driverRepository;
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private ShipmentService shipmentService;
    @Mock
    private VehicleService vehicleService;
    @Mock
    private DriverService driverService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private AiClient aiClient;

    @InjectMocks
    private DispatcherAiService dispatcherAiService;

    private Shipment delayedShipment;
    private Vehicle vehicle;
    private Driver driver;

    @BeforeEach
    void setUp() {
        delayedShipment = Shipment.builder()
                .id("SH-2001")
                .status(ShipmentStatus.DELAYED)
                .priority(ShipmentPriority.URGENT)
                .weightKg(100.0)
                .volumeM3(1.0)
                .expectedDeliveryDate(LocalDate.now())
                .deliveryAddress("500 Tech Park, Bangalore")
                .build();

        vehicle = Vehicle.builder()
                .id("VH-002")
                .registrationNumber("KA01CD5678")
                .type(VehicleType.DELIVERY_VAN)
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(1500.0)
                .currentWeightKg(200.0)
                .maxVolumeM3(12.0)
                .currentVolumeM3(2.0)
                .build();

        driver = Driver.builder()
                .id("DR-002")
                .name("Kiran Kumar")
                .status(DriverStatus.AVAILABLE)
                .licenseExpiry(LocalDate.now().plusYears(2))
                .build();
    }

    @Test
    @DisplayName("Delivery recovery copilot should propose feasible vehicle with spare capacity")
    void testGetRecoveryRecommendations() {
        when(shipmentRepository.findById("SH-2001")).thenReturn(Optional.of(delayedShipment));
        when(vehicleRepository.findAll()).thenReturn(List.of(vehicle));
        when(driverRepository.findAll()).thenReturn(List.of(driver));

        DeliveryRecoveryDtos.RecoveryRequest req = DeliveryRecoveryDtos.RecoveryRequest.builder()
                .shipmentId("SH-2001")
                .build();

        DeliveryRecoveryDtos.RecoveryResponse res = dispatcherAiService.getRecoveryRecommendations(req);

        assertNotNull(res);
        assertEquals("SH-2001", res.getTargetEntityId());
        assertTrue(res.isRequiresDispatcherApproval());
        assertFalse(res.getRankedSuggestions().isEmpty());
        assertEquals("VH-002", res.getRankedSuggestions().get(0).getTargetVehicleId());
    }

    @Test
    @DisplayName("Assignment conflict detector should flag vehicle weight capacity violation")
    void testAssignmentConflictWeight() {
        Vehicle smallVehicle = Vehicle.builder()
                .id("VH-SMALL")
                .registrationNumber("TN02XY1111")
                .type(VehicleType.MINI_TRUCK)
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(500.0)
                .currentWeightKg(450.0)
                .maxVolumeM3(5.0)
                .currentVolumeM3(2.0)
                .build();

        Shipment heavyShipment = Shipment.builder()
                .id("SH-HEAVY")
                .weightKg(100.0)
                .volumeM3(0.5)
                .build();

        when(vehicleRepository.findById("VH-SMALL")).thenReturn(Optional.of(smallVehicle));
        when(shipmentRepository.findById("SH-HEAVY")).thenReturn(Optional.of(heavyShipment));

        AssignmentConflictDtos.CheckRequest req = AssignmentConflictDtos.CheckRequest.builder()
                .vehicleId("VH-SMALL")
                .shipmentIds(List.of("SH-HEAVY"))
                .build();

        AssignmentConflictDtos.CheckResponse res = dispatcherAiService.detectAssignmentConflicts(req);

        assertNotNull(res);
        assertTrue(res.isHasConflict());
        assertTrue(res.isBlocking());
        assertEquals("WEIGHT_CAPACITY_EXCEEDED", res.getConflicts().get(0).getType());
    }

    @Test
    @DisplayName("Delay risk prediction should flag delayed shipment as high risk")
    void testPredictDelayRisk() {
        when(shipmentService.getById("SH-2001")).thenReturn(delayedShipment);

        DelayRiskPredictionResponse res = dispatcherAiService.predictDelayRisk("SH-2001");

        assertNotNull(res);
        assertEquals("SH-2001", res.getShipmentId());
        assertEquals("HIGH", res.getRiskLevel());
        assertTrue(res.isRuleBasedEstimate());
        assertFalse(res.getContributingFactors().isEmpty());
    }

    @Test
    @DisplayName("Smart shipment prioritization should rank urgent and delayed shipments higher")
    void testPrioritizeShipments() {
        Shipment standardShipment = Shipment.builder()
                .id("SH-STD")
                .status(ShipmentStatus.ASSIGNED)
                .priority(ShipmentPriority.STANDARD)
                .weightKg(20.0)
                .expectedDeliveryDate(LocalDate.now().plusDays(3))
                .build();

        when(shipmentRepository.findAll()).thenReturn(List.of(standardShipment, delayedShipment));

        ShipmentPriorityResponse res = dispatcherAiService.getPrioritizedShipments();

        assertNotNull(res);
        assertEquals(2, res.getTotalEvaluated());
        // The urgent delayed shipment should rank #1
        assertEquals("SH-2001", res.getPrioritizedShipments().get(0).getShipmentId());
        assertEquals(1, res.getPrioritizedShipments().get(0).getRank());
    }

    @Test
    @DisplayName("Workload summary should aggregate delayed consignments and unavailable fleet assets")
    void testWorkloadSummary() {
        Vehicle maintenanceVehicle = Vehicle.builder()
                .id("VH-MAINT")
                .registrationNumber("TN03ZZ9999")
                .manufacturer("Tata")
                .model("407")
                .type(VehicleType.DELIVERY_VAN)
                .status(VehicleStatus.UNDER_MAINTENANCE)
                .build();

        when(shipmentRepository.findAll()).thenReturn(List.of(delayedShipment));
        when(vehicleRepository.findAll()).thenReturn(List.of(maintenanceVehicle));
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());

        DispatcherWorkloadSummaryResponse res = dispatcherAiService.getWorkloadSummary();

        assertNotNull(res);
        assertEquals(1, res.getDelayedShipmentsCount());
        assertEquals(1, res.getUnavailableVehiclesCount());
        assertFalse(res.getUrgentActionItems().isEmpty());
    }

    @Test
    @DisplayName("Assignment conflict detector blocks unverified drivers and licenses expiring today")
    void testAssignmentConflictUnverifiedAndExpiringTodayDriver() {
        Driver unverifiedExpiring = Driver.builder()
                .id("DR-EXP-UNV")
                .name("Ravi")
                .status(DriverStatus.AVAILABLE)
                .verificationStatus(DriverVerificationStatus.PENDING_VERIFICATION)
                .licenseExpiry(LocalDate.now())
                .build();

        when(driverRepository.findById("DR-EXP-UNV")).thenReturn(Optional.of(unverifiedExpiring));

        AssignmentConflictDtos.CheckRequest req = AssignmentConflictDtos.CheckRequest.builder()
                .driverId("DR-EXP-UNV")
                .build();

        AssignmentConflictDtos.CheckResponse res = dispatcherAiService.detectAssignmentConflicts(req);

        assertTrue(res.isHasConflict());
        assertTrue(res.isBlocking());
        assertTrue(res.getConflicts().stream().anyMatch(c -> "DRIVER_UNVERIFIED".equals(c.getType())));
        assertTrue(res.getConflicts().stream().anyMatch(c -> "DRIVER_LICENSE_EXPIRED".equals(c.getType())));
    }
}
