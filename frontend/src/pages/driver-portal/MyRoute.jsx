import { useState, useEffect, useCallback } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { MapContainer, TileLayer, Marker, Popup, Polyline } from "react-leaflet";
import L from "leaflet";
import {
  Map,
  Navigation,
  CheckCircle2,
  Clock,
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
  Gauge
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { formatDistance, formatDuration, formatStatus, getStatusColor } from "../../utils/formatters";
import { PreTripInspectionModal } from "../../components/driver/PreTripInspectionModal";
import { BreakdownReportModal } from "../../components/driver/BreakdownReportModal";
import { TripLogModal } from "../../components/driver/TripLogModal";

const makeIcon = (color, label) =>
  L.divIcon({
    className: "custom-leaflet-pin",
    html: `<div style="background:${color};color:white;width:28px;height:28px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-weight:bold;font-size:11px;box-shadow:0 2px 6px rgba(0,0,0,.3);border:2px solid white;">${label}</div>`,
    iconSize: [28, 28],
    iconAnchor: [14, 14]
  });

const stopColor = (status) => {
  if (status === "COMPLETED") return "#10B981";
  if (status === "ARRIVED") return "#F59E0B";
  if (status === "SKIPPED") return "#6B7280";
  return "#2563EB";
};

export const MyRoute = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const requestedRouteId = searchParams.get("routeId");
  const { error, success } = useToast();

  const [routes, setRoutes] = useState([]);
  const [selectedRouteId, setSelectedRouteId] = useState(requestedRouteId || null);
  const [loading, setLoading] = useState(true);
  const [updatingAction, setUpdatingAction] = useState(null);
  const [inspectionOpen, setInspectionOpen] = useState(false);
  const [breakdownOpen, setBreakdownOpen] = useState(false);
  const [tripLogOpen, setTripLogOpen] = useState(false);

  const fetchRoutes = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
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
      if (!silent) setLoading(false);
    }
  }, [error, requestedRouteId]);

  useEffect(() => {
    fetchRoutes(false);
    const onFocus = () => fetchRoutes(true);
    window.addEventListener("focus", onFocus);
    const interval = setInterval(() => fetchRoutes(true), 30000);
    return () => {
      window.removeEventListener("focus", onFocus);
      clearInterval(interval);
    };
  }, [fetchRoutes]);

  const route = routes.find((r) => r.id === selectedRouteId) || routes[0] || null;

  const handleRouteStatusChange = async (newStatus) => {
    if (!route) return;
    setUpdatingAction(`route-${newStatus}`);
    try {
      await driverService.updateMyRouteStatus(route.id, newStatus);
      success("Route Updated", `Route marked as ${formatStatus(newStatus)}.`);
      await fetchRoutes(true);
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not update route status.");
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
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not update stop status.");
    } finally {
      setUpdatingAction(null);
    }
  };

  if (loading) return <LoadingSpinner fullPage message="Loading your route..." />;

  if (!route) {
    return (
      <div className="max-w-4xl mx-auto space-y-6">
        <div className="flex items-center justify-between">
          <div>
            <h2 className="text-xl font-bold text-slate-900">My Route</h2>
            <p className="text-xs text-slate-500 mt-0.5">Your assigned delivery routes and stops.</p>
          </div>
          <button onClick={() => fetchRoutes(false)} className="p-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500">
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-16 text-center">
          <Map className="w-10 h-10 text-slate-300 mx-auto mb-3" />
          <p className="text-sm font-semibold text-slate-500">No Assigned Route</p>
          <p className="text-xs text-slate-400 mt-1">You don't have an assigned route yet. Check with dispatch.</p>
        </div>
      </div>
    );
  }

  const stops = route.stops || [];
  const shipments = route.shipments || [];
  const shipmentById = Object.fromEntries(shipments.map((s) => [s.id, s]));
  const completedStops = stops.filter((s) => s.status === "COMPLETED").length;
  const remainingStops = stops.filter((s) => s.status === "PENDING" || s.status === "ARRIVED").length;

  const hasOrigin = Number(route.originLat) !== 0 && Number(route.originLng) !== 0;
  const stopPoints = stops.filter((s) => Number(s.lat) !== 0 && Number(s.lng) !== 0).map((s) => [Number(s.lat), Number(s.lng)]);
  const polylinePoints = [
    ...(hasOrigin ? [[Number(route.originLat), Number(route.originLng)]] : []),
    ...stopPoints
  ];
  const mapCenter = polylinePoints.length > 0 ? polylinePoints[0] : [13.0827, 80.2707];

  return (
    <div className="space-y-6 max-w-5xl mx-auto">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-slate-900">My Route</h2>
          <p className="text-xs text-slate-500 mt-0.5">{route.name}</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setInspectionOpen(true)}
            className="flex items-center space-x-1.5 px-3 py-2 bg-emerald-50 hover:bg-emerald-100 text-emerald-700 border border-emerald-200 rounded-xl text-xs font-semibold transition-colors"
          >
            <ShieldCheck className="w-3.5 h-3.5" />
            <span>Pre-Trip Inspection</span>
          </button>
          <button
            type="button"
            onClick={() => setTripLogOpen(true)}
            className="flex items-center space-x-1.5 px-3 py-2 bg-blue-50 hover:bg-blue-100 text-blue-700 border border-blue-200 rounded-xl text-xs font-semibold transition-colors"
          >
            <Gauge className="w-3.5 h-3.5" />
            <span>Trip Log</span>
          </button>
          <button
            type="button"
            onClick={() => setBreakdownOpen(true)}
            className="flex items-center space-x-1.5 px-3 py-2 bg-rose-50 hover:bg-rose-100 text-rose-700 border border-rose-200 rounded-xl text-xs font-semibold transition-colors"
          >
            <AlertOctagon className="w-3.5 h-3.5" />
            <span>Breakdown</span>
          </button>
          {route.status === "PLANNED" && (
            <button
              disabled={Boolean(updatingAction)}
              onClick={() => handleRouteStatusChange("ACTIVE")}
              className="flex items-center space-x-1.5 px-4 py-2 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold shadow-sm transition-colors disabled:opacity-50"
            >
              <Play className="w-3.5 h-3.5" />
              <span>Start Route</span>
            </button>
          )}
          {route.status === "ACTIVE" && (
            <button
              disabled={Boolean(updatingAction)}
              onClick={() => handleRouteStatusChange("COMPLETED")}
              className="flex items-center space-x-1.5 px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-bold shadow-sm transition-colors disabled:opacity-50"
            >
              <CheckCircle2 className="w-3.5 h-3.5" />
              <span>Complete Route</span>
            </button>
          )}
          <button
            onClick={() => fetchRoutes(false)}
            className="p-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500"
            title="Refresh Routes"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Multi-Route Switcher */}
      {routes.length > 1 && (
        <div className="flex flex-wrap gap-2">
          {routes.map((r) => (
            <button
              key={r.id}
              onClick={() => setSelectedRouteId(r.id)}
              className={`px-3.5 py-2 rounded-xl text-xs font-semibold border transition-all flex items-center space-x-2 ${
                r.id === route.id
                  ? "bg-slate-900 text-white border-slate-900 shadow-sm"
                  : "bg-white text-slate-700 border-slate-200 hover:bg-slate-50"
              }`}
            >
              <span className="font-mono">{r.id}</span>
              <span>&bull; {r.name}</span>
              <span className={`px-1.5 py-0.5 rounded text-[10px] font-bold ${getStatusColor(r.status)}`}>
                {formatStatus(r.status)}
              </span>
            </button>
          ))}
        </div>
      )}

      {/* Route Summary Cards */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        {[
          { label: "Total Stops", value: stops.length, icon: MapPin, bg: "bg-blue-50", color: "text-blue-600" },
          { label: "Completed", value: completedStops, icon: CheckCircle2, bg: "bg-emerald-50", color: "text-emerald-600" },
          { label: "Remaining", value: remainingStops, icon: Clock, bg: "bg-amber-50", color: "text-amber-600" },
          { label: "Total Distance", value: formatDistance(route.totalDistanceKm), icon: Truck, bg: "bg-indigo-50", color: "text-indigo-600" }
        ].map(({ label, value, icon: Icon, bg, color }) => (
          <div key={label} className="bg-white p-4 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-3">
            <div className={`p-2.5 rounded-xl ${bg} ${color}`}><Icon className="w-5 h-5" /></div>
            <div>
              <p className="text-xl font-bold text-slate-900">{value}</p>
              <p className="text-xs text-slate-400">{label}</p>
            </div>
          </div>
        ))}
      </div>

      {/* Route + Vehicle Info */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-5 space-y-4">
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 text-xs">
          <div>
            <p className="text-slate-400 uppercase tracking-wide text-[11px]">Route ID</p>
            <p className="font-bold text-slate-800 mt-0.5 font-mono">{route.id}</p>
          </div>
          <div>
            <p className="text-slate-400 uppercase tracking-wide text-[11px]">Origin</p>
            <p className="font-bold text-slate-800 mt-0.5">{route.originName || route.originAddress || "—"}</p>
          </div>
          <div>
            <p className="text-slate-400 uppercase tracking-wide text-[11px]">Est. Duration</p>
            <p className="font-bold text-slate-800 mt-0.5">{formatDuration(route.estimatedDurationMin)}</p>
          </div>
          <div>
            <p className="text-slate-400 uppercase tracking-wide text-[11px]">Status</p>
            <span className={`inline-block mt-0.5 px-2 py-0.5 rounded text-[11px] font-bold ${getStatusColor(route.status)}`}>
              {formatStatus(route.status)}
            </span>
          </div>
        </div>

        {route.vehicle && (
          <div className="pt-4 border-t border-slate-100 flex flex-wrap items-center justify-between gap-3 text-xs">
            <div className="flex items-center space-x-2.5">
              <div className="p-2 rounded-lg bg-slate-100 text-slate-700">
                <Truck className="w-4 h-4" />
              </div>
              <div>
                <p className="font-bold text-slate-900">
                  {route.vehicle.registrationNumber} &bull; {route.vehicle.manufacturer} {route.vehicle.model}
                </p>
                <p className="text-slate-500 text-[11px]">
                  {route.vehicle.type} &bull; {route.vehicle.fuelType} &bull; Load: {route.vehicle.currentWeightKg || 0} / {route.vehicle.maxWeightKg} kg
                </p>
              </div>
            </div>
            {route.scheduledDate && (
              <span className="px-2.5 py-1 rounded-lg bg-slate-50 border border-slate-200 text-slate-600 font-semibold">
                Scheduled: {route.scheduledDate}
              </span>
            )}
          </div>
        )}
      </div>

      {/* Map */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="p-4 border-b border-slate-100 flex items-center justify-between">
          <div className="flex items-center space-x-2 text-sm font-bold text-slate-900">
            <Navigation className="w-4 h-4 text-blue-600" />
            <span>Route Map</span>
          </div>
          <button
            onClick={() => navigate("/driver/navigate")}
            className="flex items-center space-x-1.5 px-3 py-1.5 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-semibold transition-colors"
          >
            <Navigation className="w-3.5 h-3.5" />
            <span>Live Navigation</span>
            <ArrowRight className="w-3 h-3" />
          </button>
        </div>
        <div className="h-72 w-full">
          <MapContainer center={mapCenter} zoom={9} scrollWheelZoom={false} className="h-full w-full">
            <TileLayer
              attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
              url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
            />
            {hasOrigin && (
              <Marker position={[Number(route.originLat), Number(route.originLng)]} icon={makeIcon("#0F172A", "H")}>
                <Popup>
                  <div className="text-xs">
                    <p className="font-bold">Origin: {route.originName || "Hub"}</p>
                    {route.originAddress && <p className="text-slate-500">{route.originAddress}</p>}
                  </div>
                </Popup>
              </Marker>
            )}
            {stops
              .filter((s) => Number(s.lat) !== 0 && Number(s.lng) !== 0)
              .map((stop, i) => (
                <Marker
                  key={`${stop.sequence}-${i}`}
                  position={[Number(stop.lat), Number(stop.lng)]}
                  icon={makeIcon(stopColor(stop.status), stop.sequence)}
                >
                  <Popup>
                    <div className="text-xs">
                      <p className="font-bold">Stop {stop.sequence}: {stop.address}</p>
                      <p className="text-slate-500">{stop.city}</p>
                      <p className="mt-1">Status: <span className="font-semibold">{stop.status}</span></p>
                    </div>
                  </Popup>
                </Marker>
              ))}
            {polylinePoints.length > 1 && (
              <Polyline positions={polylinePoints} color="#2563EB" weight={3} dashArray="6,4" />
            )}
          </MapContainer>
        </div>
        <div className="p-3 border-t border-slate-100 flex items-center space-x-4 text-[11px] text-slate-500">
          {[["#10B981", "Completed"], ["#F59E0B", "Arrived"], ["#2563EB", "Pending"], ["#6B7280", "Skipped"]].map(([c, l]) => (
            <span key={l} className="flex items-center space-x-1.5">
              <span className="w-3 h-3 rounded-full inline-block" style={{ background: c }} />
              <span>{l}</span>
            </span>
          ))}
        </div>
      </div>

      {/* Assigned Shipments */}
      {shipments.length > 0 && (
        <div>
          <h3 className="text-sm font-bold text-slate-900 mb-3 flex items-center space-x-2">
            <Package className="w-4 h-4 text-primary" />
            <span>Assigned Shipments ({shipments.length})</span>
          </h3>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            {shipments.map((s) => (
              <div key={s.id} className="bg-white rounded-2xl border border-slate-200 p-4 shadow-sm text-xs space-y-2">
                <div className="flex items-center justify-between">
                  <span className="font-mono font-bold text-blue-600">{s.id}</span>
                  <span className={`px-2 py-0.5 rounded text-[10px] font-bold ${getStatusColor(s.status)}`}>
                    {formatStatus(s.status)}
                  </span>
                </div>
                <p className="font-bold text-slate-900">{s.customerName || "Customer"}</p>
                <p className="text-slate-600">{s.deliveryAddress}</p>
                <div className="flex items-center justify-between text-[11px] text-slate-500 pt-1">
                  <span>{s.weightKg} kg &bull; {s.priority}</span>
                  {s.customerPhone && (
                    <a href={`tel:${s.customerPhone}`} className="inline-flex items-center space-x-1 text-primary font-semibold hover:underline">
                      <Phone className="w-3 h-3" />
                      <span>{s.customerPhone}</span>
                    </a>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Stop Cards */}
      <div>
        <h3 className="text-sm font-bold text-slate-900 mb-3">Delivery Stops</h3>
        {stops.length > 0 ? (
          <div className="space-y-3">
            {stops.map((stop) => {
              const shipment = stop.shipmentId ? shipmentById[stop.shipmentId] : null;
              const isActionable = stop.status === "ARRIVED" || stop.status === "PENDING";
              const routeCanProgress = route.status === "ACTIVE" || route.status === "PLANNED";
              return (
                <div
                  key={stop.sequence}
                  className={`bg-white rounded-2xl border shadow-sm p-4 transition-colors ${
                    stop.status === "ARRIVED"
                      ? "border-amber-300 bg-amber-50/30"
                      : stop.status === "COMPLETED"
                      ? "border-emerald-200 opacity-85"
                      : "border-slate-200"
                  }`}
                >
                  <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
                    <div className="flex items-start space-x-3">
                      <div
                        className="w-8 h-8 rounded-xl flex items-center justify-center font-bold text-sm text-white shrink-0"
                        style={{ background: stopColor(stop.status) }}
                      >
                        {stop.sequence}
                      </div>
                      <div className="text-xs">
                        <p className="font-bold text-slate-900">{stop.address}</p>
                        <p className="text-slate-500">{stop.city}</p>
                        {stop.shipmentId && (
                          <p className="text-blue-600 font-mono mt-0.5">{stop.shipmentId}</p>
                        )}
                        {shipment && (
                          <p className="text-slate-600 mt-0.5">
                            {shipment.customerName} {shipment.customerPhone ? `• ${shipment.customerPhone}` : ""}
                          </p>
                        )}
                        {stop.estimatedArrival && (
                          <p className="text-slate-400 mt-0.5 flex items-center space-x-1">
                            <Clock className="w-3 h-3" />
                            <span>ETA: {stop.estimatedArrival}</span>
                          </p>
                        )}
                      </div>
                    </div>
                    <div className="flex flex-wrap items-center gap-2 shrink-0">
                      <span className={`px-2 py-0.5 rounded text-[11px] font-bold ${getStatusColor(stop.status)}`}>
                        {formatStatus(stop.status)}
                      </span>
                      {isActionable && routeCanProgress && (
                        <>
                          {stop.status === "PENDING" && (
                            <button
                              disabled={Boolean(updatingAction)}
                              onClick={() => handleStopStatusChange(stop.sequence, "ARRIVED")}
                              className="px-2.5 py-1 rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-700 border border-amber-200 text-[11px] font-bold transition-colors disabled:opacity-50"
                            >
                              Arrived
                            </button>
                          )}
                          <button
                            disabled={Boolean(updatingAction)}
                            onClick={() => handleStopStatusChange(stop.sequence, "COMPLETED")}
                            className="px-2.5 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-[11px] font-bold transition-colors disabled:opacity-50"
                          >
                            Complete
                          </button>
                          <button
                            disabled={Boolean(updatingAction)}
                            onClick={() => handleStopStatusChange(stop.sequence, "SKIPPED")}
                            className="p-1.5 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-600 transition-colors disabled:opacity-50"
                            title="Skip Stop"
                          >
                            <SkipForward className="w-3.5 h-3.5" />
                          </button>
                        </>
                      )}
                      {isActionable && (
                        <button
                          onClick={() => navigate("/driver/navigate")}
                          className="p-1.5 rounded-lg bg-blue-50 hover:bg-blue-100 text-blue-700 transition-colors"
                          title="Navigate"
                        >
                          <Navigation className="w-3.5 h-3.5" />
                        </button>
                      )}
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
    </div>
  );
};
