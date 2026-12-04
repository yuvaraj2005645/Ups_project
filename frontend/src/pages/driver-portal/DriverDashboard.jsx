import { useState, useEffect, useCallback } from "react";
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
  Bell
} from "lucide-react";
import { MapContainer, TileLayer, Marker, Popup, Polyline } from "react-leaflet";
import L from "leaflet";
import { useAuth } from "../../contexts/AuthContext";
import { driverService } from "../../services/driverService";
import { aiService } from "../../services/aiService";
import { StatusBadge } from "../../components/StatusBadge";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { formatDate, formatDateTime } from "../../utils/formatters";
import { DriverDayPlannerModal } from "../../components/ai/DriverDayPlannerModal";
import { DriverSafetyCard } from "../../components/ai/DriverSafetyCard";
import { OperationsAssistantModal } from "../../components/ai/OperationsAssistantModal";
import { PreTripInspectionModal } from "../../components/driver/PreTripInspectionModal";
import { BreakdownReportModal } from "../../components/driver/BreakdownReportModal";
import { TripLogModal } from "../../components/driver/TripLogModal";

const createIcon = (color, label) =>
  L.divIcon({
    className: "custom-leaflet-pin",
    html: `<div style="
      background-color: ${color};
      color: white;
      width: 24px;
      height: 24px;
      border-radius: 50%;
      display: flex;
      align-items: center;
      justify-content: center;
      font-weight: bold;
      font-size: 10px;
      box-shadow: 0 2px 4px rgba(0,0,0,0.3);
      border: 2px solid white;
    ">${label}</div>`,
    iconSize: [24, 24],
    iconAnchor: [12, 12]
  });

export const DriverDashboard = () => {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { success, error } = useToast();
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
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
    try {
      const data = await driverService.getDashboard();
      setDashboard(data);
    } catch (err) {
      if (!silent) {
        error("Sync Error", err.response?.data?.message || "Could not load driver dashboard.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [error]);

  useEffect(() => {
    fetchDashboard(false);
    const onFocus = () => fetchDashboard(true);
    window.addEventListener("focus", onFocus);
    const interval = setInterval(() => fetchDashboard(true), 30000);
    return () => {
      window.removeEventListener("focus", onFocus);
      clearInterval(interval);
    };
  }, [fetchDashboard, user]);

  const handleOpenDayPlanner = async () => {
    setLoadingPlan(true);
    setDayPlannerOpen(true);
    try {
      const plan = await aiService.getDayPlan(dashboard?.driver?.id);
      setDayPlanData(plan);
    } catch (err) {
      console.error("Failed to load day plan:", err);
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

  if (loading) {
    return <LoadingSpinner fullPage message="Connecting to driver manifest & telemetry..." />;
  }

  const driver = dashboard?.driver || null;
  const vehicle = dashboard?.vehicle || null;
  const assignedRoutes = dashboard?.assignedRoutes || [];
  const route =
    dashboard?.activeRoute ||
    assignedRoutes.find((r) => r.status === "ACTIVE") ||
    assignedRoutes.find((r) => r.status === "PLANNED") ||
    assignedRoutes[0] ||
    null;
  const todayDeliveries = dashboard?.deliveries || [];

  const completedDeliveries = dashboard?.completedDeliveriesCount ?? todayDeliveries.filter((d) => d.status === "DELIVERED").length;
  const pendingDeliveries = dashboard?.pendingDeliveriesCount ?? Math.max(0, todayDeliveries.length - completedDeliveries);
  const assignedRoutesCount = dashboard?.assignedRoutesCount ?? assignedRoutes.length;
  const assignedShipmentsCount = dashboard?.assignedShipmentsCount ?? todayDeliveries.length;
  const verificationStatus = dashboard?.verificationStatus || "VERIFIED";
  const recentUpdates = dashboard?.recentUpdates || [];

  const stops = route?.stops || [];
  const hasOrigin = route && Number(route.originLat) !== 0 && Number(route.originLng) !== 0;
  const stopCoords = stops.filter((s) => Number(s.lat) !== 0 && Number(s.lng) !== 0).map((s) => [Number(s.lat), Number(s.lng)]);
  const routePoints = [
    ...(hasOrigin ? [[Number(route.originLat), Number(route.originLng)]] : []),
    ...stopCoords
  ];
  const defaultCoord = [13.0827, 80.2707];
  const mapCenter = routePoints[0] || defaultCoord;

  return (
    <div className="space-y-6 max-w-5xl mx-auto">
      {/* Welcome Banner */}
      <div className="bg-slate-900 text-white rounded-3xl p-6 sm:p-8 relative overflow-hidden shadow-lg">
        <div className="absolute right-0 top-0 translate-x-8 -translate-y-8 w-64 h-64 bg-primary/20 rounded-full blur-3xl pointer-events-none" />
        <div className="relative z-10 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <div className="flex items-center space-x-2">
              <span className="w-2.5 h-2.5 rounded-full bg-emerald-400 animate-pulse" />
              <span className="text-xs font-bold tracking-wider uppercase text-emerald-400">
                Driver Active Shift
              </span>
            </div>
            <h2 className="text-2xl font-bold mt-1">Hello, {driver?.name || user?.name}!</h2>
            <p className="text-xs text-slate-300 mt-1 max-w-md">
              You have {assignedRoutesCount} route(s) and {pendingDeliveries} pending drop(s) on your manifest.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2.5">
            <button
              onClick={() => fetchDashboard(false)}
              className="p-2.5 bg-white/10 hover:bg-white/20 text-white rounded-xl border border-white/20 transition-all"
              title="Refresh Manifest"
            >
              <RefreshCw className="w-4 h-4" />
            </button>
            <button
              onClick={() => setAssistantOpen(true)}
              className="px-4 py-2.5 bg-blue-600/90 hover:bg-blue-700 text-white rounded-xl text-xs font-semibold shadow-md shadow-blue-500/20 transition-all flex items-center space-x-2"
            >
              <Sparkles className="w-4 h-4 text-blue-200" />
              <span>Ask AI Assistant</span>
            </button>
            <button
              onClick={handleOpenDayPlanner}
              className="px-4 py-2.5 bg-white/10 hover:bg-white/20 text-white rounded-xl text-xs font-semibold backdrop-blur-sm border border-white/20 transition-all flex items-center space-x-2"
            >
              <Sparkles className="w-4 h-4 text-emerald-400" />
              <span>AI Day Planner</span>
            </button>
            <button
              onClick={() => navigate("/driver/route")}
              className="px-5 py-2.5 bg-primary hover:bg-primary-dark text-white rounded-xl text-xs font-semibold shadow-md shadow-blue-500/20 transition-all flex items-center space-x-2"
            >
              <span>View Route</span>
              <ArrowRight className="w-4 h-4" />
            </button>
          </div>
        </div>
      </div>

      {/* Onboarding / Verification Status Banner */}
      {verificationStatus && verificationStatus !== "VERIFIED" && (
        <div className={`p-4 rounded-2xl border flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs ${
          verificationStatus === "REJECTED"
            ? "bg-rose-50 border-rose-200 text-rose-900"
            : "bg-amber-50 border-amber-200 text-amber-900"
        }`}>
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
            className="px-4 py-2 bg-slate-900 hover:bg-slate-800 text-white font-semibold rounded-xl shrink-0"
          >
            {verificationStatus === "PENDING_VERIFICATION" ? "View Credentials" : "Complete Verification"}
          </button>
        </div>
      )}

      {/* Driver Operations Quick Actions & Summary */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="lg:col-span-2 bg-white rounded-2xl border border-slate-200 p-4 shadow-sm flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-3 text-xs">
            <div className="px-3 py-1.5 rounded-xl bg-slate-50 border border-slate-200">
              <span className="text-slate-400 mr-1.5">Priority:</span>
              <span className="font-bold text-slate-900">{dashboard?.todaysPriority || "STANDARD"}</span>
            </div>
            <div className="px-3 py-1.5 rounded-xl bg-slate-50 border border-slate-200">
              <span className="text-slate-400 mr-1.5">Next Deadline:</span>
              <span className="font-bold text-slate-900">{formatDate(dashboard?.upcomingDeadline)}</span>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setInspectionOpen(true)}
              className="px-3 py-2 bg-emerald-50 hover:bg-emerald-100 text-emerald-700 border border-emerald-200 rounded-xl text-xs font-semibold flex items-center gap-1.5"
            >
              <ShieldCheck className="w-3.5 h-3.5" />
              Pre-Trip Inspection
            </button>
            <button
              type="button"
              onClick={() => setTripLogOpen(true)}
              className="px-3 py-2 bg-blue-50 hover:bg-blue-100 text-blue-700 border border-blue-200 rounded-xl text-xs font-semibold flex items-center gap-1.5"
            >
              <Gauge className="w-3.5 h-3.5" />
              Trip & Fuel Log
            </button>
            <button
              type="button"
              onClick={() => setBreakdownOpen(true)}
              className="px-3 py-2 bg-rose-50 hover:bg-rose-100 text-rose-700 border border-rose-200 rounded-xl text-xs font-semibold flex items-center gap-1.5"
            >
              <AlertOctagon className="w-3.5 h-3.5" />
              Report Breakdown
            </button>
          </div>
        </div>

        <div className="bg-white rounded-2xl border border-slate-200 p-4 shadow-sm">
          <div className="flex items-center justify-between mb-2">
            <span className="text-xs font-bold text-slate-800 flex items-center gap-1.5">
              <Bell className="w-3.5 h-3.5 text-emerald-600" /> Recent Updates
            </span>
            <button
              type="button"
              onClick={() => navigate("/driver/notifications")}
              className="text-[11px] font-semibold text-blue-600 hover:underline"
            >
              View All
            </button>
          </div>
          {recentUpdates.length > 0 ? (
            <div className="space-y-1.5">
              {recentUpdates.slice(0, 2).map((n) => (
                <div key={n.id} className="text-[11px] text-slate-600 truncate">
                  <span className="font-semibold text-slate-800">{n.title}:</span> {n.message}
                  <span className="text-[10px] text-slate-400 ml-1">({formatDateTime(n.createdAt)})</span>
                </div>
              ))}
            </div>
          ) : (
            <p className="text-[11px] text-slate-400 italic">No recent dispatch updates.</p>
          )}
        </div>
      </div>

      {/* Driver Safety & Fatigue Monitor */}
      <DriverSafetyCard driverId={driver?.id} />

      {/* 4 Metrics Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 rounded-xl bg-indigo-50 text-indigo-600"><Map className="w-6 h-6" /></div>
          <div>
            <h3 className="text-2xl font-bold text-slate-900">{assignedRoutesCount}</h3>
            <p className="text-xs text-slate-400 mt-0.5">Assigned Routes</p>
          </div>
        </div>
        <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 rounded-xl bg-blue-50 text-primary"><Package className="w-6 h-6" /></div>
          <div>
            <h3 className="text-2xl font-bold text-slate-900">{assignedShipmentsCount}</h3>
            <p className="text-xs text-slate-400 mt-0.5">Assigned Shipments</p>
          </div>
        </div>
        <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-600"><CheckCircle2 className="w-6 h-6" /></div>
          <div>
            <h3 className="text-2xl font-bold text-slate-900">{completedDeliveries}</h3>
            <p className="text-xs text-slate-400 mt-0.5">Completed Drops</p>
          </div>
        </div>
        <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 rounded-xl bg-amber-50 text-amber-600"><Clock className="w-6 h-6" /></div>
          <div>
            <h3 className="text-2xl font-bold text-slate-900">{pendingDeliveries}</h3>
            <p className="text-xs text-slate-400 mt-0.5">Pending Deliveries</p>
          </div>
        </div>
      </div>

      {/* Assigned Route Summary Cards */}
      {assignedRoutes.length > 0 && (
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-5 space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2">
              <MapPin className="w-4 h-4 text-primary" />
              <span>Assigned Delivery Routes ({assignedRoutes.length})</span>
            </h3>
            <button
              onClick={() => navigate("/driver/route")}
              className="text-xs font-semibold text-primary hover:underline"
            >
              Open Full Route View
            </button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {assignedRoutes.map((r) => (
              <div key={r.id} className="p-4 rounded-xl border border-slate-200 bg-slate-50/60 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="flex items-center space-x-2">
                    <span className="font-mono text-xs font-bold text-slate-900">{r.id}</span>
                    <StatusBadge status={r.status} type="route" />
                  </div>
                  <p className="text-xs font-semibold text-slate-700 truncate mt-1">{r.name}</p>
                  <p className="text-[11px] text-slate-500 mt-0.5">
                    {r.originName || r.originAddress || "Hub"} &bull; {r.stops?.length || 0} stops &bull; {Number(r.totalDistanceKm || 0).toFixed(1)} km
                  </p>
                </div>
                <div className="flex items-center space-x-2 shrink-0">
                  {r.status === "PLANNED" && (
                    <button
                      disabled={startingRouteId === r.id}
                      onClick={() => handleStartRoute(r.id)}
                      className="px-3 py-1.5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg text-xs font-semibold flex items-center space-x-1 disabled:opacity-50"
                    >
                      <Play className="w-3 h-3" />
                      <span>Start</span>
                    </button>
                  )}
                  <button
                    onClick={() => navigate(`/driver/route?routeId=${encodeURIComponent(r.id)}`)}
                    className="px-3 py-1.5 bg-white border border-slate-200 hover:bg-slate-100 text-slate-700 rounded-lg text-xs font-semibold"
                  >
                    Details
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Vehicle Asset & Corridor Map */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Left: Assigned Vehicle Info */}
        <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
          <h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2 pb-3 border-b border-slate-100">
            <Truck className="w-4 h-4 text-primary" />
            <span>Assigned Vehicle Asset</span>
          </h3>
          {vehicle ? (
            <div className="space-y-3 text-xs">
              <div className="p-3.5 bg-slate-50 rounded-xl">
                <span className="text-[11px] text-slate-400 font-semibold block uppercase">License Plate</span>
                <span className="font-mono font-extrabold text-slate-900 text-sm mt-0.5 block">
                  {vehicle.registrationNumber}
                </span>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div className="p-3 bg-slate-50 rounded-xl">
                  <span className="text-[11px] text-slate-400 block">Chassis Model</span>
                  <span className="font-semibold text-slate-800">{vehicle.manufacturer} {vehicle.model}</span>
                </div>
                <div className="p-3 bg-slate-50 rounded-xl">
                  <span className="text-[11px] text-slate-400 block">Fuel Type</span>
                  <span className="font-semibold text-slate-800">{vehicle.fuelType}</span>
                </div>
              </div>
              <div className="p-3 bg-slate-50 rounded-xl">
                <span className="text-[11px] text-slate-400 block">Current Capacity Load</span>
                <span className="font-bold text-slate-800">
                  {vehicle.currentWeightKg || 0} / {vehicle.maxWeightKg} kg
                </span>
              </div>
            </div>
          ) : (
            <p className="text-xs text-slate-400 italic p-4 text-center">
              No vehicle assigned to your shift today.
            </p>
          )}
        </div>

        {/* Right: Route Trajectory Map */}
        <div className="lg:col-span-2 bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden flex flex-col">
          <div className="p-4 border-b border-slate-100 flex items-center justify-between">
            <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm">
              <Navigation className="w-4 h-4 text-primary" />
              <span>{route ? route.name : "Today's Transit Route Navigation"}</span>
            </div>
            {route && (
              <span className="text-xs font-semibold text-slate-500">
                {Number(route.totalDistanceKm || 0).toFixed(1)} km &bull; ~{Math.floor((route.estimatedDurationMin || 0) / 60)}h {(route.estimatedDurationMin || 0) % 60}m
              </span>
            )}
          </div>
          <div className="h-64 w-full flex-1">
            <MapContainer
              center={mapCenter}
              zoom={routePoints.length > 0 ? 8 : 6}
              scrollWheelZoom={false}
              className="h-full w-full"
            >
              <TileLayer
                attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
                url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
              />
              {hasOrigin && (
                <Marker position={[Number(route.originLat), Number(route.originLng)]} icon={createIcon("#10B981", "H")}>
                  <Popup>{route.originName || route.originAddress || "Origin Hub"}</Popup>
                </Marker>
              )}
              {stops
                .filter((s) => Number(s.lat) !== 0 && Number(s.lng) !== 0)
                .map((s, i) => (
                  <Marker
                    key={`${s.sequence}-${i}`}
                    position={[Number(s.lat), Number(s.lng)]}
                    icon={createIcon(s.status === "COMPLETED" ? "#10B981" : "#2563EB", String(s.sequence || i + 1))}
                  >
                    <Popup>
                      <div className="text-xs">
                        <p className="font-bold">Stop {s.sequence || i + 1}</p>
                        <p>{s.address}</p>
                        <p className="text-slate-500">{s.city}</p>
                      </div>
                    </Popup>
                  </Marker>
                ))}
              {routePoints.length > 1 && <Polyline positions={routePoints} color="#2563EB" weight={4} />}
            </MapContainer>
          </div>
        </div>
      </div>

      {/* Today's Active Deliveries Checklist */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="p-5 border-b border-slate-100 flex items-center justify-between">
          <h3 className="text-sm font-bold text-slate-900">Today's Delivery Manifest Queue</h3>
          <span className="text-xs text-slate-400">{todayDeliveries.length} Packages</span>
        </div>
        <div className="divide-y divide-slate-100">
          {todayDeliveries.length > 0 ? (
            todayDeliveries.map((d, index) => (
              <div
                key={d.id}
                className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 hover:bg-slate-50 transition-colors"
              >
                <div className="flex items-start space-x-3">
                  <div className="w-6 h-6 rounded-full bg-slate-100 text-slate-700 flex items-center justify-center font-bold text-xs shrink-0 mt-0.5">
                    {index + 1}
                  </div>
                  <div>
                    <div className="flex items-center space-x-2">
                      <span className="font-bold text-xs text-slate-900">{d.receiverName || "Recipient Drop"}</span>
                      <StatusBadge status={d.status} type="delivery" />
                    </div>
                    <p className="text-xs text-slate-600 mt-0.5">{d.destinationAddress}</p>
                    <span className="text-[11px] text-slate-400">{d.destinationCity}</span>
                  </div>
                </div>
                <div className="flex items-center space-x-2 self-end sm:self-auto">
                  {d.status !== "DELIVERED" && (
                    <button
                      onClick={() => navigate(`/driver/pod/${d.id}`)}
                      className="px-3.5 py-1.5 bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-lg shadow-sm transition-colors flex items-center space-x-1"
                    >
                      <CheckCircle2 className="w-3.5 h-3.5" />
                      <span>Complete Drop</span>
                    </button>
                  )}
                </div>
              </div>
            ))
          ) : (
            <div className="p-8 text-center text-xs text-slate-400">
              No packages assigned for today. Check with operations dispatch.
            </div>
          )}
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
