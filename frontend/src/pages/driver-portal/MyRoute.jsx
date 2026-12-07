import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
  Map,
  Navigation,
  CheckCircle2,
  MapPin,
  Truck,
  RefreshCw,
  ArrowRight,
  Play,
  Package,
  Phone,
  SkipForward,
  ShieldCheck,
  AlertOctagon,
  Gauge,
  AlertTriangle,
  ExternalLink,
  FileCheck,
  X,
  Crosshair
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { StatusBadge } from "../../components/StatusBadge";
import { useToast } from "../../components/Toast";
import { useGeolocation } from "../../hooks/useGeolocation";
import { subscribeOpsSync } from "../../utils/opsSync";
import { buildGoogleMapsUrl, haversineKm } from "../../utils/routeRouting";
import { formatDate, formatDateTime, formatDistance, formatDuration, formatStatus, getStatusColor } from "../../utils/formatters";
import { PreTripInspectionModal } from "../../components/driver/PreTripInspectionModal";
import { BreakdownReportModal } from "../../components/driver/BreakdownReportModal";
import { TripLogModal } from "../../components/driver/TripLogModal";
import { DeliveryExceptionModal } from "../../components/ai/DeliveryExceptionModal";

const DriverRouteMap = lazy(() => import("../../components/driver/DriverRouteMap"));

const stopColor = (status) => {
  if (status === "COMPLETED") return "#10B981";
  if (status === "ARRIVED") return "#F59E0B";
  if (status === "SKIPPED") return "#6B7280";
  return "#2563EB";
};

export const MyRoute = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const requestedRouteId = searchParams.get("routeId");
  const { error, success } = useToast();
  const { position, start: startGps } = useGeolocation();

  const [routes, setRoutes] = useState([]);
  const [selectedRouteId, setSelectedRouteId] = useState(requestedRouteId || null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [updatingAction, setUpdatingAction] = useState(null);
  const [inspectionOpen, setInspectionOpen] = useState(false);
  const [breakdownOpen, setBreakdownOpen] = useState(false);
  const [tripLogOpen, setTripLogOpen] = useState(false);
  const [exceptionShipmentId, setExceptionShipmentId] = useState(null);
  const [inspectedStop, setInspectedStop] = useState(null);
  const [recenterSignal, setRecenterSignal] = useState(0);

  const fetchRoutes = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    else setRefreshing(true);
    try {
      const list = await driverService.getMyRoutes();
      const normalized = Array.isArray(list) ? list : [];
      setRoutes(normalized);
      if (normalized.length > 0) {
        setSelectedRouteId((prev) => {
          if (requestedRouteId && normalized.some((r) => r.id === requestedRouteId)) {
            return requestedRouteId;
          }
          if (prev && normalized.some((r) => r.id === prev)) {
            return prev;
          }
          const preferred =
            normalized.find((r) => r.status === "ACTIVE") ||
            normalized.find((r) => r.status === "PLANNED") ||
            normalized[0];
          return preferred?.id || null;
        });
      } else {
        setSelectedRouteId(null);
      }
    } catch (err) {
      if (!silent) {
        error("Error", err.response?.data?.message || "Failed to load your assigned routes.");
      }
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [error, requestedRouteId]);

  useEffect(() => {
    fetchRoutes(false);
    const unsubscribe = subscribeOpsSync(() => fetchRoutes(true), undefined, "/driver/stream");
    const interval = setInterval(() => fetchRoutes(true), 30000);
    return () => {
      unsubscribe();
      clearInterval(interval);
    };
  }, [fetchRoutes]);

  const route = useMemo(
    () => routes.find((r) => r.id === selectedRouteId) || routes[0] || null,
    [routes, selectedRouteId]
  );

  const handleSelectRoute = (id) => {
    setSelectedRouteId(id);
    setSearchParams({ routeId: id }, { replace: true });
  };

  const handleRouteStatusChange = async (newStatus) => {
    if (!route) return;
    setUpdatingAction(`route-${newStatus}`);
    try {
      await driverService.updateMyRouteStatus(route.id, newStatus);
      success("Route Updated", `Route marked as ${formatStatus(newStatus)}.`);
      await fetchRoutes(true);
    } catch (err) {
      error("Route Action Blocked", err.response?.data?.message || "Could not update route status.");
    } finally {
      setUpdatingAction(null);
    }
  };

  const handleStopStatusChange = async (sequence, newStatus) => {
    if (!route) return;
    setUpdatingAction(`stop-${sequence}-${newStatus}`);
    try {
      await driverService.updateMyStopStatus(route.id, sequence, newStatus);
      success("Stop Updated", `Stop ${sequence} marked as ${formatStatus(newStatus)}.`);
      await fetchRoutes(true);
      setInspectedStop((prev) => (prev && prev.sequence === sequence ? { ...prev, status: newStatus } : prev));
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not update stop status.");
    } finally {
      setUpdatingAction(null);
    }
  };

  if (loading) return <LoadingSpinner fullPage message="Loading Route Execution Center..." />;

  if (!route) {
    return (
      <div className="max-w-5xl mx-auto space-y-6">
        <div className="flex items-center justify-between">
          <div>
            <h2 className="text-xl font-bold text-slate-900">Route Execution Center</h2>
            <p className="text-xs text-slate-500 mt-0.5">Your assigned delivery routes and stops.</p>
          </div>
          <button
            onClick={() => fetchRoutes(false)}
            aria-label="Refresh routes"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-12 sm:p-16 text-center">
          <Map className="w-10 h-10 text-slate-300 mx-auto mb-3" />
          <p className="text-sm font-semibold text-slate-500">No Assigned Route</p>
          <p className="text-xs text-slate-400 mt-1">You do not have an assigned route yet. Check with dispatch.</p>
        </div>
      </div>
    );
  }

  const stops = route.stops || [];
  const shipments = route.shipments || [];
  const shipmentById = Object.fromEntries(shipments.map((s) => [s.id, s]));

  const completedStops = stops.filter((s) => s.status === "COMPLETED").length;
  const skippedStops = stops.filter((s) => s.status === "SKIPPED").length;
  const remainingStops = stops.filter((s) => s.status === "PENDING" || s.status === "ARRIVED").length;
  const doneCount = completedStops + skippedStops;
  const progressPct = stops.length > 0 ? Math.round((doneCount / stops.length) * 100) : 0;

  const remainingFraction = stops.length > 0 ? remainingStops / stops.length : 1;
  const estRemainingKm = route.totalDistanceKm ? Math.round(route.totalDistanceKm * remainingFraction * 10) / 10 : 0;
  const estRemainingMin = route.estimatedDurationMin ? Math.round(route.estimatedDurationMin * remainingFraction) : 0;
  const estTravelledKm = position && route.originLat && route.originLng
    ? Math.round(haversineKm(route.originLat, route.originLng, position.lat, position.lng) * 10) / 10
    : route.totalDistanceKm
    ? Math.round((route.totalDistanceKm - estRemainingKm) * 10) / 10
    : 0;

  const nextStop = stops.find((s) => s.status === "ARRIVED") || stops.find((s) => s.status === "PENDING") || null;
  const nextShipment = nextStop?.shipmentId ? shipmentById[nextStop.shipmentId] : null;
  const isRouteActive = route.status === "ACTIVE";
  const vehicle = route.vehicle || null;
  const weightPct = vehicle?.maxWeightKg > 0 ? Math.min(100, Math.round(((vehicle.currentWeightKg || 0) / vehicle.maxWeightKg) * 100)) : 0;
  const remainingWeightKg = vehicle ? Math.max(0, Math.round((vehicle.maxWeightKg - (vehicle.currentWeightKg || 0)) * 10) / 10) : 0;
  const remainingVolumeM3 = vehicle ? Math.max(0, Math.round((vehicle.maxVolumeM3 - (vehicle.currentVolumeM3 || 0)) * 100) / 100) : 0;

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      {/* Header & Execution Controls */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-xl font-bold text-slate-900">Route Execution Center</h2>
            <StatusBadge status={route.status} />
          </div>
          <p className="text-xs text-slate-500 mt-0.5 break-words">{route.name} &bull; <span className="font-mono">{route.id}</span></p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setInspectionOpen(true)}
            className="flex items-center space-x-1.5 px-3 py-2 min-h-[38px] bg-emerald-50 hover:bg-emerald-100 text-emerald-700 border border-emerald-200 rounded-xl text-xs font-semibold transition-colors"
          >
            <ShieldCheck className="w-3.5 h-3.5" />
            <span>Pre-Trip Check</span>
          </button>
          <button
            type="button"
            onClick={() => setTripLogOpen(true)}
            className="flex items-center space-x-1.5 px-3 py-2 min-h-[38px] bg-blue-50 hover:bg-blue-100 text-blue-700 border border-blue-200 rounded-xl text-xs font-semibold transition-colors"
          >
            <Gauge className="w-3.5 h-3.5" />
            <span>Trip Log</span>
          </button>
          <button
            type="button"
            onClick={() => setBreakdownOpen(true)}
            className="flex items-center space-x-1.5 px-3 py-2 min-h-[38px] bg-rose-50 hover:bg-rose-100 text-rose-700 border border-rose-200 rounded-xl text-xs font-semibold transition-colors"
          >
            <AlertOctagon className="w-3.5 h-3.5" />
            <span>Breakdown</span>
          </button>
          {route.status === "PLANNED" && (
            <button
              disabled={Boolean(updatingAction)}
              onClick={() => handleRouteStatusChange("ACTIVE")}
              className="flex items-center space-x-1.5 px-4 py-2 min-h-[38px] bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold shadow-sm transition-colors disabled:opacity-50"
            >
              <Play className="w-3.5 h-3.5" />
              <span>Start Route</span>
            </button>
          )}
          {route.status === "ACTIVE" && (
            <button
              disabled={Boolean(updatingAction) || remainingStops > 0}
              title={remainingStops > 0 ? `${remainingStops} stop(s) still pending or arrived` : "Mark route completed"}
              onClick={() => handleRouteStatusChange("COMPLETED")}
              className="flex items-center space-x-1.5 px-4 py-2 min-h-[38px] bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-bold shadow-sm transition-colors disabled:opacity-45 disabled:cursor-not-allowed"
            >
              <CheckCircle2 className="w-3.5 h-3.5" />
              <span>Finish Route</span>
            </button>
          )}
          <button
            onClick={() => fetchRoutes(true)}
            aria-label="Refresh Routes"
            className="min-w-[38px] min-h-[38px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500 shrink-0"
            title="Refresh Routes"
          >
            <RefreshCw className={`w-4 h-4 ${refreshing ? "animate-spin" : ""}`} />
          </button>
        </div>
      </div>

      {/* Multi-Route Switcher */}
      {routes.length > 1 && (
        <div className="flex items-center gap-2 overflow-x-auto pb-1">
          {routes.map((r) => (
            <button
              key={r.id}
              onClick={() => handleSelectRoute(r.id)}
              className={`px-3.5 py-2 min-h-[38px] rounded-xl text-xs font-semibold border transition-all flex items-center space-x-2 shrink-0 max-w-[300px] ${
                r.id === route.id
                  ? "bg-slate-900 text-white border-slate-900 shadow-sm"
                  : "bg-white text-slate-700 border-slate-200 hover:bg-slate-50"
              }`}
            >
              <span className="font-mono shrink-0">{r.id}</span>
              <span className="truncate">&bull; {r.name}</span>
              <span className={`px-1.5 py-0.5 rounded text-[10px] font-bold shrink-0 ${getStatusColor(r.status)}`}>
                {formatStatus(r.status)}
              </span>
            </button>
          ))}
        </div>
      )}

      {/* A. Route Summary Header + B. Route Progress */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        <div className="lg:col-span-2 bg-white rounded-2xl border border-slate-200 shadow-sm p-4 sm:p-5 space-y-4">
          <div className="grid grid-cols-1 min-[420px]:grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
            <div className="min-w-0">
              <p className="text-slate-400 uppercase tracking-wide text-[10px]">Origin Hub</p>
              <p className="font-semibold text-slate-800 mt-0.5 break-words">{route.originAddress || route.originName || "—"}</p>
            </div>
            <div className="min-w-0">
              <p className="text-slate-400 uppercase tracking-wide text-[10px]">Final Destination</p>
              <p className="font-semibold text-slate-800 mt-0.5 break-words">{route.destinationAddress || "Final Stop"}</p>
            </div>
            <div className="min-w-0">
              <p className="text-slate-400 uppercase tracking-wide text-[10px]">Assigned Date</p>
              <p className="font-semibold text-slate-800 mt-0.5">{formatDate(route.scheduledDate)}</p>
            </div>
            <div className="min-w-0">
              <p className="text-slate-400 uppercase tracking-wide text-[10px]">Start / Completion</p>
              <p className="font-semibold text-slate-800 mt-0.5">
                {route.startedAt ? formatDateTime(route.startedAt) : "Not started"}
                {route.completedAt ? ` → ${formatDateTime(route.completedAt)}` : ""}
              </p>
            </div>
          </div>

          <div className="pt-3 border-t border-slate-100 space-y-2.5">
            <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
              <span className="font-bold text-slate-800">
                Route Completion Progress ({doneCount} of {stops.length} stops resolved)
              </span>
              <span className="font-extrabold text-emerald-700">{progressPct}%</span>
            </div>
            <div className="w-full h-2.5 rounded-full bg-slate-100 overflow-hidden">
              <div
                className="h-full bg-gradient-to-r from-emerald-500 to-blue-600 rounded-full transition-all duration-300"
                style={{ width: `${progressPct}%` }}
              />
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-6 gap-2 pt-1 text-xs">
              <div className="p-2.5 rounded-xl bg-slate-50">
                <span className="text-[10px] text-slate-400 block">Total Stops</span>
                <span className="font-bold text-slate-900">{stops.length}</span>
              </div>
              <div className="p-2.5 rounded-xl bg-emerald-50">
                <span className="text-[10px] text-emerald-700 block">Completed</span>
                <span className="font-bold text-emerald-800">{completedStops}</span>
              </div>
              <div className="p-2.5 rounded-xl bg-amber-50">
                <span className="text-[10px] text-amber-700 block">Remaining</span>
                <span className="font-bold text-amber-800">{remainingStops}</span>
              </div>
              <div className="p-2.5 rounded-xl bg-slate-50">
                <span className="text-[10px] text-slate-500 block">Skipped</span>
                <span className="font-bold text-slate-700">{skippedStops}</span>
              </div>
              <div className="p-2.5 rounded-xl bg-blue-50">
                <span className="text-[10px] text-blue-700 block">Est. Remaining</span>
                <span className="font-bold text-blue-800">{formatDistance(estRemainingKm)}</span>
              </div>
              <div className="p-2.5 rounded-xl bg-indigo-50">
                <span className="text-[10px] text-indigo-700 block">{position ? "GPS Travelled" : "Est. Covered"}</span>
                <span className="font-bold text-indigo-800">{formatDistance(estTravelledKm)}</span>
              </div>
            </div>
          </div>
        </div>

        {/* F. Vehicle & Load Allocation Card */}
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-4 sm:p-5 space-y-3">
          <div className="flex items-center justify-between gap-2 pb-2.5 border-b border-slate-100">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <Truck className="w-4 h-4 text-primary shrink-0" />
              <span>Vehicle & Capacity Load</span>
            </h3>
            {vehicle?.status && <StatusBadge status={vehicle.status} />}
          </div>
          {vehicle ? (
            <div className="space-y-3 text-xs">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <p className="font-mono font-bold text-sm text-slate-900">{vehicle.registrationNumber}</p>
                  <p className="text-slate-500">{vehicle.manufacturer} {vehicle.model} ({formatStatus(vehicle.type)})</p>
                </div>
                <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700 font-semibold">
                  {shipments.length} shipments
                </span>
              </div>
              <div className="space-y-1">
                <div className="flex justify-between text-[11px]">
                  <span className="text-slate-500">Allocated Payload Weight</span>
                  <span className="font-bold text-slate-900">{vehicle.currentWeightKg || 0} / {vehicle.maxWeightKg} kg ({weightPct}%)</span>
                </div>
                <div className="w-full h-2 rounded-full bg-slate-100 overflow-hidden">
                  <div className="h-full bg-primary rounded-full" style={{ width: `${weightPct}%` }} />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-2 pt-1">
                <div className="p-2.5 rounded-xl bg-slate-50">
                  <span className="text-[10px] text-slate-400 block">Remaining Weight</span>
                  <span className="font-bold text-emerald-700">{remainingWeightKg} kg</span>
                </div>
                <div className="p-2.5 rounded-xl bg-slate-50">
                  <span className="text-[10px] text-slate-400 block">Remaining Volume</span>
                  <span className="font-bold text-emerald-700">{remainingVolumeM3} m³</span>
                </div>
              </div>
            </div>
          ) : (
            <p className="text-xs text-slate-400 italic py-6 text-center">No vehicle assigned to this route.</p>
          )}
        </div>
      </div>

      {/* D. Next-Stop Action Panel */}
      {nextStop && (
        <div className="bg-white rounded-2xl border-2 border-emerald-400 shadow-sm p-4 sm:p-5 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="px-2.5 py-1 rounded-lg bg-emerald-600 text-white text-xs font-extrabold">
                NEXT STOP #{nextStop.sequence}
              </span>
              <StatusBadge status={nextStop.status} />
              {nextShipment?.priority && <StatusBadge status={nextShipment.priority} />}
              {!isRouteActive && route.status === "PLANNED" && (
                <span className="text-[11px] font-semibold text-amber-700 bg-amber-50 px-2.5 py-0.5 rounded-lg border border-amber-200">
                  Start route to enable stop check-in & completion actions
                </span>
              )}
            </div>
            <span className="text-xs text-slate-500">
              ETA: <strong className="text-slate-900">{nextStop.estimatedArrival || formatDuration(estRemainingMin) || "TBD"}</strong>
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
            <div className="space-y-1 min-w-0">
              <p className="font-bold text-sm text-slate-900 break-words">
                {nextShipment?.customerName || "Scheduled Delivery Stop"}
              </p>
              <p className="text-slate-600 break-words">{nextStop.address}{nextStop.city ? `, ${nextStop.city}` : ""}</p>
              {nextStop.shipmentId && (
                <p className="font-mono text-blue-600 break-all">
                  Shipment: {nextStop.shipmentId} {nextShipment ? `(${formatStatus(nextShipment.status)} • ${nextShipment.weightKg} kg)` : ""}
                </p>
              )}
              {(nextStop.notes || nextShipment?.notes) && (
                <p className="text-amber-800 bg-amber-50 px-2.5 py-1.5 rounded-lg border border-amber-200 mt-1 break-words">
                  Instructions: {nextStop.notes || nextShipment?.notes}
                </p>
              )}
            </div>

            <div className="flex flex-wrap items-center md:justify-end gap-2 self-start">
              {nextShipment?.customerPhone && (
                <a
                  href={`tel:${nextShipment.customerPhone}`}
                  className="px-3 py-2 min-h-[38px] rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 text-xs font-semibold inline-flex items-center gap-1.5"
                >
                  <Phone className="w-3.5 h-3.5 text-emerald-600" />
                  <span>Call Customer</span>
                </a>
              )}
              <button
                type="button"
                onClick={() => navigate(`/driver/navigate?routeId=${encodeURIComponent(route.id)}&stop=${nextStop.sequence}`)}
                className="px-3.5 py-2 min-h-[38px] rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-semibold inline-flex items-center gap-1.5"
              >
                <Navigation className="w-3.5 h-3.5" />
                <span>Navigate</span>
              </button>
              <a
                href={buildGoogleMapsUrl({ lat: nextStop.lat, lng: nextStop.lng, address: nextStop.address })}
                target="_blank"
                rel="noreferrer"
                className="px-3 py-2 min-h-[38px] rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 text-xs font-semibold inline-flex items-center gap-1.5"
              >
                <ExternalLink className="w-3.5 h-3.5" />
                <span>Maps</span>
              </a>
              {isRouteActive && nextStop.status === "PENDING" && (
                <button
                  type="button"
                  disabled={Boolean(updatingAction)}
                  onClick={() => handleStopStatusChange(nextStop.sequence, "ARRIVED")}
                  className="px-3.5 py-2 min-h-[38px] rounded-xl bg-amber-500 hover:bg-amber-600 text-slate-950 text-xs font-bold inline-flex items-center gap-1.5 disabled:opacity-50"
                >
                  <MapPin className="w-3.5 h-3.5" />
                  <span>Mark Arrived</span>
                </button>
              )}
              {nextShipment?.deliveryId && nextShipment?.deliveryStatus === "OUT_FOR_DELIVERY" ? (
                <button
                  type="button"
                  onClick={() => navigate(`/driver/pod/${nextShipment.deliveryId}`)}
                  className="px-3.5 py-2 min-h-[38px] rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold inline-flex items-center gap-1.5"
                >
                  <FileCheck className="w-3.5 h-3.5" />
                  <span>Submit e-POD</span>
                </button>
              ) : nextShipment ? (
                <button
                  type="button"
                  onClick={() => navigate(`/driver/update-status?shipmentId=${encodeURIComponent(nextShipment.id)}`)}
                  className="px-3.5 py-2 min-h-[38px] rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold inline-flex items-center gap-1.5"
                >
                  <RefreshCw className="w-3.5 h-3.5" />
                  <span>Update Status</span>
                </button>
              ) : null}
              {nextShipment && (
                <button
                  type="button"
                  onClick={() => setExceptionShipmentId(nextShipment.id)}
                  className="px-3 py-2 min-h-[38px] rounded-xl bg-rose-50 hover:bg-rose-100 text-rose-700 border border-rose-200 text-xs font-semibold inline-flex items-center gap-1.5"
                >
                  <AlertTriangle className="w-3.5 h-3.5" />
                  <span>Exception</span>
                </button>
              )}
            </div>
          </div>
        </div>
      )}

      {/* G. Route Map */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="p-4 border-b border-slate-100 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center space-x-2 text-sm font-bold text-slate-900">
            <Navigation className="w-4 h-4 text-emerald-600 shrink-0" />
            <span>Interactive Route Map</span>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => {
                startGps();
                setRecenterSignal((s) => s + 1);
              }}
              className="flex items-center space-x-1.5 px-3 py-2 min-h-[36px] border border-slate-200 hover:bg-slate-50 text-slate-700 rounded-xl text-xs font-semibold transition-colors"
            >
              <Crosshair className="w-3.5 h-3.5 text-emerald-600" />
              <span>{position ? "Center GPS" : "Locate Me"}</span>
            </button>
            <button
              type="button"
              onClick={() => navigate(`/driver/navigate?routeId=${encodeURIComponent(route.id)}`)}
              className="flex items-center space-x-1.5 px-3 py-2 min-h-[36px] bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-semibold transition-colors"
            >
              <Navigation className="w-3.5 h-3.5" />
              <span>Live Navigation</span>
              <ArrowRight className="w-3 h-3" />
            </button>
          </div>
        </div>
        <Suspense fallback={<div className="h-72 lg:h-80 bg-slate-100 animate-pulse flex items-center justify-center text-xs text-slate-400">Loading map & calculating road geometry...</div>}>
          <DriverRouteMap
            route={route}
            stops={stops}
            driverPosition={position}
            activeStopSequence={nextStop?.sequence}
            recenterSignal={recenterSignal}
            heightClass="h-72 lg:h-[360px]"
            onSelectStop={(stop) => setInspectedStop(stop)}
          />
        </Suspense>
        <div className="p-3 border-t border-slate-100 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-[11px] text-slate-500">
          {[["#0F172A", "Origin Hub"], ["#10B981", "Completed"], ["#F59E0B", "Current / Arrived"], ["#2563EB", "Pending"], ["#6B7280", "Skipped"], ["#7C3AED", "Destination"]].map(([c, l]) => (
            <span key={l} className="flex items-center space-x-1.5">
              <span className="w-3 h-3 rounded-full inline-block shrink-0" style={{ background: c }} />
              <span>{l}</span>
            </span>
          ))}
        </div>
      </div>

      {/* C. Delivery Stop Timeline */}
      <div>
        <h3 className="text-sm font-bold text-slate-900 mb-3">Delivery Stop Timeline ({stops.length})</h3>
        {stops.length > 0 ? (
          <div className="space-y-3 relative before:hidden sm:before:block before:absolute before:left-6 before:top-4 before:bottom-4 before:w-0.5 before:bg-slate-200">
            {stops.map((stop) => {
              const shipment = stop.shipmentId ? shipmentById[stop.shipmentId] : null;
              const isActionable = stop.status === "ARRIVED" || stop.status === "PENDING";
              const isNext = nextStop?.sequence === stop.sequence;
              return (
                <div
                  key={stop.sequence}
                  onClick={() => setInspectedStop(stop)}
                  className={`relative sm:pl-14 cursor-pointer`}
                >
                  <div
                    className="hidden sm:flex absolute left-2.5 top-4 w-7 h-7 rounded-full items-center justify-center font-bold text-xs text-white shadow ring-4 ring-slate-50"
                    style={{ background: stopColor(isNext && stop.status === "PENDING" ? "ARRIVED" : stop.status) }}
                  >
                    {stop.sequence}
                  </div>
                  <div
                    className={`bg-white rounded-2xl border shadow-sm p-4 transition-colors hover:border-blue-300 ${
                      isNext
                        ? "border-amber-300 bg-amber-50/20"
                        : stop.status === "COMPLETED"
                        ? "border-emerald-200"
                        : "border-slate-200"
                    }`}
                  >
                    <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
                      <div className="flex items-start space-x-3 min-w-0">
                        <div
                          className="sm:hidden w-8 h-8 rounded-xl flex items-center justify-center font-bold text-sm text-white shrink-0"
                          style={{ background: stopColor(stop.status) }}
                        >
                          {stop.sequence}
                        </div>
                        <div className="min-w-0 flex-1 text-xs space-y-0.5">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-bold text-slate-900 break-words">
                              {shipment?.customerName || `Stop #${stop.sequence}`}
                            </span>
                            {shipment?.priority && <StatusBadge status={shipment.priority} />}
                          </div>
                          <p className="text-slate-700 break-words">{stop.address}{stop.city ? `, ${stop.city}` : ""}</p>
                          <div className="flex flex-wrap items-center gap-x-3 gap-y-0.5 text-[11px] text-slate-500">
                            {stop.shipmentId && <span className="font-mono text-blue-600">{stop.shipmentId}</span>}
                            {shipment?.customerPhone && <span>{shipment.customerPhone}</span>}
                            {stop.estimatedArrival && <span>ETA: {stop.estimatedArrival}</span>}
                            {stop.actualArrival && <span className="text-emerald-700 font-semibold">Arrived: {formatDateTime(stop.actualArrival)}</span>}
                          </div>
                          {(stop.notes || shipment?.notes) && (
                            <p className="text-[11px] text-amber-700 mt-1 break-words">
                              Notes: {stop.notes || shipment?.notes}
                            </p>
                          )}
                        </div>
                      </div>
                      <div
                        className="flex flex-wrap items-center gap-2 shrink-0"
                        onClick={(e) => e.stopPropagation()}
                      >
                        <StatusBadge status={stop.status} />
                        {shipment?.status && (
                          <span className={`px-2 py-0.5 rounded text-[10px] font-semibold ${getStatusColor(shipment.status)}`}>
                            {formatStatus(shipment.status)}
                          </span>
                        )}
                        {isActionable && isRouteActive && (
                          <>
                            {stop.status === "PENDING" && (
                              <button
                                disabled={Boolean(updatingAction)}
                                onClick={() => handleStopStatusChange(stop.sequence, "ARRIVED")}
                                className="px-2.5 py-1.5 min-h-[32px] rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-700 border border-amber-200 text-[11px] font-bold transition-colors disabled:opacity-50"
                              >
                                Arrived
                              </button>
                            )}
                            <button
                              disabled={Boolean(updatingAction)}
                              onClick={() => handleStopStatusChange(stop.sequence, "COMPLETED")}
                              className="px-2.5 py-1.5 min-h-[32px] rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-[11px] font-bold transition-colors disabled:opacity-50"
                            >
                              Complete
                            </button>
                            <button
                              disabled={Boolean(updatingAction)}
                              onClick={() => handleStopStatusChange(stop.sequence, "SKIPPED")}
                              aria-label={`Skip stop ${stop.sequence}`}
                              className="min-w-[32px] min-h-[32px] flex items-center justify-center rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-600 transition-colors disabled:opacity-50"
                              title="Skip Stop"
                            >
                              <SkipForward className="w-3.5 h-3.5" />
                            </button>
                          </>
                        )}
                        {isActionable && (
                          <button
                            onClick={() => navigate(`/driver/navigate?routeId=${encodeURIComponent(route.id)}&stop=${stop.sequence}`)}
                            aria-label={`Navigate to stop ${stop.sequence}`}
                            className="min-w-[32px] min-h-[32px] flex items-center justify-center rounded-lg bg-blue-50 hover:bg-blue-100 text-blue-700 transition-colors"
                            title="Navigate"
                          >
                            <Navigation className="w-3.5 h-3.5" />
                          </button>
                        )}
                      </div>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        ) : (
          <div className="bg-white rounded-2xl border border-slate-200 p-8 text-center text-xs text-slate-400">
            No intermediate delivery stops defined for this route yet.
          </div>
        )}
      </div>

      {/* Assigned Shipments */}
      {shipments.length > 0 && (
        <div>
          <h3 className="text-sm font-bold text-slate-900 mb-3 flex items-center space-x-2">
            <Package className="w-4 h-4 text-primary" />
            <span>Route Shipments ({shipments.length})</span>
          </h3>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            {shipments.map((s) => (
              <div key={s.id} className="bg-white rounded-2xl border border-slate-200 p-4 shadow-sm text-xs space-y-2">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-mono font-bold text-blue-600 break-all">{s.id}</span>
                  <StatusBadge status={s.status} />
                </div>
                <p className="font-bold text-slate-900 truncate">{s.customerName || "Customer"}</p>
                <p className="text-slate-600 break-words">{s.deliveryAddress}</p>
                <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-500 pt-1 border-t border-slate-100">
                  <span>{s.weightKg} kg &bull; {s.priority}</span>
                  <div className="flex items-center gap-2">
                    {s.deliveryId && s.deliveryStatus === "OUT_FOR_DELIVERY" ? (
                      <button
                        type="button"
                        onClick={() => navigate(`/driver/pod/${s.deliveryId}`)}
                        className="text-emerald-700 font-bold hover:underline"
                      >
                        Submit e-POD
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => navigate(`/driver/update-status?shipmentId=${encodeURIComponent(s.id)}`)}
                        className="text-primary font-semibold hover:underline"
                      >
                        Update Status
                      </button>
                    )}
                  </div>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Stop Details Modal */}
      {inspectedStop && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-950/60 backdrop-blur-sm">
          <div className="bg-white rounded-2xl shadow-2xl w-full max-w-md max-h-[90dvh] overflow-y-auto">
            <div className="p-4 sm:p-5 border-b border-slate-100 flex items-center justify-between gap-3 sticky top-0 bg-white">
              <div>
                <h3 className="font-bold text-slate-900">Stop #{inspectedStop.sequence} Details</h3>
                <p className="text-xs text-slate-500">{inspectedStop.city || route.name}</p>
              </div>
              <button
                type="button"
                aria-label="Close stop details"
                onClick={() => setInspectedStop(null)}
                className="min-w-[38px] min-h-[38px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-400"
              >
                <X className="w-5 h-5" />
              </button>
            </div>
            <div className="p-4 sm:p-5 space-y-3 text-xs">
              {(() => {
                const s = inspectedStop.shipmentId ? shipmentById[inspectedStop.shipmentId] : null;
                return (
                  <>
                    <div className="flex flex-wrap gap-2">
                      <StatusBadge status={inspectedStop.status} />
                      {s?.status && <StatusBadge status={s.status} />}
                    </div>
                    <div className="p-3 bg-slate-50 rounded-xl space-y-1">
                      <p className="text-[11px] text-slate-400 uppercase">Destination Address</p>
                      <p className="font-semibold text-slate-800 break-words">{inspectedStop.address}</p>
                      {s && (
                        <>
                          <p className="pt-1 text-slate-600">Customer: <strong>{s.customerName}</strong></p>
                          {s.customerPhone && (
                            <a href={`tel:${s.customerPhone}`} className="text-blue-600 font-semibold hover:underline block">
                              {s.customerPhone}
                            </a>
                          )}
                          <p className="text-slate-500">Payload: {s.weightKg} kg &bull; Priority: {s.priority}</p>
                        </>
                      )}
                    </div>
                    <div className="grid grid-cols-2 gap-2">
                      <div className="p-2.5 bg-slate-50 rounded-xl">
                        <span className="text-[10px] text-slate-400 block">Expected Arrival</span>
                        <span className="font-semibold text-slate-800">{inspectedStop.estimatedArrival || "—"}</span>
                      </div>
                      <div className="p-2.5 bg-slate-50 rounded-xl">
                        <span className="text-[10px] text-slate-400 block">Actual Arrival</span>
                        <span className="font-semibold text-slate-800">{formatDateTime(inspectedStop.actualArrival)}</span>
                      </div>
                    </div>
                    {(inspectedStop.notes || s?.notes) && (
                      <div className="p-3 bg-amber-50 border border-amber-200 rounded-xl text-amber-900">
                        {inspectedStop.notes || s?.notes}
                      </div>
                    )}
                    <div className="flex flex-wrap gap-2 pt-2">
                      <a
                        href={buildGoogleMapsUrl({ lat: inspectedStop.lat, lng: inspectedStop.lng, address: inspectedStop.address })}
                        target="_blank"
                        rel="noreferrer"
                        className="px-3.5 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-700 font-semibold inline-flex items-center gap-1.5"
                      >
                        <ExternalLink className="w-3.5 h-3.5" />
                        <span>Google Maps</span>
                      </a>
                      {s && (
                        <button
                          type="button"
                          onClick={() => {
                            setInspectedStop(null);
                            navigate(
                              s.deliveryId && s.deliveryStatus === "OUT_FOR_DELIVERY"
                                ? `/driver/pod/${s.deliveryId}`
                                : `/driver/update-status?shipmentId=${encodeURIComponent(s.id)}`
                            );
                          }}
                          className="px-3.5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-semibold"
                        >
                          {s.deliveryId && s.deliveryStatus === "OUT_FOR_DELIVERY" ? "Submit e-POD" : "Update Shipment"}
                        </button>
                      )}
                    </div>
                  </>
                );
              })()}
            </div>
          </div>
        </div>
      )}

      <PreTripInspectionModal
        isOpen={inspectionOpen}
        onClose={() => setInspectionOpen(false)}
        route={route}
        vehicleId={route.vehicleId}
        onSubmitted={() => fetchRoutes(true)}
      />

      <BreakdownReportModal
        isOpen={breakdownOpen}
        onClose={() => setBreakdownOpen(false)}
        route={route}
        vehicleId={route.vehicleId}
        onSubmitted={() => fetchRoutes(true)}
      />

      <TripLogModal
        isOpen={tripLogOpen}
        onClose={() => setTripLogOpen(false)}
        route={route}
        vehicleId={route.vehicleId}
        onSubmitted={() => fetchRoutes(true)}
      />

      <DeliveryExceptionModal
        isOpen={Boolean(exceptionShipmentId)}
        onClose={() => setExceptionShipmentId(null)}
        shipmentId={exceptionShipmentId}
        onExceptionLogged={() => fetchRoutes(true)}
      />
    </div>
  );
};
