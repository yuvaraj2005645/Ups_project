import { hasValidCoords, haversineKm } from "./routeRouting";

export function pointToSegmentDistanceKm(pLat, pLng, aLat, aLng, bLat, bLng) {
  if (aLat === bLat && aLng === bLng) {
    return haversineKm(pLat, pLng, aLat, aLng);
  }
  const cosLat = Math.cos((((aLat + bLat) / 2) * Math.PI) / 180);
  const ax = aLng * cosLat;
  const ay = aLat;
  const bx = bLng * cosLat;
  const by = bLat;
  const px = pLng * cosLat;
  const py = pLat;
  const dx = bx - ax;
  const dy = by - ay;
  const lenSq = dx * dx + dy * dy;
  const t = lenSq > 0 ? Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / lenSq)) : 0;
  const projLat = aLat + t * (bLat - aLat);
  const projLng = aLng + t * (bLng - aLng);
  return haversineKm(pLat, pLng, projLat, projLng);
}

export function buildRouteBaselineWaypoints(route) {
  if (!route) return [];
  const points = [];
  if (hasValidCoords(route.originLat, route.originLng)) {
    points.push([Number(route.originLat), Number(route.originLng)]);
  }
  let addedStopCoord = false;
  const sortedStops = [...(route.stops || [])].sort(
    (a, b) => (a.sequence || a.sequenceOrder || 0) - (b.sequence || b.sequenceOrder || 0)
  );
  for (const stop of sortedStops) {
    if (hasValidCoords(stop?.lat, stop?.lng)) {
      points.push([Number(stop.lat), Number(stop.lng)]);
      addedStopCoord = true;
    }
  }
  if (!addedStopCoord && hasValidCoords(route.destinationLat, route.destinationLng)) {
    points.push([Number(route.destinationLat), Number(route.destinationLng)]);
  }
  return points;
}

function polylineDistanceKm(points) {
  if (!points || points.length < 2) return 0;
  let sum = 0;
  for (let i = 0; i < points.length - 1; i += 1) {
    sum += haversineKm(points[i][0], points[i][1], points[i + 1][0], points[i + 1][1]);
  }
  return Number(sum.toFixed(1));
}

function insertAtBestPosition(routePoints, candidate) {
  if (routePoints.length <= 1) {
    routePoints.push(candidate);
    return;
  }
  let bestIdx = routePoints.length;
  let bestDelta = Infinity;
  for (let i = 1; i <= routePoints.length; i += 1) {
    const prev = routePoints[i - 1];
    let delta;
    if (i < routePoints.length) {
      const next = routePoints[i];
      delta =
        haversineKm(prev[0], prev[1], candidate[0], candidate[1]) +
        haversineKm(candidate[0], candidate[1], next[0], next[1]) -
        haversineKm(prev[0], prev[1], next[0], next[1]);
    } else {
      delta = haversineKm(prev[0], prev[1], candidate[0], candidate[1]);
    }
    if (delta < bestDelta) {
      bestDelta = delta;
      bestIdx = i;
    }
  }
  routePoints.splice(bestIdx, 0, candidate);
}

function minCorridorDeviationKm(baseline, lat, lng) {
  if (!baseline || baseline.length === 0) return Infinity;
  if (baseline.length === 1) {
    return haversineKm(lat, lng, baseline[0][0], baseline[0][1]);
  }
  let best = Infinity;
  for (let i = 0; i < baseline.length - 1; i += 1) {
    const dist = pointToSegmentDistanceKm(
      lat,
      lng,
      baseline[i][0],
      baseline[i][1],
      baseline[i + 1][0],
      baseline[i + 1][1]
    );
    if (dist < best) best = dist;
  }
  return best;
}

const ROUTE_RANK = {
  ACTIVE: 0,
  PLANNED: 1,
  COMPLETED: 2,
  CANCELLED: 3
};

export function evaluateRoutesCompatibilityClient({
  routes = [],
  selectedShipments = [],
  vehicles = [],
  todayIso = new Date().toISOString().slice(0, 10)
}) {
  const vehicleById = new Map(vehicles.map((v) => [v.id, v]));

  const sortedRoutes = [...routes].sort((a, b) => {
    const rA = ROUTE_RANK[a.status] ?? 99;
    const rB = ROUTE_RANK[b.status] ?? 99;
    if (rA !== rB) return rA - rB;
    return String(a.id || "").localeCompare(String(b.id || ""));
  });

  return sortedRoutes.map((route) => {
    const existingIds = new Set([
      ...(route.shipmentIds || []),
      ...(route.stops || []).map((s) => s.shipmentId).filter(Boolean)
    ]);
    const addedShipments = selectedShipments.filter((s) => !existingIds.has(s.id));

    const baseline = buildRouteBaselineWaypoints(route);
    let existingDistanceKm = polylineDistanceKm(baseline);
    if (existingDistanceKm <= 0 && Number(route.totalDistanceKm || 0) > 0) {
      existingDistanceKm = Number(Number(route.totalDistanceKm).toFixed(1));
    }

    let hasInvalidShipmentCoord = false;
    let maxDeviationKm = 0;
    const validAddedCoords = [];
    for (const s of addedShipments) {
      if (!hasValidCoords(s.deliveryLat, s.deliveryLng)) {
        hasInvalidShipmentCoord = true;
      } else {
        const pt = [Number(s.deliveryLat), Number(s.deliveryLng)];
        validAddedCoords.push(pt);
        if (baseline.length > 0) {
          const dev = minCorridorDeviationKm(baseline, pt[0], pt[1]);
          if (dev > maxDeviationKm) maxDeviationKm = dev;
        }
      }
    }

    let updatedTotalDistanceKm = existingDistanceKm;
    let additionalDistanceKm = 0;
    if (baseline.length > 0 && validAddedCoords.length > 0) {
      const combined = [...baseline];
      validAddedCoords.forEach((pt) => insertAtBestPosition(combined, pt));
      updatedTotalDistanceKm = polylineDistanceKm(combined);
      additionalDistanceKm = Number(Math.max(0, updatedTotalDistanceKm - existingDistanceKm).toFixed(1));
    }

    const addedWeightKg = addedShipments.reduce((acc, s) => acc + Number(s.weightKg || 0), 0);
    const addedVolumeM3 = addedShipments.reduce((acc, s) => acc + Number(s.volumeM3 || 0), 0);
    const vehicle = route.vehicleId ? vehicleById.get(route.vehicleId) : null;

    let remainingWeightKg = null;
    let remainingVolumeM3 = null;
    let weightExceeded = false;
    let volumeExceeded = false;
    if (vehicle) {
      const curW = Number(vehicle.currentWeightKg || 0);
      const maxW = Number(vehicle.maxWeightKg || 0);
      const curV = Number(vehicle.currentVolumeM3 || 0);
      const maxV = Number(vehicle.maxVolumeM3 || 0);
      if (maxW > 0) {
        remainingWeightKg = Number(Math.max(0, maxW - (curW + addedWeightKg)).toFixed(1));
        weightExceeded = curW + addedWeightKg > maxW;
      }
      if (maxV > 0) {
        remainingVolumeM3 = Number(Math.max(0, maxV - (curV + addedVolumeM3)).toFixed(2));
        volumeExceeded = curV + addedVolumeM3 > maxV;
      }
    }

    const reasons = [];
    let compatibilityStatus = "COMPATIBLE";
    let compatible = true;
    let selectable = true;

    if (route.status === "COMPLETED") {
      compatibilityStatus = "ROUTE_COMPLETED";
      compatible = false;
      selectable = false;
      reasons.push("Route is COMPLETED and locked from further shipment assignments.");
    } else if (route.status === "CANCELLED") {
      compatibilityStatus = "ROUTE_CANCELLED";
      compatible = false;
      selectable = false;
      reasons.push("Route is CANCELLED and cannot be modified.");
    } else if (weightExceeded || volumeExceeded) {
      compatibilityStatus = "FULL_CAPACITY";
      compatible = false;
      selectable = false;
      if (weightExceeded && vehicle) {
        reasons.push(
          `Exceeds ${vehicle.registrationNumber} weight limit (${(
            Number(vehicle.currentWeightKg || 0) + addedWeightKg
          ).toFixed(1)} kg > ${vehicle.maxWeightKg} kg).`
        );
      }
      if (volumeExceeded && vehicle) {
        reasons.push(
          `Exceeds ${vehicle.registrationNumber} volume limit (${(
            Number(vehicle.currentVolumeM3 || 0) + addedVolumeM3
          ).toFixed(2)} m³ > ${vehicle.maxVolumeM3} m³).`
        );
      }
    } else if (baseline.length === 0) {
      compatibilityStatus = "INVALID_LOCATION_DATA";
      compatible = false;
      selectable = false;
      reasons.push("Route has missing or invalid (0, 0) origin/stop coordinates.");
    } else if (hasInvalidShipmentCoord) {
      compatibilityStatus = "INVALID_LOCATION_DATA";
      compatible = false;
      selectable = false;
      reasons.push("One or more selected shipments have missing or invalid (0, 0) delivery coordinates.");
    } else if (
      addedShipments.length > 0 &&
      (maxDeviationKm > 120 ||
        (existingDistanceKm > 20 && additionalDistanceKm > Math.max(180, existingDistanceKm * 0.85)))
    ) {
      compatibilityStatus = "INCOMPATIBLE";
      compatible = false;
      selectable = false;
      reasons.push(
        `Selected stops deviate ${Math.round(maxDeviationKm)} km from this corridor (+${Math.round(
          additionalDistanceKm
        )} km extra travel). Create a new route or pick a nearby corridor.`
      );
    } else {
      const geoWarn =
        addedShipments.length > 0 &&
        (maxDeviationKm > 55 ||
          (existingDistanceKm > 20 && additionalDistanceKm > Math.max(75, existingDistanceKm * 0.35)));
      const scheduledIso = route.scheduledDate ? String(route.scheduledDate).slice(0, 10) : "";
      const pastPlanned = route.status === "PLANNED" && scheduledIso && scheduledIso < todayIso;

      if (route.status === "ACTIVE" && scheduledIso && scheduledIso < todayIso) {
        reasons.push(`Active route in progress (started ${scheduledIso}).`);
      }
      if (geoWarn) {
        reasons.push(
          `Adds ~${Math.round(additionalDistanceKm)} km extra travel (${Math.round(
            maxDeviationKm
          )} km off baseline corridor).`
        );
      }
      if (pastPlanned) {
        compatibilityStatus = "PAST_SCHEDULED_DATE";
        reasons.unshift(
          `Scheduled date (${scheduledIso}) is in the past; dispatching reschedules it to today (${todayIso}).`
        );
      } else if (geoWarn) {
        compatibilityStatus = "COMPATIBLE_WITH_WARNING";
      } else {
        compatibilityStatus = "COMPATIBLE";
        reasons.push(
          addedShipments.length === 0
            ? "Selected shipments are already on this route."
            : `Aligns with corridor within ${Math.round(maxDeviationKm)} km (+${Math.round(
                additionalDistanceKm
              )} km estimated).`
        );
      }
    }

    const lastStop = (route.stops || [])[route.stops?.length - 1];
    return {
      routeId: route.id,
      routeName: route.name,
      routeStatus: route.status,
      originName: route.originName,
      originAddress: route.originAddress || route.originName,
      destinationAddress: route.destinationAddress || lastStop?.address || "",
      scheduledDate: route.scheduledDate,
      compatibilityStatus,
      compatible,
      selectable,
      summaryReason: reasons[0] || "",
      reasons,
      existingShipmentCount: existingIds.size,
      additionalShipmentCount: addedShipments.length,
      existingStopCount: route.stops?.length || 0,
      existingDistanceKm,
      additionalDistanceKm,
      updatedTotalDistanceKm: Number(updatedTotalDistanceKm.toFixed(1)),
      maxCorridorDeviationKm: Number(maxDeviationKm.toFixed(1)),
      remainingWeightKg,
      remainingVolumeM3
    };
  });
}

export const COMPATIBILITY_BADGE_CONFIG = {
  COMPATIBLE: {
    label: "Compatible",
    pillClass: "bg-emerald-100 text-emerald-800 border-emerald-200",
    cardClass: "border-slate-200 bg-white hover:border-blue-300"
  },
  COMPATIBLE_WITH_WARNING: {
    label: "Compatible with warning",
    pillClass: "bg-amber-100 text-amber-800 border-amber-200",
    cardClass: "border-amber-200 bg-amber-50/30 hover:border-amber-400"
  },
  PAST_SCHEDULED_DATE: {
    label: "Past scheduled date",
    pillClass: "bg-amber-100 text-amber-900 border-amber-300",
    cardClass: "border-amber-200 bg-amber-50/40 hover:border-amber-400"
  },
  INCOMPATIBLE: {
    label: "Incompatible",
    pillClass: "bg-rose-100 text-rose-800 border-rose-200",
    cardClass: "border-rose-200 bg-rose-50/30 opacity-85"
  },
  FULL_CAPACITY: {
    label: "Full capacity",
    pillClass: "bg-rose-100 text-rose-800 border-rose-200",
    cardClass: "border-rose-200 bg-rose-50/30 opacity-85"
  },
  ROUTE_COMPLETED: {
    label: "Route completed",
    pillClass: "bg-slate-200 text-slate-700 border-slate-300",
    cardClass: "border-slate-200 bg-slate-50 opacity-75"
  },
  ROUTE_CANCELLED: {
    label: "Route cancelled",
    pillClass: "bg-slate-200 text-slate-700 border-slate-300",
    cardClass: "border-slate-200 bg-slate-50 opacity-75"
  },
  INVALID_LOCATION_DATA: {
    label: "Invalid location data",
    pillClass: "bg-orange-100 text-orange-800 border-orange-200",
    cardClass: "border-orange-200 bg-orange-50/30 opacity-85"
  }
};
