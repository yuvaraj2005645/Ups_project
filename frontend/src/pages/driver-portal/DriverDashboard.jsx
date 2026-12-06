import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Truck,
  CheckCircle2,
  Clock,
  Package,
  Navigation,
  ArrowRight,
  Sparkles,
  Map,
  MapPin,
  RefreshCw,
  Play,
  ShieldCheck,
  AlertOctagon,
  Gauge,
  AlertTriangle,
  Bell,
  Phone,
  FileCheck,
  ExternalLink
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext";
import { driverService } from "../../services/driverService";
import { aiService } from "../../services/aiService";
import { StatusBadge } from "../../components/StatusBadge";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { formatDate, formatDateTime, formatDistance, formatDuration, formatStatus } from "../../utils/formatters";
import { subscribeOpsSync } from "../../utils/opsSync";
import { buildGoogleMapsUrl } from "../../utils/routeRouting";
import { DriverDayPlannerModal } from "../../components/ai/DriverDayPlannerModal";
import { DriverSafetyCard } from "../../components/ai/DriverSafetyCard";
import { OperationsAssistantModal } from "../../components/ai/OperationsAssistantModal";
import { PreTripInspectionModal } from "../../components/driver/PreTripInspectionModal";
import { BreakdownReportModal } from "../../components/driver/BreakdownReportModal";
import { TripLogModal } from "../../components/driver/TripLogModal";

const DriverRouteMap = lazy(() => import("../../components/driver/DriverRouteMap"));

export const DriverDashboard = () => {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { success, error } = useToast();
  const [dashboard, setDashboard] = useState(null);
  const [latestInspection, setLatestInspection] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [startingRouteId, setStartingRouteId] = useState(null);
  const [dayPlannerOpen, setDayPlannerOpen] = useState(false);
  const [dayPlanData, setDayPlanData] = useState(null);
  const [loadingPlan, setLoadingPlan] = useState(false);
  const [assistantOpen, setAssistantOpen] = useState(false);
  const [inspectionOpen, setInspectionOpen] = useState(false);
  const [breakdownOpen, setBreakdownOpen] = useState(false);
  const [tripLogOpen, setTripLogOpen] = useState(false);

  const fetchDashboard = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    else setRefreshing(true);
    try {
      const [data, inspections] = await Promise.all([
        driverService.getDashboard(),
        driverService.getMyInspections().catch(() => [])
      ]);
      setDashboard(data);
      setLatestInspection(Array.isArray(inspections) && inspections.length > 0 ? inspections[0] : null);
    } catch (err) {
      if (!silent) {
        error("Sync Error", err.response?.data?.message || "Could not load driver dashboard.");
      }
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [error]);

  useEffect(() => {
    fetchDashboard(false);
    const unsubscribe = subscribeOpsSync(() => fetchDashboard(true), undefined, "/driver/stream");
    const interval = setInterval(() => fetchDashboard(true), 30000);
    return () => {
      unsubscribe();
      clearInterval(interval);
    };
  }, [fetchDashboard]);

  const handleOpenDayPlanner = async () => {
    setLoadingPlan(true);
    setDayPlannerOpen(true);
    try {
      const plan = await aiService.getDayPlan(dashboard?.driver?.id);
      setDayPlanData(plan);
    } catch (err) {
      error("Planner Error", err.response?.data?.message || "Could not generate day plan.");
    } finally {
      setLoadingPlan(false);
    }
  };

  const handleStartRoute = async (routeId) => {
    setStartingRouteId(routeId);
    try {
      await driverService.updateMyRouteStatus(routeId, "ACTIVE");
      success("Route Started", "Your route is now active.");
      await fetchDashboard(true);
    } catch (err) {
      error("Error", err.response?.data?.message || "Failed to start route.");
    } finally {
      setStartingRouteId(null);
    }
  };

  const driver = dashboard?.driver || null;
  const vehicle = dashboard?.vehicle || null;
  const assignedRoutes = useMemo(() => dashboard?.assignedRoutes || [], [dashboard]);
  const route =
    dashboard?.activeRoute ||
    assignedRoutes.find((r) => r.status === "ACTIVE") ||
    assignedRoutes.find((r) => r.status === "PLANNED") ||
    assignedRoutes[0] ||
    null;

  const allDeliveries = useMemo(() => dashboard?.deliveries || [], [dashboard]);
  const activeDeliveries = useMemo(
    () => allDeliveries.filter((d) => !["DELIVERED", "FAILED", "RETURNED"].includes(d.status)),
    [allDeliveries]
  );

  const stops = route?.stops || [];
  const routeShipmentsById = useMemo(
    () => Object.fromEntries((route?.shipments || []).map((s) => [s.id, s])),
    [route]
  );

  const nextStop = dashboard?.nextStop || stops.find((s) => s.status === "ARRIVED" || s.status === "PENDING") || null;
  const nextShipment = nextStop?.shipmentId ? routeShipmentsById[nextStop.shipmentId] : null;
  const nextDelivery = useMemo(() => {
    if (nextShipment?.deliveryId) {
      return allDeliveries.find((d) => d.id === nextShipment.deliveryId) || activeDeliveries[0] || null;
    }
    return activeDeliveries[0] || null;
  }, [nextShipment, allDeliveries, activeDeliveries]);

  if (loading) {
    return <LoadingSpinner fullPage message="Connecting to driver manifest & telemetry..." />;
  }

  const completedDeliveries = dashboard?.completedDeliveriesCount ?? allDeliveries.filter((d) => d.status === "DELIVERED").length;
  const pendingDeliveries = dashboard?.pendingDeliveriesCount ?? activeDeliveries.length;
  const failedDeliveries = dashboard?.failedDeliveriesCount ?? allDeliveries.filter((d) => d.status === "FAILED" || d.status === "RETURNED").length;
  const assignedRoutesCount = dashboard?.assignedRoutesCount ?? assignedRoutes.length;
  const assignedShipmentsCount = dashboard?.assignedShipmentsCount ?? allDeliveries.length;
  const verificationStatus = dashboard?.verificationStatus || "VERIFIED";
  const recentUpdates = dashboard?.recentUpdates || [];

  const completedStopsCount = stops.filter((s) => s.status === "COMPLETED").length;
  const remainingStopsCount = stops.filter((s) => s.status === "PENDING" || s.status === "ARRIVED").length;
  const remainingFraction = stops.length > 0 ? remainingStopsCount / stops.length : 1;
  const remainingDurationMin = route?.estimatedDurationMin ? Math.round(route.estimatedDurationMin * remainingFraction) : 0;

  const todayStr = new Date().toLocaleDateString("en-CA");
  const todayScheduledCount = allDeliveries.filter((d) => !d.scheduledDate || d.scheduledDate === todayStr).length;
  const delayedCount = (route?.shipments || []).filter((s) => s.status === "DELAYED").length;

  return (
    <div className="space-y-6 max-w-5xl mx-auto">
      {/* Welcome Banner */}
      <div className="bg-slate-900 text-white rounded-3xl p-5 sm:p-7 relative overflow-hidden shadow-lg">
        <div className="absolute right-0 top-0 translate-x-8 -translate-y-8 w-64 h-64 bg-emerald-500/20 rounded-full blur-3xl pointer-events-none" />
        <div className="relative z-10 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="min-w-0">
            <div className="flex items-center space-x-2">
              <span className="w-2.5 h-2.5 rounded-full bg-emerald-400 animate-pulse shrink-0" />
              <span className="text-xs font-bold tracking-wider uppercase text-emerald-400">
                {driver?.status ? `Driver Shift • ${formatStatus(driver.status)}` : "Driver Operations Workspace"}
              </span>
            </div>
            <h2 className="text-xl sm:text-2xl font-bold mt-1 truncate">Hello, {driver?.name || user?.name}!</h2>
            <p className="text-xs text-slate-300 mt-1 max-w-md">
              You have {assignedRoutesCount} active route(s) and {pendingDeliveries} pending drop(s) on your manifest.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => fetchDashboard(true)}
              aria-label="Refresh Manifest"
              className="min-w-[40px] min-h-[40px] flex items-center justify-center bg-white/10 hover:bg-white/20 text-white rounded-xl border border-white/20 transition-all"
              title="Refresh Manifest"
            >
              <RefreshCw className={`w-4 h-4 ${refreshing ? "animate-spin" : ""}`} />
            </button>
            <button
              type="button"
              onClick={() => setAssistantOpen(true)}
              className="px-3.5 py-2.5 min-h-[40px] bg-blue-600/90 hover:bg-blue-700 text-white rounded-xl text-xs font-semibold shadow-md shadow-blue-500/20 transition-all flex items-center space-x-2"
            >
              <Sparkles className="w-4 h-4 text-blue-200 shrink-0" />
              <span>AI Assistant</span>
            </button>
            <button
              type="button"
              onClick={handleOpenDayPlanner}
              className="px-3.5 py-2.5 min-h-[40px] bg-white/10 hover:bg-white/20 text-white rounded-xl text-xs font-semibold backdrop-blur-sm border border-white/20 transition-all flex items-center space-x-2"
            >
              <Sparkles className="w-4 h-4 text-emerald-400 shrink-0" />
              <span>AI Day Planner</span>
            </button>
            <button
              type="button"
              onClick={() => navigate(route ? `/driver/route?routeId=${encodeURIComponent(route.id)}` : "/driver/route")}
              className="px-4 py-2.5 min-h-[40px] bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-semibold shadow-md shadow-emerald-600/20 transition-all flex items-center space-x-2"
            >
              <span>Open Route Center</span>
              <ArrowRight className="w-4 h-4 shrink-0" />
            </button>
          </div>
        </div>
      </div>

      {/* Onboarding / Verification Status Banner */}
      {verificationStatus && verificationStatus !== "VERIFIED" && (
        <div
          className={`p-4 rounded-2xl border flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs ${
            verificationStatus === "REJECTED"
              ? "bg-rose-50 border-rose-200 text-rose-900"
              : "bg-amber-50 border-amber-200 text-amber-900"
          }`}
        >
          <div className="flex items-start gap-2.5">
            <AlertTriangle className="w-5 h-5 shrink-0 mt-0.5" />
            <div>
              <p className="font-bold">
                {verificationStatus === "PROFILE_INCOMPLETE"
                  ? "Complete Your Driver Verification Profile"
                  : verificationStatus === "PENDING_VERIFICATION"
                  ? "Driver Verification Pending Admin Approval"
                  : "Driver Verification Rejected"}
              </p>
              <p className="mt-0.5 opacity-90">
                {verificationStatus === "PROFILE_INCOMPLETE"
                  ? "Submit your commercial license details and verification document before accepting dispatch routes."
                  : verificationStatus === "PENDING_VERIFICATION"
                  ? "Your submitted credentials are under review by FleetOps Admin."
                  : "Your verification was rejected. Please update your license details and resubmit."}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate("/driver/complete-profile")}
            className="px-4 py-2 min-h-[38px] bg-slate-900 hover:bg-slate-800 text-white font-semibold rounded-xl shrink-0"
          >
            {verificationStatus === "PENDING_VERIFICATION" ? "View Credentials" : "Complete Verification"}
          </button>
        </div>
      )}

      {/* Top 4 KPI Cards */}
      <div className="grid grid-cols-1 min-[360px]:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-3 sm:space-x-4 min-w-0">
          <div className="p-3 rounded-xl bg-indigo-50 text-indigo-600 shrink-0"><Map className="w-6 h-6" /></div>
          <div className="min-w-0">
            <h3 className="text-xl sm:text-2xl font-bold text-slate-900">{assignedRoutesCount}</h3>
            <p className="text-xs text-slate-400 mt-0.5 truncate">Assigned Routes</p>
          </div>
        </div>
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-3 sm:space-x-4 min-w-0">
          <div className="p-3 rounded-xl bg-blue-50 text-primary shrink-0"><Package className="w-6 h-6" /></div>
          <div className="min-w-0">
            <h3 className="text-xl sm:text-2xl font-bold text-slate-900">{assignedShipmentsCount}</h3>
            <p className="text-xs text-slate-400 mt-0.5 truncate">Assigned Shipments</p>
          </div>
        </div>
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-3 sm:space-x-4 min-w-0">
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-600 shrink-0"><CheckCircle2 className="w-6 h-6" /></div>
          <div className="min-w-0">
            <h3 className="text-xl sm:text-2xl font-bold text-slate-900">{completedDeliveries}</h3>
            <p className="text-xs text-slate-400 mt-0.5 truncate">Completed Deliveries</p>
          </div>
        </div>
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-3 sm:space-x-4 min-w-0">
          <div className="p-3 rounded-xl bg-amber-50 text-amber-600 shrink-0"><Clock className="w-6 h-6" /></div>
          <div className="min-w-0">
            <h3 className="text-xl sm:text-2xl font-bold text-slate-900">{pendingDeliveries}</h3>
            <p className="text-xs text-slate-400 mt-0.5 truncate">Pending Deliveries</p>
          </div>
        </div>
      </div>

      {/* Today's Delivery Overview & Next Delivery */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        {/* Today's Delivery Overview */}
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-4 sm:p-5 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <Clock className="w-4 h-4 text-emerald-600 shrink-0" />
              <span>Today's Delivery Overview</span>
            </h3>
            <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-slate-100 text-slate-700">
              Priority: {dashboard?.todaysPriority || "STANDARD"}
            </span>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs">
            <div className="p-3 rounded-xl bg-slate-50 border border-slate-100">
              <p className="text-[11px] text-slate-400">Scheduled</p>
              <p className="text-lg font-extrabold text-slate-900 mt-0.5">{todayScheduledCount}</p>
            </div>
            <div className="p-3 rounded-xl bg-emerald-50/70 border border-emerald-100">
              <p className="text-[11px] text-emerald-700">Completed</p>
              <p className="text-lg font-extrabold text-emerald-800 mt-0.5">{completedDeliveries}</p>
            </div>
            <div className="p-3 rounded-xl bg-amber-50/70 border border-amber-100">
              <p className="text-[11px] text-amber-700">Pending</p>
              <p className="text-lg font-extrabold text-amber-800 mt-0.5">{pendingDeliveries}</p>
            </div>
            <div className="p-3 rounded-xl bg-rose-50/70 border border-rose-100">
              <p className="text-[11px] text-rose-700">Delayed / Failed</p>
              <p className="text-lg font-extrabold text-rose-800 mt-0.5">{delayedCount + failedDeliveries}</p>
            </div>
          </div>
          <div className="flex flex-wrap items-center justify-between gap-2 pt-1 text-xs text-slate-600">
            <span>Next Delivery Deadline:</span>
            <span className="font-bold text-slate-900">{formatDate(dashboard?.upcomingDeadline)}</span>
          </div>
        </div>

        {/* Next Delivery Card */}
        <div className="bg-white rounded-2xl border border-emerald-200 shadow-sm p-4 sm:p-5 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <Navigation className="w-4 h-4 text-emerald-600 shrink-0" />
              <span>Next Scheduled Delivery</span>
            </h3>
            {nextShipment?.priority && <StatusBadge status={nextShipment.priority} />}
          </div>
          {nextStop || nextDelivery ? (
            <div className="space-y-3 text-xs">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div className="min-w-0">
                  <p className="font-bold text-sm text-slate-900 break-words">
                    {nextShipment?.customerName || nextDelivery?.customerName || nextDelivery?.receiverName || "Recipient Drop"}
                  </p>
                  <p className="font-mono text-[11px] text-blue-600 mt-0.5 break-all">
                    {nextStop?.shipmentId || nextDelivery?.shipmentId || nextDelivery?.id}
                  </p>
                </div>
                {nextDelivery?.status && <StatusBadge status={nextDelivery.status} />}
              </div>
              <p className="text-slate-600 flex items-start gap-1.5 break-words">
                <MapPin className="w-3.5 h-3.5 text-slate-400 shrink-0 mt-0.5" />
                <span>{nextStop?.address || nextDelivery?.destinationAddress || "Destination not set"}</span>
              </p>
              <div className="flex flex-wrap items-center gap-3 text-[11px] text-slate-500">
                <span>ETA / Scheduled: <strong>{nextStop?.estimatedArrival || formatDate(nextDelivery?.scheduledDate)}</strong></span>
                {(nextShipment?.customerPhone || nextDelivery?.receiverPhone) && (
                  <a
                    href={`tel:${nextShipment?.customerPhone || nextDelivery?.receiverPhone}`}
                    className="inline-flex items-center gap-1 text-emerald-700 font-semibold hover:underline"
                  >
                    <Phone className="w-3 h-3" />
                    <span>{nextShipment?.customerPhone || nextDelivery?.receiverPhone}</span>
                  </a>
                )}
              </div>
              <div className="flex flex-wrap items-center gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => navigate(route ? `/driver/navigate?routeId=${encodeURIComponent(route.id)}` : "/driver/navigate")}
                  className="px-3.5 py-2 min-h-[36px] rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-semibold inline-flex items-center gap-1.5"
                >
                  <Navigation className="w-3.5 h-3.5" />
                  <span>Navigate</span>
                </button>
                <a
                  href={buildGoogleMapsUrl({
                    lat: nextStop?.lat,
                    lng: nextStop?.lng,
                    address: nextStop?.address || nextDelivery?.destinationAddress
                  })}
                  target="_blank"
                  rel="noreferrer"
                  className="px-3 py-2 min-h-[36px] rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 font-semibold inline-flex items-center gap-1.5"
                >
                  <ExternalLink className="w-3.5 h-3.5" />
                  <span>Google Maps</span>
                </a>
                {nextDelivery?.status === "OUT_FOR_DELIVERY" && (
                  <button
                    type="button"
                    onClick={() => navigate(`/driver/pod/${nextDelivery.id}`)}
                    className="px-3 py-2 min-h-[36px] rounded-xl bg-blue-600 hover:bg-blue-700 text-white font-semibold inline-flex items-center gap-1.5"
                  >
                    <FileCheck className="w-3.5 h-3.5" />
                    <span>Submit e-POD</span>
                  </button>
                )}
              </div>
            </div>
          ) : (
            <div className="py-6 text-center text-xs text-slate-400">
              All scheduled drops are completed or awaiting dispatch assignment.
            </div>
          )}
        </div>
      </div>

      {/* Quick Operations Bar */}
      <div className="bg-white rounded-2xl border border-slate-200 p-4 shadow-sm flex flex-wrap items-center justify-between gap-3">
        <div className="text-xs text-slate-500">
          <span className="font-bold text-slate-800">Field Actions:</span> Log pre-trip checks, trip odometer/fuel, or emergency alerts directly to Dispatch.
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setInspectionOpen(true)}
            className="px-3 py-2 min-h-[38px] bg-emerald-50 hover:bg-emerald-100 text-emerald-700 border border-emerald-200 rounded-xl text-xs font-semibold flex items-center gap-1.5"
          >
            <ShieldCheck className="w-3.5 h-3.5" />
            <span>Pre-Trip Inspection</span>
          </button>
          <button
            type="button"
            onClick={() => setTripLogOpen(true)}
            className="px-3 py-2 min-h-[38px] bg-blue-50 hover:bg-blue-100 text-blue-700 border border-blue-200 rounded-xl text-xs font-semibold flex items-center gap-1.5"
          >
            <Gauge className="w-3.5 h-3.5" />
            <span>Trip & Fuel Log</span>
          </button>
          <button
            type="button"
            onClick={() => setBreakdownOpen(true)}
            className="px-3 py-2 min-h-[38px] bg-rose-50 hover:bg-rose-100 text-rose-700 border border-rose-200 rounded-xl text-xs font-semibold flex items-center gap-1.5"
          >
            <AlertOctagon className="w-3.5 h-3.5" />
            <span>Report Breakdown</span>
          </button>
        </div>
      </div>

      {/* Driver Safety & Fatigue Monitor */}
      <DriverSafetyCard driverId={driver?.id} />

      {/* Current Route Summary & Map */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="space-y-4">
          {/* Current Route Progress Summary */}
          <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm space-y-3">
            <div className="flex items-center justify-between gap-2 pb-2.5 border-b border-slate-100">
              <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
                <Map className="w-4 h-4 text-emerald-600 shrink-0" />
                <span>Current Route</span>
              </h3>
              {route?.status && <StatusBadge status={route.status} />}
            </div>
            {route ? (
              <div className="space-y-3 text-xs">
                <div>
                  <p className="font-bold text-slate-900 break-words">{route.name}</p>
                  <p className="font-mono text-[11px] text-slate-400 break-all">{route.id}</p>
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <div className="p-2.5 rounded-xl bg-slate-50">
                    <span className="text-[11px] text-slate-400 block">Stops Done</span>
                    <span className="font-bold text-slate-900">{completedStopsCount} / {stops.length}</span>
                  </div>
                  <div className="p-2.5 rounded-xl bg-slate-50">
                    <span className="text-[11px] text-slate-400 block">Remaining</span>
                    <span className="font-bold text-amber-700">{remainingStopsCount} stops</span>
                  </div>
                  <div className="p-2.5 rounded-xl bg-slate-50">
                    <span className="text-[11px] text-slate-400 block">Est. Distance</span>
                    <span className="font-bold text-slate-900">{formatDistance(route.totalDistanceKm)}</span>
                  </div>
                  <div className="p-2.5 rounded-xl bg-slate-50">
                    <span className="text-[11px] text-slate-400 block">Est. Remaining</span>
                    <span className="font-bold text-slate-900">{formatDuration(remainingDurationMin)}</span>
                  </div>
                </div>
                <div className="flex flex-wrap gap-2 pt-1">
                  {route.status === "PLANNED" && (
                    <button
                      type="button"
                      disabled={startingRouteId === route.id}
                      onClick={() => handleStartRoute(route.id)}
                      className="flex-1 px-3 py-2 min-h-[36px] bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl font-semibold inline-flex items-center justify-center gap-1.5 disabled:opacity-50"
                    >
                      <Play className="w-3.5 h-3.5" />
                      <span>Start Route</span>
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => navigate(`/driver/route?routeId=${encodeURIComponent(route.id)}`)}
                    className="flex-1 px-3 py-2 min-h-[36px] border border-slate-200 hover:bg-slate-50 text-slate-700 rounded-xl font-semibold"
                  >
                    Manage Stops
                  </button>
                </div>
              </div>
            ) : (
              <p className="text-xs text-slate-400 italic py-4 text-center">No active or planned route assigned.</p>
            )}
          </div>

          {/* Safety & Assigned Vehicle Card */}
          <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm space-y-3">
            <div className="flex items-center justify-between gap-2 pb-2.5 border-b border-slate-100">
              <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
                <Truck className="w-4 h-4 text-primary shrink-0" />
                <span>Safety & Vehicle</span>
              </h3>
              {latestInspection?.overallStatus && (
                <StatusBadge status={latestInspection.overallStatus} />
              )}
            </div>
            {vehicle ? (
              <div className="space-y-2.5 text-xs">
                <div className="p-3 bg-slate-50 rounded-xl flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <span className="text-[11px] text-slate-400 block uppercase">Vehicle Plate</span>
                    <span className="font-mono font-extrabold text-slate-900 text-sm break-all">{vehicle.registrationNumber}</span>
                  </div>
                  <StatusBadge status={vehicle.status} />
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <div className="p-2.5 bg-slate-50 rounded-xl min-w-0">
                    <span className="text-[11px] text-slate-400 block">Model</span>
                    <span className="font-semibold text-slate-800 break-words">{vehicle.manufacturer} {vehicle.model}</span>
                  </div>
                  <div className="p-2.5 bg-slate-50 rounded-xl">
                    <span className="text-[11px] text-slate-400 block">Assigned Load</span>
                    <span className="font-bold text-slate-800">{vehicle.currentWeightKg || 0} / {vehicle.maxWeightKg} kg</span>
                  </div>
                </div>
                <div className="p-2.5 bg-slate-50 rounded-xl flex items-center justify-between gap-2">
                  <span className="text-slate-500">Pre-Trip Inspection</span>
                  <span className="font-semibold text-slate-800">
                    {latestInspection ? formatDateTime(latestInspection.inspectedAt) : "Not submitted"}
                  </span>
                </div>
              </div>
            ) : (
              <p className="text-xs text-slate-400 italic py-4 text-center">No vehicle assigned to your shift.</p>
            )}
          </div>
        </div>

        {/* Right: Lazy-loaded OSRM Route Map */}
        <div className="lg:col-span-2 bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden flex flex-col">
          <div className="p-4 border-b border-slate-100 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm min-w-0">
              <Navigation className="w-4 h-4 text-emerald-600 shrink-0" />
              <span className="truncate">{route ? route.name : "Transit Corridor Map"}</span>
            </div>
            {route && (
              <button
                type="button"
                onClick={() => navigate(`/driver/navigate?routeId=${encodeURIComponent(route.id)}`)}
                className="px-3 py-1.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold inline-flex items-center gap-1.5"
              >
                <Navigation className="w-3.5 h-3.5" />
                <span>Start Navigation</span>
              </button>
            )}
          </div>
          <Suspense fallback={<div className="h-72 lg:h-96 bg-slate-100 animate-pulse flex items-center justify-center text-xs text-slate-400">Initializing route map...</div>}>
            <DriverRouteMap
              route={route}
              stops={stops}
              heightClass="h-72 lg:h-[360px]"
            />
          </Suspense>
          <div className="p-3 border-t border-slate-100 bg-slate-50/70 flex flex-wrap items-center gap-x-4 gap-y-1 text-[11px] text-slate-500">
            <span><span className="inline-block w-2.5 h-2.5 rounded-full bg-[#0F172A] mr-1" />Origin Hub</span>
            <span><span className="inline-block w-2.5 h-2.5 rounded-full bg-[#F59E0B] mr-1" />Next / Arrived Stop</span>
            <span><span className="inline-block w-2.5 h-2.5 rounded-full bg-[#2563EB] mr-1" />Pending</span>
            <span><span className="inline-block w-2.5 h-2.5 rounded-full bg-[#10B981] mr-1" />Completed</span>
          </div>
        </div>
      </div>

      {/* Recent Driver Activity & Notifications + Active Deliveries Manifest Queue */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="p-4 sm:p-5 border-b border-slate-100 flex items-center justify-between">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <Bell className="w-4 h-4 text-emerald-600 shrink-0" />
              <span>Driver Activity</span>
            </h3>
            <button
              type="button"
              onClick={() => navigate("/driver/notifications")}
              className="text-xs font-semibold text-primary hover:underline"
            >
              All Alerts
            </button>
          </div>
          <div className="divide-y divide-slate-100">
            {recentUpdates.length > 0 ? (
              recentUpdates.slice(0, 5).map((n) => (
                <div key={n.id} className="p-3.5 text-xs space-y-0.5 hover:bg-slate-50">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold text-slate-800 truncate">{n.title}</span>
                    {!n.read && <span className="w-2 h-2 rounded-full bg-blue-500 shrink-0" />}
                  </div>
                  <p className="text-slate-600 line-clamp-2 break-words">{n.message}</p>
                  <p className="text-[10px] text-slate-400">{formatDateTime(n.createdAt)}</p>
                </div>
              ))
            ) : (
              <div className="p-8 text-center text-xs text-slate-400">No recent dispatch updates.</div>
            )}
          </div>
        </div>

        <div className="lg:col-span-2 bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="p-4 sm:p-5 border-b border-slate-100 flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-sm font-bold text-slate-900">Active Delivery Manifest Queue</h3>
            <span className="text-xs text-slate-400">{activeDeliveries.length} Pending Packages</span>
          </div>
          <div className="divide-y divide-slate-100">
            {activeDeliveries.length > 0 ? (
              activeDeliveries.map((d, index) => (
                <div
                  key={d.id}
                  className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 hover:bg-slate-50 transition-colors"
                >
                  <div className="flex items-start space-x-3 min-w-0">
                    <div className="w-6 h-6 rounded-full bg-slate-100 text-slate-700 flex items-center justify-center font-bold text-xs shrink-0 mt-0.5">
                      {index + 1}
                    </div>
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-bold text-xs text-slate-900 break-words">
                          {d.customerName || d.receiverName || "Recipient Drop"}
                        </span>
                        <StatusBadge status={d.status} type="delivery" />
                      </div>
                      <p className="text-xs text-slate-600 mt-0.5 break-words">{d.destinationAddress}</p>
                      <span className="text-[11px] text-slate-400">
                        {d.shipmentId ? `${d.shipmentId} • ` : ""}{d.destinationCity || formatDate(d.scheduledDate)}
                      </span>
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2 self-start sm:self-auto shrink-0">
                    {d.status === "OUT_FOR_DELIVERY" ? (
                      <button
                        type="button"
                        onClick={() => navigate(`/driver/pod/${d.id}`)}
                        className="px-3.5 py-2 min-h-[36px] bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-lg shadow-sm transition-colors flex items-center space-x-1"
                      >
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        <span>Submit e-POD</span>
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => navigate(`/driver/update-status?shipmentId=${encodeURIComponent(d.shipmentId || "")}`)}
                        className="px-3.5 py-2 min-h-[36px] bg-blue-600 hover:bg-blue-700 text-white text-xs font-semibold rounded-lg shadow-sm transition-colors flex items-center space-x-1"
                      >
                        <RefreshCw className="w-3.5 h-3.5" />
                        <span>Update Status</span>
                      </button>
                    )}
                  </div>
                </div>
              ))
            ) : (
              <div className="p-8 text-center text-xs text-slate-400">
                No active pending packages on your manifest right now.
              </div>
            )}
          </div>
        </div>
      </div>

      <DriverDayPlannerModal
        isOpen={dayPlannerOpen}
        onClose={() => setDayPlannerOpen(false)}
        dayPlan={dayPlanData}
        loading={loadingPlan}
      />

      <OperationsAssistantModal
        isOpen={assistantOpen}
        onClose={() => setAssistantOpen(false)}
      />

      <PreTripInspectionModal
        isOpen={inspectionOpen}
        onClose={() => setInspectionOpen(false)}
        route={route}
        vehicleId={vehicle?.id}
        onSubmitted={() => fetchDashboard(true)}
      />

      <BreakdownReportModal
        isOpen={breakdownOpen}
        onClose={() => setBreakdownOpen(false)}
        route={route}
        vehicleId={vehicle?.id}
        onSubmitted={() => fetchDashboard(true)}
      />

      <TripLogModal
        isOpen={tripLogOpen}
        onClose={() => setTripLogOpen(false)}
        route={route}
        vehicleId={vehicle?.id}
        onSubmitted={() => fetchDashboard(true)}
      />
    </div>
  );
};
