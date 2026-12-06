package com.fleetops.service;

import com.fleetops.dto.AssignRouteRequest;
import com.fleetops.dto.CreateRouteRequest;
import com.fleetops.dto.DriverDashboardResponse;
import com.fleetops.dto.DriverRouteDTO;
import com.fleetops.dto.StopRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class RouteServiceTest {

    @Mock
    private RouteRepository routeRepository;

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private DriverService driverService;

    @Mock
    private VehicleService vehicleService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private RouteService routeService;

    @BeforeEach
    void injectOptionalDependencies() {
        ReflectionTestUtils.setField(routeService, "shipmentRepository", shipmentRepository);
        ReflectionTestUtils.setField(routeService, "deliveryRepository", deliveryRepository);
        ReflectionTestUtils.setField(routeService, "userRepository", userRepository);
        ReflectionTestUtils.setField(routeService, "customerRepository", customerRepository);
        ReflectionTestUtils.setField(routeService, "notificationService", notificationService);
    }

    @Test
    @DisplayName("Create route should persist route with stops and shipmentIds")
    void createRouteWithStops() {
        StopRequest stop1 = StopRequest.builder()
                .sequence(1)
                .address("123 First Ave")
                .city("Chennai")
                .lat(13.0827)
                .lng(80.2707)
                .shipmentId("SH-1001")
                .build();

        CreateRouteRequest req = CreateRouteRequest.builder()
                .name("Morning Hub Route")
                .warehouseId("WH-01")
                .originName("Central Warehouse")
                .scheduledDate(LocalDate.now())
                .driverId("DR-01")
                .vehicleId("VH-01")
                .shipmentIds(List.of("SH-1001"))
                .stops(List.of(stop1))
                .build();

        when(warehouseRepository.findById("WH-01")).thenReturn(Optional.of(
                Warehouse.builder().id("WH-01").name("Hub 1").address("Chennai").lat(13.0).lng(80.0).build()
        ));
        when(routeRepository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Route created = routeService.create(req);

        assertNotNull(created);
        assertEquals("Morning Hub Route", created.getName());
        assertEquals(RouteStatus.PLANNED, created.getStatus());
        assertEquals(1, created.getStops().size());
        assertEquals("123 First Ave", created.getStops().get(0).getAddress());
        assertEquals(1, created.getShipmentIds().size());
        assertEquals("SH-1001", created.getShipmentIds().get(0));
        verify(routeRepository).save(any(Route.class));
    }

    @Test
    @DisplayName("Create route with waypoints and driver syncs statuses and notifies assigned driver")
    void createRouteWithWaypointsMapsStopsAndNotifiesDriver() {
        Driver driver = Driver.builder()
                .id("DR-01")
                .userId("USR-003")
                .name("Arun Kumar")
                .email("driver@fleetops.com")
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .currentShipmentIds(new ArrayList<>())
                .build();

        Vehicle vehicle = Vehicle.builder()
                .id("VH-01")
                .registrationNumber("TN-01-AA-1111")
                .status(VehicleStatus.AVAILABLE)
                .currentWeightKg(0)
                .maxWeightKg(2000)
                .currentVolumeM3(0)
                .maxVolumeM3(20)
                .build();

        Shipment shipment = Shipment.builder()
                .id("SH-2001")
                .customerId("CU-01")
                .customerName("Acme Co")
                .deliveryAddress("Vellore Highway Stop, Vellore")
                .weightKg(250)
                .volumeM3(2)
                .status(ShipmentStatus.PENDING)
                .build();

        StopRequest wp1 = StopRequest.builder()
                .sequenceOrder(1)
                .address("Vellore Highway Stop, Vellore")
                .lat(12.9165)
                .lng(79.1325)
                .shipmentId("SH-2001")
                .build();

        CreateRouteRequest req = CreateRouteRequest.builder()
                .name("Chennai - Bengaluru Corridor")
                .originAddress("Chennai Central Logistics Hub")
                .originLat(13.0827)
                .originLng(80.2707)
                .destinationAddress("Electronic City Depot")
                .destinationLat(12.8452)
                .destinationLng(77.6602)
                .totalDistanceKm(345.0)
                .estimatedDurationMin(360)
                .driverId("DR-01")
                .vehicleId("VH-01")
                .waypoints(List.of(wp1))
                .build();

        when(driverService.getById("DR-01")).thenReturn(driver);
        when(vehicleService.getById("VH-01")).thenReturn(vehicle);
        when(driverRepository.findById("DR-01")).thenReturn(Optional.of(driver));
        when(vehicleRepository.findById("VH-01")).thenReturn(Optional.of(vehicle));
        when(shipmentRepository.findById("SH-2001")).thenReturn(Optional.of(shipment));
        when(deliveryRepository.findByShipmentId("SH-2001")).thenReturn(Optional.empty());
        when(routeRepository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(shipmentRepository.save(any(Shipment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Route created = routeService.create(req);

        assertEquals("Chennai Central Logistics Hub", created.getOriginName());
        assertEquals(345.0, created.getTotalDistanceKm());
        assertEquals(2, created.getStops().size());
        assertEquals("Vellore Highway Stop, Vellore", created.getStops().get(0).getAddress());
        assertEquals("Electronic City Depot", created.getStops().get(1).getAddress());
        assertEquals("SH-2001", created.getShipmentIds().get(0));
        assertEquals(ShipmentStatus.ASSIGNED, shipment.getStatus());
        assertEquals("DR-01", shipment.getDriverId());
        assertEquals(DriverStatus.ASSIGNED, driver.getStatus());
        assertEquals(VehicleStatus.ASSIGNED, vehicle.getStatus());
        verify(notificationService).addNotification(
                eq(NotificationType.ROUTE_ASSIGNED),
                eq("New Route Assigned"),
                anyString(),
                eq(created.getId()),
                eq("USR-003")
        );
        verify(deliveryRepository).save(any(Delivery.class));
    }

    @Test
    @DisplayName("Reassigning route releases old driver back to AVAILABLE and notifies new driver")
    void reassignRouteDriverReleasesOldDriverAndNotifiesBoth() {
        Driver oldDriver = Driver.builder()
                .id("DR-01")
                .userId("USR-D1")
                .name("Driver One")
                .status(DriverStatus.ASSIGNED)
                .vehicleId("VH-01")
                .currentShipmentIds(new ArrayList<>())
                .build();

        Driver newDriver = Driver.builder()
                .id("DR-02")
                .userId("USR-D2")
                .name("Driver Two")
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .currentShipmentIds(new ArrayList<>())
                .build();

        Vehicle vehicle = Vehicle.builder()
                .id("VH-01")
                .registrationNumber("TN-01-AA-1111")
                .status(VehicleStatus.ASSIGNED)
                .maxWeightKg(2000)
                .maxVolumeM3(20)
                .build();

        Route existing = Route.builder()
                .id("RT-100")
                .name("South Corridor")
                .status(RouteStatus.PLANNED)
                .driverId("DR-01")
                .vehicleId("VH-01")
                .scheduledDate(LocalDate.now())
                .stops(new ArrayList<>())
                .shipmentIds(new ArrayList<>())
                .build();

        when(routeRepository.findById("RT-100")).thenReturn(Optional.of(existing));
        when(routeRepository.findByDriverId("DR-01")).thenReturn(List.of());
        when(routeRepository.findByDriverId("DR-02")).thenReturn(List.of());
        when(driverService.getById("DR-02")).thenReturn(newDriver);
        when(vehicleService.getById("VH-01")).thenReturn(vehicle);
        when(driverRepository.findById("DR-01")).thenReturn(Optional.of(oldDriver));
        when(driverRepository.findById("DR-02")).thenReturn(Optional.of(newDriver));
        when(vehicleRepository.findById("VH-01")).thenReturn(Optional.of(vehicle));
        when(routeRepository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Route reassigned = routeService.assign(AssignRouteRequest.builder()
                .routeId("RT-100")
                .driverId("DR-02")
                .vehicleId("VH-01")
                .build());

        assertEquals("DR-02", reassigned.getDriverId());
        assertEquals(RouteStatus.ACTIVE, reassigned.getStatus());
        assertEquals(DriverStatus.AVAILABLE, oldDriver.getStatus());
        assertEquals(DriverStatus.ON_DELIVERY, newDriver.getStatus());
        verify(notificationService).addNotification(eq(NotificationType.ROUTE_UPDATED), eq("Route Reassigned"), anyString(), eq("RT-100"), eq("USR-D1"));
        verify(notificationService).addNotification(eq(NotificationType.ROUTE_ASSIGNED), eq("New Route Assigned"), anyString(), eq("RT-100"), eq("USR-D2"));
    }

    @Test
    @DisplayName("Assigning shipment overweight for vehicle throws BusinessRuleException")
    void assignRouteExceedingVehicleCapacityThrows() {
        Driver driver = Driver.builder()
                .id("DR-01")
                .name("Driver One")
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .build();
        Vehicle smallVan = Vehicle.builder()
                .id("VH-SMALL")
                .registrationNumber("TN-09-SM-0001")
                .status(VehicleStatus.AVAILABLE)
                .currentWeightKg(100)
                .maxWeightKg(500)
                .currentVolumeM3(0)
                .maxVolumeM3(10)
                .build();
        Shipment heavy = Shipment.builder().id("SH-HVY").weightKg(450).volumeM3(2).build();
        Route route = Route.builder()
                .id("RT-HVY")
                .name("Heavy Route")
                .status(RouteStatus.PLANNED)
                .stops(new ArrayList<>())
                .shipmentIds(new ArrayList<>())
                .build();

        when(routeRepository.findById("RT-HVY")).thenReturn(Optional.of(route));
        when(driverService.getById("DR-01")).thenReturn(driver);
        when(vehicleService.getById("VH-SMALL")).thenReturn(smallVan);
        when(shipmentRepository.findById("SH-HVY")).thenReturn(Optional.of(heavy));

        assertThrows(BusinessRuleException.class, () -> routeService.assign(AssignRouteRequest.builder()
                .routeId("RT-HVY")
                .driverId("DR-01")
                .vehicleId("VH-SMALL")
                .shipmentIds(List.of("SH-HVY"))
                .build()));
    }

    @Test
    @DisplayName("Driver portal enforces isolation and builds dashboard strictly from assigned driver routes")
    void driverIsolationBlocksOtherDriverAndBuildsOwnDashboard() {
        Driver driver1 = Driver.builder().id("DR-01").email("d1@fleetops.com").name("Driver One").vehicleId("VH-01").status(DriverStatus.ASSIGNED).build();
        Driver driver2 = Driver.builder().id("DR-02").email("d2@fleetops.com").name("Driver Two").status(DriverStatus.AVAILABLE).build();

        Route routeForD1 = Route.builder()
                .id("RT-D1")
                .name("D1 Corridor")
                .driverId("DR-01")
                .vehicleId("VH-01")
                .status(RouteStatus.ACTIVE)
                .stops(List.of(RouteStop.builder().sequence(1).address("Stop A").city("Vellore").status(StopStatus.PENDING).build()))
                .shipmentIds(List.of("SH-1"))
                .build();

        Delivery delD1 = Delivery.builder().id("DEL-1").driverId("DR-01").status(DeliveryStatus.IN_TRANSIT).build();

        when(driverService.findByEmail("d1@fleetops.com")).thenReturn(driver1);
        when(driverService.findByEmail("d2@fleetops.com")).thenReturn(driver2);
        when(routeRepository.findById("RT-D1")).thenReturn(Optional.of(routeForD1));
        when(routeRepository.findByDriverId("DR-01")).thenReturn(List.of(routeForD1));
        when(deliveryRepository.findByDriverId("DR-01")).thenReturn(List.of(delD1));

        DriverRouteDTO ownRoute = routeService.getDriverRouteById("d1@fleetops.com", "RT-D1");
        assertEquals("RT-D1", ownRoute.getId());

        assertThrows(AccessDeniedException.class, () -> routeService.getDriverRouteById("d2@fleetops.com", "RT-D1"));

        DriverDashboardResponse dash = routeService.getDriverDashboard("d1@fleetops.com");
        assertEquals(1, dash.getAssignedRoutesCount());
        assertEquals(1, dash.getPendingDeliveriesCount());
        assertNotNull(dash.getNextStop());
        assertEquals("Stop A", dash.getNextStop().getAddress());
    }

    @Test
    @DisplayName("GetById should throw ResourceNotFoundException when route is missing")
    void getByIdNotFound() {
        when(routeRepository.findById("RT-UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> routeService.getById("RT-UNKNOWN"));
    }

    @Test
    @DisplayName("Assigning delivered shipment throws BusinessRuleException")
    void assignDeliveredShipmentThrows() {
        Driver driver = Driver.builder()
                .id("DR-01")
                .name("Verified Driver")
                .status(DriverStatus.AVAILABLE)
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .build();
        Vehicle vehicle = Vehicle.builder()
                .id("VH-01")
                .registrationNumber("TN-01-AA-1000")
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(2000)
                .maxVolumeM3(20)
                .build();
        Shipment delivered = Shipment.builder()
                .id("SH-DONE")
                .status(ShipmentStatus.DELIVERED)
                .weightKg(50)
                .volumeM3(1)
                .build();
        Route route = Route.builder()
                .id("RT-NEW")
                .name("Test Route")
                .status(RouteStatus.PLANNED)
                .stops(new ArrayList<>())
                .shipmentIds(new ArrayList<>())
                .build();

        when(routeRepository.findById("RT-NEW")).thenReturn(Optional.of(route));
        when(driverService.getById("DR-01")).thenReturn(driver);
        when(shipmentRepository.findById("SH-DONE")).thenReturn(Optional.of(delivered));

        assertThrows(BusinessRuleException.class, () -> routeService.assign(AssignRouteRequest.builder()
                .routeId("RT-NEW")
                .driverId("DR-01")
                .vehicleId("VH-01")
                .shipmentIds(List.of("SH-DONE"))
                .build()));
    }

    @Test
    @DisplayName("Assigning shipment already linked to another active route throws BusinessRuleException")
    void assignShipmentAlreadyOnOtherRouteThrows() {
        Driver driver = Driver.builder()
                .id("DR-01")
                .name("Verified Driver")
                .status(DriverStatus.AVAILABLE)
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .build();
        Vehicle vehicle = Vehicle.builder()
                .id("VH-01")
                .registrationNumber("TN-01-AA-1000")
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(2000)
                .maxVolumeM3(20)
                .build();
        Shipment alreadyAssigned = Shipment.builder()
                .id("SH-BUSY")
                .status(ShipmentStatus.ASSIGNED)
                .routeId("RT-OTHER")
                .weightKg(50)
                .volumeM3(1)
                .build();
        Route route = Route.builder()
                .id("RT-NEW")
                .name("New Route")
                .status(RouteStatus.PLANNED)
                .stops(new ArrayList<>())
                .shipmentIds(new ArrayList<>())
                .build();
        Route otherActive = Route.builder()
                .id("RT-OTHER")
                .name("Other Active Route")
                .status(RouteStatus.ACTIVE)
                .build();

        when(routeRepository.findById("RT-NEW")).thenReturn(Optional.of(route));
        when(routeRepository.findById("RT-OTHER")).thenReturn(Optional.of(otherActive));
        when(driverService.getById("DR-01")).thenReturn(driver);
        when(shipmentRepository.findById("SH-BUSY")).thenReturn(Optional.of(alreadyAssigned));

        assertThrows(BusinessRuleException.class, () -> routeService.assign(AssignRouteRequest.builder()
                .routeId("RT-NEW")
                .driverId("DR-01")
                .vehicleId("VH-01")
                .shipmentIds(List.of("SH-BUSY"))
                .build()));
    }

    @Test
    @DisplayName("Assigning vehicle already booked on same-day planned route throws BusinessRuleException")
    void assignConflictingPlannedVehicleThrows() {
        LocalDate today = LocalDate.now();
        Driver driver = Driver.builder()
                .id("DR-01")
                .name("Verified Driver")
                .status(DriverStatus.AVAILABLE)
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .build();
        Vehicle vehicle = Vehicle.builder()
                .id("VH-01")
                .registrationNumber("TN-01-AA-1000")
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(2000)
                .maxVolumeM3(20)
                .build();
        Route targetRoute = Route.builder()
                .id("RT-NEW")
                .name("Target Route")
                .status(RouteStatus.PLANNED)
                .scheduledDate(today)
                .stops(new ArrayList<>())
                .shipmentIds(new ArrayList<>())
                .build();
        Route conflictingPlanned = Route.builder()
                .id("RT-CONFLICT")
                .name("Morning Corridor")
                .status(RouteStatus.PLANNED)
                .scheduledDate(today)
                .vehicleId("VH-01")
                .build();

        when(routeRepository.findById("RT-NEW")).thenReturn(Optional.of(targetRoute));
        when(driverService.getById("DR-01")).thenReturn(driver);
        when(vehicleService.getById("VH-01")).thenReturn(vehicle);
        when(routeRepository.findByVehicleId("VH-01")).thenReturn(List.of(conflictingPlanned));

        assertThrows(BusinessRuleException.class, () -> routeService.assign(AssignRouteRequest.builder()
                .routeId("RT-NEW")
                .driverId("DR-01")
                .vehicleId("VH-01")
                .build()));
    }

    @Test
    @DisplayName("Assign mutates stops collection in place for orphanRemoval Hibernate safety")
    void assignPreservesStopsCollectionReference() {
        List<RouteStop> originalStops = new ArrayList<>();
        originalStops.add(RouteStop.builder().sequence(1).address("Old Stop").lat(13.0).lng(80.2).build());

        Driver driver = Driver.builder().id("DR-01").name("Arun").status(DriverStatus.AVAILABLE)
                .verificationStatus(DriverVerificationStatus.VERIFIED).licenseExpiry(LocalDate.now().plusYears(2)).build();
        Vehicle vehicle = Vehicle.builder().id("VH-01").registrationNumber("TN-01-AA-1111")
                .maxWeightKg(1000).maxVolumeM3(10).status(VehicleStatus.AVAILABLE).build();

        Route route = Route.builder()
                .id("RT-STOP-SAFE")
                .name("Stop Safe Corridor")
                .status(RouteStatus.PLANNED)
                .scheduledDate(LocalDate.now().plusDays(1))
                .originLat(13.0)
                .originLng(80.2)
                .stops(originalStops)
                .shipmentIds(new ArrayList<>())
                .build();

        when(routeRepository.findById("RT-STOP-SAFE")).thenReturn(Optional.of(route));
        when(driverService.getById("DR-01")).thenReturn(driver);
        when(vehicleService.getById("VH-01")).thenReturn(vehicle);
        when(routeRepository.save(any(Route.class))).thenAnswer(inv -> inv.getArgument(0));

        Route saved = routeService.assign(AssignRouteRequest.builder()
                .routeId("RT-STOP-SAFE")
                .driverId("DR-01")
                .vehicleId("VH-01")
                .stops(List.of(StopRequest.builder().address("New Stop, Salem").lat(11.66).lng(78.14).build()))
                .build());

        assertSame(originalStops, saved.getStops());
        assertEquals(1, saved.getStops().size());
        assertEquals("New Stop, Salem", saved.getStops().get(0).getAddress());
    }
}
