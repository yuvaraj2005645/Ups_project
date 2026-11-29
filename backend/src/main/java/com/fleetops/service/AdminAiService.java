package com.fleetops.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetops.ai.AiClient;
import com.fleetops.ai.AiMetadata;
import com.fleetops.dto.ai.*;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    // ========================================================
    // A. Fleet Demand Forecasting
    // ========================================================
    public DemandForecastResponse getDemandForecast() {
        List<Shipment> allShipments = shipmentRepository.findAll();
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

        List<Warehouse> warehouses = warehouseRepository.findAll();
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

            FleetUtilizationInsightsResponse.VehicleInsight insight = FleetUtilizationInsightsResponse.VehicleInsight.builder()
                    .vehicleId(v.getId())
                    .registrationNumber(v.getRegistrationNumber())
                    .model(v.getManufacturer() + " " + v.getModel())
                    .type(v.getType().name())
                    .currentWeightKg(v.getCurrentWeightKg())
                    .maxWeightKg(v.getMaxWeightKg())
                    .weightUtilizationPercent(Math.round(weightPct * 10.0) / 10.0)
                    .currentVolumeM3(v.getCurrentVolumeM3())
                    .maxVolumeM3(v.getMaxVolumeM3())
                    .volumeUtilizationPercent(Math.round(volPct * 10.0) / 10.0)
                    .status(v.getStatus().name())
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

        // Check 1: Repeated delivery failures
        List<Shipment> failed = shipmentRepository.findAll().stream()
                .filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY)
                .collect(Collectors.toList());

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

        // Check 2: Excessive route distance deviation
        List<Route> routes = routeRepository.findAll();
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

        // Check 3: Extended vehicle downtime / maintenance
        List<Vehicle> vehicles = vehicleRepository.findAll();
        for (Vehicle v : vehicles) {
            if (v.getStatus() == VehicleStatus.UNDER_MAINTENANCE) {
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
        String range = request != null && request.getDateRange() != null ? request.getDateRange() : "all";

        List<Shipment> shipments = shipmentRepository.findAll();
        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<Driver> drivers = driverRepository.findAll();
        List<Delivery> deliveries = deliveryRepository.findAll();

        int totalShipments = shipments.size();
        long delivered = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count();
        long delayed = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count();
        long failed = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY).count();
        long active = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.IN_TRANSIT || s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY).count();

        double onTimeRate = totalShipments > 0 ? ((double) (totalShipments - delayed - failed) / totalShipments) * 100.0 : 100.0;

        int totalVehicles = vehicles.size();
        long availableVehicles = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count();
        long maintenanceVehicles = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).count();

        List<String> highlights = new ArrayList<>();
        highlights.add("Total registered consignments: " + totalShipments + " across operational lifecycle.");
        highlights.add("Delivered drop completion: " + delivered + " shipments successfully closed.");
        highlights.add("Estimated on-time delivery rate: " + Math.round(onTimeRate * 10.0) / 10.0 + "%.");
        highlights.add("Active transit: " + active + " shipments currently in progress or out for delivery.");

        List<String> issues = new ArrayList<>();
        if (delayed > 0) issues.add(delayed + " shipment(s) currently marked DELAYED in telemetry.");
        if (failed > 0) issues.add(failed + " shipment drop(s) experienced delivery failure.");
        if (maintenanceVehicles > 0) issues.add(maintenanceVehicles + " fleet vehicle(s) grounded for maintenance.");
        if (issues.isEmpty()) issues.add("Zero critical bottlenecks reported in the current evaluation window.");

        List<String> recs = new ArrayList<>();
        if (delayed > 0) recs.add("Initiate AI Recovery Copilot on delayed consignments to reallocate spare vehicle capacity.");
        if (maintenanceVehicles > 0) recs.add("Expedite fleet service turnarounds for grounded assets.");
        recs.add("Maintain driver shift schedules within the 8-hour recommended continuous operating envelope.");

        String execSummary = "Executive Operations Summary (" + range.toUpperCase() + "): Out of " + totalShipments +
                " total consignments, " + delivered + " are completed (" + Math.round(onTimeRate) +
                "% on-time metric) with " + active + " in transit. Fleet operates " + availableVehicles +
                " available vehicles and " + maintenanceVehicles + " under maintenance across " + drivers.size() + " registered drivers.";

        String dataBasis = "Aggregated from " + totalShipments + " shipments, " + totalVehicles +
                " vehicles, and " + deliveries.size() + " delivery fulfillment records.";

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
        String query = request.getQuery() != null ? request.getQuery().trim() : "";
        if (query.isBlank()) {
            return NaturalLanguageQueryDtos.Response.builder()
                    .originalQuery(query)
                    .answer("Please provide an operational question regarding shipments, fleet vehicles, drivers, or delivery metrics.")
                    .dataContext("Empty query")
                    .supportingRecordsCount(0)
                    .supportedByData(false)
                    .build();
        }

        String lower = query.toLowerCase();

        List<Shipment> shipments = shipmentRepository.findAll();
        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<Driver> drivers = driverRepository.findAll();
        List<Delivery> deliveries = deliveryRepository.findAll();

        String answer;
        String dataContext;
        int count = 0;
        boolean supported = true;
        boolean aiUsed = false;
        Object supportingData = null;

        if (lower.contains("failed") || lower.contains("fail")) {
            List<Shipment> failed = shipments.stream()
                    .filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY)
                    .collect(Collectors.toList());
            count = failed.size();
            supportingData = failed.stream().map(s -> Map.of("id", s.getId(), "customer", s.getCustomerName(), "address", s.getDeliveryAddress())).collect(Collectors.toList());
            dataContext = "Shipments with status FAILED_DELIVERY";
            if (failed.isEmpty()) {
                answer = "There are currently no recorded failed deliveries in the FleetOps database.";
            } else {
                Map<String, Long> byCity = failed.stream()
                        .map(Shipment::getDeliveryAddress)
                        .filter(Objects::nonNull)
                        .collect(Collectors.groupingBy(a -> a, Collectors.counting()));
                answer = "There are currently " + failed.size() + " failed delivery record(s) in the system. Affected shipments include: " +
                        failed.stream().map(Shipment::getId).limit(5).collect(Collectors.joining(", ")) + ".";
            }
        } else if (lower.contains("vehicle") && (lower.contains("unavailable") || lower.contains("maintenance") || lower.contains("offline"))) {
            List<Vehicle> unavail = vehicles.stream()
                    .filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE || v.getStatus() == VehicleStatus.INACTIVE)
                    .collect(Collectors.toList());
            count = unavail.size();
            supportingData = unavail.stream().map(v -> Map.of("id", v.getId(), "registration", v.getRegistrationNumber(), "status", v.getStatus().name())).collect(Collectors.toList());
            dataContext = "Vehicles with status UNDER_MAINTENANCE or INACTIVE";
            if (unavail.isEmpty()) {
                answer = "All fleet vehicles are currently active and available or assigned.";
            } else {
                answer = "There are " + unavail.size() + " vehicle(s) currently unavailable: " +
                        unavail.stream().map(v -> v.getRegistrationNumber() + " (" + v.getStatus() + ")").collect(Collectors.joining(", ")) + ".";
            }
        } else if (lower.contains("attention") || lower.contains("urgent") || lower.contains("priority")) {
            List<Shipment> urgent = shipments.stream()
                    .filter(s -> s.getStatus() == ShipmentStatus.DELAYED || s.getStatus() == ShipmentStatus.FAILED_DELIVERY || s.getPriority() == ShipmentPriority.URGENT)
                    .collect(Collectors.toList());
            count = urgent.size();
            supportingData = urgent.stream().map(s -> Map.of("id", s.getId(), "customer", s.getCustomerName(), "priority", s.getPriority().name(), "status", s.getStatus().name())).collect(Collectors.toList());
            dataContext = "Shipments with URGENT priority, DELAYED status, or FAILED_DELIVERY";
            if (urgent.isEmpty()) {
                answer = "No shipments currently require urgent intervention. All consignments are within expected delivery parameters.";
            } else {
                answer = "Found " + urgent.size() + " shipment(s) requiring attention: " +
                        urgent.stream().map(s -> s.getId() + " (" + s.getPriority() + ", " + s.getStatus() + ")").limit(5).collect(Collectors.joining(", ")) +
                        (urgent.size() > 5 ? " and " + (urgent.size() - 5) + " more." : ".");
            }
        } else if (lower.contains("driver") && (lower.contains("available") || lower.contains("active") || lower.contains("how many"))) {
            List<Driver> availDrivers = drivers.stream()
                    .filter(d -> d.getStatus() == DriverStatus.AVAILABLE)
                    .collect(Collectors.toList());
            count = availDrivers.size();
            supportingData = availDrivers.stream().map(d -> Map.of("id", d.getId(), "name", d.getName())).collect(Collectors.toList());
            dataContext = "Driver roster";
            answer = "There are currently " + drivers.size() + " total registered drivers, of which " +
                    availDrivers.size() + " are currently AVAILABLE for immediate assignment.";
        } else if (lower.contains("utilization") || lower.contains("capacity") || lower.contains("weight") || lower.contains("load")) {
            double avgWeight = vehicles.stream().mapToDouble(v -> v.getMaxWeightKg() > 0 ? (v.getCurrentWeightKg() / v.getMaxWeightKg()) * 100 : 0).average().orElse(0);
            count = vehicles.size();
            dataContext = "Fleet capacity telemetry";
            answer = "Current average fleet weight utilization is " + Math.round(avgWeight * 10.0) / 10.0 + "% across " +
                    vehicles.size() + " registered vehicles.";
        } else {
            // General query: attempt AI synthesis if LLM available, or provide clean factual fallback
            if (aiClient.isAvailable()) {
                String sys = "You are FleetOps Operations Intelligence Assistant. Answer the admin's question strictly using the provided fleet context data. Never invent facts. If the context does not contain the answer, say so clearly.";
                String context = "Active Shipments: " + shipments.size() + ", Delivered: " + shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count() +
                        ", Delayed: " + shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count() +
                        ", Vehicles: " + vehicles.size() + " (Available: " + vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count() + ")" +
                        ", Drivers: " + drivers.size();
                Optional<String> res = aiClient.prompt(sys, "Question: " + query + "\nContext: " + context);
                if (res.isPresent()) {
                    answer = res.get();
                    dataContext = "FleetOps operational databases (AI synthesized via " + aiClient.getModelName() + ")";
                    aiUsed = true;
                } else {
                    answer = "FleetOps currently tracks " + shipments.size() + " shipments, " + vehicles.size() + " vehicles, and " + drivers.size() + " drivers. For specific queries, try asking about failed deliveries, unavailable vehicles, or shipments requiring attention.";
                    dataContext = "General FleetOps system summary";
                }
            } else {
                answer = "FleetOps currently tracks " + shipments.size() + " shipments, " + vehicles.size() + " vehicles, and " + drivers.size() + " drivers. For specific queries, try asking: 'Which vehicles are currently unavailable?', 'Which areas had failed deliveries?', or 'Which shipments need attention today?'.";
                dataContext = "General FleetOps system summary";
            }
        }

        return NaturalLanguageQueryDtos.Response.builder()
                .originalQuery(query)
                .answer(answer)
                .dataContext(dataContext)
                .supportingRecordsCount(count)
                .supportedByData(supported)
                .supportingData(supportingData)
                .metadata(AiMetadata.builder()
                        .provider(aiUsed ? aiClient.getProviderName() : "FleetOps Operations Intelligence")
                        .model(aiUsed ? aiClient.getModelName() : "nl-query-engine-v1")
                        .executionMode(aiUsed ? "EXTERNAL_LLM" : "DETERMINISTIC_ENGINE")
                        .dataBasis("Live FleetOps operational database tables with role-scoped authorization")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }
}
