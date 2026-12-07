import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
  Navigation,
  MapPin,
  Crosshair,
  Wifi,
  WifiOff,
  AlertTriangle,
  ChevronRight,
  Play,
  Square,
  List,
  X,
  ExternalLink,
  Compass,
  Clock,
  FileCheck,
  RefreshCw
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { useGeolocation } from "../../hooks/useGeolocation";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { StatusBadge } from "../../components/StatusBadge";
import { useToast } from "../../components/Toast";
import { subscribeOpsSync } from "../../utils/opsSync";
import { buildGoogleMapsUrl, haversineKm } from "../../utils/routeRouting";
import { formatDateTime, formatDistance, formatDuration, formatStatus } from "../../utils/formatters";

const DriverRouteMap = lazy(() => import("../../components/driver/DriverRouteMap"));

export const RouteNavigation = () => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const requestedRouteId = searchParams.get("routeId");
  const requestedStopSeq = Number(searchParams.get("stop"));
  const { error: showError, success: showSuccess } = useToast();
  const { position, error: gpsError, loading: gpsLoading, supported, permissionState, start, stop } = useGeolocation();

  const [routes, setRoutes] = useState([]);
  const [selectedRouteId, setSelectedRouteId] = useState(requestedRouteId || null);
  const [loading, setLoading] = useState(true);
  const [navigating, setNavigating] = useState(false);
  const [followDriver, setFollowDriver] = useState(false);
  const [recenterSignal, setRecenterSignal] = useState(0);
  const [showAllStops, setShowAllStops] = useState(false);
  const [currentStopIdx, setCurrentStopIdx] = useState(0);
  const [updatingStop, setUpdatingStop] = useState(false);

  const fetchRoute = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const list = await driverService.getMyRoutes();
      const normalized = Array.isArray(list) ? list : [];
      setRoutes(normalized);

      const chosen =
        (requestedRouteId && normalized.find((r) => r.id === requestedRouteId)) ||
        normalized.find((r) => r.status === "ACTIVE") ||
        normalized.find((r) => r.status === "PLANNED") ||
        normalized[0] ||
        null;

      setSelectedRouteId((prev) => {
        if (requestedRouteId && normalized.some((r) => r.id === requestedRouteId)) {
          return requestedRouteId;
        }
        return prev && normalized.some((r) => r.id === prev) ? prev : chosen?.id || null;
      });

      if (chosen && !silent) {
        const stopsList = chosen.stops || [];
        let targetIdx = -1;
        if (Number.isFinite(requestedStopSeq) && requestedStopSeq > 0) {
          targetIdx = stopsList.findIndex((s) => s.sequence === requestedStopSeq);
        }
        if (targetIdx < 0) {
          targetIdx = stopsList.findIndex((s) => s.status === "PENDING" || s.status === "ARRIVED");
        }
        setCurrentStopIdx(targetIdx >= 0 ? targetIdx : 0);
      }
    } catch (err) {
      if (!silent) {
        showError("Error", err.response?.data?.message || "Failed to load route data.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [requestedRouteId, requestedStopSeq, showError]);

  useEffect(() => {
    fetchRoute(false);
    const unsubscribe = subscribeOpsSync(() => fetchRoute(true), undefined, "/driver/stream");
    const interval = setInterval(() => fetchRoute(true), 30000);
    return () => {
      unsubscribe();
      clearInterval(interval);
    };
  }, [fetchRoute]);

  const route = useMemo(
    () => routes.find((r) => r.id === selectedRouteId) || routes[0] || null,
    [routes, selectedRouteId]
  );

  const stops = route?.stops || [];
  const safeStopIdx = currentStopIdx < stops.length ? currentStopIdx : 0;
  const currentStop = stops[safeStopIdx] || null;
  const nextStop = stops[safeStopIdx + 1] || null;
  const shipmentsById = useMemo(
    () => Object.fromEntries((route?.shipments || []).map((s) => [s.id, s])),
    [route]
  );
  const currentShipment = currentStop?.shipmentId ? shipmentsById[currentStop.shipmentId] : null;

  const handleStopProgress = async (stopSequence, nextStatus) => {
    if (!route) return;
    setUpdatingStop(true);
    try {
      await driverService.updateMyStopStatus(route.id, stopSequence, nextStatus);
      showSuccess("Stop Updated", `Stop ${stopSequence} marked as ${formatStatus(nextStatus)}.`);
      await fetchRoute(true);
    } catch (err) {
      showError("Error", err.response?.data?.message || "Failed to update stop status.");
    } finally {
      setUpdatingStop(false);
    }
  };

  const handleStartNavigation = () => {
    setNavigating(true);
    setFollowDriver(true);
    start();
  };

  const handleStopNavigation = () => {
    setNavigating(false);
    setFollowDriver(false);
    stop();
  };

  const handleRecenter = () => {
    if (!position && supported) {
      start();
    }
    setRecenterSignal((s) => s + 1);
  };

  if (loading) return <LoadingSpinner fullPage message="Loading navigation workspace..." />;

  const distToCurrentKm = position && currentStop?.lat && currentStop?.lng
    ? Math.round(haversineKm(position.lat, position.lng, currentStop.lat, currentStop.lng) * 10) / 10
    : null;
  const isRouteActive = route?.status === "ACTIVE";

  return (
    <div className="space-y-4 max-w-5xl mx-auto">
      {/* Header */}
      <div className="flex flex-wrap items-start sm:items-center justify-between gap-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-xl font-bold text-slate-900">Route Navigation</h2>
            {route?.status && <StatusBadge status={route.status} />}
          </div>
          <p className="text-xs text-slate-500 mt-0.5 truncate">
            {route ? `${route.name} • ${formatDistance(route.totalDistanceKm)} • ~${formatDuration(route.estimatedDurationMin)}` : "No active route assigned"}
          </p>
        </div>

        {/* GPS Permission & Signal Badge */}
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <div
            className={`flex items-center space-x-1.5 px-3 py-1.5 rounded-full text-xs font-semibold ${
              !supported || permissionState === "denied"
                ? "bg-red-50 text-red-600"
                : gpsError
                ? "bg-red-50 text-red-600"
                : gpsLoading
                ? "bg-amber-50 text-amber-600"
                : position
                ? "bg-emerald-50 text-emerald-700"
                : "bg-slate-100 text-slate-600"
            }`}
          >
            {gpsError || permissionState === "denied" ? <WifiOff className="w-3.5 h-3.5 shrink-0" /> : <Wifi className="w-3.5 h-3.5 shrink-0" />}
            <span>
              {!supported
                ? "GPS Unsupported"
                : permissionState === "denied"
                ? "GPS Permission Denied"
                : gpsLoading
                ? "Acquiring GPS..."
                : gpsError
                ? "GPS Unavailable"
                : position
                ? `GPS Active${position.accuracy ? ` (±${Math.round(position.accuracy)}m)` : ""}`
                : "GPS Standby"}
            </span>
          </div>
          <button
            type="button"
            onClick={() => fetchRoute(true)}
            aria-label="Refresh route telemetry"
            className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Multi-Route Switcher */}
      {routes.length > 1 && (
        <div className="flex items-center gap-2 overflow-x-auto pb-1">
          {routes.map((r) => (
            <button
              key={r.id}
              type="button"
              onClick={() => {
                setSelectedRouteId(r.id);
                setSearchParams({ routeId: r.id }, { replace: true });
                setCurrentStopIdx(0);
              }}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold border shrink-0 transition-colors ${
                r.id === route?.id
                  ? "bg-slate-900 text-white border-slate-900"
                  : "bg-white text-slate-700 border-slate-200 hover:bg-slate-50"
              }`}
            >
              {r.name}
            </button>
          ))}
        </div>
      )}

      {/* GPS Error Banner */}
      {gpsError && (
        <div className="bg-red-50 border border-red-200 rounded-2xl p-4 flex items-start space-x-3 text-xs text-red-700">
          <AlertTriangle className="w-4 h-4 shrink-0 mt-0.5" />
          <div className="min-w-0">
            <p className="font-semibold">Location Tracking Unavailable</p>
            <p className="mt-0.5 break-words">{gpsError}</p>
          </div>
        </div>
      )}

      {/* Interactive Lazy-Loaded OSRM Map */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        <Suspense fallback={<div className="h-72 sm:h-80 lg:h-[420px] bg-slate-100 animate-pulse flex items-center justify-center text-xs text-slate-400">Initializing navigation map...</div>}>
          <DriverRouteMap
            route={route}
            stops={stops}
            driverPosition={position}
            activeStopSequence={currentStop?.sequence}
            recenterSignal={recenterSignal}
            followDriver={followDriver}
            scrollWheelZoom
            heightClass="h-72 sm:h-80 lg:h-[420px]"
            onSelectStop={(s) => {
              const idx = stops.findIndex((st) => st.sequence === s.sequence);
              if (idx >= 0) setCurrentStopIdx(idx);
            }}
          />
        </Suspense>

        {/* Map Controls */}
        <div className="p-3.5 sm:p-4 border-t border-slate-100 flex flex-wrap items-center gap-2 sm:gap-2.5">
          {!navigating ? (
            <button
              type="button"
              onClick={handleStartNavigation}
              disabled={!route}
              className="flex items-center space-x-2 px-4 py-2.5 min-h-[40px] bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold disabled:opacity-40 transition-colors shadow-sm"
            >
              <Play className="w-4 h-4" />
              <span>Start GPS Navigation</span>
            </button>
          ) : (
            <button
              type="button"
              onClick={handleStopNavigation}
              className="flex items-center space-x-2 px-4 py-2.5 min-h-[40px] bg-red-500 hover:bg-red-600 text-white rounded-xl text-xs font-bold transition-colors shadow-sm"
            >
              <Square className="w-4 h-4" />
              <span>Stop GPS</span>
            </button>
          )}

          <button
            type="button"
            onClick={handleRecenter}
            disabled={!route}
            className="flex items-center space-x-2 px-3 py-2.5 min-h-[40px] border border-slate-200 hover:bg-slate-50 text-slate-700 rounded-xl text-xs font-semibold disabled:opacity-40 transition-colors"
          >
            <Crosshair className="w-4 h-4 text-emerald-600" />
            <span>Recenter Map</span>
          </button>

          {navigating && (
            <button
              type="button"
              onClick={() => setFollowDriver((f) => !f)}
              className={`flex items-center space-x-2 px-3 py-2.5 min-h-[40px] border rounded-xl text-xs font-semibold transition-colors ${
                followDriver
                  ? "bg-emerald-50 border-emerald-300 text-emerald-700"
                  : "border-slate-200 hover:bg-slate-50 text-slate-600"
              }`}
            >
              <Compass className="w-4 h-4" />
              <span>{followDriver ? "Following GPS" : "Free Pan"}</span>
            </button>
          )}

          {safeStopIdx < stops.length - 1 && (
            <button
              type="button"
              onClick={() => setCurrentStopIdx((i) => Math.min(stops.length - 1, i + 1))}
              className="flex items-center space-x-2 px-3 py-2.5 min-h-[40px] border border-slate-200 hover:bg-slate-50 text-slate-700 rounded-xl text-xs font-semibold transition-colors"
            >
              <Navigation className="w-4 h-4 text-blue-600" />
              <span>Next Stop</span>
            </button>
          )}

          {currentStop && (
            <a
              href={buildGoogleMapsUrl({
                lat: currentStop.lat,
                lng: currentStop.lng,
                address: currentStop.address,
                originLat: position?.lat,
                originLng: position?.lng
              })}
              target="_blank"
              rel="noreferrer"
              className="flex items-center space-x-1.5 px-3 py-2.5 min-h-[40px] bg-blue-50 hover:bg-blue-100 text-blue-700 border border-blue-200 rounded-xl text-xs font-semibold transition-colors"
            >
              <ExternalLink className="w-3.5 h-3.5" />
              <span>Turn-by-Turn Maps</span>
            </a>
          )}

          <button
            type="button"
            onClick={() => setShowAllStops((s) => !s)}
            className="flex items-center space-x-2 px-3 py-2.5 min-h-[40px] border border-slate-200 hover:bg-slate-50 text-slate-600 rounded-xl text-xs font-semibold transition-colors sm:ml-auto"
          >
            <List className="w-4 h-4" />
            <span>{showAllStops ? "Hide Stops" : `All Stops (${stops.length})`}</span>
          </button>
        </div>
      </div>

      {/* Current + Next Destination Cards */}
      {route && (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          {/* Current Stop */}
          <div className="bg-white rounded-2xl border-2 border-amber-300 shadow-sm p-4 sm:p-5 min-w-0">
            <div className="flex items-center justify-between gap-2 mb-2">
              <p className="text-[11px] font-bold text-amber-600 uppercase tracking-wide flex items-center space-x-1.5">
                <Navigation className="w-3.5 h-3.5 shrink-0" /><span>Current Destination</span>
              </p>
              {distToCurrentKm != null && (
                <span className="text-[11px] font-bold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded-full">
                  ~{formatDistance(distToCurrentKm)} away
                </span>
              )}
            </div>
            {currentStop ? (
              <div className="text-xs space-y-1.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <p className="text-lg font-bold text-slate-900">Stop {currentStop.sequence}</p>
                  <StatusBadge status={currentStop.status} />
                </div>
                {currentShipment?.customerName && (
                  <p className="font-bold text-slate-800">{currentShipment.customerName}</p>
                )}
                <p className="font-semibold text-slate-700 break-words">{currentStop.address}</p>
                <p className="text-slate-500">{currentStop.city}</p>
                <div className="flex flex-wrap items-center gap-x-3 gap-y-0.5 text-[11px] text-slate-500">
                  {currentStop.shipmentId && <span className="font-mono text-blue-600">{currentStop.shipmentId}</span>}
                  {currentStop.estimatedArrival && (
                    <span className="inline-flex items-center gap-1"><Clock className="w-3 h-3" />ETA: {currentStop.estimatedArrival}</span>
                  )}
                </div>
                {currentStop.status !== "COMPLETED" && (
                  <div className="flex flex-wrap gap-2 pt-2">
                    {isRouteActive && currentStop.status === "PENDING" && (
                      <button
                        disabled={updatingStop}
                        onClick={() => handleStopProgress(currentStop.sequence, "ARRIVED")}
                        className="px-3 py-2 min-h-[36px] bg-amber-50 hover:bg-amber-100 text-amber-700 border border-amber-200 rounded-lg text-[11px] font-bold transition-colors disabled:opacity-50"
                      >
                        Mark Arrived
                      </button>
                    )}
                    {isRouteActive && (
                      <button
                        disabled={updatingStop}
                        onClick={() => handleStopProgress(currentStop.sequence, "COMPLETED")}
                        className="px-3 py-2 min-h-[36px] bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg text-[11px] font-bold transition-colors disabled:opacity-50"
                      >
                        Complete Stop
                      </button>
                    )}
                    {currentShipment?.deliveryId && currentShipment?.deliveryStatus === "OUT_FOR_DELIVERY" && (
                      <button
                        type="button"
                        onClick={() => navigate(`/driver/pod/${currentShipment.deliveryId}`)}
                        className="px-3 py-2 min-h-[36px] bg-blue-600 hover:bg-blue-700 text-white rounded-lg text-[11px] font-bold inline-flex items-center gap-1"
                      >
                        <FileCheck className="w-3.5 h-3.5" />
                        <span>Submit e-POD</span>
                      </button>
                    )}
                  </div>
                )}
              </div>
            ) : (
              <p className="text-xs text-slate-400">All stops completed.</p>
            )}
          </div>

          {/* Next Stop */}
          <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-4 sm:p-5 min-w-0">
            <p className="text-[11px] font-bold text-slate-500 uppercase tracking-wide mb-2 flex items-center space-x-1.5">
              <ChevronRight className="w-3.5 h-3.5 shrink-0" /><span>Next Destination</span>
            </p>
            {nextStop ? (
              <div className="text-xs space-y-1.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <p className="text-lg font-bold text-slate-700">Stop {nextStop.sequence}</p>
                  <StatusBadge status={nextStop.status} />
                </div>
                <p className="font-semibold text-slate-600 break-words">{nextStop.address}</p>
                <p className="text-slate-400">{nextStop.city}</p>
                {nextStop.estimatedArrival && (
                  <p className="text-slate-500">ETA: {nextStop.estimatedArrival}</p>
                )}
                {nextStop.shipmentId && (
                  <p className="text-blue-500 font-mono text-[11px] break-all">{nextStop.shipmentId}</p>
                )}
              </div>
            ) : (
              <p className="text-xs text-slate-400">No further stops after the current destination.</p>
            )}
          </div>
        </div>
      )}

      {/* GPS coordinates & last update timestamp bar */}
      {position && (
        <div className="bg-slate-900 text-white rounded-2xl p-4 flex flex-wrap items-center justify-between gap-2 text-xs">
          <div className="flex items-center space-x-2">
            <MapPin className="w-4 h-4 text-emerald-400 shrink-0" />
            <span className="font-semibold">Live GPS Coordinates</span>
            {position.timestamp && (
              <span className="text-[11px] text-slate-400">&bull; Updated {formatDateTime(new Date(position.timestamp).toISOString())}</span>
            )}
          </div>
          <div className="font-mono break-all">
            <span className="text-emerald-400">{position.lat.toFixed(5)}</span>
            <span className="text-slate-500 mx-1">,</span>
            <span className="text-emerald-400">{position.lng.toFixed(5)}</span>
            {position.accuracy && <span className="text-slate-400 ml-2">±{Math.round(position.accuracy)}m</span>}
            {position.speed != null && position.speed > 0 && (
              <span className="text-blue-300 ml-2">{Math.round(position.speed * 3.6)} km/h</span>
            )}
          </div>
        </div>
      )}

      {/* All Stops Drawer */}
      {showAllStops && (
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="p-4 border-b border-slate-100 flex items-center justify-between">
            <h3 className="text-sm font-bold text-slate-900">All Route Stops ({stops.length})</h3>
            <button onClick={() => setShowAllStops(false)} aria-label="Close stops list" className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-400">
              <X className="w-4 h-4" />
            </button>
          </div>
          <div className="divide-y divide-slate-100">
            {stops.map((stop, i) => (
              <div
                key={i}
                className={`p-4 flex items-start space-x-3 cursor-pointer hover:bg-slate-50 transition-colors ${i === safeStopIdx ? "bg-amber-50" : ""}`}
                onClick={() => {
                  setCurrentStopIdx(i);
                  setShowAllStops(false);
                }}
              >
                <div
                  className="w-7 h-7 rounded-full flex items-center justify-center font-bold text-xs text-white shrink-0"
                  style={{ background: stop.status === "COMPLETED" ? "#10B981" : i === safeStopIdx ? "#F59E0B" : "#2563EB" }}
                >
                  {stop.sequence}
                </div>
                <div className="text-xs flex-1 min-w-0">
                  <p className="font-semibold text-slate-800 break-words">{stop.address}</p>
                  <p className="text-slate-400">{stop.city} {stop.estimatedArrival ? `• ETA: ${stop.estimatedArrival}` : ""}</p>
                </div>
                <StatusBadge status={stop.status} />
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
