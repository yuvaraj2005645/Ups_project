package com.fleetops.service;

import com.fleetops.ai.AiClient;
import com.fleetops.dto.ai.NaturalLanguageQueryDtos;
import com.fleetops.exception.AiProviderException;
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
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class OperationsAssistantServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ShipmentRepository shipmentRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private DeliveryRepository deliveryRepository;
    @Mock private NotificationService notificationService;
    @Mock private DriverService driverService;
    @Mock private AiClient aiClient;

    @InjectMocks
    private OperationsAssistantService assistantService;

    private User adminUser;
    private User dispatcherUser;
    private User driverUser;
    private Driver driverD01;
    private Vehicle availVehicle;
    private Vehicle maintVehicle;
    private Shipment delayedShipment;
    private Shipment failedShipmentChennai1;
    private Shipment failedShipmentChennai2;
    private Shipment failedShipmentVellore;
    private Shipment deliveredThisMonth;
    private Shipment driverPendingShipment;
    private Delivery failedDeliveryChennai1;
    private Delivery failedDeliveryVellore;
    private Delivery deliveredDeliveryThisMonth;
    private Route activeRouteD01;
    private Route otherDriverRoute;

    @BeforeEach
    void setUp() {
        adminUser = User.builder().id("USR-001").name("Admin").email("admin@fleetops.com").role(Role.ADMIN).active(true).build();
        dispatcherUser = User.builder().id("USR-002").name("Dispatcher").email("dispatcher@fleetops.com").role(Role.DISPATCHER).active(true).build();
        driverUser = User.builder().id("USR-003").name("Ravi Kumar").email("driver@fleetops.com").role(Role.DRIVER).active(true).build();

        driverD01 = Driver.builder()
                .id("D-01")
                .name("Ravi Kumar")
                .email("driver@fleetops.com")
                .status(DriverStatus.ON_DELIVERY)
                .vehicleId("VH-001")
                .userId("USR-003")
                .build();

        availVehicle = Vehicle.builder()
                .id("VH-001")
                .registrationNumber("TN01AA1111")
                .manufacturer("Tata")
                .model("Ace")
                .type(VehicleType.DELIVERY_VAN)
                .status(VehicleStatus.AVAILABLE)
                .maxWeightKg(1000)
                .currentWeightKg(100)
                .maxVolumeM3(10)
                .currentVolumeM3(1)
                .build();

        maintVehicle = Vehicle.builder()
                .id("VH-002")
                .registrationNumber("TN02BB2222")
                .manufacturer("Ashok Leyland")
                .model("Dost")
                .type(VehicleType.PICKUP_TRUCK)
                .status(VehicleStatus.UNDER_MAINTENANCE)
                .maxWeightKg(2000)
                .currentWeightKg(0)
                .maxVolumeM3(15)
                .currentVolumeM3(0)
                .build();

        delayedShipment = Shipment.builder()
                .id("SH-101")
                .customerName("Apex Retail")
                .deliveryAddress("12 Anna Salai, Chennai")
                .status(ShipmentStatus.DELAYED)
                .priority(ShipmentPriority.URGENT)
                .expectedDeliveryDate(LocalDate.now())
                .driverId("D-02")
                .routeId("RT-002")
                .build();

        failedShipmentChennai1 = Shipment.builder()
                .id("SH-102")
                .customerName("Metro Corp")
                .deliveryAddress("45 T Nagar, Chennai")
                .status(ShipmentStatus.FAILED_DELIVERY)
                .priority(ShipmentPriority.HIGH)
                .driverId("D-01")
                .build();

        failedShipmentChennai2 = Shipment.builder()
                .id("SH-103")
                .customerName("Southern Foods")
                .deliveryAddress("88 Adyar, Chennai")
                .status(ShipmentStatus.FAILED_DELIVERY)
                .priority(ShipmentPriority.STANDARD)
                .driverId("D-02")
                .build();

        failedShipmentVellore = Shipment.builder()
                .id("SH-104")
                .customerName("Vellore Traders")
                .deliveryAddress("10 Katpadi Road, Vellore")
                .status(ShipmentStatus.FAILED_DELIVERY)
                .priority(ShipmentPriority.STANDARD)
                .driverId("D-02")
                .build();

        deliveredThisMonth = Shipment.builder()
                .id("SH-105")
                .customerName("Global Goods")
                .deliveryAddress("Hosur Tech Park, Hosur")
                .status(ShipmentStatus.DELIVERED)
                .priority(ShipmentPriority.STANDARD)
                .updatedAt(LocalDateTime.now())
                .build();

        driverPendingShipment = Shipment.builder()
                .id("SH-106")
                .customerName("Sunrise Pharma")
                .deliveryAddress("99 Guindy, Chennai")
                .status(ShipmentStatus.OUT_FOR_DELIVERY)
                .priority(ShipmentPriority.HIGH)
                .driverId("D-01")
                .routeId("RT-001")
                .build();

        failedDeliveryChennai1 = Delivery.builder()
                .id("DL-102")
                .shipmentId("SH-102")
                .driverId("D-01")
                .destinationAddress("45 T Nagar, Chennai")
                .destinationCity("Chennai")
                .status(DeliveryStatus.FAILED)
                .failureReason("Recipient unavailable")
                .build();

        failedDeliveryVellore = Delivery.builder()
                .id("DL-104")
                .shipmentId("SH-104")
                .driverId("D-02")
                .destinationAddress("10 Katpadi Road, Vellore")
                .destinationCity("Vellore")
                .status(DeliveryStatus.FAILED)
                .failureReason("Shop closed")
                .build();

        deliveredDeliveryThisMonth = Delivery.builder()
                .id("DL-105")
                .shipmentId("SH-105")
                .destinationCity("Hosur")
                .receiverName("Meera")
                .status(DeliveryStatus.DELIVERED)
                .deliveryDate(LocalDateTime.now())
                .build();

        activeRouteD01 = Route.builder()
                .id("RT-001")
                .name("Chennai South Corridor")
                .status(RouteStatus.ACTIVE)
                .driverId("D-01")
                .vehicleId("VH-001")
                .totalDistanceKm(42.5)
                .stops(List.of(
                        RouteStop.builder()
                                .sequence(1)
                                .shipmentId("SH-106")
                                .address("99 Guindy, Chennai")
                                .city("Chennai")
                                .status(StopStatus.PENDING)
                                .estimatedArrival("11:30 AM")
                                .build()
                ))
                .build();

        otherDriverRoute = Route.builder()
                .id("RT-002")
                .name("Vellore Express")
                .status(RouteStatus.ACTIVE)
                .driverId("D-02")
                .vehicleId("VH-003")
                .totalDistanceKm(110.0)
                .build();
    }

    @Test
    @DisplayName("TEST 1: Admin query for unavailable vehicles returns real unavailable vehicles")
    void testAdminUnavailableVehicles() {
        when(vehicleRepository.findAll()).thenReturn(List.of(availVehicle, maintVehicle));
        when(shipmentRepository.findAll()).thenReturn(Collections.emptyList());
        when(driverRepository.findAll()).thenReturn(Collections.emptyList());
        when(routeRepository.findAll()).thenReturn(Collections.emptyList());
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());

        var res = assistantService.answerAsAdmin(
                NaturalLanguageQueryDtos.Request.builder().query("Which vehicles are currently unavailable?").build()
        );

        assertEquals("ADMIN", res.getAuthorizedRole());
        assertEquals(1, res.getSupportingRecordsCount());
        assertTrue(res.getAnswer().contains("TN02BB2222"));
        assertFalse(res.getAnswer().contains("TN01AA1111"));
    }

    @Test
    @DisplayName("TEST 2: Admin query for failed delivery areas ranks actual database areas without double-counting")
    void testAdminFailedDeliveriesByArea() {
        when(shipmentRepository.findAll()).thenReturn(List.of(failedShipmentChennai1, failedShipmentChennai2, failedShipmentVellore));
        when(deliveryRepository.findAll()).thenReturn(List.of(failedDeliveryChennai1, failedDeliveryVellore));
        when(routeRepository.findAll()).thenReturn(Collections.emptyList());
        when(vehicleRepository.findAll()).thenReturn(Collections.emptyList());
        when(driverRepository.findAll()).thenReturn(Collections.emptyList());

        var res = assistantService.answerAsAdmin(
                NaturalLanguageQueryDtos.Request.builder().query("Which areas had the most failed deliveries?").build()
        );

        assertEquals(3, res.getSupportingRecordsCount());
        assertTrue(res.getAnswer().contains("Chennai"));
        assertTrue(res.getAnswer().contains("highest count (2)"));
    }

    @Test
    @DisplayName("Admin monthly delivered, low utilization, and active routes queries use real records")
    void testAdminAdditionalOperationalQueries() {
        when(shipmentRepository.findAll()).thenReturn(List.of(deliveredThisMonth, delayedShipment));
        when(deliveryRepository.findAll()).thenReturn(List.of(deliveredDeliveryThisMonth));
        when(vehicleRepository.findAll()).thenReturn(List.of(availVehicle, maintVehicle));
        when(routeRepository.findAll()).thenReturn(List.of(activeRouteD01, otherDriverRoute));
        when(driverRepository.findAll()).thenReturn(List.of(driverD01));

        var monthly = assistantService.answerAsAdmin(
                NaturalLanguageQueryDtos.Request.builder().query("How many shipments were delivered this month?").build()
        );
        assertEquals(1, monthly.getSupportingRecordsCount());
        assertTrue(monthly.getAnswer().contains("1 shipment(s) were delivered this month"));

        var lowUtil = assistantService.answerAsAdmin(
                NaturalLanguageQueryDtos.Request.builder().query("Which vehicles have low utilization?").build()
        );
        assertEquals(1, lowUtil.getSupportingRecordsCount());
        assertTrue(lowUtil.getAnswer().contains("TN01AA1111"));

        var activeRoutes = assistantService.answerAsAdmin(
                NaturalLanguageQueryDtos.Request.builder().query("How many active routes are currently running?").build()
        );
        assertEquals(2, activeRoutes.getSupportingRecordsCount());
        assertTrue(activeRoutes.getAnswer().contains("2 active route(s)"));
    }

    @Test
    @DisplayName("TEST 3: Dispatcher can query delayed shipments and incomplete routes, but is denied admin audit logs")
    void testDispatcherScope() {
        when(shipmentRepository.findAll()).thenReturn(List.of(delayedShipment, deliveredThisMonth));
        when(vehicleRepository.findAll()).thenReturn(List.of(availVehicle, maintVehicle));
        when(driverRepository.findAll()).thenReturn(List.of(driverD01));
        when(routeRepository.findAll()).thenReturn(List.of(activeRouteD01));
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());

        var delayedRes = assistantService.answerAsDispatcher(
                NaturalLanguageQueryDtos.Request.builder().query("Which shipments are delayed?").build()
        );
        assertEquals("DISPATCHER", delayedRes.getAuthorizedRole());
        assertEquals(1, delayedRes.getSupportingRecordsCount());
        assertTrue(delayedRes.getAnswer().contains("SH-101"));

        var incompleteRes = assistantService.answerAsDispatcher(
                NaturalLanguageQueryDtos.Request.builder().query("Which routes have incomplete deliveries?").build()
        );
        assertEquals(1, incompleteRes.getSupportingRecordsCount());
        assertTrue(incompleteRes.getAnswer().contains("RT-001"));

        assertThrows(AccessDeniedException.class, () ->
                assistantService.answerAsDispatcher(
                        NaturalLanguageQueryDtos.Request.builder().query("Show all audit log entries for all users").build()
                ));
    }

    @Test
    @DisplayName("TEST 4: Driver D-01 retrieves only D-01 assigned routes, pending shipments, and next delivery")
    void testDriverOwnDataAccess() {
        when(driverService.findByEmail("driver@fleetops.com")).thenReturn(driverD01);
        when(routeRepository.findByDriverId("D-01")).thenReturn(List.of(activeRouteD01));
        when(shipmentRepository.findByDriverId("D-01")).thenReturn(List.of(driverPendingShipment, failedShipmentChennai1));
        when(deliveryRepository.findByDriverId("D-01")).thenReturn(List.of(failedDeliveryChennai1));
        when(notificationService.getAll("driver@fleetops.com")).thenReturn(Collections.emptyList());

        var routesRes = assistantService.answerAsDriver(
                NaturalLanguageQueryDtos.Request.builder().query("Which routes are assigned to me?").build(),
                driverUser
        );
        assertEquals("DRIVER", routesRes.getAuthorizedRole());
        assertEquals(1, routesRes.getSupportingRecordsCount());
        assertTrue(routesRes.getAnswer().contains("RT-001"));
        assertFalse(routesRes.getAnswer().contains("RT-002"));

        var pendingRes = assistantService.answerAsDriver(
                NaturalLanguageQueryDtos.Request.builder().query("How many shipments are pending for me?").build(),
                driverUser
        );
        assertEquals(1, pendingRes.getSupportingRecordsCount());
        assertTrue(pendingRes.getAnswer().contains("SH-106"));

        var nextRes = assistantService.answerAsDriver(
                NaturalLanguageQueryDtos.Request.builder().query("Which delivery should I complete next?").build(),
                driverUser
        );
        assertEquals(1, nextRes.getSupportingRecordsCount());
        assertTrue(nextRes.getAnswer().contains("Stop #1"));
        assertTrue(nextRes.getAnswer().contains("SH-106"));
    }

    @Test
    @DisplayName("TEST 5: Driver D-01 attempting to access another driver's private route is denied")
    void testDriverCrossDriverAccessDenied() {
        when(driverService.findByEmail("driver@fleetops.com")).thenReturn(driverD01);
        when(routeRepository.findById("RT-002")).thenReturn(Optional.of(otherDriverRoute));

        assertThrows(AccessDeniedException.class, () ->
                assistantService.answerAsDriver(
                        NaturalLanguageQueryDtos.Request.builder()
                                .query("Which routes are assigned to me?")
                                .driverId("D-02")
                                .build(),
                        driverUser
                ));

        assertThrows(AccessDeniedException.class, () ->
                assistantService.answerAsDriver(
                        NaturalLanguageQueryDtos.Request.builder()
                                .query("Show routes assigned to D-02")
                                .build(),
                        driverUser
                ));

        assertThrows(AccessDeniedException.class, () ->
                assistantService.answerAsDriver(
                        NaturalLanguageQueryDtos.Request.builder()
                                .query("What is the status of route RT-002?")
                                .build(),
                        driverUser
                ));

        assertThrows(AccessDeniedException.class, () ->
                assistantService.answerAsDriver(
                        NaturalLanguageQueryDtos.Request.builder()
                                .query("Show all drivers and their private routes")
                                .build(),
                        driverUser
                ));
    }

    @Test
    @DisplayName("TEST 7: Empty database returns accurate empty-state message without fabricated records")
    void testEmptyDatabaseResponse() {
        when(shipmentRepository.findAll()).thenReturn(Collections.emptyList());
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());
        when(routeRepository.findAll()).thenReturn(Collections.emptyList());
        when(vehicleRepository.findAll()).thenReturn(Collections.emptyList());
        when(driverRepository.findAll()).thenReturn(Collections.emptyList());

        var res = assistantService.answerAsAdmin(
                NaturalLanguageQueryDtos.Request.builder().query("Which areas had the most failed deliveries?").build()
        );

        assertEquals(0, res.getSupportingRecordsCount());
        assertEquals("No failed deliveries were found in the available records.", res.getAnswer());
    }

    @Test
    @DisplayName("TEST 8: AI provider failure throws AiProviderException for LLM-synthesized queries")
    void testAiProviderFailure() {
        when(shipmentRepository.findAll()).thenReturn(Collections.emptyList());
        when(vehicleRepository.findAll()).thenReturn(Collections.emptyList());
        when(driverRepository.findAll()).thenReturn(Collections.emptyList());
        when(routeRepository.findAll()).thenReturn(Collections.emptyList());
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());
        when(aiClient.isAvailable()).thenReturn(true);
        when(aiClient.promptStrict(anyString(), anyString()))
                .thenThrow(new AiProviderException("The external AI provider is temporarily unavailable or timed out. Please retry."));

        assertThrows(AiProviderException.class, () ->
                assistantService.answerAsAdmin(
                        NaturalLanguageQueryDtos.Request.builder()
                                .query("Give me a strategic recommendation for next quarter operations")
                                .build()
                ));
    }
}
