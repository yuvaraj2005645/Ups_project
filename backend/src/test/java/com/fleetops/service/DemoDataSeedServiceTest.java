package com.fleetops.service;

import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DemoDataSeedServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private ShipmentRepository shipmentRepository;
    @Mock private DeliveryRepository deliveryRepository;
    @Mock private ShipmentHistoryRepository shipmentHistoryRepository;
    @Mock private AuditLogRepository auditLogRepository;

    private DemoDataSeedService seedService;

    private final Map<String, Customer> customers = new LinkedHashMap<>();
    private final Map<String, Warehouse> warehouses = new LinkedHashMap<>();
    private final Map<String, Vehicle> vehicles = new LinkedHashMap<>();
    private final Map<String, Route> routes = new LinkedHashMap<>();
    private final Map<String, Shipment> shipments = new LinkedHashMap<>();
    private final Map<String, Delivery> deliveries = new LinkedHashMap<>();
    private final Map<String, ShipmentHistory> histories = new LinkedHashMap<>();
    private final Map<String, AuditLog> auditLogs = new LinkedHashMap<>();

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        seedService = new DemoDataSeedService(
                customerRepository, warehouseRepository, vehicleRepository,
                driverRepository, routeRepository, shipmentRepository,
                deliveryRepository, shipmentHistoryRepository, auditLogRepository
        );

        List<Driver> existingDrivers = List.of(
                Driver.builder().id("DR-1").name("Driver One").status(DriverStatus.AVAILABLE).verificationStatus(DriverVerificationStatus.VERIFIED).build(),
                Driver.builder().id("DR-2").name("Driver Two").status(DriverStatus.AVAILABLE).verificationStatus(DriverVerificationStatus.VERIFIED).build()
        );
        when(driverRepository.findAll()).thenReturn(existingDrivers);

        when(customerRepository.findAll()).thenAnswer(inv -> new ArrayList<>(customers.values()));
        when(customerRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<Customer> items = inv.getArgument(0);
            List<Customer> list = new ArrayList<>();
            items.forEach(c -> { customers.put(c.getId(), c); list.add(c); });
            return list;
        });
        when(customerRepository.count()).thenAnswer(inv -> (long) customers.size());

        when(warehouseRepository.findAll()).thenAnswer(inv -> new ArrayList<>(warehouses.values()));
        when(warehouseRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<Warehouse> items = inv.getArgument(0);
            List<Warehouse> list = new ArrayList<>();
            items.forEach(w -> { warehouses.put(w.getId(), w); list.add(w); });
            return list;
        });
        when(warehouseRepository.count()).thenAnswer(inv -> (long) warehouses.size());

        when(vehicleRepository.findAll()).thenAnswer(inv -> new ArrayList<>(vehicles.values()));
        when(vehicleRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<Vehicle> items = inv.getArgument(0);
            List<Vehicle> list = new ArrayList<>();
            items.forEach(v -> { vehicles.put(v.getId(), v); list.add(v); });
            return list;
        });
        when(vehicleRepository.count()).thenAnswer(inv -> (long) vehicles.size());

        when(routeRepository.findAll()).thenAnswer(inv -> new ArrayList<>(routes.values()));
        when(routeRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<Route> items = inv.getArgument(0);
            List<Route> list = new ArrayList<>();
            items.forEach(r -> { routes.put(r.getId(), r); list.add(r); });
            return list;
        });
        when(routeRepository.count()).thenAnswer(inv -> (long) routes.size());

        when(shipmentRepository.findAll()).thenAnswer(inv -> new ArrayList<>(shipments.values()));
        when(shipmentRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<Shipment> items = inv.getArgument(0);
            List<Shipment> list = new ArrayList<>();
            items.forEach(s -> { shipments.put(s.getId(), s); list.add(s); });
            return list;
        });
        when(shipmentRepository.count()).thenAnswer(inv -> (long) shipments.size());

        when(deliveryRepository.findAll()).thenAnswer(inv -> new ArrayList<>(deliveries.values()));
        when(deliveryRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<Delivery> items = inv.getArgument(0);
            List<Delivery> list = new ArrayList<>();
            items.forEach(d -> { deliveries.put(d.getId(), d); list.add(d); });
            return list;
        });
        when(deliveryRepository.count()).thenAnswer(inv -> (long) deliveries.size());

        when(shipmentHistoryRepository.findAll()).thenAnswer(inv -> new ArrayList<>(histories.values()));
        when(shipmentHistoryRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<ShipmentHistory> items = inv.getArgument(0);
            List<ShipmentHistory> list = new ArrayList<>();
            items.forEach(h -> { histories.put(h.getId(), h); list.add(h); });
            return list;
        });

        when(auditLogRepository.findAll()).thenAnswer(inv -> new ArrayList<>(auditLogs.values()));
        when(auditLogRepository.saveAll(any())).thenAnswer(inv -> {
            Iterable<AuditLog> items = inv.getArgument(0);
            List<AuditLog> list = new ArrayList<>();
            items.forEach(a -> { auditLogs.put(a.getId(), a); list.add(a); });
            return list;
        });
    }

    @Test
    void seedDemoDataPopulatesExpectedCountsAndIsIdempotent() {
        Map<String, Object> firstRun = seedService.seedDemoData();
        assertEquals(20, firstRun.get("customersInserted"));
        assertEquals(5, firstRun.get("warehousesInserted"));
        assertEquals(15, firstRun.get("vehiclesInserted"));
        assertEquals(12, firstRun.get("routesInserted"));
        assertEquals(60, firstRun.get("shipmentsInserted"));
        assertEquals(45, firstRun.get("deliveriesInserted"));
        assertEquals(5, firstRun.get("auditLogsInserted"));
        assertEquals(2, firstRun.get("existingDriversReferenced"));
        verify(driverRepository, never()).save(any());

        Map<String, Object> secondRun = seedService.seedDemoData();
        assertEquals(0, secondRun.get("customersInserted"));
        assertEquals(0, secondRun.get("warehousesInserted"));
        assertEquals(0, secondRun.get("vehiclesInserted"));
        assertEquals(0, secondRun.get("routesInserted"));
        assertEquals(0, secondRun.get("shipmentsInserted"));
        assertEquals(0, secondRun.get("deliveriesInserted"));
        assertEquals(0, secondRun.get("auditLogsInserted"));

        // Verify seeded Salem and Tiruchirappalli shipments use true city coords rather than Kolar offsets
        Shipment salem = shipments.get("SH-DEMO-52");
        assertNotNull(salem);
        assertTrue(salem.getDeliveryAddress().contains("Salem"));
        assertTrue(salem.getDeliveryLat() > 11.4 && salem.getDeliveryLat() < 11.8);
        assertTrue(salem.getDeliveryLng() > 78.0 && salem.getDeliveryLng() < 78.3);

        Shipment trichy = shipments.get("SH-DEMO-54");
        assertNotNull(trichy);
        assertTrue(trichy.getDeliveryAddress().contains("Tiruchirappalli"));
        assertTrue(trichy.getDeliveryLat() > 10.6 && trichy.getDeliveryLat() < 11.0);
        assertTrue(trichy.getDeliveryLng() > 78.5 && trichy.getDeliveryLng() < 78.9);
    }
}
