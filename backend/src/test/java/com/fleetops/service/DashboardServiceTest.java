package com.fleetops.service;

import com.fleetops.dto.ChartAnalyticsResponse;
import com.fleetops.dto.DashboardOverviewResponse;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock private ShipmentRepository shipmentRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private DeliveryRepository deliveryRepository;

    @InjectMocks
    private DashboardService dashboardService;

    private List<Shipment> sampleShipments;
    private List<Vehicle> sampleVehicles;
    private List<Driver> sampleDrivers;
    private List<Route> sampleRoutes;
    private List<Delivery> sampleDeliveries;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.now();

        sampleShipments = List.of(
                Shipment.builder()
                        .id("SH-101")
                        .customerName("Apex Logistics")
                        .pickupAddress("Chennai Hub")
                        .deliveryAddress("Velachery")
                        .weightKg(120)
                        .priority(ShipmentPriority.HIGH)
                        .status(ShipmentStatus.DELIVERED)
                        .driverId("DR-1")
                        .routeId("RT-1")
                        .createdAt(now.minusDays(1))
                        .build(),
                Shipment.builder()
                        .id("SH-102")
                        .customerName("Metro Retail")
                        .pickupAddress("Ambattur")
                        .deliveryAddress("Anna Nagar")
                        .weightKg(90)
                        .priority(ShipmentPriority.URGENT)
                        .status(ShipmentStatus.DELAYED)
                        .driverId("DR-2")
                        .routeId("RT-2")
                        .createdAt(now.minusDays(2))
                        .build(),
                Shipment.builder()
                        .id("SH-103")
                        .customerName("South Pharma")
                        .pickupAddress("Guindy")
                        .deliveryAddress("Adyar")
                        .weightKg(45)
                        .priority(ShipmentPriority.STANDARD)
                        .status(ShipmentStatus.IN_TRANSIT)
                        .driverId("DR-1")
                        .routeId("RT-1")
                        .createdAt(now.minusDays(40))
                        .build()
        );

        sampleVehicles = List.of(
                Vehicle.builder()
                        .id("VH-1")
                        .registrationNumber("TN01AB1234")
                        .manufacturer("Tata")
                        .model("Ace Gold")
                        .type(VehicleType.MINI_TRUCK)
                        .maxWeightKg(1000)
                        .currentWeightKg(900)
                        .maxVolumeM3(12)
                        .currentVolumeM3(9)
                        .status(VehicleStatus.IN_TRANSIT)
                        .driverId("DR-1")
                        .build(),
                Vehicle.builder()
                        .id("VH-2")
                        .registrationNumber("TN02XY5678")
                        .manufacturer("Ashok Leyland")
                        .model("Dost")
                        .type(VehicleType.PICKUP_TRUCK)
                        .maxWeightKg(1500)
                        .currentWeightKg(300)
                        .maxVolumeM3(14)
                        .currentVolumeM3(2)
                        .status(VehicleStatus.AVAILABLE)
                        .driverId("DR-2")
                        .build()
        );

        sampleDrivers = List.of(
                Driver.builder()
                        .id("DR-1")
                        .name("Arun Kumar")
                        .status(DriverStatus.ON_DELIVERY)
                        .totalDeliveries(15)
                        .successfulDeliveries(15)
                        .performanceRating(4.8)
                        .city("Chennai")
                        .build(),
                Driver.builder()
                        .id("DR-2")
                        .name("Vikram Rao")
                        .status(DriverStatus.AVAILABLE)
                        .totalDeliveries(8)
                        .successfulDeliveries(5)
                        .performanceRating(3.2)
                        .city("Coimbatore")
                        .build()
        );

        sampleRoutes = List.of(
                Route.builder()
                        .id("RT-1")
                        .name("Chennai North Loop")
                        .status(RouteStatus.COMPLETED)
                        .driverId("DR-1")
                        .vehicleId("VH-1")
                        .estimatedDurationMin(120)
                        .startedAt(now.minusHours(3))
                        .completedAt(now.minusMinutes(70))
                        .totalDistanceKm(42.5)
                        .scheduledDate(LocalDate.now())
                        .createdAt(now.minusDays(1))
                        .stops(List.of(
                                RouteStop.builder().sequence(1).status(StopStatus.COMPLETED).build(),
                                RouteStop.builder().sequence(2).status(StopStatus.COMPLETED).build()
                        ))
                        .build(),
                Route.builder()
                        .id("RT-2")
                        .name("West Express")
                        .status(RouteStatus.ACTIVE)
                        .driverId("DR-2")
                        .vehicleId("VH-2")
                        .estimatedDurationMin(90)
                        .totalDistanceKm(35.0)
                        .scheduledDate(LocalDate.now().minusDays(2))
                        .createdAt(now.minusDays(2))
                        .stops(List.of(
                                RouteStop.builder().sequence(1).status(StopStatus.COMPLETED).build(),
                                RouteStop.builder().sequence(2).status(StopStatus.PENDING).build()
                        ))
                        .build()
        );

        sampleDeliveries = List.of(
                Delivery.builder()
                        .id("DL-1")
                        .shipmentId("SH-101")
                        .driverId("DR-1")
                        .routeId("RT-1")
                        .destinationAddress("Velachery")
                        .destinationCity("Chennai")
                        .receiverName("Priya")
                        .status(DeliveryStatus.DELIVERED)
                        .deliveryDate(now.minusDays(1))
                        .createdAt(now.minusDays(1))
                        .build(),
                Delivery.builder()
                        .id("DL-2")
                        .shipmentId("SH-102")
                        .driverId("DR-2")
                        .routeId("RT-2")
                        .destinationAddress("Anna Nagar")
                        .destinationCity("Chennai")
                        .status(DeliveryStatus.FAILED)
                        .failureReason("Shop closed")
                        .createdAt(now.minusMonths(1))
                        .build()
        );
    }

    private void stubAll() {
        when(shipmentRepository.findAll()).thenReturn(sampleShipments);
        when(vehicleRepository.findAll()).thenReturn(sampleVehicles);
        when(driverRepository.findAll()).thenReturn(sampleDrivers);
        when(routeRepository.findAll()).thenReturn(sampleRoutes);
        when(deliveryRepository.findAll()).thenReturn(sampleDeliveries);
    }

    @Test
    void overviewPopulatesShipmentActivityAndEnrichedFleetMetadata() {
        stubAll();

        DashboardOverviewResponse overview = dashboardService.getOverview("week", false);

        assertEquals(2L, overview.getTotalShipments());
        assertEquals(3L, overview.getAllTimeTotalShipments());
        assertEquals(0L, overview.getAvailableVehicles());
        assertNotNull(overview.getShipmentActivityData());
        assertFalse(overview.getShipmentActivityData().isEmpty());
        assertEquals(2, overview.getVehicleUtilizationData().size());
        assertTrue(overview.getVehicleUtilizationData().stream()
                .anyMatch(v -> "Chennai North Loop".equals(v.get("assignedRouteName"))));
    }

    @Test
    void vehicleUtilizationAnalyticsCalculatesRealFleetSummaryAndRouteJoin() {
        when(vehicleRepository.findAll()).thenReturn(sampleVehicles);
        when(driverRepository.findAll()).thenReturn(sampleDrivers);
        when(routeRepository.findAll()).thenReturn(sampleRoutes);

        ChartAnalyticsResponse res = dashboardService.getChartAnalytics(
                "vehicle-utilization", null, null, null, null, null, null, null, null
        );

        assertFalse(res.isDateFilterSupported());
        assertEquals(2, ((Number) res.getSummary().get("totalVehicles")).intValue());
        assertEquals(55.0, ((Number) res.getSummary().get("avgUtilizationPct")).doubleValue());
        assertEquals(90.0, ((Number) res.getSummary().get("highestUtilizationPct")).doubleValue());
        assertEquals(20.0, ((Number) res.getSummary().get("lowestUtilizationPct")).doubleValue());
        assertEquals(1L, ((Number) res.getSummary().get("underutilizedVehicles")).longValue());
        Map<String, Object> topVehicle = res.getSeriesData().get(0);
        assertEquals("TN01AB1234", topVehicle.get("regNumber"));
        assertEquals("Chennai North Loop", topVehicle.get("assignedRouteName"));
    }

    @Test
    void shipmentActivityFiltersByDateAndSearch() {
        when(shipmentRepository.findAll()).thenReturn(sampleShipments);
        when(deliveryRepository.findAll()).thenReturn(sampleDeliveries);

        ChartAnalyticsResponse weekRes = dashboardService.getChartAnalytics(
                "shipment-activity", "week", null, null, null, null, null, null, "Apex"
        );
        assertTrue(weekRes.isDateFilterSupported());
        assertEquals(1, ((Number) weekRes.getSummary().get("totalShipments")).intValue());
        assertEquals("SH-101", weekRes.getRecords().get(0).get("id"));
    }

    @Test
    void routeAndDriverAnalyticsComputeDurationAndSuccessRates() {
        when(driverRepository.findAll()).thenReturn(sampleDrivers);
        ChartAnalyticsResponse driverRes = dashboardService.getChartAnalytics(
                "driver-performance", "all", null, null, null, null, null, null, null
        );
        assertEquals("Arun Kumar", driverRes.getSummary().get("highestPerformingDriver"));
        assertEquals(1L, ((Number) driverRes.getSummary().get("driversRequiringAttention")).longValue());

        when(deliveryRepository.findAll()).thenReturn(sampleDeliveries);
        ChartAnalyticsResponse scopedDriverRes = dashboardService.getChartAnalytics(
                "driver-performance", "week", null, null, null, null, null, null, null
        );
        assertTrue(scopedDriverRes.isDateFilterSupported());
        assertEquals(1L, ((Number) scopedDriverRes.getSummary().get("completedDeliveries")).longValue());

        when(routeRepository.findAll()).thenReturn(sampleRoutes);
        when(vehicleRepository.findAll()).thenReturn(sampleVehicles);
        ChartAnalyticsResponse routeRes = dashboardService.getChartAnalytics(
                "route-performance", "all", null, null, null, null, null, null, null
        );
        assertEquals(2, ((Number) routeRes.getSummary().get("totalRoutes")).intValue());
        assertEquals(110L, ((Number) routeRes.getSeriesData().get(0).get("actualDurationMin")).longValue());
    }

    @Test
    void customDateRangeRejectsStartAfterEnd() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
                dashboardService.getChartAnalytics(
                        "monthly-deliveries",
                        "custom",
                        LocalDate.of(2026, 12, 10),
                        LocalDate.of(2026, 12, 1),
                        null, null, null, null, null
                ));
        assertTrue(ex.getMessage().contains("Start date"));
    }

    @Test
    void driverPerformanceHandlesUnratedDriversWithoutNullPointer() {
        Driver unrated = Driver.builder()
                .id("DR-NEW")
                .name("New Driver")
                .status(DriverStatus.INACTIVE)
                .performanceRating(0.0)
                .totalDeliveries(0)
                .successfulDeliveries(0)
                .build();
        when(driverRepository.findAll()).thenReturn(List.of(unrated, sampleDrivers.get(0)));

        ChartAnalyticsResponse res = dashboardService.getChartAnalytics(
                "driver-performance", "all", null, null, null, null, null, null, null
        );
        assertEquals(2, ((Number) res.getSummary().get("totalDrivers")).intValue());
        assertEquals(sampleDrivers.get(0).getPerformanceRating(),
                ((Number) res.getSummary().get("avgPerformanceRating")).doubleValue());
    }
}
