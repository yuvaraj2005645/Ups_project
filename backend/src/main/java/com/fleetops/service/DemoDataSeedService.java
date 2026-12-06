package com.fleetops.service;

import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DemoDataSeedService {

    private static final Object SEED_LOCK = new Object();

    private final CustomerRepository customerRepository;
    private final WarehouseRepository warehouseRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final RouteRepository routeRepository;
    private final ShipmentRepository shipmentRepository;
    private final DeliveryRepository deliveryRepository;
    private final ShipmentHistoryRepository shipmentHistoryRepository;
    private final AuditLogRepository auditLogRepository;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    public Map<String, Object> seedDemoData() {
        synchronized (SEED_LOCK) {
            if (transactionTemplate != null) {
                return transactionTemplate.execute(status -> executeSeedDemoData());
            }
            return executeSeedDemoData();
        }
    }

    protected Map<String, Object> executeSeedDemoData() {
        List<Driver> existingDrivers = driverRepository.findAll().stream()
                .sorted(Comparator
                        .comparing((Driver d) -> d.getVerificationStatus() == DriverVerificationStatus.VERIFIED ? 0 : 1)
                        .thenComparing(Driver::getId))
                .toList();

        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();

        int customersInserted = seedCustomers(now);
        int warehousesInserted = seedWarehouses(now);
        int vehiclesInserted = seedVehicles(existingDrivers);
        int routesInserted = seedRoutes(existingDrivers, today, now);
        SeedShipmentsResult shipmentsResult = seedShipmentsAndSyncLoads(existingDrivers, today, now);
        int deliveriesInserted = seedDeliveries(shipmentsResult.seededShipments(), now);
        int auditLogsInserted = seedAuditLogs(shipmentsResult.seededShipments(), now);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("customersInserted", customersInserted);
        result.put("warehousesInserted", warehousesInserted);
        result.put("vehiclesInserted", vehiclesInserted);
        result.put("routesInserted", routesInserted);
        result.put("shipmentsInserted", shipmentsResult.insertedCount());
        result.put("deliveriesInserted", deliveriesInserted);
        result.put("auditLogsInserted", auditLogsInserted);
        result.put("existingDriversReferenced", existingDrivers.size());
        result.put("totalCustomers", customerRepository.count());
        result.put("totalWarehouses", warehouseRepository.count());
        result.put("totalVehicles", vehicleRepository.count());
        result.put("totalRoutes", routeRepository.count());
        result.put("totalShipments", shipmentRepository.count());
        result.put("totalDeliveries", deliveryRepository.count());
        log.info("[FleetOps Demo Seeder] Complete: {}", result);
        return result;
    }

    private int seedCustomers(LocalDateTime now) {
        String[][] specs = {
                {"CU-DEMO-01", "Arvind Krishnan", "arvind@southernautocomp.in", "+91 98401 11201", "14 Ambattur Industrial Estate", "Chennai", "Tamil Nadu", "600058", "ENTERPRISE"},
                {"CU-DEMO-02", "Meera Sundaram", "meera@kaveripharmatech.in", "+91 98402 11202", "88 Guindy SIDCO Complex", "Chennai", "Tamil Nadu", "600032", "ENTERPRISE"},
                {"CU-DEMO-03", "Rohan Deshmukh", "rohan@deccanprecision.in", "+91 98450 22301", "27 Electronic City Phase 2", "Bengaluru", "Karnataka", "560100", "ENTERPRISE"},
                {"CU-DEMO-04", "Ananya Hegde", "ananya@malnadroasters.in", "+91 98451 22302", "42 Peenya 2nd Stage", "Bengaluru", "Karnataka", "560058", "BUSINESS"},
                {"CU-DEMO-05", "Karthik Subramanian", "karthik@velloretanneries.in", "+91 94431 33401", "19 Katpadi Highway Road", "Vellore", "Tamil Nadu", "632007", "BUSINESS"},
                {"CU-DEMO-06", "Divya Lakshmi", "divya@fortunehealthcare.in", "+91 94432 33402", "55 Bagayam Bypass Lane", "Vellore", "Tamil Nadu", "632002", "INDIVIDUAL"},
                {"CU-DEMO-07", "Siddharth Reddy", "siddharth@charminarbiosys.in", "+91 98490 44501", "120 Shamshabad Logistics Park", "Hyderabad", "Telangana", "500108", "ENTERPRISE"},
                {"CU-DEMO-08", "Niharika Rao", "niharika@golcondaretail.in", "+91 98491 44502", "18 Jeedimetla Industrial Area", "Hyderabad", "Telangana", "500055", "BUSINESS"},
                {"CU-DEMO-09", "Senthil Murugan", "senthil@kongupumps.in", "+91 98422 55601", "74 Neelambur Avinashi Road", "Coimbatore", "Tamil Nadu", "641062", "ENTERPRISE"},
                {"CU-DEMO-10", "Priyadharshini Balaji", "priya@nilgiriknits.in", "+91 98423 55602", "31 Tiruppur Link Corridor", "Coimbatore", "Tamil Nadu", "641014", "BUSINESS"},
                {"CU-DEMO-11", "Vigneshwaran Raj", "vignesh@salemsteelsupply.in", "+91 94433 66701", "9 Omalur Main Road", "Salem", "Tamil Nadu", "636004", "ENTERPRISE"},
                {"CU-DEMO-12", "Kavitha Natarajan", "kavitha@yercaudspices.in", "+91 94434 66702", "63 Fairlands Market Street", "Salem", "Tamil Nadu", "636016", "INDIVIDUAL"},
                {"CU-DEMO-13", "Muthukumar Selvam", "muthu@cauveryheavyfab.in", "+91 94435 77801", "102 Thuvakudi BHEL Road", "Tiruchirappalli", "Tamil Nadu", "620015", "ENTERPRISE"},
                {"CU-DEMO-14", "Janani Venkatesh", "janani@rockfortfoods.in", "+91 94436 77802", "24 Thillai Nagar 4th Cross", "Tiruchirappalli", "Tamil Nadu", "620018", "BUSINESS"},
                {"CU-DEMO-15", "Saravanan Pandian", "saravanan@vaigaicottons.in", "+91 94437 88901", "81 Kappalur SIDCO Estate", "Madurai", "Tamil Nadu", "625008", "BUSINESS"},
                {"CU-DEMO-16", "Deepika Ashok", "deepika@pandianmedicals.in", "+91 94438 88902", "16 KK Nagar Ring Road", "Madurai", "Tamil Nadu", "625020", "INDIVIDUAL"},
                {"CU-DEMO-17", "Prakash Gowda", "prakash@hosurfasteners.in", "+91 98452 99001", "38 SIPCOT Phase 1", "Hosur", "Tamil Nadu", "635126", "ENTERPRISE"},
                {"CU-DEMO-18", "Lakshmi Narayanan", "lakshmi@krishnavalve.in", "+91 98453 99002", "72 Bagalur Industrial Belt", "Hosur", "Tamil Nadu", "635109", "BUSINESS"},
                {"CU-DEMO-19", "Vikramaditya Kulkarni", "vikram@sahyadriexports.in", "+91 98201 10101", "210 Bhiwandi Freight Complex", "Mumbai", "Maharashtra", "421302", "ENTERPRISE"},
                {"CU-DEMO-20", "Sneha Joshi", "sneha@konkanelectronics.in", "+91 98202 10102", "49 Andheri MIDC Central Rd", "Mumbai", "Maharashtra", "400093", "BUSINESS"}
        };
        Set<String> existingCustomerIds = customerRepository.findAll().stream()
                .map(Customer::getId)
                .collect(Collectors.toSet());
        List<Customer> toInsert = new ArrayList<>();
        for (int i = 0; i < specs.length; i++) {
            String[] s = specs[i];
            if (existingCustomerIds.contains(s[0])) continue;
            toInsert.add(Customer.builder()
                    .id(s[0])
                    .name(s[1])
                    .email(s[2])
                    .phone(s[3])
                    .address(s[4])
                    .city(s[5])
                    .state(s[6])
                    .pincode(s[7])
                    .type(CustomerType.valueOf(s[8]))
                    .registeredAt(now.minusDays(45L - (i * 2L)))
                    .active(true)
                    .build());
        }
        if (!toInsert.isEmpty()) {
            customerRepository.saveAll(toInsert);
        }
        return toInsert.size();
    }

    private int seedWarehouses(LocalDateTime now) {
        Object[][] specs = {
                {"WH-DEMO-01", "Chennai Ambattur Central Hub", "Plot 18, Ambattur Industrial Estate, Chennai", "Chennai", "Tamil Nadu", 13.1143, 80.1548, "Suresh Kumar", "+91 44 2625 4100", 6500.0},
                {"WH-DEMO-02", "Bengaluru Electronic City Depot", "Gate 4, KIADB Logistics Zone, Bengaluru", "Bengaluru", "Karnataka", 12.8399, 77.6770, "Harishankar Nair", "+91 80 2852 7200", 7200.0},
                {"WH-DEMO-03", "Hyderabad Shamshabad Cargo Terminal", "Block B, Rajiv Freight Corridor, Hyderabad", "Hyderabad", "Telangana", 17.2543, 78.4048, "Venkat Rao", "+91 40 2400 8300", 5800.0},
                {"WH-DEMO-04", "Coimbatore Neelambur Cross-Dock", "NH-544 Industrial Link, Coimbatore", "Coimbatore", "Tamil Nadu", 11.0698, 77.0928, "Balasubramanian V", "+91 422 262 9400", 4800.0},
                {"WH-DEMO-05", "Mumbai Bhiwandi Gateway Hub", "Sector 9, Mankoli Freight Park, Mumbai", "Mumbai", "Maharashtra", 19.2813, 73.0483, "Rajeev Sawant", "+91 22 2750 6500", 8500.0}
        };
        Set<String> existingWhIds = warehouseRepository.findAll().stream()
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
        List<Warehouse> toInsert = new ArrayList<>();
        for (Object[] w : specs) {
            String id = (String) w[0];
            if (existingWhIds.contains(id)) continue;
            toInsert.add(Warehouse.builder()
                    .id(id)
                    .name((String) w[1])
                    .address((String) w[2])
                    .city((String) w[3])
                    .state((String) w[4])
                    .lat((Double) w[5])
                    .lng((Double) w[6])
                    .managerName((String) w[7])
                    .phone((String) w[8])
                    .totalCapacityM3((Double) w[9])
                    .occupiedCapacityM3(0.0)
                    .status(WarehouseStatus.ACTIVE)
                    .createdAt(now.minusMonths(6))
                    .build());
        }
        if (!toInsert.isEmpty()) {
            warehouseRepository.saveAll(toInsert);
        }
        return toInsert.size();
    }

    private int seedVehicles(List<Driver> drivers) {
        Object[][] specs = {
                {"VH-DEMO-01", "TN01CL4810", "Tata Motors", "Ace Gold", VehicleType.MINI_TRUCK, 1200.0, 9.0, FuelType.CNG, 40.0, VehicleStatus.AVAILABLE, 2023, "Arctic White", "2027-03-15", "2026-10-01"},
                {"VH-DEMO-02", "TN09DL2914", "Mahindra", "Bolero Pik-Up", VehicleType.PICKUP_TRUCK, 1700.0, 12.0, FuelType.DIESEL, 55.0, VehicleStatus.AVAILABLE, 2024, "Silver", "2027-04-20", "2026-10-12"},
                {"VH-DEMO-03", "KA01TR7741", "Ashok Leyland", "Dost+ XL", VehicleType.DELIVERY_VAN, 1500.0, 11.5, FuelType.DIESEL, 50.0, VehicleStatus.AVAILABLE, 2023, "Fleet Blue", "2027-02-28", "2026-09-18"},
                {"VH-DEMO-04", "KA05EV1108", "Tata Motors", "Ace EV", VehicleType.DELIVERY_VAN, 1000.0, 8.5, FuelType.ELECTRIC, 0.0, VehicleStatus.AVAILABLE, 2025, "Emerald", "2027-06-10", "2026-11-01"},
                {"VH-DEMO-05", "TS09HC6219", "Eicher", "Pro 2049", VehicleType.MINI_TRUCK, 2600.0, 16.0, FuelType.CNG, 65.0, VehicleStatus.AVAILABLE, 2024, "White", "2027-05-05", "2026-10-22"},
                {"VH-DEMO-06", "TN38CB3380", "Mahindra", "Furio 7", VehicleType.HEAVY_TRUCK, 4500.0, 26.0, FuelType.DIESEL, 120.0, VehicleStatus.AVAILABLE, 2023, "Slate Navy", "2027-04-02", "2026-09-30"},
                {"VH-DEMO-07", "MH04MH9023", "BharatBenz", "1217C", VehicleType.CONTAINER_TRUCK, 7500.0, 40.0, FuelType.DIESEL, 200.0, VehicleStatus.AVAILABLE, 2024, "Steel Grey", "2027-07-01", "2026-11-10"},
                {"VH-DEMO-08", "TN23VL5104", "Ashok Leyland", "Bada Dost", VehicleType.PICKUP_TRUCK, 1850.0, 13.0, FuelType.PETROL, 50.0, VehicleStatus.AVAILABLE, 2024, "White", "2027-05-18", "2026-10-25"},
                // Active / In-Transit Fleet (bound to active routes)
                {"VH-DEMO-09", "TN01FO1009", "Eicher", "Pro 2095XP", VehicleType.HEAVY_TRUCK, 5200.0, 30.0, FuelType.DIESEL, 160.0, VehicleStatus.IN_TRANSIT, 2024, "Fleet Blue", "2027-03-22", "2026-10-08"},
                {"VH-DEMO-10", "KA01FO2010", "BharatBenz", "1617R", VehicleType.CONTAINER_TRUCK, 8000.0, 44.0, FuelType.DIESEL, 215.0, VehicleStatus.IN_TRANSIT, 2024, "Navy", "2027-04-11", "2026-10-15"},
                {"VH-DEMO-11", "TS09FO3011", "Tata Motors", "Ultra T.7", VehicleType.HEAVY_TRUCK, 4000.0, 24.0, FuelType.DIESEL, 120.0, VehicleStatus.IN_TRANSIT, 2023, "Arctic White", "2027-03-04", "2026-09-25"},
                // Assigned Fleet (bound to active/planned routes)
                {"VH-DEMO-12", "TN38FO4012", "Eicher", "Pro 2059", VehicleType.DELIVERY_VAN, 2400.0, 16.0, FuelType.CNG, 70.0, VehicleStatus.ASSIGNED, 2024, "Blue", "2027-05-01", "2026-10-19"},
                {"VH-DEMO-13", "MH04FO5013", "Tata Motors", "LPT 1412", VehicleType.CONTAINER_TRUCK, 6800.0, 36.0, FuelType.DIESEL, 180.0, VehicleStatus.ASSIGNED, 2024, "White", "2027-06-14", "2026-11-05"},
                // Maintenance Fleet (never assigned to active routes/shipments)
                {"VH-DEMO-14", "TN09MT8814", "Ashok Leyland", "Ecomet 1015", VehicleType.HEAVY_TRUCK, 5000.0, 28.0, FuelType.DIESEL, 150.0, VehicleStatus.UNDER_MAINTENANCE, 2022, "White", "2026-12-08", "2026-08-14"},
                {"VH-DEMO-15", "KA02MT9915", "Mahindra", "Supro Profit", VehicleType.MINI_TRUCK, 1100.0, 8.0, FuelType.CNG, 35.0, VehicleStatus.UNDER_MAINTENANCE, 2022, "Silver", "2026-12-10", "2026-07-30"}
        };
        Set<String> existingVehIds = vehicleRepository.findAll().stream()
                .map(Vehicle::getId)
                .collect(Collectors.toSet());
        List<Vehicle> toInsert = new ArrayList<>();
        for (int i = 0; i < specs.length; i++) {
            Object[] v = specs[i];
            String id = (String) v[0];
            if (existingVehIds.contains(id)) continue;
            VehicleStatus status = (VehicleStatus) v[9];
            String driverId = (status == VehicleStatus.IN_TRANSIT || status == VehicleStatus.ASSIGNED) && !drivers.isEmpty()
                    ? drivers.get(i % drivers.size()).getId()
                    : null;
            toInsert.add(Vehicle.builder()
                    .id(id)
                    .registrationNumber((String) v[1])
                    .manufacturer((String) v[2])
                    .model((String) v[3])
                    .type((VehicleType) v[4])
                    .maxWeightKg((Double) v[5])
                    .maxVolumeM3((Double) v[6])
                    .currentWeightKg(0.0)
                    .currentVolumeM3(0.0)
                    .fuelType((FuelType) v[7])
                    .fuelTankCapacityL((Double) v[8])
                    .status(status)
                    .driverId(driverId)
                    .year((Integer) v[10])
                    .color((String) v[11])
                    .maintenanceDue((String) v[12])
                    .lastMaintenance((String) v[13])
                    .build());
        }
        if (!toInsert.isEmpty()) {
            vehicleRepository.saveAll(toInsert);
        }
        return toInsert.size();
    }

    private int seedRoutes(List<Driver> drivers, LocalDate today, LocalDateTime now) {
        record RouteSpec(
                String id, String name, String whId, String originName, String originAddr,
                double oLat, double oLng, String destAddr, double dLat, double dLng,
                double distKm, double origDistKm, int estMin, RouteStatus status,
                String vehicleId, int driverOffset, LocalDate scheduledDate,
                LocalDateTime startedAt, LocalDateTime completedAt, String[][] stopDefs
        ) {}

        List<RouteSpec> specs = List.of(
                new RouteSpec("RT-DEMO-01", "Chennai – Vellore – Hosur – Bengaluru Corridor", "WH-DEMO-01",
                        "Chennai Ambattur Central Hub", "Ambattur Industrial Estate, Chennai", 13.1143, 80.1548,
                        "Electronic City Phase 2, Bengaluru", 12.8399, 77.6770,
                        348.5, 382.0, 390, RouteStatus.ACTIVE, "VH-DEMO-09", 0, today, now.minusHours(3), null,
                        new String[][]{
                                {"Katpadi Highway Road, Vellore", "Vellore", "12.9698", "79.1559", "COMPLETED"},
                                {"SIPCOT Phase 1, Hosur", "Hosur", "12.7409", "77.8253", "ARRIVED"},
                                {"Electronic City Phase 2, Bengaluru", "Bengaluru", "12.8399", "77.6770", "PENDING"}
                        }),
                new RouteSpec("RT-DEMO-02", "Bengaluru – Hosur – Salem Express", "WH-DEMO-02",
                        "Bengaluru Electronic City Depot", "KIADB Logistics Zone, Bengaluru", 12.8399, 77.6770,
                        "Omalur Main Road, Salem", 11.6643, 78.1460,
                        212.0, 236.0, 250, RouteStatus.ACTIVE, "VH-DEMO-10", 1, today, now.minusHours(2), null,
                        new String[][]{
                                {"Bagalur Industrial Belt, Hosur", "Hosur", "12.7409", "77.8253", "COMPLETED"},
                                {"Omalur Main Road, Salem", "Salem", "11.6643", "78.1460", "PENDING"}
                        }),
                new RouteSpec("RT-DEMO-03", "Hyderabad – Tirupati – Chennai Trunk", "WH-DEMO-03",
                        "Hyderabad Shamshabad Cargo Terminal", "Shamshabad Freight Corridor, Hyderabad", 17.2543, 78.4048,
                        "Guindy SIDCO Complex, Chennai", 13.0067, 80.2206,
                        626.0, 675.0, 620, RouteStatus.ACTIVE, "VH-DEMO-11", 2, today, now.minusHours(5), null,
                        new String[][]{
                                {"Jeedimetla Industrial Area, Hyderabad", "Hyderabad", "17.5082", "78.4631", "COMPLETED"},
                                {"Bagayam Bypass Lane, Vellore", "Vellore", "12.9165", "79.1325", "PENDING"},
                                {"Guindy SIDCO Complex, Chennai", "Chennai", "13.0067", "80.2206", "PENDING"}
                        }),
                new RouteSpec("RT-DEMO-04", "Coimbatore – Salem – Trichy Loop", "WH-DEMO-04",
                        "Coimbatore Neelambur Cross-Dock", "NH-544 Link, Coimbatore", 11.0698, 77.0928,
                        "Thuvakudi BHEL Road, Tiruchirappalli", 10.7905, 78.7047,
                        285.0, 310.0, 315, RouteStatus.ACTIVE, "VH-DEMO-12", 3, today, now.minusHours(1), null,
                        new String[][]{
                                {"Fairlands Market Street, Salem", "Salem", "11.6643", "78.1460", "COMPLETED"},
                                {"Thuvakudi BHEL Road, Tiruchirappalli", "Tiruchirappalli", "10.7905", "78.7047", "PENDING"}
                        }),
                new RouteSpec("RT-DEMO-05", "Mumbai – Bhiwandi Metro Shuttle", "WH-DEMO-05",
                        "Mumbai Bhiwandi Gateway Hub", "Mankoli Freight Park, Mumbai", 19.2813, 73.0483,
                        "Andheri MIDC Central Rd, Mumbai", 19.1136, 72.8697,
                        54.0, 61.0, 110, RouteStatus.PLANNED, "VH-DEMO-13", 4, today.plusDays(1), null, null,
                        new String[][]{
                                {"Andheri MIDC Central Rd, Mumbai", "Mumbai", "19.1136", "72.8697", "PENDING"},
                                {"Bhiwandi Freight Complex, Mumbai", "Mumbai", "19.2813", "73.0483", "PENDING"}
                        }),
                new RouteSpec("RT-DEMO-06", "Madurai – Trichy Southern Spur", "WH-DEMO-04",
                        "Coimbatore Neelambur Cross-Dock", "NH-544 Link, Coimbatore", 11.0698, 77.0928,
                        "Kappalur SIDCO Estate, Madurai", 9.8551, 78.0211,
                        228.0, 240.0, 260, RouteStatus.PLANNED, null, -1, today.plusDays(1), null, null,
                        new String[][]{
                                {"Thillai Nagar 4th Cross, Tiruchirappalli", "Tiruchirappalli", "10.8224", "78.6869", "PENDING"},
                                {"Kappalur SIDCO Estate, Madurai", "Madurai", "9.8551", "78.0211", "PENDING"}
                        }),
                new RouteSpec("RT-DEMO-07", "Chennai Intra-City Rapid Ring", "WH-DEMO-01",
                        "Chennai Ambattur Central Hub", "Ambattur Industrial Estate, Chennai", 13.1143, 80.1548,
                        "Guindy SIDCO Complex, Chennai", 13.0067, 80.2206,
                        42.0, 48.0, 95, RouteStatus.COMPLETED, "VH-DEMO-01", 0, today.minusDays(1), now.minusDays(1).minusMinutes(88), now.minusDays(1),
                        new String[][]{
                                {"Ambattur Estate, Chennai", "Chennai", "13.1143", "80.1548", "COMPLETED"},
                                {"Guindy SIDCO Complex, Chennai", "Chennai", "13.0067", "80.2206", "COMPLETED"}
                        }),
                new RouteSpec("RT-DEMO-08", "Bengaluru Peenya Freight Circuit", "WH-DEMO-02",
                        "Bengaluru Electronic City Depot", "Electronic City Phase 2, Bengaluru", 12.8399, 77.6770,
                        "Peenya 2nd Stage, Bengaluru", 13.0285, 77.5197,
                        48.0, 54.0, 120, RouteStatus.COMPLETED, "VH-DEMO-03", 1, today.minusDays(3), now.minusDays(3).minusMinutes(112), now.minusDays(3),
                        new String[][]{
                                {"Peenya 2nd Stage, Bengaluru", "Bengaluru", "13.0285", "77.5197", "COMPLETED"},
                                {"Whitefield Tech Corridor, Bengaluru", "Bengaluru", "12.9698", "77.7500", "COMPLETED"}
                        }),
                new RouteSpec("RT-DEMO-09", "Coimbatore – Madurai Industrial Dispatch", "WH-DEMO-04",
                        "Coimbatore Neelambur Cross-Dock", "Neelambur Road, Coimbatore", 11.0698, 77.0928,
                        "KK Nagar Ring Road, Madurai", 9.9391, 78.1436,
                        216.0, 232.0, 240, RouteStatus.COMPLETED, "VH-DEMO-06", 2, today.minusDays(9), now.minusDays(9).minusMinutes(225), now.minusDays(9),
                        new String[][]{
                                {"Tiruppur Link Corridor, Coimbatore", "Coimbatore", "11.1085", "77.3411", "COMPLETED"},
                                {"KK Nagar Ring Road, Madurai", "Madurai", "9.9391", "78.1436", "COMPLETED"}
                        }),
                new RouteSpec("RT-DEMO-10", "Hyderabad Metro Bio-Cold Chain", "WH-DEMO-03",
                        "Hyderabad Shamshabad Cargo Terminal", "Shamshabad, Hyderabad", 17.2543, 78.4048,
                        "Jeedimetla Industrial Area, Hyderabad", 17.5082, 78.4631,
                        58.0, 65.0, 105, RouteStatus.COMPLETED, "VH-DEMO-05", 3, today.minusDays(18), now.minusDays(18).minusMinutes(130), now.minusDays(18),
                        new String[][]{
                                {"Banjara Logistics Point, Hyderabad", "Hyderabad", "17.4156", "78.4347", "COMPLETED"},
                                {"Jeedimetla Industrial Area, Hyderabad", "Hyderabad", "17.5082", "78.4631", "COMPLETED"}
                        }),
                new RouteSpec("RT-DEMO-11", "Chennai – Vellore Auto Components Linehaul", "WH-DEMO-01",
                        "Chennai Ambattur Central Hub", "Ambattur, Chennai", 13.1143, 80.1548,
                        "Katpadi Highway Road, Vellore", 12.9698, 79.1559,
                        144.0, 158.0, 175, RouteStatus.COMPLETED, "VH-DEMO-08", 4, today.minusMonths(1), now.minusMonths(1).minusMinutes(160), now.minusMonths(1),
                        new String[][]{
                                {"Sriperumbudur Depot, Chennai", "Chennai", "12.9675", "79.9419", "COMPLETED"},
                                {"Katpadi Highway Road, Vellore", "Vellore", "12.9698", "79.1559", "COMPLETED"}
                        }),
                new RouteSpec("RT-DEMO-12", "Mumbai Coastal Overflow (Rescheduled)", "WH-DEMO-05",
                        "Mumbai Bhiwandi Gateway Hub", "Bhiwandi, Mumbai", 19.2813, 73.0483,
                        "Andheri MIDC Central Rd, Mumbai", 19.1136, 72.8697,
                        52.0, 52.0, 100, RouteStatus.CANCELLED, null, -1, today.minusDays(5), null, null,
                        new String[][]{
                                {"Andheri MIDC Central Rd, Mumbai", "Mumbai", "19.1136", "72.8697", "SKIPPED"}
                        })
        );

        Set<String> existingRouteIds = routeRepository.findAll().stream()
                .map(Route::getId)
                .collect(Collectors.toSet());
        List<Route> toInsert = new ArrayList<>();
        for (RouteSpec spec : specs) {
            if (existingRouteIds.contains(spec.id())) continue;
            String driverId = spec.driverOffset() >= 0 && !drivers.isEmpty()
                    ? drivers.get(spec.driverOffset() % drivers.size()).getId()
                    : null;

            List<RouteStop> stops = new ArrayList<>();
            for (int sIdx = 0; sIdx < spec.stopDefs().length; sIdx++) {
                String[] st = spec.stopDefs()[sIdx];
                stops.add(RouteStop.builder()
                        .sequence(sIdx + 1)
                        .address(st[0])
                        .city(st[1])
                        .lat(Double.parseDouble(st[2]))
                        .lng(Double.parseDouble(st[3]))
                        .status(StopStatus.valueOf(st[4]))
                        .estimatedArrival(spec.scheduledDate() + "T14:00")
                        .build());
            }

            toInsert.add(Route.builder()
                    .id(spec.id())
                    .name(spec.name())
                    .warehouseId(spec.whId())
                    .originName(spec.originName())
                    .originAddress(spec.originAddr())
                    .originLat(spec.oLat())
                    .originLng(spec.oLng())
                    .destinationAddress(spec.destAddr())
                    .destinationLat(spec.dLat())
                    .destinationLng(spec.dLng())
                    .stops(stops)
                    .totalDistanceKm(spec.distKm())
                    .originalDistanceKm(spec.origDistKm())
                    .estimatedDurationMin(spec.estMin())
                    .status(spec.status())
                    .driverId(driverId)
                    .vehicleId(spec.vehicleId())
                    .scheduledDate(spec.scheduledDate())
                    .startedAt(spec.startedAt())
                    .completedAt(spec.completedAt())
                    .optimized(spec.origDistKm() > spec.distKm())
                    .createdAt(spec.scheduledDate().atTime(8, 0))
                    .updatedAt(now)
                    .build());
        }
        if (!toInsert.isEmpty()) {
            routeRepository.saveAll(toInsert);
        }
        return toInsert.size();
    }

    private SeedShipmentsResult seedShipmentsAndSyncLoads(List<Driver> drivers, LocalDate today, LocalDateTime now) {
        List<Customer> allCustomers = customerRepository.findAll().stream()
                .filter(c -> c.getId().startsWith("CU-DEMO-"))
                .sorted(Comparator.comparing(Customer::getId))
                .toList();
        if (allCustomers.isEmpty()) {
            allCustomers = customerRepository.findAll();
        }
        List<Warehouse> allWarehouses = warehouseRepository.findAll().stream()
                .filter(w -> w.getId().startsWith("WH-DEMO-"))
                .sorted(Comparator.comparing(Warehouse::getId))
                .toList();
        if (allWarehouses.isEmpty()) {
            allWarehouses = warehouseRepository.findAll();
        }

        String[] packages = {
                "Precision Automotive Brake Assemblies",
                "Cold-Chain Pharmaceutical Vials",
                "Industrial CNC Hydraulic Valves",
                "E-Commerce Consumer Electronics Pallets",
                "Textile Yarn Cones & Packaging",
                "Heavy Duty Steel Fasteners Crates",
                "Medical Diagnostic Equipment Units",
                "Roasted Specialty Coffee Sacks",
                "Submersible Pump Motors",
                "Solar Inverter Control Cabinets"
        };

        String[][] routeLinks = {
                {"RT-DEMO-01", "VH-DEMO-09", "WH-DEMO-01"},
                {"RT-DEMO-02", "VH-DEMO-10", "WH-DEMO-02"},
                {"RT-DEMO-03", "VH-DEMO-11", "WH-DEMO-03"},
                {"RT-DEMO-04", "VH-DEMO-12", "WH-DEMO-04"},
                {"RT-DEMO-05", "VH-DEMO-13", "WH-DEMO-05"},
                {"RT-DEMO-07", "VH-DEMO-01", "WH-DEMO-01"},
                {"RT-DEMO-08", "VH-DEMO-03", "WH-DEMO-02"},
                {"RT-DEMO-09", "VH-DEMO-06", "WH-DEMO-04"},
                {"RT-DEMO-10", "VH-DEMO-05", "WH-DEMO-03"},
                {"RT-DEMO-11", "VH-DEMO-08", "WH-DEMO-01"}
        };

        if (allCustomers.isEmpty() || allWarehouses.isEmpty()) {
            return new SeedShipmentsResult(0, Collections.emptyList());
        }

        List<Shipment> existingShipmentsList = shipmentRepository.findAll();
        Map<String, Shipment> existingShipmentsById = existingShipmentsList.stream()
                .collect(Collectors.toMap(Shipment::getId, s -> s, (a, b) -> a));
        Set<String> existingHistoryIds = shipmentHistoryRepository.findAll().stream()
                .map(ShipmentHistory::getId)
                .collect(Collectors.toSet());

        List<Shipment> toInsertShipments = new ArrayList<>();
        List<ShipmentHistory> toInsertHistory = new ArrayList<>();
        List<Shipment> seededList = new ArrayList<>();
        Map<String, List<String>> routeShipments = new HashMap<>();

        for (int idx = 1; idx <= 60; idx++) {
            String shId = String.format("SH-DEMO-%02d", idx);
            Shipment existing = existingShipmentsById.get(shId);
            if (existing != null) {
                seededList.add(existing);
                continue;
            }

            Customer cust = allCustomers.get((idx - 1) % allCustomers.size());
            Warehouse originWh;
            String routeId = null;
            String vehicleId = null;
            String driverId = null;
            ShipmentStatus status;
            ShipmentPriority priority;
            LocalDateTime createdAt;
            LocalDate expectedDate;

            if (idx <= 28) {
                // 28 DELIVERED shipments across past 5 months + today for rich Monthly Deliveries trend
                status = ShipmentStatus.DELIVERED;
                String[] completedLink = routeLinks[5 + ((idx - 1) % 5)];
                routeId = completedLink[0];
                vehicleId = completedLink[1];
                originWh = findWh(allWarehouses, completedLink[2]);
                driverId = !drivers.isEmpty() ? drivers.get((idx - 1) % drivers.size()).getId() : null;
                priority = idx % 4 == 0 ? ShipmentPriority.HIGH : ShipmentPriority.STANDARD;

                int monthsAgo = (idx - 1) % 6;
                int daysOffset = (idx % 14);
                createdAt = monthsAgo == 0
                        ? now.minusHours(3L + (idx % 4))
                        : now.minusMonths(monthsAgo).minusDays(daysOffset);
                expectedDate = createdAt.toLocalDate().plusDays(1);
            } else if (idx <= 38) {
                // 10 IN_TRANSIT shipments on active routes
                status = ShipmentStatus.IN_TRANSIT;
                String[] activeLink = routeLinks[(idx - 29) % 3];
                routeId = activeLink[0];
                vehicleId = activeLink[1];
                originWh = findWh(allWarehouses, activeLink[2]);
                driverId = !drivers.isEmpty() ? drivers.get((idx - 29) % drivers.size()).getId() : null;
                priority = idx % 2 == 0 ? ShipmentPriority.HIGH : ShipmentPriority.STANDARD;
                createdAt = now.minusDays((idx - 29) % 4).minusHours(4);
                expectedDate = today.plusDays(1);
            } else if (idx <= 44) {
                // 6 OUT_FOR_DELIVERY shipments
                status = ShipmentStatus.OUT_FOR_DELIVERY;
                String[] activeLink = routeLinks[(idx - 39) % 4];
                routeId = activeLink[0];
                vehicleId = activeLink[1];
                originWh = findWh(allWarehouses, activeLink[2]);
                driverId = !drivers.isEmpty() ? drivers.get((idx - 39) % drivers.size()).getId() : null;
                priority = ShipmentPriority.HIGH;
                createdAt = now.minusHours(6);
                expectedDate = today;
            } else if (idx <= 50) {
                // 6 ASSIGNED shipments (assigned to active/planned vehicles VH-DEMO-12, VH-DEMO-13)
                status = ShipmentStatus.ASSIGNED;
                String[] assignedLink = routeLinks[3 + ((idx - 45) % 2)];
                routeId = assignedLink[0];
                vehicleId = assignedLink[1];
                originWh = findWh(allWarehouses, assignedLink[2]);
                driverId = !drivers.isEmpty() ? drivers.get((idx - 45) % drivers.size()).getId() : null;
                priority = idx % 3 == 0 ? ShipmentPriority.URGENT : ShipmentPriority.STANDARD;
                createdAt = now.minusDays(1);
                expectedDate = today.plusDays(1);
            } else if (idx <= 55) {
                // 5 PENDING unassigned shipments (2 urgent awaiting dispatch)
                status = ShipmentStatus.PENDING;
                originWh = allWarehouses.get((idx - 51) % allWarehouses.size());
                priority = idx <= 52 ? ShipmentPriority.URGENT : ShipmentPriority.LOW;
                createdAt = now.minusHours(2L * (idx - 50));
                expectedDate = today.plusDays(2);
            } else if (idx <= 58) {
                // 3 DELAYED shipments exceeding SLA on active routes
                status = ShipmentStatus.DELAYED;
                String[] delayedLink = routeLinks[(idx - 56) % 3];
                routeId = delayedLink[0];
                vehicleId = delayedLink[1];
                originWh = findWh(allWarehouses, delayedLink[2]);
                driverId = !drivers.isEmpty() ? drivers.get((idx - 56) % drivers.size()).getId() : null;
                priority = ShipmentPriority.URGENT;
                createdAt = now.minusDays(3);
                expectedDate = today.minusDays(1);
            } else {
                // 2 CANCELLED shipments
                status = ShipmentStatus.CANCELLED;
                originWh = allWarehouses.get((idx - 59) % allWarehouses.size());
                priority = ShipmentPriority.LOW;
                createdAt = now.minusDays(6);
                expectedDate = today.minusDays(4);
            }

            double weightKg = 140.0 + ((idx * 37) % 420);
            double volumeM3 = Math.round((weightKg / 145.0) * 10.0) / 10.0;

            double[] deliveryCoords = resolveCustomerCityCoords(cust.getCity(), idx);

            Shipment sh = Shipment.builder()
                    .id(shId)
                    .customerId(cust.getId())
                    .customerName(cust.getName())
                    .pickupAddress(originWh.getAddress())
                    .pickupLat(originWh.getLat())
                    .pickupLng(originWh.getLng())
                    .deliveryAddress(cust.getAddress() + ", " + cust.getCity())
                    .deliveryLat(deliveryCoords[0])
                    .deliveryLng(deliveryCoords[1])
                    .packageDescription(packages[(idx - 1) % packages.length])
                    .weightKg(weightKg)
                    .volumeM3(volumeM3)
                    .quantity(2 + (idx % 10))
                    .priority(priority)
                    .status(status)
                    .expectedDeliveryDate(expectedDate)
                    .driverId(driverId)
                    .vehicleId(vehicleId)
                    .routeId(routeId)
                    .warehouseId(originWh.getId())
                    .createdAt(createdAt)
                    .updatedAt(status == ShipmentStatus.DELIVERED ? createdAt.plusHours(7) : now)
                    .createdBy("dispatcher@fleetops.com")
                    .notes(status == ShipmentStatus.DELAYED ? "Highway toll congestion reported en route" : "Demonstration operational shipment")
                    .build();

            toInsertShipments.add(sh);
            seededList.add(sh);

            if (routeId != null) {
                routeShipments.computeIfAbsent(routeId, k -> new ArrayList<>()).add(sh.getId());
            }

            String histId = "SHIST-" + shId;
            if (!existingHistoryIds.contains(histId)) {
                toInsertHistory.add(ShipmentHistory.builder()
                        .id(histId)
                        .shipmentId(sh.getId())
                        .fromStatus(ShipmentStatus.PENDING)
                        .toStatus(sh.getStatus())
                        .remarks("Shipment status recorded as " + sh.getStatus().name())
                        .updatedBy("SYSTEM_SEED")
                        .timestamp(sh.getUpdatedAt())
                        .build());
            }
        }

        if (!toInsertShipments.isEmpty()) {
            shipmentRepository.saveAll(toInsertShipments);
        }
        if (!toInsertHistory.isEmpty()) {
            shipmentHistoryRepository.saveAll(toInsertHistory);
        }

        // Link shipments onto seeded routes (append cleanly without overwriting existing shipment IDs)
        if (!routeShipments.isEmpty()) {
            Map<String, Route> routesById = routeRepository.findAll().stream()
                    .collect(Collectors.toMap(Route::getId, r -> r, (a, b) -> a));
            List<Route> updatedRoutes = new ArrayList<>();
            routeShipments.forEach((rtId, shIds) -> {
                Route route = routesById.get(rtId);
                if (route == null) return;
                List<String> merged = route.getShipmentIds() != null ? new ArrayList<>(route.getShipmentIds()) : new ArrayList<>();
                for (String sid : shIds) {
                    if (!merged.contains(sid)) {
                        merged.add(sid);
                    }
                }
                route.setShipmentIds(merged);
                if (route.getStops() != null) {
                    for (int i = 0; i < route.getStops().size() && i < merged.size(); i++) {
                        if (route.getStops().get(i).getShipmentId() == null) {
                            route.getStops().get(i).setShipmentId(merged.get(i));
                        }
                    }
                }
                updatedRoutes.add(route);
            });
            if (!updatedRoutes.isEmpty()) {
                routeRepository.saveAll(updatedRoutes);
            }
        }

        // Synchronize vehicle weight & volume strictly from active shipments carried on each vehicle
        List<Shipment> allShipmentsNow = shipmentRepository.findAll();
        List<Vehicle> updatedVehicles = new ArrayList<>();
        for (Vehicle v : vehicleRepository.findAll()) {
            if (!v.getId().startsWith("VH-DEMO-")) continue;
            if (v.getStatus() == VehicleStatus.UNDER_MAINTENANCE) {
                v.setCurrentWeightKg(0.0);
                v.setCurrentVolumeM3(0.0);
                updatedVehicles.add(v);
                continue;
            }
            List<Shipment> activeCargo = allShipmentsNow.stream()
                    .filter(s -> v.getId().equals(s.getVehicleId()))
                    .filter(s -> s.getStatus() == ShipmentStatus.ASSIGNED
                            || s.getStatus() == ShipmentStatus.IN_TRANSIT
                            || s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY
                            || s.getStatus() == ShipmentStatus.DELAYED)
                    .toList();
            double sumWeight = activeCargo.stream().mapToDouble(Shipment::getWeightKg).sum();
            double sumVol = activeCargo.stream().mapToDouble(Shipment::getVolumeM3).sum();
            v.setCurrentWeightKg(Math.min(v.getMaxWeightKg(), Math.round(sumWeight * 10.0) / 10.0));
            v.setCurrentVolumeM3(Math.min(v.getMaxVolumeM3(), Math.round(sumVol * 10.0) / 10.0));
            updatedVehicles.add(v);
        }
        if (!updatedVehicles.isEmpty()) {
            vehicleRepository.saveAll(updatedVehicles);
        }

        // Synchronize warehouse occupied volume from stored/queued warehouse shipments
        List<Warehouse> updatedWarehouses = new ArrayList<>();
        for (Warehouse w : warehouseRepository.findAll()) {
            if (!w.getId().startsWith("WH-DEMO-")) continue;
            double stagedVol = allShipmentsNow.stream()
                    .filter(s -> w.getId().equals(s.getWarehouseId()))
                    .filter(s -> s.getStatus() == ShipmentStatus.PENDING
                            || s.getStatus() == ShipmentStatus.SCHEDULED
                            || s.getStatus() == ShipmentStatus.ASSIGNED
                            || s.getStatus() == ShipmentStatus.IN_TRANSIT)
                    .mapToDouble(Shipment::getVolumeM3)
                    .sum();
            double realisticInventoryVolume = Math.round((stagedVol * 45.0) * 10.0) / 10.0;
            w.setOccupiedCapacityM3(Math.min(w.getTotalCapacityM3(), Math.max(stagedVol, realisticInventoryVolume)));
            updatedWarehouses.add(w);
        }
        if (!updatedWarehouses.isEmpty()) {
            warehouseRepository.saveAll(updatedWarehouses);
        }

        return new SeedShipmentsResult(toInsertShipments.size(), seededList);
    }

    private int seedDeliveries(List<Shipment> shipmentsList, LocalDateTime now) {
        List<Shipment> eligible = shipmentsList.stream()
                .filter(s -> s.getId().startsWith("SH-DEMO-"))
                .filter(s -> s.getStatus() != ShipmentStatus.PENDING && s.getStatus() != ShipmentStatus.CANCELLED)
                .sorted(Comparator.comparing(Shipment::getId))
                .toList();

        String[] receivers = {
                "S. Ramanathan", "Latha Kumari", "Mahesh Babu", "Kiran Hegde",
                "Nandini Iyer", "Praveen Shetty", "Divya Menon", "Ashwin Patel"
        };

        List<Delivery> existingDeliveries = deliveryRepository.findAll();
        Set<String> existingDeliveryIds = existingDeliveries.stream()
                .map(Delivery::getId)
                .collect(Collectors.toSet());
        Set<String> existingDeliveryShipmentIds = existingDeliveries.stream()
                .map(Delivery::getShipmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        int limit = Math.min(45, eligible.size());
        List<Delivery> toInsert = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            Shipment s = eligible.get(i);
            String dlId = String.format("DL-DEMO-%02d", i + 1);
            if (existingDeliveryIds.contains(dlId) || existingDeliveryShipmentIds.contains(s.getId())) continue;

            DeliveryStatus dlStatus;
            LocalDateTime deliveryDate = null;
            String receiverName = null;
            String failureReason = null;
            Integer rating = null;

            if (s.getStatus() == ShipmentStatus.DELIVERED) {
                dlStatus = DeliveryStatus.DELIVERED;
                deliveryDate = s.getUpdatedAt() != null ? s.getUpdatedAt() : s.getCreatedAt().plusHours(6);
                receiverName = receivers[i % receivers.length];
                rating = (i % 5 == 0) ? 4 : 5;
            } else if (s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY) {
                dlStatus = DeliveryStatus.OUT_FOR_DELIVERY;
            } else if (s.getStatus() == ShipmentStatus.DELAYED && i >= limit - 2) {
                dlStatus = DeliveryStatus.FAILED;
                failureReason = "Warehouse gate closed past 19:00 cutoff window";
            } else if (s.getStatus() == ShipmentStatus.IN_TRANSIT || s.getStatus() == ShipmentStatus.DELAYED) {
                dlStatus = DeliveryStatus.IN_TRANSIT;
            } else {
                dlStatus = DeliveryStatus.SCHEDULED;
            }

            toInsert.add(Delivery.builder()
                    .id(dlId)
                    .shipmentId(s.getId())
                    .driverId(s.getDriverId())
                    .vehicleId(s.getVehicleId())
                    .routeId(s.getRouteId())
                    .destinationAddress(s.getDeliveryAddress())
                    .destinationCity(extractCity(s.getDeliveryAddress()))
                    .scheduledDate(s.getExpectedDeliveryDate() != null ? s.getExpectedDeliveryDate() : LocalDate.now())
                    .deliveryDate(deliveryDate)
                    .status(dlStatus)
                    .receiverName(receiverName)
                    .receiverPhone("+91 98400 70" + String.format("%03d", i + 10))
                    .receiverRelationship(receiverName != null ? "Receiving Supervisor" : null)
                    .remarks(dlStatus == DeliveryStatus.DELIVERED ? "POD verified upon arrival" : "Scheduled dispatch leg")
                    .failureReason(failureReason)
                    .customerRating(rating)
                    .createdAt(s.getCreatedAt() != null ? s.getCreatedAt().plusMinutes(25) : now)
                    .build());
            existingDeliveryShipmentIds.add(s.getId());
        }
        if (!toInsert.isEmpty()) {
            deliveryRepository.saveAll(toInsert);
        }
        return toInsert.size();
    }

    private int seedAuditLogs(List<Shipment> shipments, LocalDateTime now) {
        Set<String> existingAuditIds = auditLogRepository.findAll().stream()
                .map(AuditLog::getId)
                .collect(Collectors.toSet());
        List<AuditLog> toInsert = new ArrayList<>();
        Object[][] events = {
                {"AUD-DEMO-01", "SHIPMENT_CREATED", "SHIPMENT", "SH-DEMO-51", "Urgent consignment created and queued in Ambattur Hub", now.minusMinutes(25)},
                {"AUD-DEMO-02", "ROUTE_ACTIVATED", "ROUTE", "RT-DEMO-01", "Chennai – Bengaluru corridor activated with vehicle TN01FO1009", now.minusHours(2)},
                {"AUD-DEMO-03", "DELIVERY_COMPLETED", "DELIVERY", "DL-DEMO-01", "Delivery confirmed for shipment SH-DEMO-01", now.minusHours(3)},
                {"AUD-DEMO-04", "SHIPMENT_DELAYED", "SHIPMENT", "SH-DEMO-56", "Shipment delayed on NH-48 corridor toll stretch", now.minusHours(4)},
                {"AUD-DEMO-05", "VEHICLE_CAPACITY_ALLOCATED", "VEHICLE", "VH-DEMO-10", "Payload allocated for Bengaluru – Salem Express", now.minusHours(5)}
        };
        for (Object[] ev : events) {
            String audId = (String) ev[0];
            if (existingAuditIds.contains(audId)) continue;
            toInsert.add(AuditLog.builder()
                    .id(audId)
                    .userId("USR-002")
                    .userName("Priya Nair")
                    .userRole("DISPATCHER")
                    .action((String) ev[1])
                    .entityType((String) ev[2])
                    .entityId((String) ev[3])
                    .details((String) ev[4])
                    .createdAt((LocalDateTime) ev[5])
                    .build());
        }
        if (!toInsert.isEmpty()) {
            auditLogRepository.saveAll(toInsert);
        }
        return toInsert.size();
    }

    private Warehouse findWh(List<Warehouse> list, String id) {
        return list.stream().filter(w -> w.getId().equals(id)).findFirst().orElse(list.get(0));
    }

    private String extractCity(String address) {
        if (address == null || !address.contains(",")) return "Chennai";
        String[] parts = address.split(",");
        return parts[parts.length - 1].trim();
    }

    private double[] resolveCustomerCityCoords(String city, int idx) {
        String c = city != null ? city.trim().toLowerCase(Locale.ROOT) : "";
        boolean even = (idx % 2 == 0);
        return switch (c) {
            case "chennai" -> even ? new double[]{13.0067, 80.2206} : new double[]{13.1143, 80.1548};
            case "bengaluru", "bangalore" -> even ? new double[]{13.0285, 77.5197} : new double[]{12.8399, 77.6770};
            case "vellore" -> even ? new double[]{12.8995, 79.1380} : new double[]{12.9165, 79.1325};
            case "hyderabad" -> even ? new double[]{17.4865, 78.4480} : new double[]{17.2543, 78.4048};
            case "coimbatore" -> even ? new double[]{11.0168, 76.9558} : new double[]{11.0698, 77.0928};
            case "salem" -> even ? new double[]{11.6521, 78.1579} : new double[]{11.6643, 78.1460};
            case "tiruchirappalli", "trichy" -> even ? new double[]{10.8224, 78.6869} : new double[]{10.7905, 78.7047};
            case "madurai" -> even ? new double[]{9.9391, 78.1422} : new double[]{9.8551, 78.0211};
            case "hosur" -> even ? new double[]{12.7409, 77.8253} : new double[]{12.7285, 77.8130};
            case "mumbai" -> even ? new double[]{19.1136, 72.8697} : new double[]{19.2813, 73.0483};
            default -> new double[]{13.0827, 80.2707};
        };
    }

    private record SeedShipmentsResult(int insertedCount, List<Shipment> seededShipments) {}
}
