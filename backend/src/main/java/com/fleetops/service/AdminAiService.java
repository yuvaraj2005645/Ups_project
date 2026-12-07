package com.fleetops.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetops.ai.AiClient;
import com.fleetops.ai.AiMetadata;
import com.fleetops.dto.ai.*;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminAiService {

    private final ShipmentRepository shipmentRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final RouteRepository routeRepository;
    private final DeliveryRepository deliveryRepository;
    private final WarehouseRepository warehouseRepository;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private OperationsAssistantService operationsAssistantService;

    @Autowired(required = false)
    private PerformanceQuerySupport performanceQuerySupport;

    // ========================================================
    // A. Fleet Demand Forecasting
    // ========================================================
    public DemandForecastResponse getDemandForecast() {
        final List<Shipment> allShipments;
        final List<Warehouse> warehouses;
        if (performanceQuerySupport != null) {
            var shipmentsFuture = performanceQuerySupport.supplyAsync(shipmentRepository::findAll);
            var warehousesFuture = performanceQuerySupport.supplyAsync(warehouseRepository::findAll);
            allShipments = shipmentsFuture.join();
            warehouses = warehousesFuture.join();
        } else {
            allShipments = shipmentRepository.findAll();
            warehouses = warehouseRepository.findAll();
        }
        int sampleCount = allShipments.size();
        boolean isDemo = sampleCount < 50;

        LocalDate today = LocalDate.now();
        List<DemandForecastResponse.ForecastDataPoint> points = new ArrayList<>();

        // Group past shipments by day of week to compute baseline daily distribution
        Map<DayOfWeek, Long> countsByDay = allShipments.stream()
                .filter(s -> s.getCreatedAt() != null)
                .collect(Collectors.groupingBy(s -> s.getCreatedAt().getDayOfWeek(), Collectors.counting()));

        double avgDaily = sampleCount > 0 ? (double) sampleCount / Math.max(1, Math.min(30, sampleCount)) : 5.0;
        if (avgDaily < 1.0) avgDaily = 4.0;

        String primaryWarehouse = !warehouses.isEmpty() ? warehouses.get(0).getName() : "Central Logistics Hub";

        for (int i = 1; i <= 7; i++) {
            LocalDate targetDate = today.plusDays(i);
            DayOfWeek dow = targetDate.getDayOfWeek();
            long historicalDayWeight = countsByDay.getOrDefault(dow, 2L);

            // Factor in business vs weekend volume
            double dayMultiplier = (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) ? 0.6 : 1.15;
            int projectedCount = (int) Math.max(1, Math.round(avgDaily * dayMultiplier + (historicalDayWeight * 0.2)));
            double projectedWeight = projectedCount * 45.0; // average 45 kg per shipment baseline
            double projectedVolume = projectedCount * 0.45; // average 0.45 m3

            int lowBand = Math.max(1, (int) Math.round(projectedCount * 0.8));
            int highBand = (int) Math.round(projectedCount * 1.25);

            points.add(DemandForecastResponse.ForecastDataPoint.builder()
                    .date(targetDate)
                    .dayOfWeek(dow.name())
                    .projectedShipmentCount(projectedCount)
                    .projectedWeightKg(projectedWeight)
                    .projectedVolumeM3(projectedVolume)
                    .confidenceBandLow(lowBand)
                    .confidenceBandHigh(highBand)
                    .highDemandWarehouse(primaryWarehouse)
                    .build());
        }

        String basis = isDemo
                ? "Based on " + sampleCount + " current registry shipments and baseline weekday logistics coefficient models."
                : "Aggregated from " + sampleCount + " historical shipment dispatch logs across all operational nodes.";

        return DemandForecastResponse.builder()
                .forecastPeriod("Next 7 Days (" + today.plusDays(1) + " to " + today.plusDays(7) + ")")
                .demonstrationForecast(isDemo)
                .dataBasis(basis)
                .historicalRecordsSampled(sampleCount)
                .projections(points)
                .disclaimer("Notice: Projections are indicative statistical estimates based on historical shipping cadence. Projections do not constitute guaranteed customer purchase orders or contractual delivery commitments.")
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Forecasting Engine")
                        .model("demand-moving-average-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis(basis)
                        .prototypeEstimate(isDemo)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // B. Fleet Utilization Insights
    // ========================================================
    public FleetUtilizationInsightsResponse getFleetUtilizationInsights() {
        List<Vehicle> vehicles = vehicleRepository.findAll();

        List<FleetUtilizationInsightsResponse.VehicleInsight> underutilized = new ArrayList<>();
        List<FleetUtilizationInsightsResponse.VehicleInsight> heavilyLoaded = new ArrayList<>();

        double sumWeightPct = 0;
        double sumVolPct = 0;
        int activeCount = 0;

        for (Vehicle v : vehicles) {
            double weightPct = v.getMaxWeightKg() > 0
                    ? (v.getCurrentWeightKg() / v.getMaxWeightKg()) * 100.0
                    : 0.0;
            double volPct = v.getMaxVolumeM3() > 0
                    ? (v.getCurrentVolumeM3() / v.getMaxVolumeM3()) * 100.0
                    : 0.0;

            if (v.getStatus() != VehicleStatus.INACTIVE && v.getStatus() != VehicleStatus.UNDER_MAINTENANCE) {
                sumWeightPct += weightPct;
                sumVolPct += volPct;
                activeCount++;
            }

            String vehicleModel = ((v.getManufacturer() != null ? v.getManufacturer() + " " : "")
                    + (v.getModel() != null ? v.getModel() : "")).trim();
            FleetUtilizationInsightsResponse.VehicleInsight insight = FleetUtilizationInsightsResponse.VehicleInsight.builder()
                    .vehicleId(v.getId())
                    .registrationNumber(v.getRegistrationNumber())
                    .model(vehicleModel.isEmpty() ? "Fleet Vehicle" : vehicleModel)
                    .type(v.getType() != null ? v.getType().name() : "UNKNOWN")
                    .currentWeightKg(v.getCurrentWeightKg())
                    .maxWeightKg(v.getMaxWeightKg())
                    .weightUtilizationPercent(Math.round(weightPct * 10.0) / 10.0)
                    .currentVolumeM3(v.getCurrentVolumeM3())
                    .maxVolumeM3(v.getMaxVolumeM3())
                    .volumeUtilizationPercent(Math.round(volPct * 10.0) / 10.0)
                    .status(v.getStatus() != null ? v.getStatus().name() : "UNKNOWN")
                    .build();

            if (v.getStatus() == VehicleStatus.AVAILABLE && weightPct < 20.0) {
                insight.setObservation("Vehicle has under 20% payload assigned while registered as AVAILABLE.");
                insight.setSuggestion("Recommended for consolidation of pending standard-tier deliveries.");
                underutilized.add(insight);
            } else if (weightPct >= 85.0 || volPct >= 85.0) {
                insight.setObservation("Asset operating above 85% capacity threshold (" + Math.round(weightPct) + "% weight, " + Math.round(volPct) + "% volume).");
                insight.setSuggestion("Cap further stop additions to preserve vehicle powertrain health and avoid overload.");
                heavilyLoaded.add(insight);
            }
        }

        double avgWeight = activeCount > 0 ? sumWeightPct / activeCount : 0.0;
        double avgVol = activeCount > 0 ? sumVolPct / activeCount : 0.0;

        String rec = "Fleet utilization audit: " + underutilized.size() + " asset(s) operating with significant spare payload, and " +
                heavilyLoaded.size() + " vehicle(s) operating near maximum load capacity. Dispatchers should review vehicle class assignments.";

        return FleetUtilizationInsightsResponse.builder()
                .evaluationPeriod("Current Active Manifest Cycle")
                .totalFleetCount(vehicles.size())
                .averageFleetWeightUtilization(Math.round(avgWeight * 10.0) / 10.0)
                .averageFleetVolumeUtilization(Math.round(avgVol * 10.0) / 10.0)
                .underutilizedVehicles(underutilized)
                .heavilyLoadedVehicles(heavilyLoaded)
                .administrativeRecommendation(rec)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Fleet Analytics")
                        .model("capacity-utilization-heuristics-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Live vehicle max/current payload telemetry")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // C. Operational Anomaly Detection
    // ========================================================
    public AnomalyDetectionResponse detectAnomalies() {
        List<AnomalyDetectionResponse.AnomalyItem> anomalies = new ArrayList<>();

        final List<Shipment> failed;
        final List<Route> routes;
        final List<Vehicle> maintenanceVehicles;
        if (performanceQuerySupport != null) {
            var failedFuture = performanceQuerySupport.supplyAsync(
                    () -> performanceQuerySupport.findShipmentsByStatus(ShipmentStatus.FAILED_DELIVERY));
            var routesFuture = performanceQuerySupport.supplyAsync(performanceQuerySupport::findRouteDistanceSummaries);
            var vehiclesFuture = performanceQuerySupport.supplyAsync(
                    () -> vehicleRepository.findByStatus(VehicleStatus.UNDER_MAINTENANCE));
            failed = failedFuture.join();
            routes = routesFuture.join();
            maintenanceVehicles = vehiclesFuture.join();
        } else {
            failed = shipmentRepository.findAll().stream()
                    .filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY)
                    .collect(Collectors.toList());
            routes = routeRepository.findAll();
            maintenanceVehicles = vehicleRepository.findAll().stream()
                    .filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE)
                    .collect(Collectors.toList());
        }

        for (Shipment s : failed) {
            anomalies.add(AnomalyDetectionResponse.AnomalyItem.builder()
                    .id("ANOM-FAIL-" + s.getId())
                    .anomalyType("REPEATED_DELIVERY_FAILURE")
                    .severity("CRITICAL")
                    .title("Delivery Failure: " + s.getId())
                    .description("Shipment for " + s.getCustomerName() + " to " + s.getDeliveryAddress() + " marked as FAILED_DELIVERY.")
                    .affectedEntityId(s.getId())
                    .entityType("SHIPMENT")
                    .evidence("Status logged as FAILED_DELIVERY. Driver exception or recipient unavailability recorded.")
                    .targetUrl("/shipments/" + s.getId())
                    .detectedAt(s.getUpdatedAt() != null ? s.getUpdatedAt() : LocalDateTime.now())
                    .build());
        }

        for (Route r : routes) {
            if (r.getOriginalDistanceKm() > 0 && r.getTotalDistanceKm() > 0) {
                double ratio = r.getTotalDistanceKm() / r.getOriginalDistanceKm();
                if (ratio >= 1.35) {
                    anomalies.add(AnomalyDetectionResponse.AnomalyItem.builder()
                            .id("ANOM-DIST-" + r.getId())
                            .anomalyType("EXCESSIVE_ROUTE_DISTANCE")
                            .severity("WARNING")
                            .title("Excessive Route Extension: " + r.getName())
                            .description("Actual route distance (" + Math.round(r.getTotalDistanceKm()) + " km) exceeds original planned distance (" + Math.round(r.getOriginalDistanceKm()) + " km) by " + Math.round((ratio - 1) * 100) + "%.")
                            .affectedEntityId(r.getId())
                            .entityType("ROUTE")
                            .evidence("Route baseline " + r.getOriginalDistanceKm() + " km vs current " + r.getTotalDistanceKm() + " km.")
                            .targetUrl("/routes/" + r.getId())
                            .detectedAt(LocalDateTime.now())
                            .build());
                }
            }
        }

        for (Vehicle v : maintenanceVehicles) {
            anomalies.add(AnomalyDetectionResponse.AnomalyItem.builder()
                    .id("ANOM-MAINT-" + v.getId())
                    .anomalyType("FREQUENT_VEHICLE_DOWNTIME")
                    .severity("WARNING")
                    .title("Vehicle Asset Inactive: " + v.getRegistrationNumber())
                    .description(v.getManufacturer() + " " + v.getModel() + " is flagged UNDER_MAINTENANCE and unavailable for dispatch.")
                    .affectedEntityId(v.getId())
                    .entityType("VEHICLE")
                    .evidence("Status: UNDER_MAINTENANCE. Last maintenance: " + (v.getLastMaintenance() != null ? v.getLastMaintenance() : "N/A"))
                    .targetUrl("/fleet/" + v.getId())
                    .detectedAt(LocalDateTime.now())
                    .build());
        }

        return AnomalyDetectionResponse.builder()
                .anomaliesFound(anomalies.size())
                .evaluationScope("Fleet shipments, route telemetry, and asset maintenance records")
                .anomalies(anomalies)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Anomaly Radar")
                        .model("operational-pattern-detector-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Real-time discrepancy triggers across delivery logs and GPS routes")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // D. AI Report Summaries
    // ========================================================
    public ReportSummaryDtos.Response generateReportSummary(ReportSummaryDtos.Request request) {
        String range = request != null && request.getDateRange() != null ? request.getDateRange().trim().toLowerCase() : "all";

        LocalDate today = LocalDate.now();
        LocalDate startDate = switch (range) {
            case "today" -> today;
            case "week", "7d" -> today.minusDays(6);
            case "month", "30d" -> today.withDayOfMonth(1);
            default -> null;
        };

        List<Shipment> allShipments = shipmentRepository.findAll();
        List<Shipment> shipments = allShipments.stream()
                .filter(s -> startDate == null || (s.getCreatedAt() != null && !s.getCreatedAt().toLocalDate().isBefore(startDate)))
                .toList();
        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<Driver> drivers = driverRepository.findAll();
        List<Route> routes = routeRepository.findAll();
        List<Delivery> deliveries = deliveryRepository.findAll().stream()
                .filter(d -> startDate == null || (d.getCreatedAt() != null && !d.getCreatedAt().toLocalDate().isBefore(startDate)))
                .toList();

        Set<String> busyVehicleIds = routes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                .map(Route::getVehicleId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        int totalShipments = shipments.size();
        long delivered = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count();
        long delayed = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count();
        long failed = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY).count();
        long active = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.IN_TRANSIT || s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY).count();

        double onTimeRate = totalShipments > 0 ? ((double) Math.max(0, totalShipments - delayed - failed) / totalShipments) * 100.0 : 0.0;

        int totalVehicles = vehicles.size();
        long availableVehicles = vehicles.stream()
                .filter(v -> v.getStatus() == VehicleStatus.AVAILABLE && !busyVehicleIds.contains(v.getId()))
                .count();
        long maintenanceVehicles = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).count();

        List<String> highlights = new ArrayList<>();
        highlights.add("Shipments in window (" + range.toUpperCase() + "): " + totalShipments + " registered across operational records.");
        highlights.add("Delivered drop completion: " + delivered + " shipment(s) completed, " + deliveries.size() + " delivery record(s) logged.");
        highlights.add(totalShipments > 0
                ? "On-time performance rate: " + Math.round(onTimeRate * 10.0) / 10.0 + "%."
                : "On-time performance rate: N/A (no shipments recorded in this date window).");
        highlights.add("Active transit: " + active + " shipment(s) currently IN_TRANSIT or OUT_FOR_DELIVERY.");

        List<String> issues = new ArrayList<>();
        if (delayed > 0) issues.add(delayed + " shipment(s) currently marked DELAYED in telemetry.");
        if (failed > 0) issues.add(failed + " shipment drop(s) experienced delivery failure.");
        if (maintenanceVehicles > 0) issues.add(maintenanceVehicles + " fleet vehicle(s) under maintenance.");
        if (issues.isEmpty()) issues.add("Zero delayed, failed, or maintenance bottlenecks in the current evaluation window.");

        List<String> recs = new ArrayList<>();
        if (delayed > 0) recs.add("Review delayed shipments and reallocate to " + availableVehicles + " unblocked available fleet vehicle(s).");
        if (maintenanceVehicles > 0) recs.add("Complete scheduled inspections and maintenance turnarounds for grounded vehicles.");
        if (recs.isEmpty()) recs.add("Fleet and shipment pipelines are balanced; continue standard route adherence monitoring.");

        String execSummary = totalShipments > 0
                ? "Executive Operations Summary (" + range.toUpperCase() + "): " + totalShipments +
                " shipment(s) tracked with " + delivered + " completed (" + Math.round(onTimeRate) +
                "% on-time rate) and " + active + " actively in transit. Fleet has " + availableVehicles +
                " of " + totalVehicles + " vehicles free for dispatch (" + maintenanceVehicles + " under maintenance) across " + drivers.size() + " drivers."
                : "Executive Operations Summary (" + range.toUpperCase() + "): No shipments recorded in this selected period (" +
                allShipments.size() + " total lifetime shipments). Fleet has " + availableVehicles + " of " + totalVehicles +
                " vehicles available across " + drivers.size() + " registered drivers.";

        String dataBasis = "Computed strictly from Neon PostgreSQL (" + range.toUpperCase() + " window): " +
                totalShipments + " shipments, " + totalVehicles + " vehicles, " + routes.size() + " routes, and " + deliveries.size() + " deliveries.";

        return ReportSummaryDtos.Response.builder()
                .dateRange(range)
                .executiveSummary(execSummary)
                .keyHighlights(highlights)
                .operationalIssues(issues)
                .actionableRecommendations(recs)
                .dataBasis(dataBasis)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Executive Intelligence")
                        .model("report-synthesizer-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis(dataBasis)
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // E. Natural-Language Operations Assistant
    // ========================================================
    public NaturalLanguageQueryDtos.Response answerOperationsQuery(NaturalLanguageQueryDtos.Request request) {
        if (operationsAssistantService != null) {
            return operationsAssistantService.answerAsAdmin(request);
        }
        OperationsAssistantService engine = new OperationsAssistantService(
                null,
                shipmentRepository,
                vehicleRepository,
                driverRepository,
                routeRepository,
                deliveryRepository,
                null,
                null,
                aiClient
        );
        return engine.answerAsAdmin(request);
    }
}
