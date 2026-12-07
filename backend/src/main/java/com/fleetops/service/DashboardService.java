package com.fleetops.service;

import com.fleetops.dto.ChartAnalyticsResponse;
import com.fleetops.dto.DashboardOverviewResponse;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final String RANGE_TODAY = "today";
    private static final String RANGE_WEEK = "week";
    private static final String RANGE_MONTH = "month";
    private static final String RANGE_QUARTER = "quarter";
    private static final String RANGE_HALF_YEAR = "half_year";
    private static final String RANGE_YEAR = "year";
    private static final String RANGE_CUSTOM = "custom";
    private static final String RANGE_ALL = "all";

    private final ShipmentRepository shipments;
    private final VehicleRepository vehicles;
    private final DriverRepository drivers;
    private final RouteRepository routes;
    private final DeliveryRepository deliveries;

    @Autowired(required = false)
    private UserRepository userRepository;

    @Autowired(required = false)
    private AuditLogRepository auditLogRepository;

    @Autowired(required = false)
    private PerformanceQuerySupport performanceQuerySupport;

    private List<Driver> loadDriversLean() {
        return performanceQuerySupport != null
                ? performanceQuerySupport.findAllDriverSummaries(false)
                : drivers.findAll();
    }

    private List<Delivery> loadDeliveriesLean() {
        return performanceQuerySupport != null
                ? performanceQuerySupport.findAllDeliverySummaries()
                : deliveries.findAll();
    }

    private List<Route> loadRoutesWithStopsLean() {
        return performanceQuerySupport != null
                ? performanceQuerySupport.findAllRoutesWithStops()
                : routes.findAll();
    }

    public DashboardOverviewResponse getOverview() {
        return getOverview(null, null, null, false);
    }

    public DashboardOverviewResponse getOverview(String range) {
        return getOverview(range, null, null, false);
    }

    public DashboardOverviewResponse getOverview(String range, boolean includeAdminApprovals) {
        return getOverview(range, null, null, includeAdminApprovals);
    }

    public DashboardOverviewResponse getOverview(String range, LocalDate from, LocalDate to, boolean includeAdminApprovals) {
        DateWindow window = (range != null && RANGE_CUSTOM.equalsIgnoreCase(range) && (from != null || to != null))
                ? resolveAnalyticsWindow(range, from, to, RANGE_ALL)
                : resolveOverviewWindow(range);

        final List<Shipment> allShipments;
        final List<Vehicle> vehicleList;
        final List<Driver> driverList;
        final List<Route> routeList;
        final List<Delivery> allDeliveries;
        final List<User> pendingUsers;

        if (performanceQuerySupport != null) {
            var shipmentsFuture = performanceQuerySupport.supplyAsync(shipments::findAll);
            var vehiclesFuture = performanceQuerySupport.supplyAsync(vehicles::findAll);
            var driversFuture = performanceQuerySupport.supplyAsync(() -> performanceQuerySupport.findAllDriverSummaries(false));
            var routesFuture = performanceQuerySupport.supplyAsync(performanceQuerySupport::findAllRoutesWithStops);
            var deliveriesFuture = performanceQuerySupport.supplyAsync(performanceQuerySupport::findAllDeliverySummaries);
            var pendingFuture = includeAdminApprovals
                    ? performanceQuerySupport.supplyAsync(this::getPendingUsersStream)
                    : java.util.concurrent.CompletableFuture.completedFuture(Collections.<User>emptyList());

            allShipments = shipmentsFuture.join();
            vehicleList = vehiclesFuture.join();
            driverList = driversFuture.join();
            routeList = routesFuture.join();
            allDeliveries = deliveriesFuture.join();
            pendingUsers = pendingFuture.join();
        } else {
            allShipments = shipments.findAll();
            vehicleList = vehicles.findAll();
            driverList = drivers.findAll();
            routeList = routes.findAll();
            allDeliveries = deliveries.findAll();
            pendingUsers = includeAdminApprovals ? getPendingUsersStream() : Collections.emptyList();
        }

        List<Shipment> shipmentList = filterShipmentsByWindow(allShipments, window);
        List<Delivery> deliveryList = filterDeliveriesByWindow(allDeliveries, window);

        Map<String, Driver> driverById = mapDriversById(driverList);
        Map<String, Vehicle> vehicleById = mapVehiclesById(vehicleList);
        Map<String, Route> routeByVehicleId = mapPrimaryRouteByVehicle(routeList);

        Set<String> busyRouteVehicleIds = routeList.stream()
                .filter(r -> r.getVehicleId() != null)
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                .map(Route::getVehicleId)
                .collect(Collectors.toSet());

        long trueAvailableVehicles = vehicleList.stream()
                .filter(v -> v.getStatus() == VehicleStatus.AVAILABLE)
                .filter(v -> !busyRouteVehicleIds.contains(v.getId()))
                .count();

        Map<String, Long> statusDistribution = shipmentList.stream()
                .filter(s -> s.getStatus() != null)
                .collect(Collectors.groupingBy(s -> s.getStatus().name(), LinkedHashMap::new, Collectors.counting()));

        List<Map<String, Object>> vehicleUtilData = vehicleList.stream()
                .map(v -> toVehicleChartRow(v, driverById, routeByVehicleId))
                .toList();

        List<Vehicle> activeFleet = vehicleList.stream()
                .filter(v -> v.getStatus() != VehicleStatus.UNDER_MAINTENANCE && v.getStatus() != VehicleStatus.INACTIVE)
                .toList();
        double avgWeightUtil = activeFleet.isEmpty() ? 0.0 : activeFleet.stream()
                .mapToDouble(this::computeWeightUtilizationPct)
                .average().orElse(0.0);
        double avgVolUtil = activeFleet.isEmpty() ? 0.0 : activeFleet.stream()
                .mapToDouble(v -> v.getMaxVolumeM3() > 0 ? (v.getCurrentVolumeM3() / v.getMaxVolumeM3()) * 100.0 : 0.0)
                .average().orElse(0.0);
        double avgUtil = activeFleet.isEmpty() ? 0.0 : (avgWeightUtil + avgVolUtil) / 2.0;

        LocalDate seriesStart = window.startDate() != null ? window.startDate() : LocalDate.now().minusDays(6);
        LocalDate seriesEnd = window.endDate() != null ? window.endDate() : LocalDate.now();
        List<Map<String, Object>> shipmentActivity = (shipmentList.isEmpty() && deliveryList.isEmpty())
                ? Collections.emptyList()
                : buildShipmentActivitySeries(shipmentList, deliveryList, seriesStart, seriesEnd);

        List<Map<String, Object>> monthlyDeliveries = buildMonthlyDeliveries(allDeliveries, YearMonth.now().minusMonths(5), YearMonth.now());
        boolean hasAnyMonthly = monthlyDeliveries.stream().anyMatch(m -> ((Number) m.get("count")).longValue() > 0);
        if (!hasAnyMonthly) {
            monthlyDeliveries = Collections.emptyList();
        }

        Map<String, List<Delivery>> allDeliveriesByDriver = allDeliveries.stream()
                .filter(d -> d.getDriverId() != null)
                .collect(Collectors.groupingBy(Delivery::getDriverId));

        List<Map<String, Object>> driverPerf = driverList.stream()
                .map(d -> toOverviewDriverRow(d, allDeliveriesByDriver.getOrDefault(d.getId(), Collections.emptyList())))
                .sorted(Comparator.comparingInt((Map<String, Object> m) -> ((Number) m.get("deliveries")).intValue()).reversed())
                .limit(10)
                .toList();

        List<Map<String, Object>> routePerf = routeList.stream()
                .sorted(Comparator.comparing(Route::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(12)
                .map(r -> toRouteChartRow(r, driverById, vehicleById))
                .toList();

        double routeOnTimePct = routePerf.isEmpty() ? 0.0 : round1(routePerf.stream()
                .mapToDouble(r -> ((Number) r.get("onTime")).doubleValue())
                .average().orElse(0.0));

        LocalDate today = LocalDate.now();
        long shipmentsToday = allShipments.stream()
                .filter(s -> s.getCreatedAt() != null && s.getCreatedAt().toLocalDate().equals(today))
                .count();
        long inTransitNow = allShipments.stream()
                .filter(s -> s.getStatus() == ShipmentStatus.IN_TRANSIT || s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY)
                .count();
        long deliveriesToday = allDeliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.DELIVERED)
                .filter(d -> {
                    LocalDate dt = resolveDeliveryEffectiveDate(d);
                    return dt != null && dt.equals(today);
                }).count();
        Set<String> delayedOrFailedShipmentIds = new HashSet<>();
        allShipments.stream()
                .filter(s -> s.getStatus() == ShipmentStatus.DELAYED)
                .map(Shipment::getId)
                .forEach(delayedOrFailedShipmentIds::add);
        allDeliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED)
                .map(d -> d.getShipmentId() != null ? d.getShipmentId() : d.getId())
                .forEach(delayedOrFailedShipmentIds::add);
        long delayedDeliveriesCount = delayedOrFailedShipmentIds.size();

        Set<String> driversOnOpenRoutes = routeList.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                .map(Route::getDriverId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        long verifiedAvailableDrivers = driverList.stream()
                .filter(d -> d.getStatus() == DriverStatus.AVAILABLE)
                .filter(d -> d.getVerificationStatus() == DriverVerificationStatus.VERIFIED)
                .filter(d -> d.getLicenseExpiry() == null || d.getLicenseExpiry().isAfter(today))
                .filter(d -> !driversOnOpenRoutes.contains(d.getId()))
                .count();

        List<Map<String, Object>> recentActivity = buildRecentActivity(allShipments, allDeliveries, routeList);
        List<Map<String, Object>> pendingActions = buildPendingActions(allShipments, vehicleList, routeList, allDeliveries);

        return DashboardOverviewResponse.builder()
                .totalShipments(shipmentList.size())
                .activeShipments(shipmentList.stream().filter(this::isActiveShipment).count())
                .deliveredShipments(shipmentList.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count())
                .delayedShipments(shipmentList.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count())
                .allTimeTotalShipments(allShipments.size())
                .allTimeActiveShipments(allShipments.stream().filter(this::isActiveShipment).count())
                .allTimeDeliveredShipments(allShipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count())
                .allTimeDelayedShipments(allShipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count())
                .totalVehicles(vehicleList.size())
                .availableVehicles(trueAvailableVehicles)
                .vehiclesUnderMaintenance(vehicleList.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).count())
                .totalDrivers(driverList.size())
                .availableDrivers(verifiedAvailableDrivers)
                .activeRoutes(routeList.stream().filter(r -> r.getStatus() == RouteStatus.ACTIVE).count())
                .completedRoutes(routeList.stream().filter(r -> r.getStatus() == RouteStatus.COMPLETED).count())
                .plannedRoutes(routeList.stream().filter(r -> r.getStatus() == RouteStatus.PLANNED).count())
                .avgVehicleUtilization(round1(avgUtil))
                .avgWeightUtilizationPct(round1(avgWeightUtil))
                .avgVolumeUtilizationPct(round1(avgVolUtil))
                .resolvedRangeLabel(window.label())
                .shipmentsToday(shipmentsToday)
                .shipmentsInTransit(inTransitNow)
                .deliveriesCompletedToday(deliveriesToday)
                .delayedDeliveries(delayedDeliveriesCount)
                .periodShipments(shipmentList.size())
                .periodDeliveries(deliveryList.stream().filter(d -> d.getStatus() == DeliveryStatus.DELIVERED).count())
                .routeOnTimeRatePct(routeOnTimePct)
                .recentShipments(shipmentList.stream().sorted(Comparator.comparing(Shipment::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))).limit(5).toList())
                .recentDeliveries(deliveryList.stream().sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))).limit(5).toList())
                .delayedAlerts(shipmentList.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).toList())
                .vehiclesNeedingMaintenance(vehicleList.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).toList())
                .shipmentActivityData(shipmentActivity)
                .monthlyDeliveriesData(monthlyDeliveries)
                .shipmentStatusDistribution(statusDistribution)
                .vehicleUtilizationData(vehicleUtilData)
                .driverPerformanceData(driverPerf)
                .routePerformanceData(routePerf)
                .recentActivity(recentActivity)
                .pendingActions(pendingActions)
                .pendingApprovalsCount(includeAdminApprovals ? pendingUsers.size() : 0)
                .pendingDriverRegistrations(includeAdminApprovals ? pendingUsers.stream().filter(u -> u.getRole() == Role.DRIVER).count() : 0)
                .pendingDispatcherRegistrations(includeAdminApprovals ? pendingUsers.stream().filter(u -> u.getRole() == Role.DISPATCHER).count() : 0)
                .pendingUsers(includeAdminApprovals ? pendingUsers.stream().limit(10).map(this::toSummaryDto).toList() : Collections.emptyList())
                .build();
    }

    public ChartAnalyticsResponse getChartAnalytics(
            String chartId,
            String range,
            LocalDate from,
            LocalDate to,
            String status,
            String category,
            String driverId,
            String routeId,
            String search
    ) {
        if (chartId == null || chartId.isBlank()) {
            throw new BusinessRuleException("Chart identifier is required.");
        }

        String normalizedChartId = chartId.trim().toLowerCase(Locale.ENGLISH);
        String normalizedSearch = normalizeSearch(search);
        String normalizedStatus = normalizeUpper(status);
        String normalizedCategory = normalizeUpper(category);

        return switch (normalizedChartId) {
            case "shipment-activity" -> buildShipmentActivityAnalytics(
                    normalizedChartId, range, from, to, normalizedStatus, driverId, routeId, normalizedSearch);
            case "shipment-status" -> buildShipmentStatusAnalytics(
                    normalizedChartId, range, from, to, normalizedStatus, normalizedCategory, driverId, normalizedSearch);
            case "monthly-deliveries" -> buildMonthlyDeliveriesAnalytics(
                    normalizedChartId, range, from, to, normalizedStatus, driverId, normalizedSearch);
            case "vehicle-utilization" -> buildVehicleUtilizationAnalytics(
                    normalizedChartId, normalizedStatus, normalizedCategory, driverId, routeId, normalizedSearch);
            case "driver-performance" -> buildDriverPerformanceAnalytics(
                    normalizedChartId, range, from, to, normalizedStatus, normalizedSearch);
            case "route-performance" -> buildRoutePerformanceAnalytics(
                    normalizedChartId, range, from, to, normalizedStatus, driverId, normalizedSearch);
            default -> throw new BusinessRuleException("Unsupported analytics chart identifier: " + chartId);
        };
    }

    private ChartAnalyticsResponse buildShipmentActivityAnalytics(
            String chartId,
            String range,
            LocalDate from,
            LocalDate to,
            String statusFilter,
            String driverId,
            String routeId,
            String search
    ) {
        DateWindow window = resolveAnalyticsWindow(range, from, to, RANGE_WEEK);
        List<Shipment> allShipments = shipments.findAll();
        List<Delivery> allDeliveries = loadDeliveriesLean();

        List<Shipment> matchingBaseShipments = allShipments.stream()
                .filter(s -> isBlankOrAll(statusFilter) || (s.getStatus() != null && statusFilter.equals(s.getStatus().name())))
                .filter(s -> isBlankOrAll(driverId) || driverId.equals(s.getDriverId()))
                .filter(s -> isBlankOrAll(routeId) || routeId.equals(s.getRouteId()))
                .filter(s -> matchesShipmentSearch(s, search))
                .toList();

        List<Shipment> windowShipments = filterShipmentsByWindow(matchingBaseShipments, window);
        List<Delivery> windowDeliveries = filterDeliveriesByWindow(allDeliveries, window).stream()
                .filter(d -> isBlankOrAll(driverId) || driverId.equals(d.getDriverId()))
                .filter(d -> isBlankOrAll(routeId) || routeId.equals(d.getRouteId()))
                .toList();

        LocalDate seriesStart = window.startDate() != null ? window.startDate() : LocalDate.now().minusDays(29);
        LocalDate seriesEnd = window.endDate() != null ? window.endDate() : LocalDate.now();
        List<Map<String, Object>> series = buildShipmentActivitySeries(windowShipments, windowDeliveries, seriesStart, seriesEnd);

        Double periodChangePct = null;
        if (window.startDate() != null && window.endDate() != null) {
            long spanDays = ChronoUnit.DAYS.between(window.startDate(), window.endDate()) + 1;
            DateWindow prevWindow = new DateWindow(
                    window.startDate().minusDays(spanDays),
                    window.startDate().minusDays(1),
                    "Previous Period",
                    "previous"
            );
            long previousCount = filterShipmentsByWindow(matchingBaseShipments, prevWindow).size();
            if (previousCount > 0) {
                periodChangePct = round1(((double) (windowShipments.size() - previousCount) / previousCount) * 100.0);
            }
        }

        long activeCount = windowShipments.stream().filter(this::isActiveShipment).count();
        long completedCount = windowShipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count();
        long delayedCount = windowShipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count();
        long failedCount = windowShipments.stream()
                .filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY || s.getStatus() == ShipmentStatus.RETURNED)
                .count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalShipments", windowShipments.size());
        summary.put("activeShipments", activeCount);
        summary.put("completedShipments", completedCount);
        summary.put("delayedShipments", delayedCount);
        summary.put("failedShipments", failedCount);
        summary.put("periodChangePct", periodChangePct);
        summary.put("avgDailyShipments", series.isEmpty() ? 0.0 : round1((double) windowShipments.size() / series.size()));

        List<Map<String, Object>> records = windowShipments.stream()
                .sorted(Comparator.comparing(Shipment::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toShipmentRecord)
                .toList();

        return ChartAnalyticsResponse.builder()
                .chartId(chartId)
                .range(window.normalizedRange())
                .fromDate(formatDate(window.startDate()))
                .toDate(formatDate(window.endDate()))
                .resolvedRangeLabel(window.label())
                .dateFilterSupported(true)
                .summary(summary)
                .seriesData(series)
                .records(records)
                .availableStatuses(Arrays.stream(ShipmentStatus.values()).map(Enum::name).toList())
                .availableCategories(List.of("LOW", "STANDARD", "HIGH", "URGENT"))
                .build();
    }

    private ChartAnalyticsResponse buildShipmentStatusAnalytics(
            String chartId,
            String range,
            LocalDate from,
            LocalDate to,
            String statusFilter,
            String priorityFilter,
            String driverId,
            String search
    ) {
        DateWindow window = resolveAnalyticsWindow(range, from, to, RANGE_MONTH);
        List<Shipment> windowShipments = filterShipmentsByWindow(shipments.findAll(), window);

        List<Shipment> filtered = windowShipments.stream()
                .filter(s -> isBlankOrAll(statusFilter) || (s.getStatus() != null && statusFilter.equals(s.getStatus().name())))
                .filter(s -> isBlankOrAll(priorityFilter) || (s.getPriority() != null && priorityFilter.equals(s.getPriority().name())))
                .filter(s -> isBlankOrAll(driverId) || driverId.equals(s.getDriverId()))
                .filter(s -> matchesShipmentSearch(s, search))
                .toList();

        long total = filtered.size();
        Map<ShipmentStatus, Long> grouped = filtered.stream()
                .filter(s -> s.getStatus() != null)
                .collect(Collectors.groupingBy(Shipment::getStatus, LinkedHashMap::new, Collectors.counting()));

        List<Map<String, Object>> series = grouped.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<ShipmentStatus, Long>comparingByValue().reversed())
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("statusKey", e.getKey().name());
                    m.put("status", e.getKey().name().replace("_", " "));
                    m.put("count", e.getValue());
                    m.put("percentage", total > 0 ? round1((e.getValue() * 100.0) / total) : 0.0);
                    return m;
                }).toList();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalShipments", total);
        summary.put("pendingShipments", grouped.getOrDefault(ShipmentStatus.PENDING, 0L) + grouped.getOrDefault(ShipmentStatus.SCHEDULED, 0L));
        summary.put("inTransitShipments", grouped.getOrDefault(ShipmentStatus.IN_TRANSIT, 0L)
                + grouped.getOrDefault(ShipmentStatus.OUT_FOR_DELIVERY, 0L)
                + grouped.getOrDefault(ShipmentStatus.ASSIGNED, 0L));
        summary.put("deliveredShipments", grouped.getOrDefault(ShipmentStatus.DELIVERED, 0L));
        summary.put("delayedShipments", grouped.getOrDefault(ShipmentStatus.DELAYED, 0L));
        summary.put("failedShipments", grouped.getOrDefault(ShipmentStatus.FAILED_DELIVERY, 0L)
                + grouped.getOrDefault(ShipmentStatus.RETURNED, 0L));

        List<Map<String, Object>> records = filtered.stream()
                .sorted(Comparator.comparing(Shipment::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toShipmentRecord)
                .toList();

        return ChartAnalyticsResponse.builder()
                .chartId(chartId)
                .range(window.normalizedRange())
                .fromDate(formatDate(window.startDate()))
                .toDate(formatDate(window.endDate()))
                .resolvedRangeLabel(window.label())
                .dateFilterSupported(true)
                .summary(summary)
                .seriesData(series)
                .records(records)
                .availableStatuses(Arrays.stream(ShipmentStatus.values()).map(Enum::name).toList())
                .availableCategories(List.of("LOW", "STANDARD", "HIGH", "URGENT"))
                .build();
    }

    private ChartAnalyticsResponse buildMonthlyDeliveriesAnalytics(
            String chartId,
            String range,
            LocalDate from,
            LocalDate to,
            String statusFilter,
            String driverId,
            String search
    ) {
        String effectiveRange = (range == null || range.isBlank()) ? RANGE_HALF_YEAR : range;
        DateWindow window = resolveAnalyticsWindow(effectiveRange, from, to, RANGE_HALF_YEAR);

        Map<String, Driver> driverById = mapDriversById(loadDriversLean());
        List<Delivery> allDeliveries = loadDeliveriesLean();

        List<Delivery> filtered = filterDeliveriesByWindow(allDeliveries, window).stream()
                .filter(d -> isBlankOrAll(statusFilter) || (d.getStatus() != null && statusFilter.equals(d.getStatus().name())))
                .filter(d -> isBlankOrAll(driverId) || driverId.equals(d.getDriverId()))
                .filter(d -> matchesDeliverySearch(d, driverById, search))
                .toList();

        YearMonth endYm = window.endDate() != null ? YearMonth.from(window.endDate()) : YearMonth.now();
        YearMonth startYm = window.startDate() != null
                ? YearMonth.from(window.startDate())
                : endYm.minusMonths(5);

        if (startYm.isAfter(endYm)) {
            startYm = endYm;
        }
        if (ChronoUnit.MONTHS.between(startYm, endYm) > 24) {
            startYm = endYm.minusMonths(24);
        }

        Map<YearMonth, long[]> monthlyBuckets = new LinkedHashMap<>();
        YearMonth cursor = startYm;
        while (!cursor.isAfter(endYm)) {
            monthlyBuckets.put(cursor, new long[]{0L, 0L, 0L}); // [completed, failed, total]
            cursor = cursor.plusMonths(1);
        }

        for (Delivery d : filtered) {
            LocalDate effectiveDate = resolveDeliveryEffectiveDate(d);
            if (effectiveDate == null) continue;
            YearMonth ym = YearMonth.from(effectiveDate);
            long[] bucket = monthlyBuckets.get(ym);
            if (bucket == null) continue;
            bucket[2]++;
            if (d.getStatus() == DeliveryStatus.DELIVERED) {
                bucket[0]++;
            } else if (d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED) {
                bucket[1]++;
            }
        }

        List<Map<String, Object>> series = monthlyBuckets.entrySet().stream().map(e -> {
            YearMonth ym = e.getKey();
            long[] counts = e.getValue();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("monthKey", ym.toString());
            row.put("month", ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + String.valueOf(ym.getYear()).substring(2));
            row.put("fullMonth", ym.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.getYear());
            row.put("count", counts[0]);
            row.put("failed", counts[1]);
            row.put("total", counts[2]);
            return row;
        }).toList();

        long totalCompleted = filtered.stream().filter(d -> d.getStatus() == DeliveryStatus.DELIVERED).count();
        long totalFailed = filtered.stream().filter(d -> d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED).count();

        YearMonth currentYm = YearMonth.now();
        YearMonth previousYm = currentYm.minusMonths(1);
        long currentMonthDeliveries = allDeliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.DELIVERED)
                .filter(d -> isBlankOrAll(driverId) || driverId.equals(d.getDriverId()))
                .filter(d -> {
                    LocalDate dt = resolveDeliveryEffectiveDate(d);
                    return dt != null && YearMonth.from(dt).equals(currentYm);
                }).count();
        long previousMonthDeliveries = allDeliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.DELIVERED)
                .filter(d -> isBlankOrAll(driverId) || driverId.equals(d.getDriverId()))
                .filter(d -> {
                    LocalDate dt = resolveDeliveryEffectiveDate(d);
                    return dt != null && YearMonth.from(dt).equals(previousYm);
                }).count();

        Double monthlyChangePct = previousMonthDeliveries > 0
                ? round1(((double) (currentMonthDeliveries - previousMonthDeliveries) / previousMonthDeliveries) * 100.0)
                : null;

        Optional<Map<String, Object>> bestMonth = series.stream()
                .filter(r -> ((Number) r.get("count")).longValue() > 0)
                .max(Comparator.comparingLong(r -> ((Number) r.get("count")).longValue()));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalCompletedDeliveries", totalCompleted);
        summary.put("totalFailedDeliveries", totalFailed);
        summary.put("currentMonthDeliveries", currentMonthDeliveries);
        summary.put("previousMonthDeliveries", previousMonthDeliveries);
        summary.put("monthlyChangePct", monthlyChangePct);
        summary.put("bestPerformingMonth", bestMonth.map(m -> (String) m.get("fullMonth")).orElse("No Completed Deliveries"));
        summary.put("bestPerformingMonthCount", bestMonth.map(m -> ((Number) m.get("count")).longValue()).orElse(0L));

        List<Map<String, Object>> records = filtered.stream()
                .sorted(Comparator.comparing(this::resolveDeliveryEffectiveDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(d -> toDeliveryRecord(d, driverById))
                .toList();

        return ChartAnalyticsResponse.builder()
                .chartId(chartId)
                .range(window.normalizedRange())
                .fromDate(formatDate(window.startDate()))
                .toDate(formatDate(window.endDate()))
                .resolvedRangeLabel(window.label())
                .dateFilterSupported(true)
                .summary(summary)
                .seriesData(series)
                .records(records)
                .availableStatuses(Arrays.stream(DeliveryStatus.values()).map(Enum::name).toList())
                .availableCategories(List.of())
                .build();
    }

    private ChartAnalyticsResponse buildVehicleUtilizationAnalytics(
            String chartId,
            String statusFilter,
            String vehicleTypeFilter,
            String driverId,
            String routeId,
            String search
    ) {
        List<Vehicle> allVehicles = vehicles.findAll();
        Map<String, Driver> driverById = mapDriversById(loadDriversLean());
        List<Route> allRoutes = loadRoutesWithStopsLean();
        Map<String, Route> routeByVehicle = mapPrimaryRouteByVehicle(allRoutes);

        List<Vehicle> filtered = allVehicles.stream()
                .filter(v -> isBlankOrAll(statusFilter) || (v.getStatus() != null && statusFilter.equals(v.getStatus().name())))
                .filter(v -> isBlankOrAll(vehicleTypeFilter) || (v.getType() != null && vehicleTypeFilter.equals(v.getType().name())))
                .filter(v -> isBlankOrAll(driverId) || driverId.equals(v.getDriverId()))
                .filter(v -> {
                    if (isBlankOrAll(routeId)) return true;
                    Route r = routeByVehicle.get(v.getId());
                    return r != null && routeId.equals(r.getId());
                })
                .filter(v -> matchesVehicleSearch(v, driverById, routeByVehicle, search))
                .sorted(Comparator.comparingDouble(this::computeWeightUtilizationPct).reversed())
                .toList();

        List<Map<String, Object>> series = filtered.stream()
                .map(v -> toVehicleChartRow(v, driverById, routeByVehicle))
                .toList();

        double avgUtil = filtered.isEmpty() ? 0.0 : round1(filtered.stream()
                .mapToDouble(this::computeWeightUtilizationPct)
                .average().orElse(0.0));
        double maxUtil = filtered.isEmpty() ? 0.0 : round1(filtered.stream()
                .mapToDouble(this::computeWeightUtilizationPct)
                .max().orElse(0.0));
        double minUtil = filtered.isEmpty() ? 0.0 : round1(filtered.stream()
                .mapToDouble(this::computeWeightUtilizationPct)
                .min().orElse(0.0));
        long underutilizedCount = filtered.stream().filter(v -> computeWeightUtilizationPct(v) < 30.0).count();
        long nearCapacityCount = filtered.stream().filter(v -> computeWeightUtilizationPct(v) >= 85.0 && computeWeightUtilizationPct(v) <= 100.0).count();
        long overloadedCount = filtered.stream().filter(v -> computeWeightUtilizationPct(v) > 100.0).count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalVehicles", filtered.size());
        summary.put("avgUtilizationPct", avgUtil);
        summary.put("highestUtilizationPct", maxUtil);
        summary.put("lowestUtilizationPct", minUtil);
        summary.put("underutilizedVehicles", underutilizedCount);
        summary.put("nearCapacityVehicles", nearCapacityCount);
        summary.put("overloadedVehicles", overloadedCount);

        return ChartAnalyticsResponse.builder()
                .chartId(chartId)
                .range(RANGE_ALL)
                .resolvedRangeLabel("Current Fleet Load Snapshot")
                .dateFilterSupported(false)
                .summary(summary)
                .seriesData(series)
                .records(series)
                .availableStatuses(Arrays.stream(VehicleStatus.values()).map(Enum::name).toList())
                .availableCategories(Arrays.stream(VehicleType.values()).map(Enum::name).toList())
                .build();
    }

    private ChartAnalyticsResponse buildDriverPerformanceAnalytics(
            String chartId,
            String range,
            LocalDate from,
            LocalDate to,
            String statusFilter,
            String search
    ) {
        String effectiveRange = (range == null || range.isBlank()) ? RANGE_ALL : range;
        DateWindow window = resolveAnalyticsWindow(effectiveRange, from, to, RANGE_ALL);
        boolean periodScoped = window.startDate() != null || window.endDate() != null;

        List<Driver> filteredDrivers = loadDriversLean().stream()
                .filter(d -> isBlankOrAll(statusFilter) || (d.getStatus() != null && statusFilter.equals(d.getStatus().name())))
                .filter(d -> matchesDriverSearch(d, search))
                .toList();

        List<Delivery> windowDeliveries = periodScoped
                ? filterDeliveriesByWindow(loadDeliveriesLean(), window)
                : Collections.emptyList();
        Map<String, List<Delivery>> deliveriesByDriver = windowDeliveries.stream()
                .filter(d -> d.getDriverId() != null)
                .collect(Collectors.groupingBy(Delivery::getDriverId));

        List<Map<String, Object>> rows = filteredDrivers.stream()
                .map(d -> toDriverChartRow(d, periodScoped ? deliveriesByDriver.getOrDefault(d.getId(), Collections.emptyList()) : null))
                .sorted(Comparator.comparingInt((Map<String, Object> m) -> ((Number) m.get("deliveries")).intValue()).reversed())
                .toList();

        long totalCompleted = rows.stream().mapToLong(r -> ((Number) r.get("successful")).longValue()).sum();
        long totalLogged = rows.stream().mapToLong(r -> ((Number) r.get("deliveries")).longValue()).sum();
        long totalFailed = rows.stream().mapToLong(r -> ((Number) r.get("failed")).longValue()).sum();
        double avgRating = round1(rows.stream()
                .map(r -> r.get("rating"))
                .filter(Number.class::isInstance)
                .mapToDouble(n -> ((Number) n).doubleValue())
                .filter(v -> v > 0)
                .average()
                .orElse(0.0));
        double avgSuccessRate = totalLogged > 0 ? round1((totalCompleted * 100.0) / totalLogged) : 0.0;

        Optional<Map<String, Object>> topDriver = rows.stream()
                .filter(r -> ((Number) r.get("deliveries")).intValue() > 0)
                .max(Comparator
                        .comparingDouble((Map<String, Object> r) -> ((Number) r.get("successRate")).doubleValue())
                        .thenComparingInt(r -> ((Number) r.get("successful")).intValue()));

        long attentionCount = rows.stream()
                .filter(r -> ((Number) r.get("failed")).intValue() > 0
                        || (((Number) r.get("deliveries")).intValue() > 0 && ((Number) r.get("successRate")).doubleValue() < 80.0)
                        || (r.get("rating") instanceof Number ratingNum && ratingNum.doubleValue() > 0 && ratingNum.doubleValue() < 3.5))
                .count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalDrivers", rows.size());
        summary.put("completedDeliveries", totalCompleted);
        summary.put("failedDeliveries", totalFailed);
        summary.put("avgDeliveryPerformancePct", avgSuccessRate);
        summary.put("avgPerformanceRating", avgRating);
        summary.put("highestPerformingDriver", topDriver.map(r -> (String) r.get("fullName")).orElse("N/A"));
        summary.put("driversRequiringAttention", attentionCount);

        return ChartAnalyticsResponse.builder()
                .chartId(chartId)
                .range(window.normalizedRange())
                .fromDate(formatDate(window.startDate()))
                .toDate(formatDate(window.endDate()))
                .resolvedRangeLabel(window.label())
                .dateFilterSupported(true)
                .summary(summary)
                .seriesData(rows)
                .records(rows)
                .availableStatuses(Arrays.stream(DriverStatus.values()).map(Enum::name).toList())
                .availableCategories(List.of())
                .build();
    }

    private ChartAnalyticsResponse buildRoutePerformanceAnalytics(
            String chartId,
            String range,
            LocalDate from,
            LocalDate to,
            String statusFilter,
            String driverId,
            String search
    ) {
        String effectiveRange = (range == null || range.isBlank()) ? RANGE_ALL : range;
        DateWindow window = resolveAnalyticsWindow(effectiveRange, from, to, RANGE_ALL);

        Map<String, Driver> driverById = mapDriversById(loadDriversLean());
        Map<String, Vehicle> vehicleById = mapVehiclesById(vehicles.findAll());

        List<Route> filtered = filterRoutesByWindow(loadRoutesWithStopsLean(), window).stream()
                .filter(r -> isBlankOrAll(statusFilter) || (r.getStatus() != null && statusFilter.equals(r.getStatus().name())))
                .filter(r -> isBlankOrAll(driverId) || driverId.equals(r.getDriverId()))
                .filter(r -> matchesRouteSearch(r, driverById, vehicleById, search))
                .sorted(Comparator.comparing(Route::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        List<Map<String, Object>> rows = filtered.stream()
                .map(r -> toRouteChartRow(r, driverById, vehicleById))
                .toList();

        long onTimeRoutes = rows.stream().filter(r -> Boolean.TRUE.equals(r.get("onTimeFlag"))).count();
        long delayedRoutes = rows.size() - onTimeRoutes;
        double avgOnTimePct = rows.isEmpty() ? 0.0 : round1(rows.stream()
                .mapToDouble(r -> ((Number) r.get("onTime")).doubleValue())
                .average().orElse(0.0));
        long attentionRoutes = rows.stream()
                .filter(r -> !Boolean.TRUE.equals(r.get("onTimeFlag")) && !"CANCELLED".equals(r.get("status")))
                .count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalRoutes", rows.size());
        summary.put("onTimeRoutes", onTimeRoutes);
        summary.put("delayedRoutes", delayedRoutes);
        summary.put("onTimePercentage", avgOnTimePct);
        summary.put("routesRequiringAttention", attentionRoutes);

        return ChartAnalyticsResponse.builder()
                .chartId(chartId)
                .range(window.normalizedRange())
                .fromDate(formatDate(window.startDate()))
                .toDate(formatDate(window.endDate()))
                .resolvedRangeLabel(window.label())
                .dateFilterSupported(true)
                .summary(summary)
                .seriesData(rows)
                .records(rows)
                .availableStatuses(Arrays.stream(RouteStatus.values()).map(Enum::name).toList())
                .availableCategories(List.of())
                .build();
    }

    private List<Map<String, Object>> buildShipmentActivitySeries(
            List<Shipment> shipmentList,
            List<Delivery> deliveryList,
            LocalDate startDate,
            LocalDate endDate
    ) {
        LocalDate safeEnd = endDate != null ? endDate : LocalDate.now();
        LocalDate safeStart = startDate != null ? startDate : safeEnd.minusDays(6);
        if (safeStart.isAfter(safeEnd)) {
            safeStart = safeEnd;
        }
        if (ChronoUnit.DAYS.between(safeStart, safeEnd) > 90) {
            safeStart = safeEnd.minusDays(90);
        }

        Map<LocalDate, long[]> dayCounts = new LinkedHashMap<>();
        LocalDate cursor = safeStart;
        while (!cursor.isAfter(safeEnd)) {
            dayCounts.put(cursor, new long[]{0L, 0L, 0L}); // [createdShipments, deliveredShipments, delayedOrFailed]
            cursor = cursor.plusDays(1);
        }

        for (Shipment s : shipmentList) {
            LocalDate dt = s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate() : LocalDate.now();
            long[] counts = dayCounts.get(dt);
            if (counts != null) {
                counts[0]++;
                if (s.getStatus() == ShipmentStatus.DELIVERED) {
                    counts[1]++;
                }
                if (s.getStatus() == ShipmentStatus.DELAYED
                        || s.getStatus() == ShipmentStatus.FAILED_DELIVERY
                        || s.getStatus() == ShipmentStatus.RETURNED) {
                    counts[2]++;
                }
            }
        }

        Map<LocalDate, Long> deliveredByDay = new HashMap<>();
        for (Delivery d : deliveryList) {
            if (d.getStatus() == DeliveryStatus.DELIVERED) {
                LocalDate dt = resolveDeliveryEffectiveDate(d);
                if (dt != null) {
                    deliveredByDay.merge(dt, 1L, Long::sum);
                }
            }
        }

        return dayCounts.entrySet().stream().map(e -> {
            LocalDate date = e.getKey();
            long[] counts = e.getValue();
            long deliveredCount = Math.max(counts[1], deliveredByDay.getOrDefault(date, 0L));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("date", date.toString());
            m.put("day", date.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + date.getDayOfMonth());
            m.put("shipments", counts[0]);
            m.put("delivered", deliveredCount);
            m.put("exceptions", counts[2]);
            return m;
        }).toList();
    }

    private List<Map<String, Object>> buildMonthlyDeliveries(List<Delivery> allDeliveries, YearMonth startYm, YearMonth endYm) {
        Map<YearMonth, Long> byMonth = new LinkedHashMap<>();
        YearMonth cursor = startYm;
        while (!cursor.isAfter(endYm)) {
            byMonth.put(cursor, 0L);
            cursor = cursor.plusMonths(1);
        }
        for (Delivery d : allDeliveries) {
            if (d.getStatus() == DeliveryStatus.DELIVERED) {
                LocalDate dt = resolveDeliveryEffectiveDate(d);
                if (dt != null) {
                    YearMonth ym = YearMonth.from(dt);
                    if (byMonth.containsKey(ym)) {
                        byMonth.put(ym, byMonth.get(ym) + 1);
                    }
                }
            }
        }
        return byMonth.entrySet().stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("monthKey", e.getKey().toString());
            m.put("month", e.getKey().getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            m.put("count", e.getValue());
            return m;
        }).toList();
    }

    private Map<String, Object> toVehicleChartRow(
            Vehicle v,
            Map<String, Driver> driverById,
            Map<String, Route> routeByVehicle
    ) {
        double weightPct = round1(computeWeightUtilizationPct(v));
        double volumePct = v.getMaxVolumeM3() > 0 ? round1((v.getCurrentVolumeM3() / v.getMaxVolumeM3()) * 100.0) : 0.0;
        Route assignedRoute = routeByVehicle.get(v.getId());
        Driver driver = v.getDriverId() != null ? driverById.get(v.getDriverId()) : null;
        if (driver == null && assignedRoute != null && assignedRoute.getDriverId() != null) {
            driver = driverById.get(assignedRoute.getDriverId());
        }

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("vehicleId", v.getId());
        map.put("registrationNumber", v.getRegistrationNumber());
        map.put("regNumber", v.getRegistrationNumber());
        map.put("model", ((v.getManufacturer() != null ? v.getManufacturer() + " " : "") + (v.getModel() != null ? v.getModel() : "")).trim());
        map.put("type", v.getType() != null ? v.getType().name() : "");
        map.put("maxWeightKg", round1(v.getMaxWeightKg()));
        map.put("currentWeightKg", round1(v.getCurrentWeightKg()));
        map.put("availableWeightKg", round1(Math.max(0.0, v.getMaxWeightKg() - v.getCurrentWeightKg())));
        map.put("maxVolumeM3", round1(v.getMaxVolumeM3()));
        map.put("currentVolumeM3", round1(v.getCurrentVolumeM3()));
        map.put("availableVolumeM3", round1(Math.max(0.0, v.getMaxVolumeM3() - v.getCurrentVolumeM3())));
        map.put("utilizationPct", weightPct);
        map.put("utilization", weightPct);
        map.put("volumeUtilizationPct", volumePct);
        map.put("status", v.getStatus() != null ? v.getStatus().name() : "");
        map.put("driverId", driver != null ? driver.getId() : v.getDriverId());
        map.put("driverName", driver != null ? driver.getName() : "Unassigned");
        map.put("assignedRouteId", assignedRoute != null ? assignedRoute.getId() : null);
        map.put("assignedRouteName", assignedRoute != null ? assignedRoute.getName() : "Unassigned");
        map.put("capacityBand", resolveCapacityBand(weightPct));
        return map;
    }

    private Map<String, Object> toDriverChartRow(Driver d, List<Delivery> periodDeliveries) {
        int totalDeliveries;
        int successful;
        int failed;
        if (periodDeliveries != null) {
            totalDeliveries = periodDeliveries.size();
            successful = (int) periodDeliveries.stream().filter(del -> del.getStatus() == DeliveryStatus.DELIVERED).count();
            failed = (int) periodDeliveries.stream().filter(del -> del.getStatus() == DeliveryStatus.FAILED || del.getStatus() == DeliveryStatus.RETURNED).count();
        } else {
            totalDeliveries = d.getTotalDeliveries();
            successful = d.getSuccessfulDeliveries();
            failed = Math.max(0, totalDeliveries - successful);
        }
        double successRate = totalDeliveries > 0 ? round1((successful * 100.0) / totalDeliveries) : 0.0;

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("driverId", d.getId());
        map.put("name", d.getName() != null ? d.getName().split(" ")[0] : d.getId());
        map.put("fullName", d.getName() != null ? d.getName() : d.getId());
        map.put("deliveries", totalDeliveries);
        map.put("successful", successful);
        map.put("failed", failed);
        map.put("onTimeDeliveries", successful);
        map.put("successRate", successRate);
        map.put("rating", d.getPerformanceRating() > 0 ? round1(d.getPerformanceRating()) : null);
        map.put("status", d.getStatus() != null ? d.getStatus().name() : "");
        map.put("city", d.getCity());
        return map;
    }

    private Map<String, Object> toOverviewDriverRow(Driver d, List<Delivery> driverDeliveries) {
        if (d.getTotalDeliveries() == 0 && driverDeliveries != null && !driverDeliveries.isEmpty()) {
            Map<String, Object> row = toDriverChartRow(d, driverDeliveries);
            OptionalDouble avgCustomerRating = driverDeliveries.stream()
                    .filter(del -> del.getCustomerRating() != null && del.getCustomerRating() > 0)
                    .mapToInt(Delivery::getCustomerRating)
                    .average();
            if (avgCustomerRating.isPresent()) {
                row.put("rating", round1(avgCustomerRating.getAsDouble()));
            }
            return row;
        }
        return toDriverChartRow(d, null);
    }

    private List<Map<String, Object>> buildRecentActivity(
            List<Shipment> allShipments,
            List<Delivery> allDeliveries,
            List<Route> routeList
    ) {
        if (auditLogRepository != null) {
            List<AuditLog> logs = auditLogRepository.findAllByOrderByCreatedAtDesc();
            if (!logs.isEmpty()) {
                return logs.stream().limit(10).map(log -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", log.getId());
                    item.put("eventType", log.getAction());
                    item.put("description", log.getDetails());
                    item.put("relatedId", log.getEntityId());
                    item.put("entityType", log.getEntityType());
                    item.put("actor", log.getUserName() != null && !log.getUserName().isBlank() ? log.getUserName() : "System");
                    item.put("timestamp", log.getCreatedAt() != null ? log.getCreatedAt().toString() : null);
                    item.put("status", resolveAuditStatusLabel(log.getAction()));
                    item.put("targetUrl", resolveEntityUrl(log.getEntityType(), log.getEntityId()));
                    return item;
                }).toList();
            }
        }

        record ActivityEvent(LocalDateTime ts, Map<String, Object> payload) {}
        List<ActivityEvent> derived = new ArrayList<>();
        allShipments.stream()
                .sorted(Comparator.comparing(Shipment::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .forEach(s -> {
                    LocalDateTime ts = s.getUpdatedAt() != null ? s.getUpdatedAt() : s.getCreatedAt();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", "ACT-" + s.getId());
                    m.put("eventType", "SHIPMENT_" + (s.getStatus() != null ? s.getStatus().name() : "UPDATED"));
                    m.put("description", "Shipment for " + s.getCustomerName() + " → " + s.getDeliveryAddress());
                    m.put("relatedId", s.getId());
                    m.put("entityType", "SHIPMENT");
                    m.put("actor", s.getCreatedBy() != null ? s.getCreatedBy() : "Dispatch System");
                    m.put("timestamp", ts != null ? ts.toString() : null);
                    m.put("status", s.getStatus() != null ? s.getStatus().name() : "PENDING");
                    m.put("targetUrl", "/shipments/" + s.getId());
                    derived.add(new ActivityEvent(ts, m));
                });
        allDeliveries.stream()
                .sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(4)
                .forEach(d -> {
                    LocalDateTime ts = d.getDeliveryDate() != null ? d.getDeliveryDate() : d.getCreatedAt();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", "ACT-" + d.getId());
                    m.put("eventType", "DELIVERY_" + (d.getStatus() != null ? d.getStatus().name() : "UPDATED"));
                    m.put("description", "Delivery " + d.getId() + " (" + (d.getDestinationCity() != null ? d.getDestinationCity() : d.getDestinationAddress()) + ")");
                    m.put("relatedId", d.getId());
                    m.put("entityType", "DELIVERY");
                    m.put("actor", "Field Delivery");
                    m.put("timestamp", ts != null ? ts.toString() : null);
                    m.put("status", d.getStatus() != null ? d.getStatus().name() : "SCHEDULED");
                    m.put("targetUrl", "/deliveries/" + d.getId());
                    derived.add(new ActivityEvent(ts, m));
                });
        routeList.stream()
                .sorted(Comparator.comparing(Route::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(3)
                .forEach(r -> {
                    LocalDateTime ts = r.getUpdatedAt() != null ? r.getUpdatedAt() : r.getCreatedAt();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", "ACT-" + r.getId());
                    m.put("eventType", "ROUTE_" + (r.getStatus() != null ? r.getStatus().name() : "UPDATED"));
                    m.put("description", r.getName() != null ? r.getName() : r.getId());
                    m.put("relatedId", r.getId());
                    m.put("entityType", "ROUTE");
                    m.put("actor", "Route Operations");
                    m.put("timestamp", ts != null ? ts.toString() : null);
                    m.put("status", r.getStatus() != null ? r.getStatus().name() : "PLANNED");
                    m.put("targetUrl", "/routes/" + r.getId());
                    derived.add(new ActivityEvent(ts, m));
                });

        return derived.stream()
                .sorted(Comparator.comparing(ActivityEvent::ts, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(10)
                .map(ActivityEvent::payload)
                .toList();
    }

    private List<Map<String, Object>> buildPendingActions(
            List<Shipment> allShipments,
            List<Vehicle> vehicleList,
            List<Route> routeList,
            List<Delivery> allDeliveries
    ) {
        List<Map<String, Object>> actions = new ArrayList<>();

        long urgentPending = allShipments.stream()
                .filter(s -> s.getStatus() == ShipmentStatus.PENDING)
                .filter(s -> s.getPriority() == ShipmentPriority.URGENT || s.getPriority() == ShipmentPriority.HIGH)
                .count();
        if (urgentPending > 0) {
            actions.add(Map.of(
                    "id", "ACT-URGENT-SHIPMENTS",
                    "severity", "HIGH",
                    "title", urgentPending + " High-Priority Shipment" + (urgentPending > 1 ? "s" : "") + " Awaiting Dispatch",
                    "description", "Pending high/urgent consignments require vehicle and driver assignment.",
                    "count", urgentPending,
                    "targetUrl", "/shipments",
                    "actionLabel", "Assign Shipments"
            ));
        }

        long delayedCount = allShipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count();
        if (delayedCount > 0) {
            actions.add(Map.of(
                    "id", "ACT-DELAYED-SHIPMENTS",
                    "severity", "CRITICAL",
                    "title", delayedCount + " Delayed Shipment" + (delayedCount > 1 ? "s" : "") + " Exceeding SLA",
                    "description", "Active consignments have breached expected delivery windows.",
                    "count", delayedCount,
                    "targetUrl", "/shipments",
                    "actionLabel", "Inspect Delays"
            ));
        }

        long maintenanceVehicles = vehicleList.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE).count();
        if (maintenanceVehicles > 0) {
            actions.add(Map.of(
                    "id", "ACT-MAINTENANCE-FLEET",
                    "severity", "WARNING",
                    "title", maintenanceVehicles + " Vehicle" + (maintenanceVehicles > 1 ? "s" : "") + " Under Maintenance",
                    "description", "Fleet assets offline for service/inspection and excluded from dispatch.",
                    "count", maintenanceVehicles,
                    "targetUrl", "/fleet",
                    "actionLabel", "View Fleet"
            ));
        }

        long unassignedRoutes = routeList.stream()
                .filter(r -> r.getStatus() == RouteStatus.PLANNED)
                .filter(r -> r.getVehicleId() == null || r.getVehicleId().isBlank() || r.getDriverId() == null || r.getDriverId().isBlank())
                .count();
        if (unassignedRoutes > 0) {
            actions.add(Map.of(
                    "id", "ACT-PLANNED-ROUTES",
                    "severity", "WARNING",
                    "title", unassignedRoutes + " Route" + (unassignedRoutes > 1 ? "s" : "") + " Awaiting Vehicle/Driver Assignment",
                    "description", "Planned corridors require resource assignment before dispatch activation.",
                    "count", unassignedRoutes,
                    "targetUrl", "/routes",
                    "actionLabel", "Assign Routes"
            ));
        }

        long failedDeliveries = allDeliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED)
                .count();
        if (failedDeliveries > 0) {
            actions.add(Map.of(
                    "id", "ACT-FAILED-DELIVERIES",
                    "severity", "HIGH",
                    "title", failedDeliveries + " Failed/Returned Deliver" + (failedDeliveries > 1 ? "ies" : "y") + " Need Attention",
                    "description", "Incomplete drop exceptions require re-attempt scheduling or exception resolution.",
                    "count", failedDeliveries,
                    "targetUrl", "/deliveries",
                    "actionLabel", "Review Deliveries"
            ));
        }

        return actions;
    }

    private String resolveAuditStatusLabel(String action) {
        if (action == null) return "INFO";
        String up = action.toUpperCase(Locale.ENGLISH);
        if (up.contains("DELAY")) return "DELAYED";
        if (up.contains("FAIL")) return "FAILED";
        if (up.contains("DELIVER") || up.contains("COMPLETED") || up.contains("APPROV")) return "DELIVERED";
        if (up.contains("ACTIVAT") || up.contains("ALLOCAT") || up.contains("TRANSIT")) return "ACTIVE";
        return "PENDING";
    }

    private String resolveEntityUrl(String entityType, String entityId) {
        if (entityType == null) return "/dashboard";
        String suffix = (entityId != null && !entityId.isBlank()) ? "/" + entityId : "";
        return switch (entityType.toUpperCase(Locale.ENGLISH)) {
            case "SHIPMENT" -> "/shipments" + suffix;
            case "VEHICLE" -> "/fleet" + suffix;
            case "ROUTE" -> "/routes" + suffix;
            case "DELIVERY" -> "/deliveries" + suffix;
            case "DRIVER" -> "/drivers" + suffix;
            case "USER" -> "/users";
            default -> "/dashboard";
        };
    }

    private Map<String, Object> toRouteChartRow(
            Route r,
            Map<String, Driver> driverById,
            Map<String, Vehicle> vehicleById
    ) {
        int totalStops = r.getStops() != null ? r.getStops().size() : 0;
        long completedStops = r.getStops() != null
                ? r.getStops().stream().filter(st -> st.getStatus() == StopStatus.COMPLETED).count()
                : 0;

        Long actualDurationMin = (r.getStartedAt() != null && r.getCompletedAt() != null)
                ? Math.max(0L, Duration.between(r.getStartedAt(), r.getCompletedAt()).toMinutes())
                : null;

        double completionPct;
        if (totalStops > 0) {
            completionPct = Math.round((completedStops * 100.0) / totalStops);
        } else {
            completionPct = r.getStatus() == RouteStatus.COMPLETED ? 100.0 : 0.0;
        }

        boolean withinDuration = actualDurationMin == null
                || r.getEstimatedDurationMin() <= 0
                || actualDurationMin <= r.getEstimatedDurationMin();
        boolean onTimeFlag = completionPct >= 80.0 && withinDuration && r.getStatus() != RouteStatus.CANCELLED;

        Driver driver = r.getDriverId() != null ? driverById.get(r.getDriverId()) : null;
        Vehicle vehicle = r.getVehicleId() != null ? vehicleById.get(r.getVehicleId()) : null;

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("routeId", r.getId());
        map.put("routeName", r.getName() != null ? r.getName() : r.getId());
        map.put("day", r.getName() != null && r.getName().length() > 14 ? r.getName().substring(0, 14) : (r.getName() != null ? r.getName() : r.getId()));
        map.put("onTime", completionPct);
        map.put("onTimeFlag", onTimeFlag);
        map.put("distance", round1(r.getTotalDistanceKm()));
        map.put("totalStops", totalStops);
        map.put("completedStops", completedStops);
        map.put("estimatedDurationMin", r.getEstimatedDurationMin());
        map.put("actualDurationMin", actualDurationMin);
        map.put("driverId", r.getDriverId());
        map.put("driverName", driver != null ? driver.getName() : "Unassigned");
        map.put("vehicleId", r.getVehicleId());
        map.put("vehicleRegNumber", vehicle != null ? vehicle.getRegistrationNumber() : "Unassigned");
        map.put("scheduledDate", r.getScheduledDate() != null ? r.getScheduledDate().toString() : null);
        map.put("status", r.getStatus() != null ? r.getStatus().name() : "");
        return map;
    }

    private Map<String, Object> toShipmentRecord(Shipment s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("customerName", s.getCustomerName());
        m.put("pickupAddress", s.getPickupAddress());
        m.put("deliveryAddress", s.getDeliveryAddress());
        m.put("weightKg", round1(s.getWeightKg()));
        m.put("priority", s.getPriority() != null ? s.getPriority().name() : "");
        m.put("status", s.getStatus() != null ? s.getStatus().name() : "");
        m.put("driverId", s.getDriverId());
        m.put("routeId", s.getRouteId());
        m.put("createdDate", s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate().toString() : null);
        m.put("expectedDeliveryDate", s.getExpectedDeliveryDate() != null ? s.getExpectedDeliveryDate().toString() : null);
        return m;
    }

    private Map<String, Object> toDeliveryRecord(Delivery d, Map<String, Driver> driverById) {
        LocalDate effectiveDate = resolveDeliveryEffectiveDate(d);
        Driver driver = d.getDriverId() != null ? driverById.get(d.getDriverId()) : null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("shipmentId", d.getShipmentId());
        m.put("driverId", d.getDriverId());
        m.put("driverName", driver != null ? driver.getName() : (d.getDriverId() != null ? d.getDriverId() : "Unassigned"));
        m.put("routeId", d.getRouteId());
        m.put("destinationAddress", d.getDestinationAddress());
        m.put("destinationCity", d.getDestinationCity());
        m.put("receiverName", d.getReceiverName());
        m.put("status", d.getStatus() != null ? d.getStatus().name() : "");
        m.put("customerRating", d.getCustomerRating());
        m.put("failureReason", d.getFailureReason());
        m.put("deliveryDate", effectiveDate != null ? effectiveDate.toString() : null);
        m.put("monthKey", effectiveDate != null ? YearMonth.from(effectiveDate).toString() : null);
        return m;
    }

    private DateWindow resolveOverviewWindow(String range) {
        if (range == null || range.isBlank() || RANGE_ALL.equalsIgnoreCase(range) || RANGE_CUSTOM.equalsIgnoreCase(range)) {
            return new DateWindow(null, null, "All Time", RANGE_ALL);
        }
        return resolveAnalyticsWindow(range, null, null, RANGE_ALL);
    }

    private DateWindow resolveAnalyticsWindow(String range, LocalDate from, LocalDate to, String defaultRange) {
        String effective = (range == null || range.isBlank()) ? defaultRange : range.trim().toLowerCase(Locale.ENGLISH);
        LocalDate today = LocalDate.now();
        return switch (effective) {
            case RANGE_TODAY -> new DateWindow(today, today, "Today (" + today + ")", RANGE_TODAY);
            case RANGE_WEEK -> new DateWindow(today.minusDays(6), today, "This Week", RANGE_WEEK);
            case RANGE_MONTH -> new DateWindow(today.minusDays(29), today, "This Month", RANGE_MONTH);
            case RANGE_QUARTER -> new DateWindow(today.minusDays(89), today, "Last 3 Months", RANGE_QUARTER);
            case RANGE_HALF_YEAR -> new DateWindow(today.minusMonths(5).withDayOfMonth(1), today, "Last 6 Months", RANGE_HALF_YEAR);
            case RANGE_YEAR -> new DateWindow(today.withDayOfYear(1), today, "This Year", RANGE_YEAR);
            case RANGE_CUSTOM -> {
                if (from != null && to != null && from.isAfter(to)) {
                    throw new BusinessRuleException("Start date cannot be after end date.");
                }
                if (from == null && to == null) {
                    throw new BusinessRuleException("Custom date range requires a start or end date.");
                }
                LocalDate start = from != null ? from : to.minusDays(30);
                LocalDate end = to != null ? to : LocalDate.now();
                yield new DateWindow(start, end, start + " to " + end, RANGE_CUSTOM);
            }
            case RANGE_ALL -> new DateWindow(null, null, "All Available Records", RANGE_ALL);
            default -> throw new BusinessRuleException("Unsupported date range filter: " + range);
        };
    }

    private List<Shipment> filterShipmentsByWindow(List<Shipment> list, DateWindow window) {
        if (window.startDate() == null && window.endDate() == null) {
            return list;
        }
        return list.stream().filter(s -> isWithinWindow(
                s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate() : null, window
        )).toList();
    }

    private List<Delivery> filterDeliveriesByWindow(List<Delivery> list, DateWindow window) {
        if (window.startDate() == null && window.endDate() == null) {
            return list;
        }
        return list.stream().filter(d -> isWithinWindow(resolveDeliveryEffectiveDate(d), window)).toList();
    }

    private List<Route> filterRoutesByWindow(List<Route> list, DateWindow window) {
        if (window.startDate() == null && window.endDate() == null) {
            return list;
        }
        return list.stream().filter(r -> {
            LocalDate dt = r.getScheduledDate() != null
                    ? r.getScheduledDate()
                    : (r.getCreatedAt() != null ? r.getCreatedAt().toLocalDate() : null);
            return isWithinWindow(dt, window);
        }).toList();
    }

    private boolean isWithinWindow(LocalDate date, DateWindow window) {
        if (date == null) return window.startDate() == null && window.endDate() == null;
        if (window.startDate() != null && date.isBefore(window.startDate())) return false;
        return window.endDate() == null || !date.isAfter(window.endDate());
    }

    private LocalDate resolveDeliveryEffectiveDate(Delivery d) {
        if (d.getDeliveryDate() != null) return d.getDeliveryDate().toLocalDate();
        if (d.getCreatedAt() != null) return d.getCreatedAt().toLocalDate();
        return d.getScheduledDate();
    }

    private boolean isActiveShipment(Shipment s) {
        return s.getStatus() == ShipmentStatus.IN_TRANSIT
                || s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY
                || s.getStatus() == ShipmentStatus.ASSIGNED;
    }

    private double computeWeightUtilizationPct(Vehicle v) {
        return v.getMaxWeightKg() > 0 ? (v.getCurrentWeightKg() / v.getMaxWeightKg()) * 100.0 : 0.0;
    }

    private String resolveCapacityBand(double pct) {
        if (pct > 100.0) return "OVERLOADED";
        if (pct >= 85.0) return "NEAR_CAPACITY";
        if (pct < 30.0) return "UNDERUTILIZED";
        return "OPTIMAL";
    }

    private Map<String, Driver> mapDriversById(List<Driver> list) {
        return list.stream().collect(Collectors.toMap(Driver::getId, d -> d, (a, b) -> a));
    }

    private Map<String, Vehicle> mapVehiclesById(List<Vehicle> list) {
        return list.stream().collect(Collectors.toMap(Vehicle::getId, v -> v, (a, b) -> a));
    }

    private Map<String, Route> mapPrimaryRouteByVehicle(List<Route> list) {
        return list.stream()
                .filter(r -> r.getVehicleId() != null)
                .sorted(Comparator.comparing((Route r) -> r.getStatus() == RouteStatus.ACTIVE ? 0 : 1)
                        .thenComparing(Route::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toMap(Route::getVehicleId, r -> r, (a, b) -> a));
    }

    private boolean matchesShipmentSearch(Shipment s, String search) {
        if (search == null) return true;
        return contains(s.getId(), search)
                || contains(s.getCustomerName(), search)
                || contains(s.getPickupAddress(), search)
                || contains(s.getDeliveryAddress(), search);
    }

    private boolean matchesDeliverySearch(Delivery d, Map<String, Driver> driverById, String search) {
        if (search == null) return true;
        Driver driver = d.getDriverId() != null ? driverById.get(d.getDriverId()) : null;
        return contains(d.getId(), search)
                || contains(d.getShipmentId(), search)
                || contains(d.getDestinationCity(), search)
                || contains(d.getDestinationAddress(), search)
                || contains(d.getReceiverName(), search)
                || (driver != null && contains(driver.getName(), search));
    }

    private boolean matchesVehicleSearch(Vehicle v, Map<String, Driver> driverById, Map<String, Route> routeByVehicle, String search) {
        if (search == null) return true;
        Driver d = v.getDriverId() != null ? driverById.get(v.getDriverId()) : null;
        Route r = routeByVehicle.get(v.getId());
        return contains(v.getId(), search)
                || contains(v.getRegistrationNumber(), search)
                || contains(v.getManufacturer(), search)
                || contains(v.getModel(), search)
                || (d != null && contains(d.getName(), search))
                || (r != null && contains(r.getName(), search));
    }

    private boolean matchesDriverSearch(Driver d, String search) {
        if (search == null) return true;
        return contains(d.getId(), search)
                || contains(d.getName(), search)
                || contains(d.getCity(), search);
    }

    private boolean matchesRouteSearch(Route r, Map<String, Driver> driverById, Map<String, Vehicle> vehicleById, String search) {
        if (search == null) return true;
        Driver d = r.getDriverId() != null ? driverById.get(r.getDriverId()) : null;
        Vehicle v = r.getVehicleId() != null ? vehicleById.get(r.getVehicleId()) : null;
        return contains(r.getId(), search)
                || contains(r.getName(), search)
                || contains(r.getDestinationAddress(), search)
                || (d != null && contains(d.getName(), search))
                || (v != null && contains(v.getRegistrationNumber(), search));
    }

    private boolean contains(String haystack, String needle) {
        return haystack != null && haystack.toLowerCase(Locale.ENGLISH).contains(needle);
    }

    private String normalizeSearch(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim().toLowerCase(Locale.ENGLISH);
    }

    private String normalizeUpper(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim().toUpperCase(Locale.ENGLISH);
    }

    private boolean isBlankOrAll(String value) {
        return value == null || value.isBlank() || "ALL".equalsIgnoreCase(value);
    }

    private String formatDate(LocalDate d) {
        return d != null ? d.toString() : null;
    }

    private double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private List<User> getPendingUsersStream() {
        if (userRepository == null) return Collections.emptyList();
        return userRepository.findByApprovalStatusOrderByCreatedAtDesc(UserApprovalStatus.PENDING);
    }

    private UserDTO toSummaryDto(User u) {
        return UserDTO.builder()
                .id(u.getId())
                .name(u.getName())
                .email(u.getEmail())
                .role(u.getRole())
                .phone(u.getPhone())
                .active(u.isActive())
                .approvalStatus(u.getApprovalStatus())
                .createdAt(u.getCreatedAt())
                .build();
    }

    private record DateWindow(LocalDate startDate, LocalDate endDate, String label, String normalizedRange) {
    }
}
