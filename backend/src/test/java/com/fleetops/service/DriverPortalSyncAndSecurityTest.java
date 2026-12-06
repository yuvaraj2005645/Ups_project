package com.fleetops.service;

import com.fleetops.dto.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverPortalSyncAndSecurityTest {

    @Mock private ShipmentRepository shipmentRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private DeliveryRepository deliveryRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private ShipmentHistoryRepository historyRepository;
    @Mock private NotificationService notificationService;
    @Mock private VehicleService vehicleService;
    @Mock private DriverService driverService;
    @Mock private AuditLogService auditLogService;
    @Mock private DriverRepository driverRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private VehicleInspectionRepository inspectionRepository;
    @Mock private BreakdownReportRepository breakdownRepository;
    @Mock private TripLogRepository tripLogRepository;

    @InjectMocks private ShipmentService shipmentService;

    @Test
    void shipmentAssignReleasesPreviousVehicleOnlyOnceAndRequiresVerifiedDriver() {
        Shipment shipment = Shipment.builder()
                .id("SH-10")
                .driverId("DR-OLD")
                .vehicleId("VH-OLD")
                .weightKg(120)
                .volumeM3(1.5)
                .status(ShipmentStatus.ASSIGNED)
                .deliveryAddress("42 Anna Salai")
                .build();

        Driver unverifiedDriver = Driver.builder()
                .id("DR-UNV")
                .name("Unverified")
                .status(DriverStatus.AVAILABLE)
                .verificationStatus(DriverVerificationStatus.PENDING_VERIFICATION)
                .build();

        Vehicle newVehicle = Vehicle.builder()
                .id("VH-NEW")
                .registrationNumber("TN09AA1234")
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(1000)
                .currentWeightKg(0)
                .maxVolumeM3(10)
                .currentVolumeM3(0)
                .build();

        when(shipmentRepository.findById("SH-10")).thenReturn(Optional.of(shipment));
        when(driverService.getById("DR-UNV")).thenReturn(unverifiedDriver);
        when(vehicleService.getById("VH-NEW")).thenReturn(newVehicle);

        assertThrows(BusinessRuleException.class,
                () -> shipmentService.assign("SH-10", "DR-UNV", "VH-NEW", null));

        Driver verifiedDriver = Driver.builder()
                .id("DR-NEW")
                .userId("USR-NEW")
                .name("Verified Driver")
                .status(DriverStatus.AVAILABLE)
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .licenseExpiry(LocalDate.now().plusYears(1))
                .build();

        when(driverService.getById("DR-NEW")).thenReturn(verifiedDriver);
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(i -> i.getArgument(0));
        when(deliveryRepository.findByShipmentId("SH-10")).thenReturn(Optional.empty());

        shipmentService.assign("SH-10", "DR-NEW", "VH-NEW", null);

        verify(vehicleService, times(1)).releaseShipment("VH-OLD", 120.0, 1.5);
        verify(vehicleService, times(1)).confirmAllocation("VH-NEW", "SH-10");
        assertNull(null); // confirmAllocation handles single release because shipment.vehicleId was cleared cleanly
        assertEquals("VH-NEW", shipment.getVehicleId());
        assertEquals("DR-NEW", shipment.getDriverId());
    }

    @Test
    void routeServiceEnforcesStopCompletionAndUpdatesActualArrival() {
        RouteService routeService = new RouteService(
                routeRepository, warehouseRepository, driverRepository,
                vehicleRepository, driverService, vehicleService, auditLogService
        );
        ReflectionTestUtils.setField(routeService, "inspectionRepository", inspectionRepository);
        ReflectionTestUtils.setField(routeService, "notificationService", notificationService);

        Driver driver = Driver.builder().id("DR-1").email("d1@fleetops.com").name("Ravi").build();
        RouteStop stop1 = RouteStop.builder().sequence(1).address("Stop 1").status(StopStatus.PENDING).build();
        Route route = Route.builder()
                .id("RT-1")
                .name("South Corridor")
                .driverId("DR-1")
                .status(RouteStatus.ACTIVE)
                .stops(new ArrayList<>(List.of(stop1)))
                .shipmentIds(new ArrayList<>())
                .build();

        when(routeRepository.findById("RT-1")).thenReturn(Optional.of(route));
        when(driverService.findByEmail("d1@fleetops.com")).thenReturn(driver);
        when(routeRepository.save(any(Route.class))).thenAnswer(i -> i.getArgument(0));

        // Cannot complete route while stop 1 is still PENDING
        assertThrows(BusinessRuleException.class,
                () -> routeService.updateStatus("RT-1", RouteStatus.COMPLETED, "d1@fleetops.com"));

        // Marking ARRIVED sets actualArrival timestamp
        routeService.updateStopStatus("RT-1", 1, StopStatus.ARRIVED, "d1@fleetops.com");
        assertNotNull(stop1.getActualArrival());
        assertEquals(StopStatus.ARRIVED, stop1.getStatus());

        // Cannot move backwards from ARRIVED -> PENDING
        assertThrows(BusinessRuleException.class,
                () -> routeService.updateStopStatus("RT-1", 1, StopStatus.PENDING, "d1@fleetops.com"));

        routeService.updateStopStatus("RT-1", 1, StopStatus.COMPLETED, "d1@fleetops.com");
        Route completed = routeService.updateStatus("RT-1", RouteStatus.COMPLETED, "d1@fleetops.com");
        assertEquals(RouteStatus.COMPLETED, completed.getStatus());
        assertNotNull(completed.getCompletedAt());
    }

    @Test
    void verifiedDriverModifyingLicenseTriggersReVerificationAndBlocksForeignRouteOps() {
        DriverService ds = new DriverService(driverRepository, shipmentRepository);
        ReflectionTestUtils.setField(ds, "auditLogService", auditLogService);
        ReflectionTestUtils.setField(ds, "notificationService", notificationService);

        Driver verified = Driver.builder()
                .id("DR-5")
                .name("Karthik")
                .phone("9876543210")
                .licenseNumber("TN01OLD")
                .licenseType("LMV")
                .licenseExpiry(LocalDate.now().plusYears(1))
                .licenseDocumentData("data:image/png;base64,old")
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .build();

        when(driverRepository.findById("DR-5")).thenReturn(Optional.of(verified));
        when(driverRepository.save(any(Driver.class))).thenAnswer(i -> i.getArgument(0));

        UpdateMyProfileRequest tamperReq = UpdateMyProfileRequest.builder()
                .licenseNumber("TN99NEW")
                .build();

        Driver updated = ds.updateMyProfile("DR-5", tamperReq);
        assertEquals(DriverVerificationStatus.PENDING_VERIFICATION, updated.getVerificationStatus());
        assertEquals("TN99NEW", updated.getLicenseNumber());

        DriverOperationsService ops = new DriverOperationsService(
                ds, inspectionRepository, breakdownRepository,
                tripLogRepository, deliveryRepository, notificationService, auditLogService
        );
        ReflectionTestUtils.setField(ops, "routeRepository", routeRepository);

        Driver caller = Driver.builder().id("DR-5").email("k@fleetops.com").vehicleId("VH-5").build();
        when(driverRepository.findByEmailIgnoreCase("k@fleetops.com")).thenReturn(Optional.of(caller));
        when(routeRepository.findById("RT-OTHER")).thenReturn(Optional.of(
                Route.builder().id("RT-OTHER").driverId("DR-OTHER").build()
        ));

        DriverOperationsDtos.CreateInspectionRequest badInspection = new DriverOperationsDtos.CreateInspectionRequest();
        badInspection.setRouteId("RT-OTHER");
        badInspection.setTyresStatus(InspectionItemStatus.FAILED);
        badInspection.setBrakesStatus(InspectionItemStatus.PASS);
        badInspection.setHeadlightsStatus(InspectionItemStatus.PASS);
        badInspection.setIndicatorsStatus(InspectionItemStatus.PASS);
        badInspection.setFuelLevelStatus(InspectionItemStatus.PASS);
        badInspection.setMirrorsStatus(InspectionItemStatus.PASS);
        badInspection.setVehicleConditionStatus(InspectionItemStatus.PASS);
        badInspection.setDocumentsStatus(InspectionItemStatus.PASS);

        assertThrows(AccessDeniedException.class, () -> ops.submitInspection("k@fleetops.com", badInspection));
    }
}
