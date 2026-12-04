package com.fleetops.dto;

import com.fleetops.model.Delivery;
import com.fleetops.model.Shipment;
import com.fleetops.model.Vehicle;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DashboardOverviewResponse {
    // Top 10 KPIs (Lifetime / Live Fleet Metrics)
    private long totalShipments;
    private long activeShipments;
    private long deliveredShipments;
    private long delayedShipments;

    private long allTimeTotalShipments;
    private long allTimeActiveShipments;
    private long allTimeDeliveredShipments;
    private long allTimeDelayedShipments;

    private long totalVehicles;
    private long availableVehicles;
    private long vehiclesUnderMaintenance;

    private long totalDrivers;
    private long availableDrivers;

    private long activeRoutes;
    private long completedRoutes;
    private long plannedRoutes;

    private double avgVehicleUtilization;
    private double avgWeightUtilizationPct;
    private double avgVolumeUtilizationPct;

    // Selected-Period & Today Operations Overview
    private String resolvedRangeLabel;
    private long shipmentsToday;
    private long shipmentsInTransit;
    private long deliveriesCompletedToday;
    private long delayedDeliveries;
    private long periodShipments;
    private long periodDeliveries;
    private double routeOnTimeRatePct;

    private List<Shipment> recentShipments;
    private List<Delivery> recentDeliveries;
    private List<Shipment> delayedAlerts;
    private List<Vehicle> vehiclesNeedingMaintenance;

    private List<Map<String, Object>> shipmentActivityData;
    private List<Map<String, Object>> monthlyDeliveriesData;
    private Map<String, Long> shipmentStatusDistribution;
    private List<Map<String, Object>> vehicleUtilizationData;
    private List<Map<String, Object>> driverPerformanceData;
    private List<Map<String, Object>> routePerformanceData;

    // Operational Activity & Action Queue
    private List<Map<String, Object>> recentActivity;
    private List<Map<String, Object>> pendingActions;

    // Admin-only registration approval metrics
    private long pendingApprovalsCount;
    private long pendingDriverRegistrations;
    private long pendingDispatcherRegistrations;
    private List<UserDTO> pendingUsers;
}
