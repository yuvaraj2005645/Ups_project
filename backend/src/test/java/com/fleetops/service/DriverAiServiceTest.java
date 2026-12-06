package com.fleetops.service;

import com.fleetops.dto.ai.*;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class DriverAiServiceTest {

    @Mock
    private DriverRepository driverRepository;
    @Mock
    private ShipmentRepository shipmentRepository;
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private ShipmentService shipmentService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private DriverService driverService;

    @InjectMocks
    private DriverAiService driverAiService;

    private Driver driver;
    private Shipment shipment;

    @BeforeEach
    void setUp() {
        driver = Driver.builder()
                .id("DR-001")
                .name("Ravi Kumar")
                .email("driver@fleetops.com")
                .vehicleId("VH-001")
                .status(DriverStatus.AVAILABLE)
                .build();

        shipment = Shipment.builder()
                .id("SH-1001")
                .driverId("DR-001")
                .vehicleId("VH-001")
                .customerName("Acme Corp")
                .deliveryAddress("100 Industrial Road, Chennai")
                .status(ShipmentStatus.OUT_FOR_DELIVERY)
                .priority(ShipmentPriority.HIGH)
                .weightKg(40.0)
                .volumeM3(0.5)
                .expectedDeliveryDate(LocalDate.now())
                .build();
    }

    @Test
    @DisplayName("Day Planner should aggregate assigned shipments and route stops")
    void testGetDayPlan() {
        when(driverService.findByEmail("driver@fleetops.com")).thenReturn(driver);
        when(shipmentRepository.findByDriverId("DR-001")).thenReturn(List.of(shipment));
        when(routeRepository.findByDriverId("DR-001")).thenReturn(Collections.emptyList());

        DriverDayPlanResponse plan = driverAiService.getDayPlan("driver@fleetops.com", "DR-001");

        assertNotNull(plan);
        assertEquals("DR-001", plan.getDriverId());
        assertEquals("Ravi Kumar", plan.getDriverName());
        assertEquals(1, plan.getTotalStops());
        assertEquals("SH-1001", plan.getStops().get(0).getShipmentId());
        assertTrue(plan.getStops().get(0).getRequiredProofItems().contains("Receiver Signature"));
    }

    @Test
    @DisplayName("Delivery exception assistant should notify dispatch and provide safe next steps")
    void testReportException() {
        when(driverService.findByEmail("driver@fleetops.com")).thenReturn(driver);
        when(shipmentService.getById("SH-1001")).thenReturn(shipment);
        when(notificationService.addNotification(any(), anyString(), anyString(), anyString(), any()))
                .thenReturn(Notification.builder().id("NT-001").build());

        ExceptionAssistantDtos.ReportRequest req = ExceptionAssistantDtos.ReportRequest.builder()
                .shipmentId("SH-1001")
                .issueType("BLOCKED_ROAD")
                .driverDescription("Tree down on main access road")
                .build();

        ExceptionAssistantDtos.ReportResponse res = driverAiService.reportException(req, "driver@fleetops.com");

        assertNotNull(res);
        assertEquals("BLOCKED_ROAD", res.getIssueType());
        assertTrue(res.isDispatcherNotified());
        assertTrue(res.isRequiresDispatcherApproval());
        assertFalse(res.getSuggestedSafeNextSteps().isEmpty());
    }

    @Test
    @DisplayName("Smart POD checker should identify missing signature and name")
    void testCheckProofOfDeliveryMissing() {
        SmartPodDtos.CheckRequest req = SmartPodDtos.CheckRequest.builder()
                .deliveryId("DL-001")
                .receiverName("")
                .signatureBase64("")
                .build();

        SmartPodDtos.CheckResponse res = driverAiService.checkProofOfDelivery(req);

        assertNotNull(res);
        assertFalse(res.isComplete());
        assertEquals(2, res.getMissingFields().size());
        assertNotNull(res.getVerificationDisclaimer());
    }

    @Test
    @DisplayName("Driver Safety & Fatigue alerts should warn on high planned duration")
    void testSafetyFatigueAlerts() {
        when(driverService.findByEmail("driver@fleetops.com")).thenReturn(driver);
        when(shipmentRepository.findByDriverId("DR-001")).thenReturn(List.of(shipment));

        Route route = Route.builder()
                .id("RT-001")
                .driverId("DR-001")
                .totalDistanceKm(300.0)
                .estimatedDurationMin(540) // 9 hours
                .status(RouteStatus.ACTIVE)
                .build();

        when(routeRepository.findByDriverId("DR-001")).thenReturn(List.of(route));

        DriverSafetyFatigueResponse res = driverAiService.getSafetyAndFatigueAlerts("driver@fleetops.com", "DR-001");

        assertNotNull(res);
        assertEquals("ELEVATED_FATIGUE_RISK", res.getRiskLevel());
        assertTrue(res.isDispatcherReviewRecommended());
        assertNotNull(res.getAdvisoryNote());
    }

    @Test
    @DisplayName("Should block driver from mutating unassigned shipment via exception")
    void testBlocksUnassignedShipmentOwnership() {
        Shipment unassigned = Shipment.builder().id("SH-FREE").driverId(null).status(ShipmentStatus.PENDING).build();
        assertThrows(AccessDeniedException.class, () -> driverAiService.assertDriverOwnsShipment(driver, unassigned));
    }
}
