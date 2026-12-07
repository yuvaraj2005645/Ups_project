package com.fleetops.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetops.ai.AiClient;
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

import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AdminAiServiceTest {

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
    private WarehouseRepository warehouseRepository;
    @Mock
    private AiClient aiClient;
    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private AdminAiService adminAiService;

    private Shipment sampleShipment;
    private Vehicle sampleVehicle;

    @BeforeEach
    void setUp() {
        sampleShipment = Shipment.builder()
                .id("SH-3001")
                .customerName("Global Logistics")
                .deliveryAddress("Chennai Port Hub")
                .status(ShipmentStatus.FAILED_DELIVERY)
                .priority(ShipmentPriority.HIGH)
                .createdAt(LocalDateTime.now().minusDays(2))
                .build();

        sampleVehicle = Vehicle.builder()
                .id("VH-3001")
                .registrationNumber("TN05AB1000")
                .manufacturer("Ashok Leyland")
                .model("Boss")
                .type(VehicleType.HEAVY_TRUCK)
                .status(VehicleStatus.UNDER_MAINTENANCE)
                .maxWeightKg(5000.0)
                .currentWeightKg(0.0)
                .maxVolumeM3(30.0)
                .currentVolumeM3(0.0)
                .build();
    }

    @Test
    @DisplayName("Demand forecast should label demo forecast when sample count is low")
    void testDemandForecast() {
        when(shipmentRepository.findAll()).thenReturn(List.of(sampleShipment));
        when(warehouseRepository.findAll()).thenReturn(Collections.emptyList());

        DemandForecastResponse res = adminAiService.getDemandForecast();

        assertNotNull(res);
        assertTrue(res.isDemonstrationForecast());
        assertEquals(7, res.getProjections().size());
        assertNotNull(res.getDisclaimer());
    }

    @Test
    @DisplayName("Fleet utilization insights should calculate vehicle payload percentages")
    void testFleetUtilization() {
        Vehicle activeVehicle = Vehicle.builder()
                .id("VH-ACTIVE")
                .registrationNumber("TN05CD2000")
                .manufacturer("Eicher")
                .model("Pro")
                .type(VehicleType.DELIVERY_VAN)
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(2000.0)
                .currentWeightKg(200.0) // 10%
                .maxVolumeM3(15.0)
                .currentVolumeM3(1.5)
                .build();

        when(vehicleRepository.findAll()).thenReturn(List.of(activeVehicle, sampleVehicle));

        FleetUtilizationInsightsResponse res = adminAiService.getFleetUtilizationInsights();

        assertNotNull(res);
        assertEquals(2, res.getTotalFleetCount());
        assertFalse(res.getUnderutilizedVehicles().isEmpty());
    }

    @Test
    @DisplayName("Anomaly detection should flag failed deliveries and maintenance assets")
    void testAnomalyDetection() {
        when(shipmentRepository.findAll()).thenReturn(List.of(sampleShipment));
        when(routeRepository.findAll()).thenReturn(Collections.emptyList());
        when(vehicleRepository.findAll()).thenReturn(List.of(sampleVehicle));

        AnomalyDetectionResponse res = adminAiService.detectAnomalies();

        assertNotNull(res);
        assertEquals(2, res.getAnomaliesFound());
    }

    @Test
    @DisplayName("Report summaries should aggregate operational indicators")
    void testReportSummary() {
        when(shipmentRepository.findAll()).thenReturn(List.of(sampleShipment));
        when(vehicleRepository.findAll()).thenReturn(List.of(sampleVehicle));
        when(driverRepository.findAll()).thenReturn(Collections.emptyList());
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());

        ReportSummaryDtos.Response res = adminAiService.generateReportSummary(new ReportSummaryDtos.Request("today"));

        assertNotNull(res);
        assertNotNull(res.getExecutiveSummary());
        assertFalse(res.getKeyHighlights().isEmpty());
    }

    @Test
    @DisplayName("Natural language query should answer factual questions regarding unavailable vehicles")
    void testNaturalLanguageQuery() {
        when(shipmentRepository.findAll()).thenReturn(Collections.emptyList());
        when(vehicleRepository.findAll()).thenReturn(List.of(sampleVehicle));
        when(driverRepository.findAll()).thenReturn(Collections.emptyList());
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());

        NaturalLanguageQueryDtos.Request req = NaturalLanguageQueryDtos.Request.builder()
                .query("Which vehicles are currently unavailable?")
                .build();

        NaturalLanguageQueryDtos.Response res = adminAiService.answerOperationsQuery(req);

        assertNotNull(res);
        assertTrue(res.isSupportedByData());
        assertTrue(res.getAnswer().contains("TN05AB1000"));
    }

    @Test
    @DisplayName("Fleet utilization handles vehicles with null type, status, manufacturer, or model without NPE")
    void testFleetUtilizationNullSafe() {
        Vehicle partialVehicle = Vehicle.builder()
                .id("VH-PARTIAL")
                .registrationNumber("KA09XX0001")
                .maxWeightKg(1000.0)
                .currentWeightKg(100.0)
                .maxVolumeM3(10.0)
                .currentVolumeM3(1.0)
                .build();

        when(vehicleRepository.findAll()).thenReturn(List.of(partialVehicle));

        FleetUtilizationInsightsResponse res = adminAiService.getFleetUtilizationInsights();

        assertNotNull(res);
        assertEquals(1, res.getTotalFleetCount());
    }
}
