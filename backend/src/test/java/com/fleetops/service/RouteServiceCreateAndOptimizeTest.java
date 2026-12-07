package com.fleetops.service;

import com.fleetops.dto.CreateRouteRequest;
import com.fleetops.dto.OptimizeRouteRequest;
import com.fleetops.dto.RouteOptimizationResponse;
import com.fleetops.dto.StopRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ValidationException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RouteServiceCreateAndOptimizeTest {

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

    private Warehouse activeHub;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(routeService, "shipmentRepository", shipmentRepository);
        ReflectionTestUtils.setField(routeService, "deliveryRepository", deliveryRepository);
        ReflectionTestUtils.setField(routeService, "userRepository", userRepository);
        ReflectionTestUtils.setField(routeService, "customerRepository", customerRepository);
        ReflectionTestUtils.setField(routeService, "notificationService", notificationService);

        activeHub = Warehouse.builder()
                .id("WH-01")
                .name("Chennai Central Hub")
                .address("Ambattur Industrial Estate")
                .city("Chennai")
                .lat(13.0827)
                .lng(80.2707)
                .status(WarehouseStatus.ACTIVE)
                .build();
    }

    @Test
    @DisplayName("Creates route with full metadata (priority, departureTime, returnWarehouse, driving & service durations)")
    void createRoutePersistsEnhancedMetadata() {
        Warehouse returnHub = Warehouse.builder()
                .id("WH-02")
                .name("Coimbatore Depot")
                .address("Peelamedu")
                .city("Coimbatore")
                .lat(11.0168)
                .lng(76.9558)
                .status(WarehouseStatus.ACTIVE)
                .build();

        CreateRouteRequest req = CreateRouteRequest.builder()
                .name("Chennai Hub → Vellore & Salem")
                .warehouseId("WH-01")
                .returnWarehouseId("WH-02")
                .scheduledDate(LocalDate.now().plusDays(1))
                .departureTime("08:30")
                .priority(ShipmentPriority.HIGH)
                .description("Fragile cold-chain run")
                .totalDistanceKm(365.4)
                .drivingDurationMin(440)
                .serviceDurationMin(30)
                .estimatedDurationMin(470)
                .estimatedCompletionTime("16:20")
                .distanceSource("CLIENT_OSRM")
                .optimized(true)
                .shipmentIds(List.of("SH-1", "SH-2"))
                .stops(List.of(
                        StopRequest.builder().sequence(1).shipmentId("SH-1").address("Vellore").lat(12.9165).lng(79.1325).estimatedArrival("10:45").build(),
                        StopRequest.builder().sequence(2).shipmentId("SH-2").address("Salem").lat(11.6643).lng(78.1460).estimatedArrival("13:15").build()
                ))
                .build();

        when(routeRepository.existsByNameIgnoreCaseAndStatusIn(eq("Chennai Hub → Vellore & Salem"), anyList())).thenReturn(false);
        when(warehouseRepository.findById("WH-01")).thenReturn(Optional.of(activeHub));
        when(warehouseRepository.findById("WH-02")).thenReturn(Optional.of(returnHub));
        when(routeRepository.save(any(Route.class))).thenAnswer(inv -> inv.getArgument(0));

        Route saved = routeService.create(req);

        assertEquals("Chennai Hub → Vellore & Salem", saved.getName());
        assertEquals("08:30", saved.getDepartureTime());
        assertEquals("WH-02", saved.getReturnWarehouseId());
        assertEquals(ShipmentPriority.HIGH, saved.getPriority());
        assertEquals("Fragile cold-chain run", saved.getDescription());
        assertEquals(440, saved.getDrivingDurationMin());
        assertEquals(30, saved.getServiceDurationMin());
        assertEquals(470, saved.getEstimatedDurationMin());
        assertEquals("16:20", saved.getEstimatedCompletionTime());
        assertEquals("CLIENT_OSRM", saved.getDistanceSource());
        assertTrue(saved.isOptimized());
        // Appends return hub final stop on top of the 2 delivery stops
        assertEquals(3, saved.getStops().size());
        assertEquals(List.of("SH-1", "SH-2"), saved.getShipmentIds());
    }

    @Test
    @DisplayName("Rejects duplicate names, past planned dates, invalid departure times, inactive hubs, and duplicate stops")
    void createRouteValidationGuards() {
        // 1. Duplicate open route name
        when(routeRepository.existsByNameIgnoreCaseAndStatusIn(eq("Duplicate Trunk"), anyList())).thenReturn(true);
        assertThrows(BusinessRuleException.class, () -> routeService.create(
                CreateRouteRequest.builder().name("Duplicate Trunk").build()));

        // 2. Past departure date for PLANNED route
        when(routeRepository.existsByNameIgnoreCaseAndStatusIn(eq("Past Plan"), anyList())).thenReturn(false);
        assertThrows(BusinessRuleException.class, () -> routeService.create(
                CreateRouteRequest.builder().name("Past Plan").scheduledDate(LocalDate.now().minusDays(1)).build()));

        // 3. Invalid departure time
        assertThrows(ValidationException.class, () -> routeService.create(
                CreateRouteRequest.builder().name("Bad Time").scheduledDate(LocalDate.now()).departureTime("25:99").build()));

        // 4. Inactive origin warehouse
        Warehouse inactiveWh = Warehouse.builder().id("WH-OFF").name("Closed Depot").status(WarehouseStatus.INACTIVE).build();
        when(warehouseRepository.findById("WH-OFF")).thenReturn(Optional.of(inactiveWh));
        assertThrows(BusinessRuleException.class, () -> routeService.create(
                CreateRouteRequest.builder().name("Closed Hub Run").warehouseId("WH-OFF").scheduledDate(LocalDate.now()).build()));

        // 5. Duplicate shipment stop
        when(warehouseRepository.findById("WH-01")).thenReturn(Optional.of(activeHub));
        assertThrows(BusinessRuleException.class, () -> routeService.create(
                CreateRouteRequest.builder()
                        .name("Dup Stop Run")
                        .warehouseId("WH-01")
                        .scheduledDate(LocalDate.now())
                        .stops(List.of(
                                StopRequest.builder().shipmentId("SH-1").address("Addr 1").lat(12.9).lng(79.1).build(),
                                StopRequest.builder().shipmentId("SH-1").address("Addr 1").lat(12.9).lng(79.1).build()
                        ))
                        .build()));
    }

    @Test
    @DisplayName("Constrained 2-opt route optimizer minimizes backtracking while preserving pinned stops")
    void optimizePreservesPinnedStopsAndReducesDistance() {
        when(warehouseRepository.findById("WH-01")).thenReturn(Optional.of(activeHub));

        // Origin Chennai (13.08, 80.27) -> Far Madurai (9.92, 78.12) -> Close Vellore (12.91, 79.13) -> Trichy (10.79, 78.70)
        // Pin Trichy at index 2 (last), let optimizer reorder Vellore before Madurai
        OptimizeRouteRequest req = OptimizeRouteRequest.builder()
                .warehouseId("WH-01")
                .serviceMinutesPerStop(15)
                .stops(List.of(
                        StopRequest.builder().shipmentId("SH-MADURAI").address("Madurai").lat(9.9252).lng(78.1198).pinned(false).build(),
                        StopRequest.builder().shipmentId("SH-VELLORE").address("Vellore").lat(12.9165).lng(79.1325).pinned(false).build(),
                        StopRequest.builder().shipmentId("SH-TRICHY").address("Trichy").lat(10.7905).lng(78.7047).pinned(true).build()
                ))
                .build();

        RouteOptimizationResponse res = routeService.optimize(req);

        assertTrue(res.isConstraintsPreserved());
        assertEquals("Nearest-Neighbor + 2-opt heuristic (distance-based)", res.getAlgorithm());
        assertEquals("SH-TRICHY", res.getOptimizedStops().get(2).getShipmentId());
        assertEquals("SH-VELLORE", res.getOptimizedStops().get(0).getShipmentId());
        assertTrue(res.getOptimizedDistanceKm() < res.getOriginalDistanceKm());
        assertTrue(res.getDistanceSavedKm() > 50.0);
        assertEquals(45, res.getEstimatedServiceMin());
        assertTrue(res.getTotalOperationalMin() > res.getEstimatedDrivingMin());
    }
}
