import { useState, useEffect, useCallback, useRef, useLayoutEffect } from "react";
import { useNavigate } from "react-router-dom";
import {
  Package,
  Truck,
  Users,
  MapPin,
  TrendingUp,
  AlertTriangle,
  CheckCircle2,
  Clock,
  Gauge,
  Navigation,
  Calendar,
  ChevronRight,
  Wrench,
  UserCheck,
  Sparkles,
  RefreshCw,
  Activity,
  ShieldAlert,
  Radio,
  Star
} from "lucide-react";
import {
  ResponsiveContainer,
  LineChart,
  Line,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend
} from "recharts";
import { dashboardService } from "../../services/dashboardService";
import { vehicleService } from "../../services/vehicleService";
import { driverService } from "../../services/driverService";
import { useAuth } from "../../contexts/AuthContext";
import { StatCard } from "../../components/StatCard";
import { StatusBadge } from "../../components/StatusBadge";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { ReportSummaryCard } from "../../components/ai/ReportSummaryCard";
import { DispatcherWorkloadSummaryCard } from "../../components/ai/DispatcherWorkloadSummaryCard";
import { OperationsAssistantModal } from "../../components/ai/OperationsAssistantModal";
import { InteractiveChartCard } from "../../components/analytics/InteractiveChartCard";
import { ExpandedChartView } from "../../components/analytics/ExpandedChartView";
import { PIE_COLORS } from "../../components/analytics/chartRegistry";
import { subscribeOpsSync } from "../../utils/opsSync";
import { HowFleetOpsWorks } from "../../components/help/HowFleetOpsWorks";

const DEFAULT_OVERVIEW = {
  totalShipments: 0,
  activeShipments: 0,
  deliveredShipments: 0,
  delayedShipments: 0,
  allTimeTotalShipments: 0,
  allTimeActiveShipments: 0,
  allTimeDeliveredShipments: 0,
  allTimeDelayedShipments: 0,
  totalVehicles: 0,
  availableVehicles: 0,
  vehiclesUnderMaintenance: 0,
  totalDrivers: 0,
  availableDrivers: 0,
  activeRoutes: 0,
  completedRoutes: 0,
  plannedRoutes: 0,
  avgVehicleUtilization: 0,
  avgWeightUtilizationPct: 0,
  avgVolumeUtilizationPct: 0,
  resolvedRangeLabel: "Today",
  shipmentsToday: 0,
  shipmentsInTransit: 0,
  deliveriesCompletedToday: 0,
  delayedDeliveries: 0,
  periodShipments: 0,
  periodDeliveries: 0,
  routeOnTimeRatePct: 0,
  pendingApprovalsCount: 0,
  pendingDriverRegistrations: 0,
  pendingDispatcherRegistrations: 0,
  recentShipments: [],
  recentDeliveries: [],
  delayedAlerts: [],
  recentActivity: [],
  pendingActions: [],
  shipmentActivityData: [],
  shipmentStatusDistribution: {},
  monthlyDeliveriesData: [],
  vehicleUtilizationData: [],
  driverPerformanceData: [],
  routePerformanceData: []
};

export const AdminDashboard = () => {
  const { hasRole } = useAuth();
  const isAdmin = hasRole("ADMIN");
  const navigate = useNavigate();

  const [dateRange, setDateRange] = useState("week");
  const [customFrom, setCustomFrom] = useState("");
  const [customTo, setCustomTo] = useState("");
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [overview, setOverview] = useState(null);
  const [maintenanceVehicles, setMaintenanceVehicles] = useState([]);
  const [availableDriversList, setAvailableDriversList] = useState([]);
  const [assistantOpen, setAssistantOpen] = useState(false);
  const [streamStatus, setStreamStatus] = useState("standby");
  const [lastSyncedAt, setLastSyncedAt] = useState(null);
  const [syncNonce, setSyncNonce] = useState(0);

  const [selectedChartId, setSelectedChartId] = useState(null);
  const rootRef = useRef(null);
  const savedScrollTopRef = useRef(0);
  const shouldRestoreScrollRef = useRef(false);
  const syncDebounceRef = useRef(null);

  const fetchDashboardData = useCallback(
    async ({ silent = false } = {}) => {
      if (dateRange === "custom" && (!customFrom || !customTo)) {
        return;
      }

      if (silent) {
        setRefreshing(true);
      } else {
        setLoading(true);
      }

      try {
        const rangeParams =
          dateRange === "custom" ? { from: customFrom, to: customTo } : {};
        const [overviewData, vehicles, drivers] = await Promise.all([
          dashboardService.getOverview(dateRange, rangeParams).catch(() => null),
          vehicleService.getAll({ status: "UNDER_MAINTENANCE" }).catch(() => []),
          driverService.getAll({ status: "AVAILABLE" }).catch(() => [])
        ]);

        setOverview(overviewData || DEFAULT_OVERVIEW);
        setMaintenanceVehicles(vehicles || []);
        setAvailableDriversList(drivers || []);
        setLastSyncedAt(new Date());
      } catch (err) {
        console.error("Error fetching dashboard:", err);
      } finally {
        setLoading(false);
        setRefreshing(false);
      }
    },
    [dateRange, customFrom, customTo]
  );

  useEffect(() => {
    fetchDashboardData();
  }, [fetchDashboardData]);

  useEffect(() => {
    const unsubscribe = subscribeOpsSync(
      () => {
        if (syncDebounceRef.current) {
          clearTimeout(syncDebounceRef.current);
        }
        syncDebounceRef.current = window.setTimeout(() => {
          setSyncNonce((prev) => prev + 1);
          fetchDashboardData({ silent: true });
        }, 350);
      },
      (status) => setStreamStatus(status)
    );

    return () => {
      if (syncDebounceRef.current) clearTimeout(syncDebounceRef.current);
      unsubscribe();
    };
  }, [fetchDashboardData]);

  const getScrollContainer = () => rootRef.current?.closest("main") || null;

  const handleSelectChart = useCallback((chartId) => {
    const container = getScrollContainer();
    savedScrollTopRef.current = container ? container.scrollTop : window.scrollY;
    setSelectedChartId(chartId);
    requestAnimationFrame(() => {
      const target = getScrollContainer();
      if (target) {
        target.scrollTop = 0;
      } else if (typeof window.scrollTo === "function") {
        window.scrollTo(0, 0);
      }
    });
  }, []);

  const handleCloseExpandedChart = useCallback(() => {
    shouldRestoreScrollRef.current = true;
    setSelectedChartId(null);
  }, []);

  useLayoutEffect(() => {
    if (!selectedChartId && shouldRestoreScrollRef.current) {
      shouldRestoreScrollRef.current = false;
      requestAnimationFrame(() => {
        const container = getScrollContainer();
        if (container) {
          container.scrollTop = savedScrollTopRef.current;
        } else if (typeof window.scrollTo === "function") {
          window.scrollTo(0, savedScrollTopRef.current);
        }
      });
    }
  }, [selectedChartId]);

  if (loading && !overview) {
    return <LoadingSpinner fullPage message="Loading FleetOps live operations telemetry..." />;
  }

  const rawDist = overview?.shipmentStatusDistribution;
  const statusPieData = Array.isArray(rawDist)
    ? rawDist
    : rawDist && typeof rawDist === "object"
    ? Object.entries(rawDist)
        .filter(([, count]) => Number(count) > 0)
        .map(([status, count]) => ({ status: status.replaceAll("_", " "), count: Number(count) }))
    : [];
  const statusPieTotal = statusPieData.reduce((sum, item) => sum + Number(item.count || 0), 0);

  const shipmentActivityData = Array.isArray(overview?.shipmentActivityData)
    ? overview.shipmentActivityData
    : [];

  const deliveryTrendsData = Array.isArray(overview?.monthlyDeliveriesData)
    ? overview.monthlyDeliveriesData
    : [];

  const vehicleChartData = Array.isArray(overview?.vehicleUtilizationData)
    ? overview.vehicleUtilizationData
    : [];

  const driverPerformanceData = Array.isArray(overview?.driverPerformanceData)
    ? overview.driverPerformanceData
    : [];

  const routePerformanceData = Array.isArray(overview?.routePerformanceData)
    ? overview.routePerformanceData
    : [];

  const recentActivity = Array.isArray(overview?.recentActivity)
    ? overview.recentActivity
    : [];

  const pendingActions = Array.isArray(overview?.pendingActions)
    ? overview.pendingActions
    : [];

  const topKpis = [
    {
      title: "Total Shipments",
      value: overview?.allTimeTotalShipments ?? overview?.totalShipments ?? 0,
      icon: Package,
      color: "blue",
      subtitle: "All registered consignments",
      onClick: () => navigate("/shipments")
    },
    {
      title: "Active Shipments",
      value: overview?.allTimeActiveShipments ?? overview?.activeShipments ?? 0,
      icon: TrendingUp,
      color: "indigo",
      subtitle: "Assigned & in transit",
      onClick: () => navigate("/shipments")
    },
    {
      title: "Delivered Shipments",
      value: overview?.allTimeDeliveredShipments ?? overview?.deliveredShipments ?? 0,
      icon: CheckCircle2,
      color: "emerald",
      subtitle: "Completed shipments",
      onClick: () => navigate("/deliveries")
    },
    {
      title: "Delayed Alerts",
      value: overview?.allTimeDelayedShipments ?? overview?.delayedShipments ?? 0,
      icon: AlertTriangle,
      color: "rose",
      subtitle: "Require attention",
      onClick: () => navigate("/shipments")
    },
    {
      title: "Total Vehicles",
      value: overview?.totalVehicles ?? 0,
      icon: Truck,
      color: "slate",
      subtitle: "Registered fleet units",
      onClick: () => navigate("/fleet")
    },
    {
      title: "Available Vehicles",
      value: overview?.availableVehicles ?? 0,
      icon: CheckCircle2,
      color: "emerald",
      subtitle: "Free & dispatch-ready",
      onClick: () => navigate("/fleet")
    },
    {
      title: "Total Drivers",
      value: overview?.totalDrivers ?? 0,
      icon: Users,
      color: "blue",
      subtitle: "Onboarded fleet drivers",
      onClick: () => navigate("/drivers")
    },
    {
      title: "Available Drivers",
      value: overview?.availableDrivers ?? 0,
      icon: UserCheck,
      color: "indigo",
      subtitle: "Ready for assignment",
      onClick: () => navigate("/drivers")
    },
    {
      title: "Active Routes",
      value: overview?.activeRoutes ?? 0,
      icon: Navigation,
      color: "purple",
      subtitle: `${overview?.plannedRoutes ?? 0} planned \u2022 ${overview?.completedRoutes ?? 0} completed`,
      onClick: () => navigate("/routes")
    },
    {
      title: "Average Fleet Capacity",
      value: `${overview?.avgVehicleUtilization ?? 0}%`,
      icon: Gauge,
      color: "amber",
      subtitle: `Wt ${overview?.avgWeightUtilizationPct ?? 0}% \u2022 Vol ${overview?.avgVolumeUtilizationPct ?? 0}%`,
      onClick: () => navigate("/fleet")
    }
  ];

  const getSeverityBadgeStyle = (severity) => {
    switch ((severity || "").toUpperCase()) {
      case "CRITICAL":
        return "bg-rose-50 border-rose-300 text-rose-900";
      case "HIGH":
        return "bg-rose-50 border-rose-200 text-rose-800";
      case "WARNING":
      case "MEDIUM":
        return "bg-amber-50 border-amber-200 text-amber-800";
      default:
        return "bg-blue-50 border-blue-200 text-blue-800";
    }
  };

  return (
    <div ref={rootRef}>
      {selectedChartId ? (
        <ExpandedChartView
          chartId={selectedChartId}
          overview={overview}
          availableDriversList={availableDriversList}
          initialDateRange={dateRange}
          onClose={handleCloseExpandedChart}
        />
      ) : (
        <div className="space-y-6">
          {/* Header & Controls */}
          <div className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-4 sm:p-5">
            <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2.5">
                  <h2 className="text-xl sm:text-2xl font-bold text-slate-900 tracking-tight break-words">
                    {isAdmin ? "Enterprise Operations Control Center" : "Dispatch Operations Dashboard"}
                  </h2>
                  <span
                    className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-semibold border ${
                      streamStatus === "live"
                        ? "bg-emerald-50 text-emerald-700 border-emerald-200"
                        : "bg-slate-100 text-slate-600 border-slate-200"
                    }`}
                  >
                    <Radio className={`w-3 h-3 ${streamStatus === "live" ? "text-emerald-500 animate-pulse" : "text-slate-400"}`} />
                    {streamStatus === "live" ? "Live Sync" : "Connected"}
                  </span>
                </div>
                <p className="text-xs sm:text-sm text-slate-500 mt-1">
                  Real-time telemetry across shipments, fleet capacity, routes, and fulfillment.
                  {lastSyncedAt && (
                    <span className="ml-2 text-slate-400">
                      Synced {lastSyncedAt.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" })}
                    </span>
                  )}
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2 sm:gap-2.5">
                <button
                  type="button"
                  onClick={() => fetchDashboardData({ silent: true })}
                  disabled={refreshing}
                  className="px-3 py-2 min-h-[38px] bg-white hover:bg-slate-50 border border-slate-200 text-slate-700 rounded-xl text-xs font-semibold transition-all flex items-center gap-1.5 disabled:opacity-60"
                  title="Refresh live operational metrics"
                >
                  <RefreshCw className={`w-3.5 h-3.5 ${refreshing ? "animate-spin text-blue-600" : ""}`} />
                  <span>Refresh</span>
                </button>

                <button
                  type="button"
                  onClick={() => setAssistantOpen(true)}
                  className="px-3.5 py-2 min-h-[38px] bg-gradient-to-r from-blue-600 to-indigo-600 hover:from-blue-700 hover:to-indigo-700 text-white rounded-xl text-xs font-bold shadow-sm shadow-blue-500/20 transition-all flex items-center gap-1.5"
                >
                  <Sparkles className="w-3.5 h-3.5" />
                  <span>Ask AI Assistant</span>
                </button>

                <div className="flex flex-wrap bg-slate-100 p-1 rounded-xl text-xs font-semibold border border-slate-200/70 max-w-full">
                  {[
                    { key: "today", label: "Today" },
                    { key: "week", label: "This Week" },
                    { key: "month", label: "This Month" },
                    { key: "custom", label: "Custom" }
                  ].map((tab) => (
                    <button
                      key={tab.key}
                      type="button"
                      onClick={() => setDateRange(tab.key)}
                      className={`px-2.5 sm:px-3 py-1.5 min-h-[34px] rounded-lg transition-all ${
                        dateRange === tab.key
                          ? "bg-white text-slate-900 shadow-sm"
                          : "text-slate-600 hover:text-slate-900"
                      }`}
                    >
                      {tab.label}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            {dateRange === "custom" && (
              <div className="mt-4 pt-3.5 border-t border-slate-100 flex flex-wrap items-center gap-3 text-xs">
                <span className="font-semibold text-slate-600 flex items-center gap-1.5">
                  <Calendar className="w-3.5 h-3.5 text-blue-600" />
                  Custom Range:
                </span>
                <label className="flex items-center gap-1.5 text-slate-600">
                  <span>From</span>
                  <input
                    type="date"
                    aria-label="Custom start date"
                    value={customFrom}
                    onChange={(e) => setCustomFrom(e.target.value)}
                    className="px-2.5 py-1.5 rounded-lg border border-slate-200 text-slate-800 bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/30"
                  />
                </label>
                <label className="flex items-center gap-1.5 text-slate-600">
                  <span>To</span>
                  <input
                    type="date"
                    aria-label="Custom end date"
                    value={customTo}
                    onChange={(e) => setCustomTo(e.target.value)}
                    className="px-2.5 py-1.5 rounded-lg border border-slate-200 text-slate-800 bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/30"
                  />
                </label>
              </div>
            )}
          </div>

          {/* TOP 10 KPI CARDS (Strict 5-column x 2-row grid on desktop, adapts on mobile/tablet) */}
          <section aria-label="Primary Fleet KPIs" data-testid="top-kpi-grid">
            <div className="grid grid-cols-1 min-[420px]:grid-cols-2 md:grid-cols-3 xl:grid-cols-5 gap-3 sm:gap-4">
              {topKpis.map((kpi) => (
                <div
                  key={kpi.title}
                  onClick={kpi.onClick}
                  className="cursor-pointer transition-transform hover:-translate-y-0.5"
                >
                  <StatCard
                    title={kpi.title}
                    value={kpi.value}
                    icon={kpi.icon}
                    color={kpi.color}
                    subtitle={kpi.subtitle}
                  />
                </div>
              ))}
            </div>
          </section>

          {/* HOW FLEETOPS WORKS — GUIDED WORKFLOW SEQUENCE */}
          <HowFleetOpsWorks overview={overview} isAdmin={isAdmin} />

          {/* SECTION 1: OPERATIONS OVERVIEW */}
          <section className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-4 sm:p-5 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100">
              <div className="min-w-0">
                <h3 className="text-base font-bold text-slate-900">Operations Overview</h3>
                <p className="text-xs text-slate-500">
                  Live daily dispatch pulse and selected-period summary ({overview?.resolvedRangeLabel || "Today"})
                </p>
              </div>
              <span className="px-2.5 py-1 rounded-lg bg-slate-100 text-slate-700 text-[11px] font-semibold shrink-0">
                Period: {overview?.resolvedRangeLabel || dateRange.toUpperCase()}
              </span>
            </div>

            <div className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-6 gap-2.5 sm:gap-3">
              <div className="p-3.5 rounded-xl bg-slate-50/90 border border-slate-200/70">
                <p className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider">Shipments Today</p>
                <p className="text-xl font-bold text-slate-900 mt-1">{overview?.shipmentsToday ?? 0}</p>
                <p className="text-[11px] text-slate-500 mt-0.5">Created today</p>
              </div>
              <div className="p-3.5 rounded-xl bg-blue-50/60 border border-blue-100">
                <p className="text-[11px] font-semibold text-blue-700 uppercase tracking-wider">In Transit Now</p>
                <p className="text-xl font-bold text-blue-900 mt-1">{overview?.shipmentsInTransit ?? 0}</p>
                <p className="text-[11px] text-blue-700/80 mt-0.5">Moving / out for drop</p>
              </div>
              <div className="p-3.5 rounded-xl bg-emerald-50/60 border border-emerald-100">
                <p className="text-[11px] font-semibold text-emerald-700 uppercase tracking-wider">Delivered Today</p>
                <p className="text-xl font-bold text-emerald-900 mt-1">{overview?.deliveriesCompletedToday ?? 0}</p>
                <p className="text-[11px] text-emerald-700/80 mt-0.5">Confirmed completions</p>
              </div>
              <div className="p-3.5 rounded-xl bg-rose-50/60 border border-rose-100">
                <p className="text-[11px] font-semibold text-rose-700 uppercase tracking-wider">Delayed / Failed</p>
                <p className="text-xl font-bold text-rose-900 mt-1">{overview?.delayedDeliveries ?? 0}</p>
                <p className="text-[11px] text-rose-700/80 mt-0.5">Active exceptions</p>
              </div>
              <div className="p-3.5 rounded-xl bg-indigo-50/60 border border-indigo-100">
                <p className="text-[11px] font-semibold text-indigo-700 uppercase tracking-wider">Period Shipments</p>
                <p className="text-xl font-bold text-indigo-900 mt-1">{overview?.periodShipments ?? overview?.totalShipments ?? 0}</p>
                <p className="text-[11px] text-indigo-700/80 mt-0.5">Within selected window</p>
              </div>
              <div className="p-3.5 rounded-xl bg-slate-50/90 border border-slate-200/70">
                <p className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider">Period Deliveries</p>
                <p className="text-xl font-bold text-slate-900 mt-1">{overview?.periodDeliveries ?? overview?.deliveredShipments ?? 0}</p>
                <p className="text-[11px] text-slate-500 mt-0.5">Completed in window</p>
              </div>
            </div>

            {isAdmin && (overview?.pendingApprovalsCount ?? 0) > 0 && (
              <div className="flex flex-wrap items-center justify-between gap-3 p-3.5 rounded-xl bg-amber-50 border border-amber-200">
                <div className="flex items-center gap-2.5 text-xs text-amber-900">
                  <ShieldAlert className="w-4 h-4 text-amber-600 shrink-0" />
                  <span>
                    <strong>{overview.pendingApprovalsCount} user registration(s)</strong> pending review (
                    {overview.pendingDriverRegistrations ?? 0} Drivers, {overview.pendingDispatcherRegistrations ?? 0} Dispatchers).
                  </span>
                </div>
                <button
                  type="button"
                  onClick={() => navigate("/users")}
                  className="px-3 py-1.5 rounded-lg bg-amber-600 hover:bg-amber-700 text-white text-xs font-semibold transition-colors"
                >
                  Review Registrations
                </button>
              </div>
            )}

            {!isAdmin && <DispatcherWorkloadSummaryCard />}
          </section>

          {/* SECTION 2: SHIPMENT ANALYTICS */}
          <section className="space-y-2.5">
            <div>
              <h3 className="text-base font-bold text-slate-900">Shipment Analytics</h3>
              <p className="text-xs text-slate-500">Dispatch volume trajectory and lifecycle status distribution</p>
            </div>
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 sm:gap-5">
              <InteractiveChartCard
                chartId="shipment-activity"
                title="Shipment Activity Trend"
                subtitle="Daily dispatch creation, completed deliveries, and exceptions"
                badge={`${overview?.resolvedRangeLabel || "Period"}`}
                badgeTone="slate"
                heightClass="h-[210px]"
                onSelect={handleSelectChart}
              >
                {shipmentActivityData.length > 0 ? (
                  <ResponsiveContainer width="100%" height="100%" minWidth={0}>
                    <LineChart data={shipmentActivityData} margin={{ top: 6, right: 10, left: -18, bottom: 0 }}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                      <XAxis dataKey="day" stroke="#94A3B8" fontSize={11} tickLine={false} axisLine={false} />
                      <YAxis stroke="#94A3B8" fontSize={11} tickLine={false} axisLine={false} allowDecimals={false} />
                      <Tooltip
                        contentStyle={{ backgroundColor: "#fff", borderRadius: "12px", border: "1px solid #E2E8F0", fontSize: "12px" }}
                      />
                      <Legend wrapperStyle={{ fontSize: "11px", paddingTop: "2px" }} />
                      <Line type="monotone" dataKey="shipments" name="Shipments" stroke="#2563EB" strokeWidth={2.25} dot={{ r: 3 }} />
                      <Line type="monotone" dataKey="delivered" name="Delivered" stroke="#10B981" strokeWidth={2.25} dot={{ r: 3 }} />
                      <Line type="monotone" dataKey="exceptions" name="Delayed / Failed" stroke="#F59E0B" strokeWidth={2} dot={{ r: 2.5 }} />
                    </LineChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-full flex items-center justify-center text-xs text-slate-400">
                    No shipment activity available for this period.
                  </div>
                )}
              </InteractiveChartCard>

              <InteractiveChartCard
                chartId="shipment-status"
                title="Shipment Status Distribution"
                subtitle="Current lifecycle breakdown across consignments"
                badge={`${statusPieTotal} Total`}
                badgeTone="blue"
                heightClass="h-[210px]"
                onSelect={handleSelectChart}
              >
                {statusPieData.length > 0 ? (
                  <ResponsiveContainer width="100%" height="100%" minWidth={0}>
                    <PieChart>
                      <Pie
                        data={statusPieData}
                        cx="50%"
                        cy="44%"
                        innerRadius="42%"
                        outerRadius="68%"
                        paddingAngle={3}
                        dataKey="count"
                        nameKey="status"
                      >
                        {statusPieData.map((_, index) => (
                          <Cell key={`cell-${index}`} fill={PIE_COLORS[index % PIE_COLORS.length]} />
                        ))}
                      </Pie>
                      <Tooltip
                        contentStyle={{ backgroundColor: "#fff", borderRadius: "12px", border: "1px solid #E2E8F0", fontSize: "12px" }}
                      />
                      <Legend wrapperStyle={{ fontSize: "11px", paddingTop: "0px" }} />
                    </PieChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-full flex items-center justify-center text-xs text-slate-400">
                    No shipment status records available for this period.
                  </div>
                )}
              </InteractiveChartCard>
            </div>
          </section>

          {/* SECTION 3: FLEET & DELIVERY ANALYTICS */}
          <section className="space-y-2.5">
            <div>
              <h3 className="text-base font-bold text-slate-900">Fleet &amp; Delivery Analytics</h3>
              <p className="text-xs text-slate-500">Vehicle weight vs. volume capacity load and monthly fulfillment throughput</p>
            </div>
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 sm:gap-5">
              <InteractiveChartCard
                chartId="vehicle-utilization"
                title="Vehicle Capacity Utilization"
                subtitle="Weight (%) and Volume (%) utilization across fleet units"
                badge={`Avg ${overview?.avgVehicleUtilization ?? 0}%`}
                badgeTone="amber"
                heightClass="h-[210px]"
                onSelect={handleSelectChart}
              >
                {vehicleChartData.length > 0 ? (
                  <ResponsiveContainer width="100%" height="100%" minWidth={0}>
                    <BarChart data={vehicleChartData.slice(0, 8)} barGap={4} margin={{ top: 6, right: 10, left: -14, bottom: 0 }}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                      <XAxis dataKey="regNumber" stroke="#94A3B8" fontSize={10} tickLine={false} axisLine={false} />
                      <YAxis domain={[0, 100]} stroke="#94A3B8" fontSize={10} tickLine={false} axisLine={false} unit="%" />
                      <Tooltip
                        contentStyle={{ backgroundColor: "#fff", borderRadius: "12px", border: "1px solid #E2E8F0", fontSize: "12px" }}
                      />
                      <Legend wrapperStyle={{ fontSize: "11px", paddingTop: "2px" }} />
                      <Bar dataKey="utilizationPct" name="Weight (%)" fill="#3B82F6" radius={[4, 4, 0, 0]} maxBarSize={22} />
                      <Bar dataKey="volumeUtilizationPct" name="Volume (%)" fill="#06B6D4" radius={[4, 4, 0, 0]} maxBarSize={22} />
                    </BarChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-full flex items-center justify-center text-xs text-slate-400">
                    No fleet vehicles registered.
                  </div>
                )}
              </InteractiveChartCard>

              <InteractiveChartCard
                chartId="monthly-deliveries"
                title="Monthly Deliveries Completed"
                subtitle="Six-month fulfilled delivery progression"
                badge="6-Month Trend"
                badgeTone="emerald"
                heightClass="h-[210px]"
                onSelect={handleSelectChart}
              >
                {deliveryTrendsData.length > 0 ? (
                  <ResponsiveContainer width="100%" height="100%" minWidth={0}>
                    <BarChart data={deliveryTrendsData} margin={{ top: 6, right: 10, left: -18, bottom: 0 }}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                      <XAxis dataKey="month" stroke="#94A3B8" fontSize={11} tickLine={false} axisLine={false} />
                      <YAxis stroke="#94A3B8" fontSize={11} tickLine={false} axisLine={false} allowDecimals={false} />
                      <Tooltip
                        contentStyle={{ backgroundColor: "#fff", borderRadius: "12px", border: "1px solid #E2E8F0", fontSize: "12px" }}
                      />
                      <Bar dataKey="count" name="Deliveries Completed" fill="#10B981" radius={[5, 5, 0, 0]} maxBarSize={34} />
                    </BarChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-full flex items-center justify-center text-xs text-slate-400">
                    No completed deliveries logged over the past 6 months.
                  </div>
                )}
              </InteractiveChartCard>
            </div>
          </section>

          {/* SECTION 4: ROUTE & DRIVER PERFORMANCE */}
          <section className="space-y-2.5">
            <div>
              <h3 className="text-base font-bold text-slate-900">Route &amp; Driver Performance</h3>
              <p className="text-xs text-slate-500">Schedule adherence across active/completed corridors and driver fulfillment counts</p>
            </div>
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 sm:gap-5">
              <InteractiveChartCard
                chartId="route-performance"
                title="Route Performance Overview"
                subtitle={`On-time rate: ${overview?.routeOnTimeRatePct ?? 0}% \u2022 ${overview?.activeRoutes ?? 0} active \u2022 ${overview?.completedRoutes ?? 0} completed`}
                badge={`${overview?.routeOnTimeRatePct ?? 0}% On-Time`}
                badgeTone="indigo"
                heightClass="h-[210px]"
                onSelect={handleSelectChart}
              >
                {routePerformanceData.length > 0 ? (
                  <ResponsiveContainer width="100%" height="100%" minWidth={0}>
                    <BarChart data={routePerformanceData.slice(0, 8)} margin={{ top: 6, right: 10, left: -18, bottom: 0 }}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                      <XAxis dataKey="routeName" stroke="#94A3B8" fontSize={10} tickLine={false} axisLine={false} />
                      <YAxis stroke="#94A3B8" fontSize={10} tickLine={false} axisLine={false} />
                      <Tooltip
                        contentStyle={{ backgroundColor: "#fff", borderRadius: "12px", border: "1px solid #E2E8F0", fontSize: "12px" }}
                      />
                      <Legend wrapperStyle={{ fontSize: "11px", paddingTop: "2px" }} />
                      <Bar dataKey="onTime" name="On-Time (%)" fill="#6366F1" radius={[4, 4, 0, 0]} maxBarSize={22} />
                      <Bar dataKey="distance" name="Distance (km)" fill="#10B981" radius={[4, 4, 0, 0]} maxBarSize={22} />
                    </BarChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-full flex items-center justify-center text-xs text-slate-400">
                    No route execution data available.
                  </div>
                )}
              </InteractiveChartCard>

              <InteractiveChartCard
                chartId="driver-performance"
                title="Driver Performance Breakdown"
                subtitle="Total vs. successful deliveries per driver (ratings shown only when recorded)"
                badge={`${overview?.totalDrivers ?? 0} Drivers`}
                badgeTone="emerald"
                heightClass="h-[245px] sm:h-[210px]"
                onSelect={handleSelectChart}
              >
                {driverPerformanceData.length > 0 ? (
                  <div className="h-full flex flex-col justify-between gap-1.5">
                    <div className="flex-1 min-h-0">
                      <ResponsiveContainer width="100%" height="100%" minWidth={0}>
                        <BarChart data={driverPerformanceData.slice(0, 7)} margin={{ top: 4, right: 8, left: -18, bottom: 0 }}>
                          <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
                          <XAxis dataKey="name" stroke="#94A3B8" fontSize={10} tickLine={false} axisLine={false} />
                          <YAxis stroke="#94A3B8" fontSize={10} tickLine={false} axisLine={false} allowDecimals={false} />
                          <Tooltip
                            contentStyle={{ backgroundColor: "#fff", borderRadius: "12px", border: "1px solid #E2E8F0", fontSize: "12px" }}
                          />
                          <Bar dataKey="deliveries" name="Deliveries" fill="#3B82F6" radius={[4, 4, 0, 0]} maxBarSize={20} />
                          <Bar dataKey="successful" name="Successful" fill="#10B981" radius={[4, 4, 0, 0]} maxBarSize={20} />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                    <div className="grid grid-cols-1 min-[420px]:grid-cols-3 gap-1.5 pt-1.5 border-t border-slate-100 shrink-0">
                      {driverPerformanceData.slice(0, 3).map((d) => (
                        <div key={d.driverId || d.name} className="px-2.5 py-1.5 rounded-lg bg-slate-50 border border-slate-100 text-[11px] flex items-center justify-between gap-1">
                          <span className="font-semibold text-slate-700 truncate">{d.fullName || d.name}</span>
                          {Number(d.rating) > 0 ? (
                            <span className="inline-flex items-center gap-0.5 font-bold text-amber-600 shrink-0">
                              <Star className="w-3 h-3 fill-amber-500 text-amber-500" />
                              {(Number(d.rating) > 5 ? Number(d.rating) / 20 : Number(d.rating)).toFixed(1)}
                            </span>
                          ) : (
                            <span className="text-slate-400 shrink-0">{d.deliveries ?? 0} trips</span>
                          )}
                        </div>
                      ))}
                    </div>
                  </div>
                ) : (
                  <div className="h-full flex items-center justify-center text-xs text-slate-400">
                    No driver fulfillment metrics recorded.
                  </div>
                )}
              </InteractiveChartCard>
            </div>
          </section>

          {/* SECTION 5 & 6: RECENT ACTIVITY + PENDING OPERATIONAL ACTIONS */}
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
            {/* Section 5: Recent Operational Activity */}
            <section className="lg:col-span-7 bg-white rounded-2xl border border-slate-200/80 shadow-sm overflow-hidden min-w-0">
              <div className="p-4 sm:p-5 border-b border-slate-100 flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2 min-w-0">
                  <Activity className="w-4 h-4 text-blue-600 shrink-0" />
                  <div className="min-w-0">
                    <h3 className="text-sm font-bold text-slate-900">Recent Operational Activity</h3>
                    <p className="text-xs text-slate-500">Latest audit events, dispatch updates, and deliveries</p>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => navigate("/audit-logs")}
                  className="text-xs font-semibold text-blue-600 hover:text-blue-700 flex items-center gap-1 py-1.5 px-2 rounded-lg hover:bg-blue-50 shrink-0"
                >
                  <span>Full Log</span>
                  <ChevronRight className="w-3.5 h-3.5" />
                </button>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="bg-slate-50 text-slate-500 uppercase tracking-wider text-[11px] font-semibold">
                    <tr>
                      <th className="px-4 py-3">Event</th>
                      <th className="px-4 py-3">Details</th>
                      <th className="px-4 py-3">Actor</th>
                      <th className="px-4 py-3 text-right">Time</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {recentActivity.length > 0 ? (
                      recentActivity.slice(0, 8).map((item) => (
                        <tr
                          key={item.id}
                          onClick={() => item.targetUrl && navigate(item.targetUrl)}
                          className={`hover:bg-slate-50/80 transition-colors ${item.targetUrl ? "cursor-pointer" : ""}`}
                        >
                          <td className="px-4 py-3 whitespace-nowrap">
                            <span className="font-mono font-bold text-blue-700 block">{item.relatedId || item.id}</span>
                            <span className="text-[10px] font-semibold text-slate-500">{item.eventType || item.entityType}</span>
                          </td>
                          <td className="px-4 py-3 text-slate-700 max-w-xs truncate">{item.description}</td>
                          <td className="px-4 py-3 text-slate-600 whitespace-nowrap">{item.actor || "System"}</td>
                          <td className="px-4 py-3 text-right text-slate-500 whitespace-nowrap">
                            {item.timestamp
                              ? new Date(item.timestamp).toLocaleString([], {
                                  month: "short",
                                  day: "numeric",
                                  hour: "2-digit",
                                  minute: "2-digit"
                                })
                              : "Recent"}
                          </td>
                        </tr>
                      ))
                    ) : (
                      <tr>
                        <td colSpan={4} className="px-4 py-8 text-center text-slate-400">
                          No recent operational activity recorded.
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </section>

            {/* Section 6: Pending Operational Actions */}
            <section className="lg:col-span-5 bg-white rounded-2xl border border-slate-200/80 shadow-sm p-5 flex flex-col justify-between gap-4">
              <div>
                <div className="flex items-center justify-between pb-3 border-b border-slate-100">
                  <div className="flex items-center gap-2">
                    <Clock className="w-4 h-4 text-amber-600" />
                    <div>
                      <h3 className="text-sm font-bold text-slate-900">Pending Operational Actions</h3>
                      <p className="text-xs text-slate-500">Real-time queues requiring coordinator intervention</p>
                    </div>
                  </div>
                  <span className="px-2 py-0.5 rounded-full text-[11px] font-bold bg-slate-100 text-slate-700">
                    {pendingActions.length}
                  </span>
                </div>

                <div className="mt-4 space-y-2.5">
                  {pendingActions.length > 0 ? (
                    pendingActions.map((action) => (
                      <button
                        key={action.id}
                        type="button"
                        onClick={() => navigate(action.targetUrl || "/shipments")}
                        className={`w-full text-left p-3.5 rounded-xl border transition-all hover:shadow-sm flex items-start justify-between gap-3 ${getSeverityBadgeStyle(action.severity)}`}
                      >
                        <div className="space-y-0.5">
                          <div className="flex items-center gap-2">
                            <span className="font-bold text-xs">{action.title}</span>
                            <span className="px-1.5 py-0.5 rounded bg-white/80 text-[10px] font-bold">
                              {action.count}
                            </span>
                          </div>
                          <p className="text-[11px] opacity-90">{action.description}</p>
                        </div>
                        <ChevronRight className="w-4 h-4 shrink-0 mt-0.5 opacity-75" />
                      </button>
                    ))
                  ) : (
                    <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-200 text-xs text-emerald-800 flex items-center gap-2.5">
                      <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
                      <span>All operational queues are clear. No unassigned routes or delayed alerts pending.</span>
                    </div>
                  )}
                </div>
              </div>

              {/* Compact Quick Status Footer (Maintenance & Ready Drivers) */}
              <div className="grid grid-cols-2 gap-3 pt-3 border-t border-slate-100 text-xs">
                <button
                  type="button"
                  onClick={() => navigate("/fleet")}
                  className="p-2.5 rounded-xl bg-amber-50/70 border border-amber-200/80 text-left hover:bg-amber-50 transition-colors"
                >
                  <div className="flex items-center gap-1.5 text-amber-800 font-semibold">
                    <Wrench className="w-3.5 h-3.5" />
                    <span>Maintenance ({maintenanceVehicles.length})</span>
                  </div>
                  <p className="text-[11px] text-amber-700 mt-0.5 truncate">
                    {maintenanceVehicles[0]?.registrationNumber || "All fleet units operational"}
                  </p>
                </button>
                <button
                  type="button"
                  onClick={() => navigate("/drivers")}
                  className="p-2.5 rounded-xl bg-emerald-50/70 border border-emerald-200/80 text-left hover:bg-emerald-50 transition-colors"
                >
                  <div className="flex items-center gap-1.5 text-emerald-800 font-semibold">
                    <UserCheck className="w-3.5 h-3.5" />
                    <span>Ready Drivers ({availableDriversList.length})</span>
                  </div>
                  <p className="text-[11px] text-emerald-700 mt-0.5 truncate">
                    {availableDriversList[0]?.name || "No unassigned drivers"}
                  </p>
                </button>
              </div>
            </section>
          </div>

          {/* Compact AI Executive Report Summary (Admin Only) */}
          {isAdmin && <ReportSummaryCard dateRange={dateRange} syncNonce={syncNonce} />}
        </div>
      )}

      <OperationsAssistantModal isOpen={assistantOpen} onClose={() => setAssistantOpen(false)} />
    </div>
  );
};
