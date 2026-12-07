package com.fleetops.service;

import com.fleetops.dto.AssignRouteRequest;
import com.fleetops.dto.RouteCompatibilityDtos;
import com.fleetops.dto.StopRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RouteCompatibilityAndAssignmentTest {

    @Mock private RouteRepository routeRepository;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private DriverService driverService;
    @Mock private VehicleService vehicleService;
    @Mock private AuditLogService auditLogService;
    @Mock private ShipmentRepository shipmentRepository;
    @Mock private DeliveryRepository deliveryRepository;
    @Mock private UserRepository userRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private NotificationService notificationService;

    @InjectMocks
    private RouteService routeService;

    private Shipment salemShipment;
    private Shipment trichyShipment;
    private Shipment invalidCoordShipment;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(routeService, "shipmentRepository", shipmentRepository);
        ReflectionTestUtils.setField(routeService, "deliveryRepository", deliveryRepository);
        ReflectionTestUtils.setField(routeService, "userRepository", userRepository);
        ReflectionTestUtils.setField(routeService, "customerRepository", customerRepository);
        ReflectionTestUtils.setField(routeService, "notificationService", notificationService);

        salemShipment = Shipment.builder()
                .id("SH-DEMO-52")
                .customerName("Kavitha Natarajan")
                .deliveryAddress("63 Fairlands Market Street, Salem")
                .deliveryLat(11.6643)
                .deliveryLng(78.1460)
                .weightKg(120)
                .volumeM3(1.2)
                .status(ShipmentStatus.PENDING)
                .build();

        trichyShipment = Shipment.builder()
                .id("SH-DEMO-54")
                .customerName("Janani Venkatesh")
                .deliveryAddress("24 Thillai Nagar 4th Cross, Tiruchirappalli")
                .deliveryLat(10.7905)
                .deliveryLng(78.7047)
                .weightKg(150)
                .volumeM3(1.5)
                .status(ShipmentStatus.PENDING)
                .build();

        invalidCoordShipment = Shipment.builder()
                .id("SH-2325B340")
                .customerName("Missing Coords")
                .deliveryAddress("Unknown Road")
                .deliveryLat(0.0)
                .deliveryLng(0.0)
                .weightKg(50)
                .volumeM3(0.5)
                .status(ShipmentStatus.PENDING)
                .build();
    }

    @Test
    @DisplayName("Scenarios 1,2,7,8,9,10: evaluates geographic, status, date, capacity & coord compatibility accurately")
    void evaluateCompatibilityCoversAllStatusesAndCorridors() {
        LocalDate yesterday = LocalDate.now().minusDays(2);

        Route maduraiSpur = Route.builder()
                .id("RT-DEMO-06")
                .name("Madurai – Trichy Southern Spur")
                .originName("Coimbatore DC")
                .originLat(11.0698)
                .originLng(77.0928)
                .destinationAddress("Madurai")
                .destinationLat(9.8551)
                .destinationLng(78.0211)
                .totalDistanceKm(240.0)
                .status(RouteStatus.PLANNED)
                .scheduledDate(LocalDate.now().plusDays(1))
                .stops(new ArrayList<>(List.of(
                        RouteStop.builder().sequence(1).address("Trichy Hub").lat(10.7905).lng(78.7047).shipmentId("SH-EXT-1").build(),
                        RouteStop.builder().sequence(2).address("Madurai Depot").lat(9.8551).lng(78.0211).shipmentId("SH-EXT-2").build()
                )))
                .shipmentIds(new ArrayList<>(List.of("SH-EXT-1", "SH-EXT-2")))
                .build();

        Route mumbaiShuttle = Route.builder()
                .id("RT-DEMO-05")
                .name("Mumbai – Bhiwandi Metro Shuttle")
                .originLat(19.2813)
                .originLng(73.0483)
                .destinationLat(19.1136)
                .destinationLng(72.8697)
                .totalDistanceKm(26.2)
                .status(RouteStatus.PLANNED)
                .scheduledDate(LocalDate.now())
                .stops(new ArrayList<>(List.of(
                        RouteStop.builder().sequence(1).address("Bhiwandi").lat(19.2813).lng(73.0483).build(),
                        RouteStop.builder().sequence(2).address("Andheri East, Mumbai").lat(19.1136).lng(72.8697).build()
                )))
                .shipmentIds(new ArrayList<>())
                .build();

        Route pastPlannedSameCorridor = Route.builder()
                .id("RT-PAST-PLANNED")
                .name("Coimbatore – Salem Legacy Plan")
                .originLat(11.0698)
                .originLng(77.0928)
                .destinationLat(11.6643)
                .destinationLng(78.1460)
                .status(RouteStatus.PLANNED)
                .scheduledDate(yesterday)
                .stops(new ArrayList<>(List.of(
                        RouteStop.builder().sequence(1).address("Salem").lat(11.6643).lng(78.1460).build()
                )))
                .shipmentIds(new ArrayList<>())
                .build();

        Route pastActiveSameCorridor = Route.builder()
                .id("RT-PAST-ACTIVE")
                .name("Coimbatore – Salem Active Trunk")
                .originLat(11.0698)
                .originLng(77.0928)
                .destinationLat(11.6643)
                .destinationLng(78.1460)
                .status(RouteStatus.ACTIVE)
                .scheduledDate(yesterday)
                .stops(new ArrayList<>(List.of(
                        RouteStop.builder().sequence(1).address("Salem").lat(11.6643).lng(78.1460).build()
                )))
                .shipmentIds(new ArrayList<>())
                .build();

        Route completedRoute = Route.builder()
                .id("RT-COMP")
                .name("Finished Southern Spur")
                .status(RouteStatus.COMPLETED)
                .stops(new ArrayList<>())
                .shipmentIds(new ArrayList<>())
                .build();

        Route cancelledRoute = Route.builder()
                .id("RT-CANC")
                .name("Cancelled Spur")
                .status(RouteStatus.CANCELLED)
                .stops(new ArrayList<>())
                .shipmentIds(new ArrayList<>())
                .build();

        Route fullVehicleRoute = Route.builder()
                .id("RT-FULL")
                .name("Madurai Tight Payload Route")
                .originLat(11.0698)
                .originLng(77.0928)
                .status(RouteStatus.PLANNED)
                .vehicleId("VH-TINY")
                .stops(new ArrayList<>(List.of(RouteStop.builder().sequence(1).lat(10.79).lng(78.70).build())))
                .shipmentIds(new ArrayList<>())
                .build();

        Vehicle tinyVehicle = Vehicle.builder()
                .id("VH-TINY")
                .registrationNumber("TN-99-FULL")
                .currentWeightKg(900)
                .maxWeightKg(1000)
                .currentVolumeM3(9)
                .maxVolumeM3(10)
                .build();

        when(shipmentRepository.findAllById(anyList())).thenReturn(List.of(salemShipment, trichyShipment));
        when(routeRepository.findAll()).thenReturn(List.of(
                maduraiSpur, mumbaiShuttle, pastPlannedSameCorridor, pastActiveSameCorridor,
                completedRoute, cancelledRoute, fullVehicleRoute
        ));
        when(vehicleRepository.findAllById(any())).thenReturn(List.of(tinyVehicle));

        List<RouteCompatibilityDtos.RouteCompatibilityItem> results = routeService.evaluateCompatibility(
                RouteCompatibilityDtos.CompatibilityRequest.builder()
                        .shipmentIds(List.of("SH-DEMO-52", "SH-DEMO-54"))
                        .build()
        );

        var byId = results.stream().collect(java.util.stream.Collectors.toMap(
                RouteCompatibilityDtos.RouteCompatibilityItem::getRouteId, r -> r));

        // Scenario 1: Compatible route (Salem adds ~68km regional detour -> COMPATIBLE_WITH_WARNING, selectable)
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.COMPATIBLE_WITH_WARNING, byId.get("RT-DEMO-06").getCompatibilityStatus());
        assertTrue(byId.get("RT-DEMO-06").isCompatible());
        assertTrue(byId.get("RT-DEMO-06").isSelectable());

        // Scenario 2: Mumbai shuttle rejected with huge geographic deviation
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.INCOMPATIBLE, byId.get("RT-DEMO-05").getCompatibilityStatus());
        assertFalse(byId.get("RT-DEMO-05").isSelectable());
        assertTrue(byId.get("RT-DEMO-05").getMaxCorridorDeviationKm() > 700.0);

        // Scenario 8: Past PLANNED gets PAST_SCHEDULED_DATE warning; past ACTIVE is NOT rejected
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.PAST_SCHEDULED_DATE, byId.get("RT-PAST-PLANNED").getCompatibilityStatus());
        assertTrue(byId.get("RT-PAST-PLANNED").isSelectable());
        assertNotEquals(RouteCompatibilityDtos.CompatibilityStatus.PAST_SCHEDULED_DATE, byId.get("RT-PAST-ACTIVE").getCompatibilityStatus());
        assertTrue(byId.get("RT-PAST-ACTIVE").isCompatible());
        assertTrue(byId.get("RT-PAST-ACTIVE").isSelectable());

        // Exact zero-detour stop along Coimbatore-Trichy-Madurai evaluates to strict COMPATIBLE
        when(shipmentRepository.findAllById(anyList())).thenReturn(List.of(trichyShipment));
        when(routeRepository.findAll()).thenReturn(List.of(maduraiSpur));
        var strictMatch = routeService.evaluateCompatibility(
                RouteCompatibilityDtos.CompatibilityRequest.builder().shipmentIds(List.of("SH-DEMO-54")).build());
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.COMPATIBLE, strictMatch.get(0).getCompatibilityStatus());
        assertTrue(strictMatch.get(0).isSelectable());

        // Scenario 7: COMPLETED and CANCELLED blocked
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.ROUTE_COMPLETED, byId.get("RT-COMP").getCompatibilityStatus());
        assertFalse(byId.get("RT-COMP").isSelectable());
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.ROUTE_CANCELLED, byId.get("RT-CANC").getCompatibilityStatus());
        assertFalse(byId.get("RT-CANC").isSelectable());

        // Scenario 10: Vehicle capacity exceeded -> FULL_CAPACITY
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.FULL_CAPACITY, byId.get("RT-FULL").getCompatibilityStatus());
        assertFalse(byId.get("RT-FULL").isSelectable());

        // Scenario 9: Missing/zero coords on shipment -> INVALID_LOCATION_DATA
        when(shipmentRepository.findAllById(anyList())).thenReturn(List.of(invalidCoordShipment));
        when(routeRepository.findAll()).thenReturn(List.of(maduraiSpur));
        var invalidRes = routeService.evaluateCompatibility(
                RouteCompatibilityDtos.CompatibilityRequest.builder().shipmentIds(List.of("SH-2325B340")).build());
        assertEquals(RouteCompatibilityDtos.CompatibilityStatus.INVALID_LOCATION_DATA, invalidRes.get(0).getCompatibilityStatus());
        assertFalse(invalidRes.get(0).isSelectable());
    }

    @Test
    @DisplayName("Scenarios 2 & 9: assign() rejects geographically incompatible and invalid-(0,0) shipments")
    void assignRejectsIncompatibleAndInvalidCoordShipments() {
        Route mumbaiShuttle = Route.builder()
                .id("RT-DEMO-05")
                .name("Mumbai – Bhiwandi Metro Shuttle")
                .originLat(19.2813)
                .originLng(73.0483)
                .status(RouteStatus.PLANNED)
                .scheduledDate(LocalDate.now())
                .stops(new ArrayList<>(List.of(
                        RouteStop.builder().sequence(1).address("Mumbai").lat(19.1136).lng(72.8697).build()
                )))
                .shipmentIds(new ArrayList<>())
                .build();

        Driver driver = Driver.builder().id("DR-1").name("Ramesh").verificationStatus(DriverVerificationStatus.VERIFIED).status(DriverStatus.AVAILABLE).build();
        Vehicle vehicle = Vehicle.builder().id("VH-1").registrationNumber("MH01").status(VehicleStatus.AVAILABLE).maxWeightKg(5000).maxVolumeM3(50).build();

        when(routeRepository.findByIdWithLock("RT-DEMO-05")).thenReturn(Optional.of(mumbaiShuttle));
        when(shipmentRepository.findByIdWithLock("SH-DEMO-52")).thenReturn(Optional.of(salemShipment));
        when(driverService.getById("DR-1")).thenReturn(driver);

        BusinessRuleException geoEx = assertThrows(BusinessRuleException.class, () ->
                routeService.assign(AssignRouteRequest.builder()
                        .routeId("RT-DEMO-05")
                        .driverId("DR-1")
                        .vehicleId("VH-1")
                        .shipmentIds(List.of("SH-DEMO-52"))
                        .appendShipments(true)
                        .build()));
        assertTrue(geoEx.getMessage().contains("Cannot attach shipments"));

        when(shipmentRepository.findByIdWithLock("SH-2325B340")).thenReturn(Optional.of(invalidCoordShipment));
        assertThrows(BusinessRuleException.class, () ->
                routeService.assign(AssignRouteRequest.builder()
                        .routeId("RT-DEMO-05")
                        .driverId("DR-1")
                        .vehicleId("VH-1")
                        .shipmentIds(List.of("SH-2325B340"))
                        .appendShipments(true)
                        .build()));
    }

    @Test
    @DisplayName("Scenarios 3,4,6,11: append preserves existing stops, prevents duplicates, recalculates distance & uses pessimistic locks")
    void assignAppendPreservesExistingStopsRecalculatesDistanceAndLocksInOrder() {
        Route existingRoute = Route.builder()
                .id("RT-DEMO-06")
                .name("Madurai – Trichy Southern Spur")
                .originLat(11.0698)
                .originLng(77.0928)
                .status(RouteStatus.ACTIVE)
                .scheduledDate(LocalDate.now())
                .stops(new ArrayList<>(List.of(
                        RouteStop.builder()
                                .sequence(1)
                                .shipmentId("SH-EXT-1")
                                .address("Trichy Main Depot")
                                .city("Tiruchirappalli")
                                .lat(10.7905)
                                .lng(78.7047)
                                .status(StopStatus.ARRIVED)
                                .build()
                )))
                .shipmentIds(new ArrayList<>(List.of("SH-EXT-1")))
                .build();

        Shipment existingShipment = Shipment.builder()
                .id("SH-EXT-1")
                .routeId("RT-DEMO-06")
                .deliveryAddress("Trichy Main Depot")
                .deliveryLat(10.7905)
                .deliveryLng(78.7047)
                .weightKg(200)
                .volumeM3(2)
                .status(ShipmentStatus.ASSIGNED)
                .build();

        Driver driver = Driver.builder().id("DR-1").name("Arjun").verificationStatus(DriverVerificationStatus.VERIFIED).status(DriverStatus.AVAILABLE).currentShipmentIds(new ArrayList<>()).build();
        Vehicle vehicle = Vehicle.builder().id("VH-1").registrationNumber("TN37").status(VehicleStatus.AVAILABLE).maxWeightKg(5000).maxVolumeM3(40).build();

        when(routeRepository.findByIdWithLock("RT-DEMO-06")).thenReturn(Optional.of(existingRoute));
        when(shipmentRepository.findByIdWithLock("SH-DEMO-52")).thenReturn(Optional.of(salemShipment));
        when(shipmentRepository.findByIdWithLock("SH-EXT-1")).thenReturn(Optional.of(existingShipment));
        when(shipmentRepository.findById("SH-DEMO-52")).thenReturn(Optional.of(salemShipment));
        when(shipmentRepository.findById("SH-EXT-1")).thenReturn(Optional.of(existingShipment));
        when(driverService.getById("DR-1")).thenReturn(driver);
        when(vehicleService.getById("VH-1")).thenReturn(vehicle);
        when(driverRepository.findById("DR-1")).thenReturn(Optional.of(driver));
        when(vehicleRepository.findById("VH-1")).thenReturn(Optional.of(vehicle));
        when(routeRepository.save(any(Route.class))).thenAnswer(inv -> inv.getArgument(0));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(inv -> inv.getArgument(0));

        // Intentionally submit overlapping SH-EXT-1 + SH-DEMO-52 (and duplicate SH-DEMO-52)
        Route saved = routeService.assign(AssignRouteRequest.builder()
                .routeId("RT-DEMO-06")
                .driverId("DR-1")
                .vehicleId("VH-1")
                .shipmentIds(List.of("SH-EXT-1", "SH-DEMO-52", "SH-DEMO-52"))
                .appendShipments(true)
                .build());

        // Existing stop status ARRIVED is preserved, and Salem stop is appended without duplicates
        assertEquals(List.of("SH-EXT-1", "SH-DEMO-52"), saved.getShipmentIds());
        assertEquals(2, saved.getStops().size());
        assertEquals("SH-EXT-1", saved.getStops().get(0).getShipmentId());
        assertEquals(StopStatus.ARRIVED, saved.getStops().get(0).getStatus());
        assertEquals("SH-DEMO-52", saved.getStops().get(1).getShipmentId());
        assertEquals(2, saved.getStops().get(1).getSequence());

        // Distance & duration recalculated
        assertTrue(saved.getTotalDistanceKm() > 250.0);
        assertTrue(saved.getEstimatedDurationMin() > 60);

        // Scenario 11: Pessimistic locks acquired on route & shipments in deterministic sorted ID order
        InOrder inOrder = inOrder(routeRepository, shipmentRepository);
        inOrder.verify(routeRepository).findByIdWithLock("RT-DEMO-06");
        inOrder.verify(shipmentRepository).findByIdWithLock("SH-DEMO-52");
        inOrder.verify(shipmentRepository).findByIdWithLock("SH-EXT-1");
    }

    @Test
    @DisplayName("Scenario 7 & 12: RouteService enforces @Transactional rollback semantics and blocks terminal routes")
    void terminalRoutesThrowAndServiceIsTransactionalWithoutBusinessRuleNoRollback() {
        Transactional tx = RouteService.class.getAnnotation(Transactional.class);
        assertNotNull(tx, "RouteService must remain @Transactional for atomic rollback");
        assertEquals(0, tx.noRollbackFor().length, "BusinessRuleException/RuntimeException must roll back RouteService mutations");

        Route completed = Route.builder().id("RT-END").status(RouteStatus.COMPLETED).build();
        when(routeRepository.findByIdWithLock("RT-END")).thenReturn(Optional.of(completed));
        assertThrows(BusinessRuleException.class, () -> routeService.assign(
                AssignRouteRequest.builder().routeId("RT-END").driverId("D").vehicleId("V").build()));

        // Execute through Spring's actual TransactionInterceptor to prove mid-method failure calls txManager.rollback
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        TransactionStatus txStatus = new SimpleTransactionStatus();
        when(txManager.getTransaction(any(TransactionDefinition.class))).thenReturn(txStatus);

        ProxyFactory proxyFactory = new ProxyFactory(routeService);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAdvice(new TransactionInterceptor(txManager, new AnnotationTransactionAttributeSource()));
        RouteService proxiedRouteService = (RouteService) proxyFactory.getProxy();

        Route validRoute = Route.builder()
                .id("RT-TX")
                .status(RouteStatus.PLANNED)
                .originLat(11.0698)
                .originLng(77.0928)
                .stops(new ArrayList<>(List.of(RouteStop.builder().sequence(1).lat(10.7905).lng(78.7047).build())))
                .shipmentIds(new ArrayList<>())
                .build();
        Driver verifiedDriver = Driver.builder().id("DR-TX").name("Tx Driver").verificationStatus(DriverVerificationStatus.VERIFIED).status(DriverStatus.AVAILABLE).build();
        Vehicle validVehicle = Vehicle.builder().id("VH-TX").registrationNumber("TN01").status(VehicleStatus.AVAILABLE).maxWeightKg(5000).maxVolumeM3(30).build();

        when(routeRepository.findByIdWithLock("RT-TX")).thenReturn(Optional.of(validRoute));
        when(shipmentRepository.findByIdWithLock("SH-DEMO-52")).thenReturn(Optional.of(salemShipment));
        when(shipmentRepository.findById("SH-DEMO-52")).thenReturn(Optional.of(salemShipment));
        when(driverService.getById("DR-TX")).thenReturn(verifiedDriver);
        when(vehicleService.getById("VH-TX")).thenReturn(validVehicle);
        when(routeRepository.save(any(Route.class))).thenReturn(validRoute);
        // Force mid-assignment runtime exception during vehicle/driver sync after repository.save
        doThrow(new BusinessRuleException("Simulated mid-assignment sync failure"))
                .when(vehicleService).confirmAllocation(any(), any());

        assertThrows(BusinessRuleException.class, () -> proxiedRouteService.assign(
                AssignRouteRequest.builder()
                        .routeId("RT-TX")
                        .driverId("DR-TX")
                        .vehicleId("VH-TX")
                        .shipmentIds(List.of("SH-DEMO-52"))
                        .appendShipments(true)
                        .build()));

        verify(txManager).rollback(txStatus);
        verify(txManager, never()).commit(txStatus);
    }
}
