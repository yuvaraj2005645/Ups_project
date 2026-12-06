import { useEffect, useMemo, useRef, useState } from "react";
import { Circle, MapContainer, Marker, Polyline, Popup, TileLayer, useMap } from "react-leaflet";
import L from "leaflet";
import { AlertTriangle, Navigation, Route as RouteIcon } from "lucide-react";
import { fetchOsrmRouteGeometry, geocodeAddressCached, hasValidCoords } from "../../utils/routeRouting";
import { formatDistance, formatDuration, formatStatus } from "../../utils/formatters";

const createMarkerIcon = (color, label, size = 28, highlight = false) =>
  L.divIcon({
    className: "",
    html: `<div style="background:${color};color:white;width:${size}px;height:${size}px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:11px;box-shadow:${
      highlight ? "0 0 0 4px rgba(245,158,11,0.35), 0 3px 10px rgba(0,0,0,.35)" : "0 2px 8px rgba(0,0,0,.35)"
    };border:2px solid white;">${label}</div>`,
    iconSize: [size, size],
    iconAnchor: [size / 2, size / 2],
  });

const driverGpsIcon = L.divIcon({
  className: "",
  html: `<div style="width:16px;height:16px;border-radius:50%;background:#10B981;border:3px solid white;box-shadow:0 0 0 5px rgba(16,185,129,0.28);"></div>`,
  iconSize: [16, 16],
  iconAnchor: [8, 8],
});

const stopColor = (status, isNext) => {
  if (status === "COMPLETED") return "#10B981";
  if (status === "SKIPPED") return "#64748B";
  if (isNext || status === "ARRIVED") return "#F59E0B";
  return "#2563EB";
};

function MapController({ boundsPoints, recenterTarget, recenterSignal, followDriver, driverPosition }) {
  const map = useMap();
  const prevBoundsKeyRef = useRef("");
  const prevSignalRef = useRef(0);

  useEffect(() => {
    if (!boundsPoints || boundsPoints.length === 0) return;
    const key = boundsPoints.map(([lat, lng]) => `${lat.toFixed(3)},${lng.toFixed(3)}`).join("|");
    if (key === prevBoundsKeyRef.current) return;
    prevBoundsKeyRef.current = key;

    if (boundsPoints.length === 1) {
      map.setView(boundsPoints[0], 13);
    } else {
      map.fitBounds(L.latLngBounds(boundsPoints), { padding: [36, 36], maxZoom: 14 });
    }
  }, [boundsPoints, map]);

  useEffect(() => {
    if (recenterSignal > prevSignalRef.current) {
      prevSignalRef.current = recenterSignal;
      if (recenterTarget && hasValidCoords(recenterTarget.lat, recenterTarget.lng)) {
        map.flyTo([recenterTarget.lat, recenterTarget.lng], 15, { duration: 0.8 });
      } else if (boundsPoints && boundsPoints.length > 1) {
        map.fitBounds(L.latLngBounds(boundsPoints), { padding: [36, 36], maxZoom: 14 });
      }
    }
  }, [recenterSignal, recenterTarget, boundsPoints, map]);

  useEffect(() => {
    if (followDriver && driverPosition && hasValidCoords(driverPosition.lat, driverPosition.lng)) {
      map.panTo([driverPosition.lat, driverPosition.lng], { animate: true, duration: 0.6 });
    }
  }, [followDriver, driverPosition, map]);

  return null;
}

export default function DriverRouteMap({
  route,
  stops = [],
  driverPosition = null,
  activeStopSequence = null,
  recenterSignal = 0,
  followDriver = false,
  heightClass = "h-72",
  scrollWheelZoom = false,
  onSelectStop,
  showSummaryOverlay = true,
}) {
  const [resolvedStops, setResolvedStops] = useState(stops);
  const [unresolvedAddresses, setUnresolvedAddresses] = useState([]);
  const [roadGeometry, setRoadGeometry] = useState({
    coordinates: [],
    distanceKm: 0,
    durationMin: 0,
    source: "idle",
  });

  // Resolve any missing stop coordinates cleanly via cached Nominatim geocoder
  useEffect(() => {
    let active = true;
    const controller = new AbortController();

    const syncStops = async () => {
      if (!stops || stops.length === 0) {
        setResolvedStops([]);
        setUnresolvedAddresses([]);
        return;
      }

      const missing = [];
      const nextStops = await Promise.all(
        stops.map(async (stop) => {
          if (hasValidCoords(stop.lat, stop.lng)) return stop;
          const fullAddress = [stop.address, stop.city].filter(Boolean).join(", ");
          const geo = fullAddress ? await geocodeAddressCached(fullAddress, controller.signal) : null;
          if (geo) {
            return { ...stop, lat: geo.lat, lng: geo.lng, geocoded: true };
          }
          if (fullAddress) missing.push(fullAddress);
          return stop;
        })
      );

      if (active) {
        setResolvedStops(nextStops);
        setUnresolvedAddresses(missing);
      }
    };

    syncStops().catch((err) => {
      if (err?.name !== "AbortError" && active) {
        setResolvedStops(stops);
      }
    });

    return () => {
      active = false;
      controller.abort();
    };
  }, [stops]);

  const hasOrigin = route && hasValidCoords(route.originLat, route.originLng);
  const hasDestination = route && hasValidCoords(route.destinationLat, route.destinationLng);

  const waypoints = useMemo(() => {
    const pts = [];
    if (hasOrigin) {
      pts.push({ lat: Number(route.originLat), lng: Number(route.originLng) });
    }
    resolvedStops.forEach((s) => {
      if (hasValidCoords(s.lat, s.lng)) {
        pts.push({ lat: Number(s.lat), lng: Number(s.lng) });
      }
    });
    if (hasDestination) {
      const last = pts[pts.length - 1];
      const dLat = Number(route.destinationLat);
      const dLng = Number(route.destinationLng);
      if (!last || Math.abs(last.lat - dLat) > 0.001 || Math.abs(last.lng - dLng) > 0.001) {
        pts.push({ lat: dLat, lng: dLng });
      }
    }
    return pts;
  }, [hasOrigin, hasDestination, route?.originLat, route?.originLng, route?.destinationLat, route?.destinationLng, resolvedStops]);

  // Fetch cached OSRM road route whenever verified waypoints change
  useEffect(() => {
    if (waypoints.length < 2) {
      setRoadGeometry({ coordinates: [], distanceKm: 0, durationMin: 0, source: "insufficient" });
      return undefined;
    }
    let active = true;
    const controller = new AbortController();

    fetchOsrmRouteGeometry(waypoints, controller.signal)
      .then((geo) => {
        if (active) setRoadGeometry(geo);
      })
      .catch((err) => {
        if (err?.name !== "AbortError" && active) {
          setRoadGeometry({
            coordinates: waypoints.map((w) => [w.lat, w.lng]),
            distanceKm: 0,
            durationMin: 0,
            source: "straight_line",
          });
        }
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [waypoints]);

  const nextPendingSequence = useMemo(() => {
    if (activeStopSequence != null) return activeStopSequence;
    const next = resolvedStops.find((s) => s.status === "ARRIVED" || s.status === "PENDING");
    return next ? next.sequence : null;
  }, [activeStopSequence, resolvedStops]);

  const boundsPoints = useMemo(() => {
    const pts = roadGeometry.coordinates.length > 1
      ? [...roadGeometry.coordinates]
      : waypoints.map((w) => [w.lat, w.lng]);
    if (driverPosition && hasValidCoords(driverPosition.lat, driverPosition.lng)) {
      pts.push([driverPosition.lat, driverPosition.lng]);
    }
    return pts;
  }, [roadGeometry.coordinates, waypoints, driverPosition]);

  const defaultCenter = useMemo(() => {
    if (driverPosition && hasValidCoords(driverPosition.lat, driverPosition.lng)) {
      return [driverPosition.lat, driverPosition.lng];
    }
    if (waypoints.length > 0) return [waypoints[0].lat, waypoints[0].lng];
    return [13.0827, 80.2707];
  }, [driverPosition, waypoints]);

  const displayDistKm = route?.totalDistanceKm > 0 ? route.totalDistanceKm : roadGeometry.distanceKm;
  const displayDurMin = route?.estimatedDurationMin > 0 ? route.estimatedDurationMin : roadGeometry.durationMin;

  return (
    <div className="relative w-full">
      {showSummaryOverlay && (displayDistKm > 0 || roadGeometry.source !== "idle") && (
        <div className="absolute top-2.5 right-2.5 z-[400] flex flex-wrap items-center gap-1.5 pointer-events-none">
          {displayDistKm > 0 && (
            <span className="px-2.5 py-1 rounded-lg bg-slate-900/85 text-white text-[11px] font-semibold shadow-sm backdrop-blur-sm flex items-center gap-1.5">
              <RouteIcon className="w-3 h-3 text-emerald-400" />
              <span>{formatDistance(displayDistKm)}</span>
              {displayDurMin > 0 && <span className="text-slate-300">&bull; ~{formatDuration(displayDurMin)}</span>}
            </span>
          )}
          <span
            className={`px-2 py-1 rounded-lg text-[10px] font-bold shadow-sm backdrop-blur-sm ${
              roadGeometry.source === "osrm"
                ? "bg-emerald-600/90 text-white"
                : roadGeometry.source === "straight_line"
                ? "bg-amber-500/90 text-slate-950"
                : "bg-slate-800/85 text-slate-200"
            }`}
          >
            {roadGeometry.source === "osrm"
              ? "Road Route (OSRM)"
              : roadGeometry.source === "straight_line"
              ? "Estimated Path"
              : "Coordinates Preview"}
          </span>
        </div>
      )}

      <div className={`${heightClass} w-full relative`}>
        <MapContainer center={defaultCenter} zoom={9} scrollWheelZoom={scrollWheelZoom} className="h-full w-full">
          <TileLayer
            attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
            url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
          />

          <MapController
            boundsPoints={boundsPoints}
            recenterTarget={driverPosition}
            recenterSignal={recenterSignal}
            followDriver={followDriver}
            driverPosition={driverPosition}
          />

          {driverPosition && hasValidCoords(driverPosition.lat, driverPosition.lng) && (
            <>
              <Marker position={[driverPosition.lat, driverPosition.lng]} icon={driverGpsIcon}>
                <Popup>
                  <div className="text-xs">
                    <p className="font-bold text-emerald-700">Your Current Location</p>
                    {driverPosition.accuracy && <p className="text-slate-500">Accuracy: ±{Math.round(driverPosition.accuracy)}m</p>}
                  </div>
                </Popup>
              </Marker>
              {driverPosition.accuracy && (
                <Circle
                  center={[driverPosition.lat, driverPosition.lng]}
                  radius={Math.min(driverPosition.accuracy, 500)}
                  pathOptions={{ color: "#10B981", fillColor: "#10B981", fillOpacity: 0.12, weight: 1 }}
                />
              )}
            </>
          )}

          {hasOrigin && (
            <Marker
              position={[Number(route.originLat), Number(route.originLng)]}
              icon={createMarkerIcon("#0F172A", "H", 28)}
            >
              <Popup>
                <div className="text-xs">
                  <p className="font-bold">Origin: {route.originName || "Dispatch Hub"}</p>
                  {route.originAddress && <p className="text-slate-500">{route.originAddress}</p>}
                </div>
              </Popup>
            </Marker>
          )}

          {resolvedStops
            .filter((s) => hasValidCoords(s.lat, s.lng))
            .map((stop, i) => {
              const isNext = nextPendingSequence != null && stop.sequence === nextPendingSequence;
              return (
                <Marker
                  key={`${stop.sequence}-${i}`}
                  position={[Number(stop.lat), Number(stop.lng)]}
                  icon={createMarkerIcon(stopColor(stop.status, isNext), String(stop.sequence || i + 1), isNext ? 34 : 28, isNext)}
                  eventHandlers={
                    onSelectStop
                      ? {
                          click: () => onSelectStop(stop),
                        }
                      : undefined
                  }
                >
                  <Popup>
                    <div className="text-xs space-y-0.5">
                      <p className="font-bold flex items-center gap-1">
                        <Navigation className="w-3 h-3 text-blue-600" />
                        <span>Stop {stop.sequence}{isNext ? " (Next)" : ""}</span>
                      </p>
                      <p className="font-medium text-slate-800">{stop.address}</p>
                      {stop.city && <p className="text-slate-500">{stop.city}</p>}
                      <p className="pt-0.5">
                        Status: <span className="font-semibold">{formatStatus(stop.status)}</span>
                      </p>
                      {stop.estimatedArrival && <p className="text-slate-400">ETA: {stop.estimatedArrival}</p>}
                    </div>
                  </Popup>
                </Marker>
              );
            })}

          {hasDestination && (
            <Marker
              position={[Number(route.destinationLat), Number(route.destinationLng)]}
              icon={createMarkerIcon("#7C3AED", "D", 28)}
            >
              <Popup>
                <div className="text-xs">
                  <p className="font-bold text-purple-700">Final Destination</p>
                  {route.destinationAddress && <p className="text-slate-500">{route.destinationAddress}</p>}
                </div>
              </Popup>
            </Marker>
          )}

          {roadGeometry.coordinates.length > 1 && (
            <Polyline
              positions={roadGeometry.coordinates}
              color={roadGeometry.source === "osrm" ? "#2563EB" : "#64748B"}
              weight={roadGeometry.source === "osrm" ? 4 : 3}
              dashArray={roadGeometry.source === "osrm" ? undefined : "6,6"}
            />
          )}
        </MapContainer>
      </div>

      {unresolvedAddresses.length > 0 && (
        <div className="px-3.5 py-2 bg-amber-50 border-t border-amber-200 flex items-start gap-2 text-[11px] text-amber-800">
          <AlertTriangle className="w-3.5 h-3.5 text-amber-600 shrink-0 mt-0.5" />
          <span className="break-words">
            {unresolvedAddresses.length} stop address(es) lack map coordinates and could not be geocoded automatically:{" "}
            <strong>{unresolvedAddresses.slice(0, 2).join("; ")}</strong>
            {unresolvedAddresses.length > 2 ? ` (+${unresolvedAddresses.length - 2} more)` : ""}. Showing only verified stops.
          </span>
        </div>
      )}
    </div>
  );
}
