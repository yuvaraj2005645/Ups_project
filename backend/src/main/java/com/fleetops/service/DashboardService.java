package com.fleetops.service;

import com.fleetops.dto.DashboardOverviewResponse;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final ShipmentRepository shipments;
    private final VehicleRepository vehicles;
    private final DriverRepository drivers;
    private final RouteRepository routes;
    private final DeliveryRepository deliveries;

    public DashboardOverviewResponse getOverview() {
        List<Shipment> shipmentList = shipments.findAll();
        List<Vehicle> vehicleList = vehicles.findAll();
        List<Driver> driverList = drivers.findAll();
        List<Route> routeList = routes.findAll();
        List<Delivery> deliveryList = deliveries.findAll();

        Map<String, Long> statusDistribution = shipmentList.stream()
                .filter(s -> s.getStatus() != null)
                .collect(Collectors.groupingBy(s -> s.getStatus().name(), LinkedHashMap::new, Collectors.counting()));

        List<Map<String, Object>> vehicleUtilData = vehicleList.stream().map(v -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("vehicleId", v.getId());
            map.put("registrationNumber", v.getRegistrationNumber());
            map.put("model", v.getManufacturer() + " " + v.getModel());
            map.put("type", v.getType() != null ? v.getType().name() : "");
            map.put("utilizationPct", v.getMaxWeightKg() > 0 ? Math.round(v.getCurrentWeightKg() / v.getMaxWeightKg() * 1000.0) / 10.0 : 0.0);
            map.put("status", v.getStatus() != null ? v.getStatus().name() : "");
            return map;
        }).toList();

        double avgUtil = vehicleList.isEmpty() ? 0.0 : vehicleList.stream()
                .mapToDouble(v -> v.getMaxWeightKg() > 0 ? v.getCurrentWeightKg() / v.getMaxWeightKg() * 100.0 : 0.0)
                .average().orElse(0.0);

        return DashboardOverviewResponse.builder()
                .totalShipments(shipmentList.size())
                .activeShipments(shipmentList.stream().filter(s -> s.getStatus() == ShipmentStatus.IN_TRANSIT || s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY || s.getStatus() == ShipmentStatus.ASSIGNED).count())
                .deliveredShipments(shipmentList.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count())
                .delayedShipments(shipmentList.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count())
                .totalVehicles(vehicleList.size())
                .availableVehicles(vehicleList.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count())
                .vehiclesUnderMaintenance(vehicleList.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).count())
                .totalDrivers(driverList.size())
                .availableDrivers(driverList.stream().filter(d -> d.getStatus() == DriverStatus.AVAILABLE).count())
                .activeRoutes(routeList.stream().filter(r -> r.getStatus() == RouteStatus.ACTIVE).count())
                .completedRoutes(routeList.stream().filter(r -> r.getStatus() == RouteStatus.COMPLETED).count())
                .avgVehicleUtilization(Math.round(avgUtil * 100.0) / 100.0)
                .recentShipments(shipmentList.stream().sorted(Comparator.comparing(Shipment::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))).limit(5).toList())
                .recentDeliveries(deliveryList.stream().sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))).limit(5).toList())
                .delayedAlerts(shipmentList.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).toList())
                .vehiclesNeedingMaintenance(vehicleList.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).toList())
                .monthlyDeliveriesData(List.of())
                .shipmentStatusDistribution(statusDistribution)
                .vehicleUtilizationData(vehicleUtilData)
                .build();
    }
}
