export const PIE_COLORS = ["#3B82F6", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#64748B", "#06B6D4"];

export const DATE_RANGE_OPTIONS = [
  { value: "today", label: "Today" },
  { value: "week", label: "This Week" },
  { value: "month", label: "This Month" },
  { value: "quarter", label: "Last 3 Months" },
  { value: "half_year", label: "Last 6 Months" },
  { value: "year", label: "This Year" },
  { value: "custom", label: "Custom Range" }
];

const formatPct = (val) => {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return "N/A";
  return `${Number(val).toFixed(1).replace(/\.0$/, "")}%`;
};

const formatSignedPct = (val) => {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return "N/A";
  const num = Number(val);
  const sign = num > 0 ? "+" : "";
  return `${sign}${num.toFixed(1).replace(/\.0$/, "")}%`;
};

export const CHART_REGISTRY = {
  "shipment-activity": {
    id: "shipment-activity",
    title: "Shipment Activity Trend",
    subtitle: "Daily shipment dispatch, completed deliveries, and exception trajectory",
    chartType: "line",
    supportsDateRange: true,
    usesBackendEndpoint: true,
    defaultRange: "week",
    searchPlaceholder: "Search shipments by ID, customer, or address...",
    statusLabel: "Shipment Status",
    categoryLabel: null,
    series: [
      { key: "shipments", name: "Shipments Created", color: "#2563EB", strokeWidth: 2.5 },
      { key: "delivered", name: "Deliveries Completed", color: "#10B981", strokeWidth: 2.5 },
      { key: "exceptions", name: "Delayed / Failed", color: "#F59E0B", strokeWidth: 2 }
    ],
    xKey: "day",
    drillDownTitle: "Shipment Activity Records",
    recordRoutePrefix: "/shipments",
    buildFallbackFromOverview: ({ overview, initialRange }) => {
      const seriesData = Array.isArray(overview?.shipmentActivityData)
        ? overview.shipmentActivityData
        : [];
      return {
        chartId: "shipment-activity",
        range: initialRange || "week",
        resolvedRangeLabel: initialRange === "today" ? "Today" : "Current Period",
        dateFilterSupported: true,
        summary: {
          totalShipments: overview?.totalShipments ?? 0,
          activeShipments: overview?.activeShipments ?? 0,
          completedShipments: overview?.deliveredShipments ?? 0,
          delayedShipments: overview?.delayedShipments ?? 0,
          periodChangePct: null
        },
        seriesData,
        records: Array.isArray(overview?.recentShipments)
          ? overview.recentShipments.map((s) => ({
              id: s.id,
              customerName: s.customerName,
              pickupAddress: s.pickupAddress,
              deliveryAddress: s.deliveryAddress,
              weightKg: s.weightKg,
              priority: s.priority,
              status: s.status,
              createdDate: s.createdAt ? String(s.createdAt).slice(0, 10) : null
            }))
          : [],
        availableStatuses: ["PENDING", "SCHEDULED", "ASSIGNED", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED", "DELAYED", "FAILED_DELIVERY", "RETURNED", "CANCELLED"]
      };
    },
    buildSummaryCards: (summary = {}) => [
      { label: "Total Shipments", value: summary.totalShipments ?? 0, tone: "blue" },
      { label: "Active Shipments", value: summary.activeShipments ?? 0, tone: "indigo" },
      { label: "Completed Shipments", value: summary.completedShipments ?? 0, tone: "emerald" },
      { label: "Delayed / Exceptions", value: (summary.delayedShipments ?? 0) + (summary.failedShipments ?? 0), tone: "amber" },
      {
        label: "Period-over-Period",
        value: formatSignedPct(summary.periodChangePct),
        helper: summary.periodChangePct === null || summary.periodChangePct === undefined ? "No prior period baseline" : "vs previous equivalent period",
        tone: (summary.periodChangePct ?? 0) >= 0 ? "emerald" : "rose"
      }
    ],
    matchRecordToPoint: (record, point) => !point?.date || record?.createdDate === point.date,
    getPointSelectionLabel: (point) => point ? `Activity on ${point.day} (${point.date || "Selected Period"})` : "",
    getDrillDownFields: (point, matchingRecords) => point ? [
      { label: "Date", value: point.date || point.day },
      { label: "Shipments Created", value: point.shipments ?? 0 },
      { label: "Completed Deliveries", value: point.delivered ?? 0 },
      { label: "Delayed / Exceptions", value: point.exceptions ?? 0 },
      { label: "Matching Shipment Records", value: matchingRecords.length }
    ] : [],
    recordColumns: [
      { key: "id", label: "Shipment ID", isId: true },
      { key: "customerName", label: "Customer" },
      { key: "deliveryAddress", label: "Destination" },
      { key: "weightKg", label: "Weight (kg)" },
      { key: "priority", label: "Priority" },
      { key: "status", label: "Status", isStatus: true },
      { key: "createdDate", label: "Created Date" }
    ],
    seriesColumns: [
      { key: "date", label: "Date" },
      { key: "day", label: "Day Label" },
      { key: "shipments", label: "Shipments Created" },
      { key: "delivered", label: "Deliveries Completed" },
      { key: "exceptions", label: "Delayed / Failed" }
    ]
  },

  "shipment-status": {
    id: "shipment-status",
    title: "Shipment Status Distribution",
    subtitle: "Fulfillment pipeline breakdown across every active and completed shipment state",
    chartType: "pie",
    supportsDateRange: true,
    usesBackendEndpoint: true,
    defaultRange: "month",
    searchPlaceholder: "Search shipments by ID, customer, or route address...",
    statusLabel: "Status Filter",
    categoryLabel: "Priority",
    series: [{ key: "count", name: "Shipments", color: "#3B82F6" }],
    nameKey: "status",
    valueKey: "count",
    drillDownTitle: "Shipments by Status",
    recordRoutePrefix: "/shipments",
    buildFallbackFromOverview: ({ overview, initialRange }) => {
      const rawDist = overview?.shipmentStatusDistribution;
      const seriesData = Array.isArray(rawDist)
        ? rawDist
        : rawDist && typeof rawDist === "object"
        ? Object.entries(rawDist)
            .filter(([, count]) => Number(count) > 0)
            .map(([status, count]) => ({
              statusKey: status,
              status: status.replaceAll("_", " "),
              count: Number(count)
            }))
        : [];
      const distObj = rawDist && !Array.isArray(rawDist) ? rawDist : {};
      return {
        chartId: "shipment-status",
        range: initialRange || "month",
        resolvedRangeLabel: "Overview Snapshot",
        dateFilterSupported: true,
        summary: {
          totalShipments: overview?.totalShipments ?? 0,
          pendingShipments: (distObj.PENDING ?? 0) + (distObj.SCHEDULED ?? 0),
          inTransitShipments: (distObj.IN_TRANSIT ?? 0) + (distObj.OUT_FOR_DELIVERY ?? 0) + (distObj.ASSIGNED ?? 0),
          deliveredShipments: distObj.DELIVERED ?? overview?.deliveredShipments ?? 0,
          delayedShipments: distObj.DELAYED ?? overview?.delayedShipments ?? 0,
          failedShipments: (distObj.FAILED_DELIVERY ?? 0) + (distObj.RETURNED ?? 0)
        },
        seriesData,
        records: Array.isArray(overview?.recentShipments) ? overview.recentShipments : [],
        availableStatuses: ["PENDING", "SCHEDULED", "ASSIGNED", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED", "DELAYED", "FAILED_DELIVERY", "RETURNED", "CANCELLED"],
        availableCategories: ["LOW", "STANDARD", "HIGH", "URGENT"]
      };
    },
    buildSummaryCards: (summary = {}) => [
      { label: "Pending / Scheduled", value: summary.pendingShipments ?? 0, tone: "slate" },
      { label: "In-Transit & Active", value: summary.inTransitShipments ?? 0, tone: "blue" },
      { label: "Delivered", value: summary.deliveredShipments ?? 0, tone: "emerald" },
      { label: "Delayed", value: summary.delayedShipments ?? 0, tone: "amber" },
      { label: "Failed / Returned", value: summary.failedShipments ?? 0, tone: "rose" }
    ],
    matchRecordToPoint: (record, point) => {
      if (!point) return true;
      const targetKey = point.statusKey || String(point.status || "").replaceAll(" ", "_");
      return record?.status === targetKey;
    },
    getPointSelectionLabel: (point) => point ? `Status: ${point.status}` : "",
    getDrillDownFields: (point) => point ? [
      { label: "Shipment Status", value: point.status },
      { label: "Total Shipments", value: point.count ?? 0 },
      { label: "Share of Total", value: formatPct(point.percentage) }
    ] : [],
    recordColumns: [
      { key: "id", label: "Shipment ID", isId: true },
      { key: "customerName", label: "Customer" },
      { key: "pickupAddress", label: "Origin" },
      { key: "deliveryAddress", label: "Destination" },
      { key: "priority", label: "Priority" },
      { key: "weightKg", label: "Weight (kg)" },
      { key: "status", label: "Status", isStatus: true }
    ],
    seriesColumns: [
      { key: "status", label: "Status" },
      { key: "count", label: "Shipments Count" },
      { key: "percentage", label: "Share (%)" }
    ]
  },

  "monthly-deliveries": {
    id: "monthly-deliveries",
    title: "Monthly Deliveries Completed",
    subtitle: "Monthly delivery completions and failed delivery comparison across billing cycles",
    chartType: "bar",
    supportsDateRange: true,
    usesBackendEndpoint: true,
    defaultRange: "half_year",
    searchPlaceholder: "Search deliveries by ID, shipment, driver, city, or receiver...",
    statusLabel: "Delivery Status",
    categoryLabel: null,
    series: [
      { key: "count", name: "Completed Deliveries", color: "#3B82F6" },
      { key: "failed", name: "Failed / Returned", color: "#EF4444" }
    ],
    xKey: "month",
    drillDownTitle: "Monthly Delivery Records",
    recordRoutePrefix: "/deliveries",
    buildFallbackFromOverview: ({ overview }) => ({
      chartId: "monthly-deliveries",
      range: "half_year",
      resolvedRangeLabel: "Last 6 Months",
      dateFilterSupported: true,
      summary: {
        totalCompletedDeliveries: (overview?.monthlyDeliveriesData || []).reduce((acc, m) => acc + (Number(m.count) || 0), 0),
        currentMonthDeliveries: overview?.monthlyDeliveriesData?.slice(-1)?.[0]?.count ?? 0,
        previousMonthDeliveries: overview?.monthlyDeliveriesData?.slice(-2, -1)?.[0]?.count ?? 0,
        monthlyChangePct: null,
        bestPerformingMonth: "Calculating..."
      },
      seriesData: Array.isArray(overview?.monthlyDeliveriesData) ? overview.monthlyDeliveriesData : [],
      records: Array.isArray(overview?.recentDeliveries) ? overview.recentDeliveries : [],
      availableStatuses: ["SCHEDULED", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED", "FAILED", "RETURNED"]
    }),
    buildSummaryCards: (summary = {}) => [
      { label: "Total Completed Deliveries", value: summary.totalCompletedDeliveries ?? 0, tone: "blue" },
      { label: "Current Month", value: summary.currentMonthDeliveries ?? 0, tone: "emerald" },
      { label: "Previous Month", value: summary.previousMonthDeliveries ?? 0, tone: "slate" },
      {
        label: "Monthly Growth / Decline",
        value: formatSignedPct(summary.monthlyChangePct),
        helper: summary.monthlyChangePct === null || summary.monthlyChangePct === undefined ? "No prior month baseline" : "Current vs previous month",
        tone: (summary.monthlyChangePct ?? 0) >= 0 ? "emerald" : "rose"
      },
      {
        label: "Best Performing Month",
        value: summary.bestPerformingMonth || "N/A",
        helper: summary.bestPerformingMonthCount ? `${summary.bestPerformingMonthCount} completed deliveries` : undefined,
        tone: "indigo"
      }
    ],
    matchRecordToPoint: (record, point) => {
      if (!point) return true;
      if (point.monthKey && record?.monthKey) return record.monthKey === point.monthKey;
      return true;
    },
    getPointSelectionLabel: (point) => point ? `Month: ${point.fullMonth || point.month}` : "",
    getDrillDownFields: (point, matchingRecords) => point ? [
      { label: "Billing Month", value: point.fullMonth || point.month },
      { label: "Completed Deliveries", value: point.count ?? 0 },
      { label: "Failed / Returned", value: point.failed ?? 0 },
      { label: "Filtered Delivery Records", value: matchingRecords.length }
    ] : [],
    recordColumns: [
      { key: "id", label: "Delivery ID", isId: true },
      { key: "shipmentId", label: "Shipment ID" },
      { key: "driverName", label: "Driver" },
      { key: "destinationCity", label: "City" },
      { key: "receiverName", label: "Receiver" },
      { key: "deliveryDate", label: "Delivery Date" },
      { key: "status", label: "Status", isStatus: true }
    ],
    seriesColumns: [
      { key: "monthKey", label: "Month Key" },
      { key: "fullMonth", label: "Month" },
      { key: "count", label: "Completed Deliveries" },
      { key: "failed", label: "Failed / Returned" }
    ]
  },

  "vehicle-utilization": {
    id: "vehicle-utilization",
    title: "Vehicle Capacity Utilization (%)",
    subtitle: "Active fleet weight load versus maximum payload capacity",
    chartType: "horizontalBar",
    supportsDateRange: false,
    snapshotNote: "Reflects real-time vehicle weight allocation across the active fleet. Filter by vehicle status, type, utilization band, or search.",
    usesBackendEndpoint: true,
    defaultRange: "all",
    searchPlaceholder: "Search vehicle reg number, model, driver, or route...",
    statusLabel: "Availability",
    categoryLabel: "Vehicle Type",
    supportsBandFilter: true,
    bandOptions: [
      { value: "ALL", label: "All Capacity Bands" },
      { value: "UNDERUTILIZED", label: "Underutilized (<30%)" },
      { value: "OPTIMAL", label: "Optimal (30%–85%)" },
      { value: "NEAR_CAPACITY", label: "Near Capacity (85%–100%)" },
      { value: "OVERLOADED", label: "Overloaded (>100%)" }
    ],
    series: [
      { key: "utilization", name: "Weight Utilization (%)", color: "#10B981" },
      { key: "volumeUtilizationPct", name: "Volume Utilization (%)", color: "#3B82F6" }
    ],
    yKey: "regNumber",
    drillDownTitle: "Vehicle Fleet Utilization Details",
    recordRoutePrefix: "/fleet",
    buildFallbackFromOverview: ({ overview }) => {
      const rows = Array.isArray(overview?.vehicleUtilizationData) ? overview.vehicleUtilizationData : [];
      return {
        chartId: "vehicle-utilization",
        range: "all",
        resolvedRangeLabel: "Current Fleet Load Snapshot",
        dateFilterSupported: false,
        summary: {
          totalVehicles: overview?.totalVehicles ?? rows.length,
          avgUtilizationPct: overview?.avgVehicleUtilization ?? 0,
          highestUtilizationPct: rows.length ? Math.max(...rows.map((v) => Number(v.utilization) || 0)) : 0,
          lowestUtilizationPct: rows.length ? Math.min(...rows.map((v) => Number(v.utilization) || 0)) : 0,
          underutilizedVehicles: rows.filter((v) => (Number(v.utilization) || 0) < 30).length,
          overloadedVehicles: rows.filter((v) => (Number(v.utilization) || 0) > 100).length
        },
        seriesData: rows,
        records: rows,
        availableStatuses: ["AVAILABLE", "ASSIGNED", "IN_TRANSIT", "UNDER_MAINTENANCE", "INACTIVE"],
        availableCategories: ["MINI_TRUCK", "DELIVERY_VAN", "PICKUP_TRUCK", "HEAVY_TRUCK", "CONTAINER_TRUCK"]
      };
    },
    buildSummaryCards: (summary = {}) => [
      { label: "Total Vehicles", value: summary.totalVehicles ?? 0, tone: "blue" },
      { label: "Avg Capacity Utilization", value: formatPct(summary.avgUtilizationPct), tone: "emerald" },
      { label: "Highest Utilization", value: formatPct(summary.highestUtilizationPct), tone: "indigo" },
      { label: "Lowest Utilization", value: formatPct(summary.lowestUtilizationPct), tone: "slate" },
      { label: "Underutilized (<30%)", value: summary.underutilizedVehicles ?? 0, tone: "amber" },
      { label: "Overloaded (>100%)", value: summary.overloadedVehicles ?? 0, tone: (summary.overloadedVehicles ?? 0) > 0 ? "rose" : "emerald" }
    ],
    matchRecordToPoint: (record, point) => !point?.vehicleId || record?.vehicleId === point.vehicleId,
    getPointSelectionLabel: (point) => point ? `Vehicle: ${point.registrationNumber || point.regNumber}` : "",
    getDrillDownFields: (point) => point ? [
      { label: "Vehicle Registration Number", value: point.registrationNumber || point.regNumber },
      { label: "Maximum Capacity", value: point.maxWeightKg ? `${point.maxWeightKg} kg (${point.maxVolumeM3 ?? 0} m³)` : "N/A" },
      { label: "Current Load", value: point.currentWeightKg !== undefined ? `${point.currentWeightKg} kg (${point.currentVolumeM3 ?? 0} m³)` : "N/A" },
      { label: "Utilization Percentage", value: formatPct(point.utilization ?? point.utilizationPct) },
      { label: "Assigned Route", value: point.assignedRouteName || "Unassigned" },
      { label: "Vehicle Availability", value: point.status || "N/A" }
    ] : [],
    recordColumns: [
      { key: "registrationNumber", label: "Registration #", isId: true, idField: "vehicleId" },
      { key: "model", label: "Vehicle Model" },
      { key: "type", label: "Type" },
      { key: "currentWeightKg", label: "Current Load (kg)" },
      { key: "maxWeightKg", label: "Max Capacity (kg)" },
      { key: "utilization", label: "Utilization (%)" },
      { key: "assignedRouteName", label: "Assigned Route" },
      { key: "status", label: "Availability", isStatus: true }
    ],
    seriesColumns: [
      { key: "regNumber", label: "Registration #" },
      { key: "model", label: "Model" },
      { key: "utilization", label: "Weight Utilization (%)" },
      { key: "volumeUtilizationPct", label: "Volume Utilization (%)" },
      { key: "currentWeightKg", label: "Current Load (kg)" },
      { key: "maxWeightKg", label: "Max Capacity (kg)" },
      { key: "status", label: "Status" }
    ]
  },

  "driver-performance": {
    id: "driver-performance",
    title: "Driver Performance Metrics",
    subtitle: "Completed deliveries, failed deliveries, success rates, and ratings per driver",
    chartType: "bar",
    supportsDateRange: true,
    usesBackendEndpoint: true,
    defaultRange: "all",
    defaultRangeIncludesAll: true,
    searchPlaceholder: "Search driver name or city...",
    statusLabel: "Driver Status",
    categoryLabel: null,
    series: [
      { key: "deliveries", name: "Total Deliveries", color: "#6366F1" },
      { key: "successful", name: "Successful", color: "#10B981" },
      { key: "failed", name: "Failed", color: "#EF4444" }
    ],
    xKey: "name",
    drillDownTitle: "Driver Performance Breakdown",
    recordRoutePrefix: "/drivers",
    buildFallbackFromOverview: ({ overview, availableDriversList }) => {
      const rows = Array.isArray(overview?.driverPerformanceData) && overview.driverPerformanceData.length > 0
        ? overview.driverPerformanceData
        : (availableDriversList || []).map((d) => ({
            driverId: d.id,
            name: d.name?.split(" ")?.[0] || d.id,
            fullName: d.name,
            deliveries: d.totalDeliveries || 0,
            successful: d.successfulDeliveries || 0,
            failed: Math.max(0, (d.totalDeliveries || 0) - (d.successfulDeliveries || 0)),
            successRate: d.totalDeliveries ? Math.round(((d.successfulDeliveries || 0) * 1000) / d.totalDeliveries) / 10 : 0,
            rating: d.performanceRating || 0,
            status: d.status || "AVAILABLE"
          }));
      return {
        chartId: "driver-performance",
        range: "all",
        resolvedRangeLabel: "All Available Records",
        dateFilterSupported: true,
        summary: {
          totalDrivers: overview?.totalDrivers ?? rows.length,
          completedDeliveries: rows.reduce((acc, d) => acc + (Number(d.successful ?? d.deliveries) || 0), 0),
          avgDeliveryPerformancePct: 0,
          highestPerformingDriver: rows[0]?.fullName || rows[0]?.name || "N/A",
          driversRequiringAttention: 0
        },
        seriesData: rows,
        records: rows,
        availableStatuses: ["AVAILABLE", "ASSIGNED", "ON_DELIVERY", "ON_LEAVE", "INACTIVE"]
      };
    },
    buildSummaryCards: (summary = {}) => [
      { label: "Total Drivers", value: summary.totalDrivers ?? 0, tone: "blue" },
      { label: "Completed Deliveries", value: summary.completedDeliveries ?? 0, tone: "emerald" },
      {
        label: "Avg Success Rate",
        value: formatPct(summary.avgDeliveryPerformancePct),
        helper: summary.avgPerformanceRating ? `Avg Rating: ${summary.avgPerformanceRating} ★` : undefined,
        tone: "indigo"
      },
      { label: "Top Performing Driver", value: summary.highestPerformingDriver || "N/A", tone: "emerald" },
      { label: "Requiring Attention", value: summary.driversRequiringAttention ?? 0, tone: (summary.driversRequiringAttention ?? 0) > 0 ? "amber" : "slate" }
    ],
    matchRecordToPoint: (record, point) => !point?.driverId || record?.driverId === point.driverId,
    getPointSelectionLabel: (point) => point ? `Driver: ${point.fullName || point.name}` : "",
    getDrillDownFields: (point) => point ? [
      { label: "Driver Name", value: point.fullName || point.name },
      { label: "Completed Deliveries", value: point.successful ?? point.deliveries ?? 0 },
      { label: "Failed Deliveries", value: point.failed ?? 0 },
      { label: "On-Time / Successful Deliveries", value: point.onTimeDeliveries ?? point.successful ?? 0 },
      { label: "Delivery Success Rate", value: formatPct(point.successRate) },
      { label: "Availability Status", value: point.status || "N/A" }
    ] : [],
    recordColumns: [
      { key: "fullName", label: "Driver Name", isId: true, idField: "driverId" },
      { key: "deliveries", label: "Total Logged" },
      { key: "successful", label: "Completed" },
      { key: "failed", label: "Failed" },
      { key: "successRate", label: "Success Rate (%)" },
      { key: "rating", label: "Rating" },
      { key: "status", label: "Status", isStatus: true }
    ],
    seriesColumns: [
      { key: "fullName", label: "Driver Name" },
      { key: "deliveries", label: "Total Deliveries" },
      { key: "successful", label: "Successful Deliveries" },
      { key: "failed", label: "Failed Deliveries" },
      { key: "successRate", label: "Success Rate (%)" },
      { key: "rating", label: "Performance Rating" }
    ]
  },

  "route-performance": {
    id: "route-performance",
    title: "Route On-Time Performance (%)",
    subtitle: "Route completion rate, schedule adherence, and distance performance",
    chartType: "line",
    supportsDateRange: true,
    usesBackendEndpoint: true,
    defaultRange: "all",
    defaultRangeIncludesAll: true,
    searchPlaceholder: "Search route name, ID, driver, or vehicle...",
    statusLabel: "Route Status",
    categoryLabel: null,
    series: [
      { key: "onTime", name: "On-Time / Completion %", color: "#10B981", strokeWidth: 2.5 },
      { key: "distance", name: "Total Distance (km)", color: "#2563EB", strokeWidth: 2 }
    ],
    xKey: "day",
    drillDownTitle: "Route Performance & Adherence Details",
    recordRoutePrefix: "/routes",
    buildFallbackFromOverview: ({ overview }) => {
      const rows = Array.isArray(overview?.routePerformanceData) ? overview.routePerformanceData : [];
      return {
        chartId: "route-performance",
        range: "all",
        resolvedRangeLabel: "All Available Routes",
        dateFilterSupported: true,
        summary: {
          totalRoutes: rows.length,
          onTimeRoutes: rows.filter((r) => (Number(r.onTime) || 0) >= 80).length,
          delayedRoutes: rows.filter((r) => (Number(r.onTime) || 0) < 80).length,
          onTimePercentage: rows.length ? Math.round((rows.reduce((a, r) => a + (Number(r.onTime) || 0), 0) / rows.length) * 10) / 10 : 0,
          routesRequiringAttention: rows.filter((r) => (Number(r.onTime) || 0) < 80).length
        },
        seriesData: rows,
        records: rows,
        availableStatuses: ["PLANNED", "ACTIVE", "COMPLETED", "CANCELLED"]
      };
    },
    buildSummaryCards: (summary = {}) => [
      { label: "Total Routes", value: summary.totalRoutes ?? 0, tone: "blue" },
      { label: "On-Time Routes", value: summary.onTimeRoutes ?? 0, tone: "emerald" },
      { label: "Delayed / Lagging", value: summary.delayedRoutes ?? 0, tone: (summary.delayedRoutes ?? 0) > 0 ? "amber" : "slate" },
      { label: "Avg On-Time Rate", value: formatPct(summary.onTimePercentage), tone: "indigo" },
      { label: "Requiring Attention", value: summary.routesRequiringAttention ?? 0, tone: (summary.routesRequiringAttention ?? 0) > 0 ? "rose" : "slate" }
    ],
    matchRecordToPoint: (record, point) => !point?.routeId || record?.routeId === point.routeId,
    getPointSelectionLabel: (point) => point ? `Route: ${point.routeName || point.day} (${point.routeId || ""})` : "",
    getDrillDownFields: (point) => point ? [
      { label: "Route Name", value: point.routeName || point.day },
      { label: "Route ID", value: point.routeId || "N/A" },
      { label: "Assigned Driver", value: point.driverName || "Unassigned" },
      { label: "Assigned Vehicle", value: point.vehicleRegNumber || "Unassigned" },
      { label: "Scheduled Duration", value: point.estimatedDurationMin ? `${point.estimatedDurationMin} min` : "N/A" },
      { label: "Actual Duration", value: point.actualDurationMin !== null && point.actualDurationMin !== undefined ? `${point.actualDurationMin} min` : "In Progress / Not Recorded" },
      { label: "Route Status", value: point.status || "N/A" }
    ] : [],
    recordColumns: [
      { key: "routeId", label: "Route ID", isId: true },
      { key: "routeName", label: "Route Name" },
      { key: "driverName", label: "Driver" },
      { key: "vehicleRegNumber", label: "Vehicle" },
      { key: "estimatedDurationMin", label: "Scheduled (min)" },
      { key: "actualDurationMin", label: "Actual (min)" },
      { key: "onTime", label: "On-Time %" },
      { key: "status", label: "Status", isStatus: true }
    ],
    seriesColumns: [
      { key: "routeId", label: "Route ID" },
      { key: "routeName", label: "Route Name" },
      { key: "onTime", label: "On-Time %" },
      { key: "distance", label: "Distance (km)" },
      { key: "status", label: "Status" }
    ]
  }
};
