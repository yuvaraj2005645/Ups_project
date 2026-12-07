package com.fleetops.service;

import com.fleetops.dto.*;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ShipmentRepository shipmentRepository;
    private final VehicleRepository vehicleRepository;
    private final RouteRepository routeRepository;
    private final DriverRepository driverRepository;
    private final DeliveryRepository deliveryRepository;

    @Autowired(required = false)
    private PerformanceQuerySupport performanceQuerySupport;

    public ShipmentReportResponse getShipmentReport(LocalDate from, LocalDate to) {
        List<Shipment> list = shipmentRepository.findAll().stream()
                .filter(s -> {
                    if (s.getCreatedAt() == null) return from == null && to == null;
                    LocalDate createdDate = s.getCreatedAt().toLocalDate();
                    if (from != null && createdDate.isBefore(from)) return false;
                    return to == null || !createdDate.isAfter(to);
                })
                .collect(Collectors.toList());

        long total = list.size();
        long completed = list.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count();
        long pending = list.stream().filter(s -> s.getStatus() == ShipmentStatus.PENDING || s.getStatus() == ShipmentStatus.SCHEDULED).count();
        long delayed = list.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count();

        double totalWeight = list.stream().mapToDouble(Shipment::getWeightKg).sum();
        double totalVolume = list.stream().mapToDouble(Shipment::getVolumeM3).sum();

        Map<String, Long> statusBreakdown = list.stream()
                .collect(Collectors.groupingBy(s -> s.getStatus() != null ? s.getStatus().name() : "UNKNOWN", Collectors.counting()));

        Map<String, Long> priorityBreakdown = list.stream()
                .collect(Collectors.groupingBy(s -> s.getPriority() != null ? s.getPriority().name() : "STANDARD", Collectors.counting()));

        return ShipmentReportResponse.builder()
                .totalShipments(total)
                .completedShipments(completed)
                .pendingShipments(pending)
                .delayedShipments(delayed)
                .totalWeightKg(Math.round(totalWeight * 100.0) / 100.0)
                .totalVolumeM3(Math.round(totalVolume * 100.0) / 100.0)
                .statusBreakdown(statusBreakdown)
                .priorityBreakdown(priorityBreakdown)
                .shipments(list)
                .build();
    }

    public VehicleReportResponse getVehicleReport() {
        List<Vehicle> list = vehicleRepository.findAll();
        long total = list.size();
        long available = list.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count();
        long inTransit = list.stream().filter(v -> v.getStatus() == VehicleStatus.IN_TRANSIT).count();
        long maintenance = list.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).count();

        double totalMaxWeight = list.stream().mapToDouble(Vehicle::getMaxWeightKg).sum();
        double totalCurWeight = list.stream().mapToDouble(Vehicle::getCurrentWeightKg).sum();
        double overallUtil = totalMaxWeight > 0 ? (totalCurWeight / totalMaxWeight * 100.0) : 0;

        Map<String, Long> typeBreakdown = list.stream()
                .collect(Collectors.groupingBy(v -> v.getType() != null ? v.getType().name() : "OTHER", Collectors.counting()));

        return VehicleReportResponse.builder()
                .totalVehicles(total)
                .availableVehicles(available)
                .inTransitVehicles(inTransit)
                .maintenanceVehicles(maintenance)
                .overallCapacityUtilization(Math.round(overallUtil * 100.0) / 100.0)
                .typeBreakdown(typeBreakdown)
                .vehicles(list)
                .build();
    }

    public RouteReportResponse getRouteReport() {
        List<Route> joined = performanceQuerySupport != null ? performanceQuerySupport.findAllRoutesWithStops() : null;
        List<Route> list = (joined != null && !joined.isEmpty()) ? joined : routeRepository.findAll();
        long total = list.size();
        long active = list.stream().filter(r -> r.getStatus() == RouteStatus.ACTIVE).count();
        long completed = list.stream().filter(r -> r.getStatus() == RouteStatus.COMPLETED).count();

        double totalDist = list.stream().mapToDouble(Route::getTotalDistanceKm).sum();
        double totalSaved = list.stream().mapToDouble(r -> Math.max(0, r.getOriginalDistanceKm() - r.getTotalDistanceKm())).sum();

        double avgImprovement = list.stream()
                .filter(Route::isOptimized)
                .mapToDouble(r -> (r.getOriginalDistanceKm() > 0 ? ((r.getOriginalDistanceKm() - r.getTotalDistanceKm()) / r.getOriginalDistanceKm() * 100.0) : 0))
                .average()
                .orElse(0.0);

        return RouteReportResponse.builder()
                .totalRoutes(total)
                .activeRoutes(active)
                .completedRoutes(completed)
                .totalDistanceKm(Math.round(totalDist * 100.0) / 100.0)
                .totalDistanceSavedKm(Math.round(totalSaved * 100.0) / 100.0)
                .avgOptimizationImprovement(Math.round(avgImprovement * 100.0) / 100.0)
                .routes(list)
                .build();
    }

    public DriverReportResponse getDriverReport() {
        List<Driver> list = performanceQuerySupport != null
                ? performanceQuerySupport.findAllDriverSummaries(false)
                : driverRepository.findAll();
        long total = list.size();
        long available = list.stream().filter(d -> d.getStatus() == DriverStatus.AVAILABLE).count();
        long onDelivery = list.stream().filter(d -> d.getStatus() == DriverStatus.ON_DELIVERY).count();

        double avgRating = list.stream().mapToDouble(Driver::getPerformanceRating).average().orElse(0);
        int totalDeliveries = list.stream().mapToInt(Driver::getTotalDeliveries).sum();
        int totalSuccessful = list.stream().mapToInt(Driver::getSuccessfulDeliveries).sum();
        double successRate = totalDeliveries > 0 ? ((double) totalSuccessful / totalDeliveries * 100.0) : 0;

        return DriverReportResponse.builder()
                .totalDrivers(total)
                .availableDrivers(available)
                .onDeliveryDrivers(onDelivery)
                .avgPerformanceRating(Math.round(avgRating * 100.0) / 100.0)
                .totalDeliveriesLogged(totalDeliveries)
                .totalSuccessfulDeliveriesLogged(totalSuccessful)
                .overallSuccessRate(Math.round(successRate * 100.0) / 100.0)
                .drivers(list)
                .build();
    }

    public DeliveryReportResponse getDeliveryReport(LocalDate from, LocalDate to) {
        List<Delivery> source = performanceQuerySupport != null
                ? performanceQuerySupport.findAllDeliverySummaries()
                : deliveryRepository.findAll();
        List<Delivery> list = source.stream()
                .filter(d -> {
                    if (d.getCreatedAt() == null) return from == null && to == null;
                    LocalDate date = d.getCreatedAt().toLocalDate();
                    if (from != null && date.isBefore(from)) return false;
                    return to == null || !date.isAfter(to);
                })
                .collect(Collectors.toList());

        long total = list.size();
        long successful = list.stream().filter(d -> d.getStatus() == DeliveryStatus.DELIVERED).count();
        long failed = list.stream().filter(d -> d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED).count();
        long pending = total - (successful + failed);

        double rate = total > 0 ? ((double) successful / total * 100.0) : 0;
        Map<String, Long> statusBreakdown = list.stream()
                .collect(Collectors.groupingBy(d -> d.getStatus() != null ? d.getStatus().name() : "UNKNOWN", Collectors.counting()));

        return DeliveryReportResponse.builder()
                .totalDeliveries(total)
                .successfulDeliveries(successful)
                .failedDeliveries(failed)
                .pendingDeliveries(pending)
                .successRate(Math.round(rate * 100.0) / 100.0)
                .statusBreakdown(statusBreakdown)
                .deliveries(list)
                .build();
    }

    public String exportShipmentsCsv(LocalDate from, LocalDate to) {
        ShipmentReportResponse report = getShipmentReport(from, to);
        StringBuilder sb = new StringBuilder();
        sb.append("ID,Customer,Pickup Address,Delivery Address,Weight (kg),Volume (m3),Priority,Status,Expected Delivery,Route ID,Driver ID\n");
        for (Shipment s : report.getShipments()) {
            sb.append(csvCell(s.getId())).append(',')
              .append(csvCell(s.getCustomerName())).append(',')
              .append(csvCell(s.getPickupAddress())).append(',')
              .append(csvCell(s.getDeliveryAddress())).append(',')
              .append(s.getWeightKg()).append(',')
              .append(s.getVolumeM3()).append(',')
              .append(csvCell(s.getPriority() != null ? s.getPriority().name() : "")).append(',')
              .append(csvCell(s.getStatus() != null ? s.getStatus().name() : "")).append(',')
              .append(csvCell(s.getExpectedDeliveryDate() != null ? s.getExpectedDeliveryDate().toString() : "")).append(',')
              .append(csvCell(s.getRouteId())).append(',')
              .append(csvCell(s.getDriverId())).append('\n');
        }
        return sb.toString();
    }

    private String csvCell(String value) {
        if (value == null) return "\"\"";
        String safe = value.replace("\r", " ").replace("\n", " ");
        if (!safe.isEmpty() && ("=+-@\t\r".indexOf(safe.charAt(0)) >= 0)) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
