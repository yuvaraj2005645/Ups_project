/**
 * Shared route geometry (OSRM), coordinate validation, schedule calculation,
 * and address geocoding utilities with in-memory + sessionStorage caching.
 */

const ROUTE_CACHE_PREFIX = "fleetops_osrm_v2:";
const GEOCODE_CACHE_PREFIX = "fleetops_geo_v1:";
const OSRM_TIMEOUT_MS = 9000;

const memoryRouteCache = new Map();
const memoryGeocodeCache = new Map();

export const clearRouteGeometryCache = () => {
  memoryRouteCache.clear();
  memoryGeocodeCache.clear();
};

export const extractLatLng = (pt) => {
  if (!pt) return null;
  if (Array.isArray(pt) && pt.length >= 2) {
    return { lat: Number(pt[0]), lng: Number(pt[1]) };
  }
  if (typeof pt === "object") {
    return { lat: Number(pt.lat), lng: Number(pt.lng) };
  }
  return null;
};

export const hasValidCoords = (lat, lng) => {
  const nLat = Number(lat);
  const nLng = Number(lng);
  return (
    Number.isFinite(nLat) &&
    Number.isFinite(nLng) &&
    !(Math.abs(nLat) < 0.0001 && Math.abs(nLng) < 0.0001) &&
    Math.abs(nLat) <= 90 &&
    Math.abs(nLng) <= 180
  );
};

export const haversineKm = (lat1, lng1, lat2, lng2) => {
  if (!hasValidCoords(lat1, lng1) || !hasValidCoords(lat2, lng2)) return 0;
  const R = 6371;
  const dLat = ((Number(lat2) - Number(lat1)) * Math.PI) / 180;
  const dLng = ((Number(lng2) - Number(lng1)) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos((Number(lat1) * Math.PI) / 180) *
      Math.cos((Number(lat2) * Math.PI) / 180) *
      Math.sin(dLng / 2) ** 2;
  return R * (2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
};

export const buildGoogleMapsUrl = ({ lat, lng, address, originLat, originLng }) => {
  const dest = hasValidCoords(lat, lng)
    ? `${Number(lat)},${Number(lng)}`
    : encodeURIComponent(address || "");
  if (!dest) return "https://www.google.com/maps";
  let url = `https://www.google.com/maps/dir/?api=1&destination=${dest}&travelmode=driving`;
  if (hasValidCoords(originLat, originLng)) {
    url += `&origin=${Number(originLat)},${Number(originLng)}`;
  }
  return url;
};

const readSession = (key) => {
  try {
    if (typeof sessionStorage === "undefined") return null;
    const raw = sessionStorage.getItem(key);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
};

const writeSession = (key, val) => {
  try {
    if (typeof sessionStorage === "undefined") return;
    sessionStorage.setItem(key, JSON.stringify(val));
  } catch {
    // Ignore quota failures
  }
};

/**
 * Normalizes array `[lat, lng]` or `{ lat, lng }` waypoints into valid coordinates
 * and fetches actual driving road polyline + per-leg distances & driving durations from OSRM.
 * Never silently presents straight-line fallback as road geometry.
 */
export const fetchOsrmRouteGeometry = async (waypoints, externalSignal, options = {}) => {
  const { bypassCache = false } = options || {};
  const validPoints = (waypoints || [])
    .map(extractLatLng)
    .filter((pt) => pt && hasValidCoords(pt.lat, pt.lng));

  if (validPoints.length < 2) {
    return {
      coordinates: validPoints.map((p) => [p.lat, p.lng]),
      distanceKm: 0,
      durationMin: 0,
      legs: [],
      source: "insufficient",
      errorReason: null,
      errorType: null
    };
  }

  const cacheKey = validPoints
    .map((p) => `${p.lat.toFixed(4)},${p.lng.toFixed(4)}`)
    .join(";");

  if (!bypassCache && memoryRouteCache.has(cacheKey)) {
    return memoryRouteCache.get(cacheKey);
  }
  if (!bypassCache) {
    const sessionHit = readSession(`${ROUTE_CACHE_PREFIX}${cacheKey}`);
    if (sessionHit) {
      memoryRouteCache.set(cacheKey, sessionHit);
      return sessionHit;
    }
  }

  const osrmCoords = validPoints.map((p) => `${p.lng},${p.lat}`).join(";");
  const timeoutController = new AbortController();
  let timedOut = false;
  const timeoutId = setTimeout(() => {
    timedOut = true;
    timeoutController.abort();
  }, OSRM_TIMEOUT_MS);

  const forwardAbort = () => timeoutController.abort();
  if (externalSignal) {
    if (externalSignal.aborted) {
      clearTimeout(timeoutId);
      const abortErr = new Error("Aborted");
      abortErr.name = "AbortError";
      throw abortErr;
    }
    externalSignal.addEventListener("abort", forwardAbort, { once: true });
  }

  let errorReason = "Routing service unreachable";
  let errorType = "network";

  try {
    const res = await fetch(
      `https://router.project-osrm.org/route/v1/driving/${osrmCoords}?overview=full&geometries=geojson&steps=false`,
      { signal: timeoutController.signal }
    );
    if (res.status === 429) {
      errorReason = "OSRM routing API rate limit reached (HTTP 429)";
      errorType = "rate_limit";
    } else if (!res.ok) {
      errorReason = `OSRM routing service returned HTTP ${res.status}`;
      errorType = "api_error";
    } else {
      const data = await res.json();
      const route = data?.routes?.[0];
      if (route?.geometry?.coordinates?.length > 1) {
        const legs = Array.isArray(route.legs)
          ? route.legs.map((leg) => ({
              distanceKm: Math.round(((leg.distance || 0) / 1000) * 10) / 10,
              durationMin: Math.max(1, Math.round((leg.duration || 0) / 60))
            }))
          : [];
        const result = {
          coordinates: route.geometry.coordinates.map(([lng, lat]) => [lat, lng]),
          distanceKm: Math.round(((route.distance || 0) / 1000) * 10) / 10,
          durationMin: Math.max(1, Math.round((route.duration || 0) / 60)),
          legs,
          source: "osrm",
          errorReason: null,
          errorType: null
        };
        memoryRouteCache.set(cacheKey, result);
        writeSession(`${ROUTE_CACHE_PREFIX}${cacheKey}`, result);
        return result;
      }
      errorReason = data?.message || "No drivable road route found between waypoints";
      errorType = "no_route";
    }
  } catch (err) {
    if (err?.name === "AbortError") {
      if (externalSignal?.aborted && !timedOut) {
        throw err;
      }
      errorReason = "Road routing request timed out";
      errorType = "timeout";
    } else {
      errorReason = err?.message || "Network failure contacting OSRM road routing service";
      errorType = "network";
    }
  } finally {
    clearTimeout(timeoutId);
    if (externalSignal) {
      externalSignal.removeEventListener("abort", forwardAbort);
    }
  }

  // Honest straight-line corridor fallback (strictly tagged as non-road fallback)
  let totalDist = 0;
  const fallbackLegs = [];
  for (let i = 0; i < validPoints.length - 1; i++) {
    const legDist = haversineKm(
      validPoints[i].lat,
      validPoints[i].lng,
      validPoints[i + 1].lat,
      validPoints[i + 1].lng
    );
    totalDist += legDist;
    const legRounded = Math.round(legDist * 10) / 10;
    fallbackLegs.push({
      distanceKm: legRounded,
      durationMin: legDist > 0 ? Math.max(1, Math.round((legDist / 45) * 60)) : 0
    });
  }
  const fallback = {
    coordinates: validPoints.map((p) => [p.lat, p.lng]),
    distanceKm: Math.round(totalDist * 10) / 10,
    durationMin: totalDist > 0 ? Math.max(1, Math.round((totalDist / 45) * 60)) : 0,
    legs: fallbackLegs,
    source: "straight_line",
    errorReason,
    errorType
  };
  return fallback;
};

/**
 * Formats minutes since 00:00 as HH:mm with optional (+Nd) rollover indicator.
 */
export const formatClockFromMinutes = (totalMinutes) => {
  if (!Number.isFinite(totalMinutes)) return "—";
  const rounded = Math.max(0, Math.round(totalMinutes));
  const dayOffset = Math.floor(rounded / 1440);
  const minsOfDay = rounded % 1440;
  const hh = String(Math.floor(minsOfDay / 60)).padStart(2, "0");
  const mm = String(minsOfDay % 60).padStart(2, "0");
  return dayOffset > 0 ? `${hh}:${mm} (+${dayOffset}d)` : `${hh}:${mm}`;
};

export const parseClockMinutes = (hhmm) => {
  if (!hhmm || typeof hhmm !== "string") return null;
  const match = hhmm.trim().match(/^([01]?\d|2[0-3]):([0-5]\d)$/);
  if (!match) return null;
  return Number(match[1]) * 60 + Number(match[2]);
};

/**
 * Computes distance, driving time, stop service time, operational duration,
 * per-stop ETAs, and completion time from OSRM legs (or tagged straight-line fallback).
 */
export const computeRouteSchedule = ({
  origin,
  stops = [],
  destination = null,
  osrmLegs = [],
  osrmDistanceKm = 0,
  osrmDurationMin = 0,
  source = "insufficient",
  departureTime = "09:00",
  serviceMinutesPerStop = 15
}) => {
  const originValid = Boolean(origin && hasValidCoords(origin.lat, origin.lng));
  const destValid = Boolean(destination && hasValidCoords(destination.lat, destination.lng));

  let prevLat = originValid ? Number(origin.lat) : null;
  let prevLng = originValid ? Number(origin.lng) : null;

  const legCoordsDist = [];
  for (let i = 0; i < stops.length; i += 1) {
    const s = stops[i];
    const stopValid = hasValidCoords(s.lat, s.lng);
    if (prevLat != null && prevLng != null && stopValid) {
      legCoordsDist.push(haversineKm(prevLat, prevLng, s.lat, s.lng));
    } else {
      legCoordsDist.push(0);
    }
    if (stopValid) {
      prevLat = Number(s.lat);
      prevLng = Number(s.lng);
    }
  }
  if (destValid && prevLat != null && prevLng != null) {
    legCoordsDist.push(haversineKm(prevLat, prevLng, destination.lat, destination.lng));
  }

  const startMins = parseClockMinutes(departureTime);
  let cursorMins = startMins != null ? startMins : 9 * 60;
  let totalDist = 0;
  let totalDriving = 0;
  let totalService = 0;

  let osrmLegCursor = 0;
  const stopSchedules = stops.map((stop, idx) => {
    const stopHasCoords = hasValidCoords(stop.lat, stop.lng);
    let legDistKm = Number((legCoordsDist[idx] || 0).toFixed(1));
    let legDriveMin = legDistKm > 0 ? Math.max(1, Math.round((legDistKm / 45) * 60)) : 0;

    if (osrmLegs && osrmLegs[osrmLegCursor] && (idx > 0 ? stopHasCoords : originValid && stopHasCoords)) {
      legDistKm = Number((osrmLegs[osrmLegCursor].distanceKm || legDistKm).toFixed(1));
      legDriveMin = Math.max(1, Math.round(osrmLegs[osrmLegCursor].durationMin || legDriveMin));
      osrmLegCursor += 1;
    } else if (source === "straight_line" && osrmLegs && osrmLegs[osrmLegCursor] && stopHasCoords) {
      osrmLegCursor += 1;
    }

    totalDist += legDistKm;
    totalDriving += legDriveMin;
    cursorMins += legDriveMin;
    const etaClock = formatClockFromMinutes(cursorMins);
    const serviceMin = serviceMinutesPerStop;
    totalService += serviceMin;
    cursorMins += serviceMin;

    return {
      shipmentId: stop.shipmentId,
      legDistanceKm: legDistKm,
      legDrivingMin: legDriveMin,
      serviceMin,
      estimatedArrival: etaClock,
      departureAfterStop: formatClockFromMinutes(cursorMins)
    };
  });

  if (destValid && stops.length > 0) {
    const returnStraight = legCoordsDist[stops.length] || 0;
    const returnOsrm = osrmLegs?.[osrmLegCursor];
    const retDist = returnOsrm ? Number((returnOsrm.distanceKm || 0).toFixed(1)) : Number(returnStraight.toFixed(1));
    const retDrive = returnOsrm
      ? Math.max(1, Math.round(returnOsrm.durationMin || 0))
      : (retDist > 0 ? Math.max(1, Math.round((retDist / 45) * 60)) : 0);
    totalDist += retDist;
    totalDriving += retDrive;
    cursorMins += retDrive;
  }

  const finalDistanceKm =
    osrmDistanceKm > 0 ? Number(osrmDistanceKm.toFixed(1)) : Number(totalDist.toFixed(1));
  const finalDrivingMin =
    osrmDurationMin > 0 ? Math.max(1, Math.round(osrmDurationMin)) : Math.max(0, Math.round(totalDriving));
  const finalOperationalMin = finalDrivingMin + totalService;
  const computedCompletionClock =
    stops.length > 0 && finalDrivingMin > 0
      ? formatClockFromMinutes((startMins != null ? startMins : 9 * 60) + finalOperationalMin)
      : "—";

  return {
    totalDistanceKm: finalDistanceKm,
    drivingDurationMin: finalDrivingMin,
    serviceDurationMin: totalService,
    operationalDurationMin: finalOperationalMin,
    estimatedCompletionTime: computedCompletionClock,
    stopSchedules,
    source
  };
};

const CITY_COORDINATE_ANCHORS = {
  salem: [11.6643, 78.146],
  tiruchirappalli: [10.7905, 78.7047],
  trichy: [10.7905, 78.7047],
  madurai: [9.9252, 78.1198],
  coimbatore: [11.0168, 76.9558],
  chennai: [13.0827, 80.2707],
  bengaluru: [12.9716, 77.5946],
  bangalore: [12.9716, 77.5946],
  hyderabad: [17.385, 78.4867],
  mumbai: [19.076, 72.8777],
  vellore: [12.9165, 79.1325],
  hosur: [12.7409, 77.8253]
};

/**
 * Checks whether stored coordinates are missing/invalid OR contradict an explicit
 * city named in the address (e.g., Salem shipment accidentally pointing near Kolar).
 */
export const isStopCoordinateInvalidOrMismatched = (address, city, lat, lng) => {
  if (!hasValidCoords(lat, lng)) return true;
  const text = `${city || ""} ${address || ""}`.toLowerCase();
  for (const [cityKey, [anchorLat, anchorLng]] of Object.entries(CITY_COORDINATE_ANCHORS)) {
    if (new RegExp(`\\b${cityKey}\\b`, "i").test(text)) {
      const driftKm = haversineKm(lat, lng, anchorLat, anchorLng);
      if (driftKm > 120) {
        return true;
      }
      break;
    }
  }
  return false;
};

/**
 * Resolves coordinates for an address via OpenStreetMap Nominatim when route stops lack coordinates.
 * Cached aggressively by normalized address string.
 */
export const geocodeAddressCached = async (address, signal) => {
  const normalized = (address || "").trim().toLowerCase();
  if (!normalized || normalized.length < 4) return null;

  if (memoryGeocodeCache.has(normalized)) {
    return memoryGeocodeCache.get(normalized);
  }
  const sessionHit = readSession(`${GEOCODE_CACHE_PREFIX}${normalized}`);
  if (sessionHit) {
    memoryGeocodeCache.set(normalized, sessionHit);
    return sessionHit;
  }

  try {
    const res = await fetch(
      `https://nominatim.openstreetmap.org/search?format=json&limit=1&q=${encodeURIComponent(address)}`,
      {
        signal,
        headers: { Accept: "application/json" }
      }
    );
    if (!res.ok) return null;
    const rows = await res.json();
    const first = Array.isArray(rows) ? rows[0] : null;
    if (first && hasValidCoords(first.lat, first.lon)) {
      const hit = { lat: Number(first.lat), lng: Number(first.lon) };
      memoryGeocodeCache.set(normalized, hit);
      writeSession(`${GEOCODE_CACHE_PREFIX}${normalized}`, hit);
      return hit;
    }
  } catch (err) {
    if (err?.name === "AbortError") throw err;
  }
  return null;
};
