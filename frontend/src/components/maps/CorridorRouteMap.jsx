import React, { useEffect, useMemo, useRef, useState } from "react";
import { MapContainer, TileLayer, Marker, Popup, Polyline, useMap } from "react-leaflet";
import L from "leaflet";
import { AlertTriangle, Loader2, MapPin, Navigation, RefreshCw } from "lucide-react";
import { fetchOsrmRouteGeometry, hasValidCoords } from "../../utils/routeRouting";

function createBadgeIcon(label, bgColor, borderColor = "#ffffff") {
  if (typeof L?.divIcon !== "function") return undefined;
  return L.divIcon({
    className: "fleetops-map-pin",
    html: `<div style="width:26px;height:26px;border-radius:9999px;background:${bgColor};color:#fff;border:2px solid ${borderColor};box-shadow:0 2px 6px rgba(15,23,42,0.35);display:flex;align-items:center;justify-content:center;font-size:11px;font-weight:800;">${label}</div>`,
    iconSize: [26, 26],
    iconAnchor: [13, 13],
    popupAnchor: [0, -14]
  });
}

function MapBoundsController({ points, boundsKey }) {
  const map = useMap();

  useEffect(() => {
    if (!map || !points || points.length === 0) return;
    if (points.length === 1 && typeof map.setView === "function") {
      map.setView(points[0], 11, { animate: true });
      return;
    }
    if (typeof L?.latLngBounds === "function" && typeof map.fitBounds === "function") {
      const bounds = L.latLngBounds(points);
      if (typeof bounds.isValid === "function" ? bounds.isValid() : true) {
        map.fitBounds(bounds, { padding: [36, 36], maxZoom: 13 });
      }
    }
  }, [map, boundsKey, points]);

  return null;
}

export function CorridorRouteMap({
  origin = null,
  stops = [],
  destination = null,
  heightClass = "h-72",
  onMetricsChange = null,
  showLegend = true,
  simplified = false
}) {
  const onMetricsChangeRef = useRef(onMetricsChange);
  onMetricsChangeRef.current = onMetricsChange;

  const [retryNonce, setRetryNonce] = useState(0);

  const originValid = Boolean(origin && hasValidCoords(origin.lat, origin.lng));
  const destValid = Boolean(destination && hasValidCoords(destination.lat, destination.lng));

  const { validStops, invalidStops } = useMemo(() => {
    const valid = [];
    const invalid = [];
    (stops || []).forEach((stop, index) => {
      const seq = stop?.sequence || index + 1;
      if (hasValidCoords(stop?.lat, stop?.lng)) {
        valid.push({ ...stop, displaySeq: seq });
      } else {
        invalid.push({ ...stop, displaySeq: seq });
      }
    });
    return { validStops: valid, invalidStops: invalid };
  }, [stops]);

  const fullWaypoints = useMemo(() => {
    const list = [];
    if (originValid) {
      list.push([Number(origin.lat), Number(origin.lng)]);
    }
    validStops.forEach((stop) => {
      list.push([Number(stop.lat), Number(stop.lng)]);
    });
    if (destValid) {
      list.push([Number(destination.lat), Number(destination.lng)]);
    }
    return list;
  }, [originValid, origin?.lat, origin?.lng, validStops, destValid, destination?.lat, destination?.lng]);

  const existingWaypoints = useMemo(() => {
    const existingStops = validStops.filter((s) => s.isExisting);
    if (existingStops.length === 0) return [];
    const list = [];
    if (originValid) {
      list.push([Number(origin.lat), Number(origin.lng)]);
    }
    existingStops.forEach((s) => list.push([Number(s.lat), Number(s.lng)]));
    return list;
  }, [originValid, origin?.lat, origin?.lng, validStops]);

  const waypointsKey = useMemo(
    () =>
      JSON.stringify({
        full: fullWaypoints.map(([a, b]) => [Number(a.toFixed(5)), Number(b.toFixed(5))]),
        existing: existingWaypoints.map(([a, b]) => [Number(a.toFixed(5)), Number(b.toFixed(5))])
      }),
    [fullWaypoints, existingWaypoints]
  );

  const [routeState, setRouteState] = useState({
    coordinates: [],
    distanceKm: 0,
    durationMin: 0,
    existingDistanceKm: 0,
    additionalDistanceKm: 0,
    legs: [],
    source: "insufficient",
    errorReason: null,
    errorType: null,
    loading: false
  });

  useEffect(() => {
    if (fullWaypoints.length < 2) {
      const next = {
        coordinates: [],
        distanceKm: 0,
        durationMin: 0,
        existingDistanceKm: 0,
        additionalDistanceKm: 0,
        legs: [],
        source: "insufficient",
        errorReason: null,
        errorType: null,
        loading: false
      };
      setRouteState(next);
      onMetricsChangeRef.current?.({
        ...next,
        invalidStopCount: invalidStops.length,
        originValid
      });
      return undefined;
    }

    const controller = new AbortController();
    let active = true;
    const bypassCache = retryNonce > 0;

    // Immediately clear stale geometry and metrics whenever route waypoints change
    const loadingState = {
      coordinates: [],
      distanceKm: 0,
      durationMin: 0,
      existingDistanceKm: 0,
      additionalDistanceKm: 0,
      legs: [],
      source: "loading",
      errorReason: null,
      errorType: null,
      loading: true
    };
    setRouteState(loadingState);
    onMetricsChangeRef.current?.({
      ...loadingState,
      invalidStopCount: invalidStops.length,
      originValid
    });

    Promise.all([
      fetchOsrmRouteGeometry(fullWaypoints, controller.signal, { bypassCache }),
      existingWaypoints.length >= 2
        ? fetchOsrmRouteGeometry(existingWaypoints, controller.signal, { bypassCache })
        : Promise.resolve({
            distanceKm: 0,
            durationMin: 0,
            legs: [],
            source: "insufficient",
            coordinates: []
          })
    ])
      .then(([fullRes, baseRes]) => {
        if (!active) return;

        if (fullRes.source !== "osrm") {
          const errState = {
            coordinates: [],
            distanceKm: 0,
            durationMin: 0,
            existingDistanceKm: 0,
            additionalDistanceKm: 0,
            legs: [],
            source: fullRes.source || "straight_line",
            errorReason: fullRes.errorReason || "Unable to fetch road route from routing service.",
            errorType: fullRes.errorType || "network",
            loading: false
          };
          setRouteState(errState);
          onMetricsChangeRef.current?.({
            ...errState,
            invalidStopCount: invalidStops.length,
            originValid
          });
          return;
        }

        const totalKm = Number((fullRes.distanceKm || 0).toFixed(1));
        const baseKm = baseRes.source === "osrm" ? Number((baseRes.distanceKm || 0).toFixed(1)) : 0;
        const addKm =
          existingWaypoints.length >= 2 && baseKm > 0
            ? Number(Math.max(0, totalKm - baseKm).toFixed(1))
            : totalKm;

        const next = {
          coordinates: fullRes.coordinates,
          distanceKm: totalKm,
          durationMin: Math.max(1, Math.round(fullRes.durationMin || 0)),
          existingDistanceKm: baseKm,
          additionalDistanceKm: addKm,
          legs: Array.isArray(fullRes.legs) ? fullRes.legs : [],
          source: "osrm",
          errorReason: null,
          errorType: null,
          loading: false
        };
        setRouteState(next);
        onMetricsChangeRef.current?.({
          ...next,
          invalidStopCount: invalidStops.length,
          originValid
        });
      })
      .catch((err) => {
        if (!active || err?.name === "AbortError") return;
        const errState = {
          coordinates: [],
          distanceKm: 0,
          durationMin: 0,
          existingDistanceKm: 0,
          additionalDistanceKm: 0,
          legs: [],
          source: "straight_line",
          errorReason: err?.message || "Road routing service failed.",
          errorType: "network",
          loading: false
        };
        setRouteState(errState);
        onMetricsChangeRef.current?.({
          ...errState,
          invalidStopCount: invalidStops.length,
          originValid
        });
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [waypointsKey, retryNonce, invalidStops.length, originValid]); // eslint-disable-line react-hooks/exhaustive-deps

  const mapCenter = fullWaypoints[0] || null;
  const polyBoundsPoints = useMemo(() => {
    const coords = routeState.coordinates || [];
    if (routeState.source === "osrm" && coords.length >= 2) {
      const step = Math.max(1, Math.floor(coords.length / 24));
      const sampled = [];
      for (let i = 0; i < coords.length; i += step) {
        sampled.push(coords[i]);
      }
      sampled.push(coords[coords.length - 1]);
      return [...fullWaypoints, ...sampled];
    }
    return fullWaypoints;
  }, [fullWaypoints, routeState.coordinates, routeState.source]);

  const effectiveBoundsKey = `${waypointsKey}:${routeState.coordinates?.length || 0}`;

  if (!mapCenter) {
    return (
      <div className="rounded-2xl border border-amber-200 bg-amber-50/90 p-5 text-center space-y-2">
        <AlertTriangle className="w-6 h-6 text-amber-600 mx-auto" />
        <p className="text-xs font-bold text-amber-950">
          Map cannot be rendered — valid coordinates are missing
        </p>
        <p className="text-[11px] text-amber-800 max-w-md mx-auto">
          {!originValid ? "Origin warehouse coordinates are missing or invalid. " : ""}
          {invalidStops.length > 0
            ? `Location unavailable for: ${invalidStops
                .map((s) => s.shipmentId || s.address || `Stop ${s.displaySeq}`)
                .join(", ")}.`
            : "Select locations with valid coordinates to display the route map."}
        </p>
      </div>
    );
  }

  return (
    <div className="space-y-2">
      {(invalidStops.length > 0 || !originValid || routeState.source === "straight_line") && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-[11px] font-medium text-amber-900"
        >
          <div className="flex items-start gap-2">
            <AlertTriangle className="w-3.5 h-3.5 text-amber-600 shrink-0 mt-0.5" />
            <span>
              {!originValid && "Origin warehouse location unavailable. "}
              {invalidStops.length > 0 &&
                `Excluded ${invalidStops.length} stop(s) with unavailable coordinates (${invalidStops
                  .map((s) => s.shipmentId || `Stop ${s.displaySeq}`)
                  .join(", ")}). `}
              {routeState.source === "straight_line" &&
                `Route calculation error (${routeState.errorReason || "routing unavailable"}). Showing markers only without fabricated route lines.`}
            </span>
          </div>
          {routeState.source === "straight_line" && fullWaypoints.length >= 2 && (
            <button
              type="button"
              onClick={() => setRetryNonce((n) => n + 1)}
              className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-white border border-amber-300 hover:bg-amber-100 text-amber-950 font-bold shrink-0"
            >
              <RefreshCw className="w-3 h-3" />
              Retry
            </button>
          )}
        </div>
      )}

      <div className={`${heightClass} rounded-xl overflow-hidden border border-slate-200 bg-slate-100 relative`}>
        {routeState.loading && (
          <div className="absolute top-2.5 right-2.5 z-[400] inline-flex items-center gap-1.5 rounded-lg bg-white/95 px-2.5 py-1 text-[11px] font-bold text-slate-700 shadow border border-slate-200">
            <Loader2 className="w-3 h-3 animate-spin text-primary" />
            Calculating road route...
          </div>
        )}
        {!simplified && !routeState.loading && routeState.source === "osrm" && (
          <div className="absolute top-2.5 right-2.5 z-[400] inline-flex items-center gap-1 rounded-lg bg-emerald-50/95 px-2.5 py-1 text-[10px] font-bold text-emerald-800 shadow-sm border border-emerald-200">
            <Navigation className="w-3 h-3" />
            OSRM Road Route ({routeState.distanceKm} km)
          </div>
        )}
        <MapContainer center={mapCenter} zoom={7} className="h-full w-full z-0">
          <TileLayer
            attribution="&copy; OpenStreetMap"
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />
          <MapBoundsController points={polyBoundsPoints} boundsKey={effectiveBoundsKey} />

          {originValid && (
            <Marker
              position={[Number(origin.lat), Number(origin.lng)]}
              icon={createBadgeIcon("H", "#0f172a")}
            >
              <Popup>
                <div className="text-xs space-y-0.5">
                  <p className="font-bold text-slate-900">Origin Hub: {origin.name || "Dispatch Hub"}</p>
                  {origin.address && <p className="text-slate-600">{origin.address}</p>}
                </div>
              </Popup>
            </Marker>
          )}

          {validStops.map((stop, idx) => {
            const isFinalStop = !destValid && idx === validStops.length - 1;
            const pinColor = stop.isExisting
              ? "#2563eb"
              : isFinalStop
                ? "#dc2626"
                : "#059669";
            return (
              <Marker
                key={`${stop.shipmentId || "stop"}-${idx}-${stop.lat}-${stop.lng}`}
                position={[Number(stop.lat), Number(stop.lng)]}
                icon={createBadgeIcon(String(stop.displaySeq), pinColor)}
              >
                <Popup>
                  <div className="text-xs space-y-0.5">
                    <p className="font-bold text-slate-900">
                      Stop {stop.displaySeq} •{" "}
                      {stop.isExisting
                        ? "Existing Route Stop"
                        : isFinalStop
                          ? "Final Delivery Stop"
                          : "Delivery Stop"}
                    </p>
                    {stop.shipmentId && <p className="font-semibold text-primary">{stop.shipmentId}</p>}
                    {stop.customerName && <p>{stop.customerName}</p>}
                    <p className="text-slate-600">{stop.address || stop.city}</p>
                  </div>
                </Popup>
              </Marker>
            );
          })}

          {destValid && (
            <Marker
              position={[Number(destination.lat), Number(destination.lng)]}
              icon={createBadgeIcon("R", "#7c3aed")}
            >
              <Popup>
                <div className="text-xs space-y-0.5">
                  <p className="font-bold text-slate-900">
                    Return / Destination Hub: {destination.name || "Destination Warehouse"}
                  </p>
                  {destination.address && <p className="text-slate-600">{destination.address}</p>}
                </div>
              </Popup>
            </Marker>
          )}

          {routeState.source === "osrm" && routeState.coordinates?.length >= 2 && (
            <Polyline
              positions={routeState.coordinates}
              pathOptions={{
                color: "#1d4ed8",
                weight: 4.5,
                opacity: 0.9
              }}
            />
          )}
        </MapContainer>
      </div>

      {showLegend && (
        <div className="flex flex-wrap items-center gap-3 text-[11px] text-slate-600 px-0.5">
          <span className="inline-flex items-center gap-1.5 font-semibold">
            <span className="w-3 h-3 rounded-full bg-slate-900 inline-block" /> Origin Hub (H)
          </span>
          {existingWaypoints.length >= 2 && (
            <span className="inline-flex items-center gap-1.5 font-semibold">
              <span className="w-3 h-3 rounded-full bg-blue-600 inline-block" /> Existing Stops
            </span>
          )}
          <span className="inline-flex items-center gap-1.5 font-semibold">
            <span className="w-3 h-3 rounded-full bg-emerald-600 inline-block" /> Delivery Stops
          </span>
          {!destValid && validStops.length > 0 && (
            <span className="inline-flex items-center gap-1.5 font-semibold">
              <span className="w-3 h-3 rounded-full bg-red-600 inline-block" /> Final Stop
            </span>
          )}
          {destValid && (
            <span className="inline-flex items-center gap-1.5 font-semibold">
              <span className="w-3 h-3 rounded-full bg-violet-600 inline-block" /> Return Warehouse (R)
            </span>
          )}
          {!simplified && (
            <span className="inline-flex items-center gap-1 text-slate-500 ml-auto">
              <MapPin className="w-3 h-3" /> Auto-fit to all valid stops
            </span>
          )}
        </div>
      )}
    </div>
  );
}
