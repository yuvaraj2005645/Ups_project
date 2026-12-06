import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import "leaflet/dist/leaflet.css";
import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Compass,
  HelpCircle,
  RefreshCw
} from "lucide-react";
import { shipmentService } from "../../services/shipmentService";
import { routeService } from "../../services/routeService";
import { vehicleService } from "../../services/vehicleService";
import { driverService } from "../../services/driverService";
import { warehouseService } from "../../services/warehouseService";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { ConfirmModal } from "../../components/ConfirmModal";
import { useToast } from "../../components/Toast";
import { WorkflowStepper } from "../../components/help/WorkflowStepper";
import { CorridorRouteMap } from "../../components/maps/CorridorRouteMap";
import { WizardGuideModal } from "../../components/operations/WizardGuideModal";
import {
  extractShipmentCity,
  WizardStep1Shipments
} from "../../components/operations/WizardStep1Shipments";
import {
  CreateRouteConfigFields,
  RouteStopSequencePanel,
  RouteThreeMetricStrip
} from "../../components/operations/CreateRouteStepPanel";
import { WizardStep3Vehicle } from "../../components/operations/WizardStep3Vehicle";
import { WizardStep4Driver } from "../../components/operations/WizardStep4Driver";
import { WizardStep5Review } from "../../components/operations/WizardStep5Review";
import {
  COMPATIBILITY_BADGE_CONFIG,
  evaluateRoutesCompatibilityClient
} from "../../utils/routeCompatibility";
import {
  computeRouteSchedule,
  geocodeAddressCached,
  hasValidCoords,
  haversineKm,
  isStopCoordinateInvalidOrMismatched,
  parseClockMinutes
} from "../../utils/routeRouting";
import { emitOpsSync } from "../../utils/opsSync";

const GUIDE_DISMISSED_KEY = "fleetops_assign_guide_dismissed";

const WIZARD_STEPS = [
  { step: 1, title: "Select Shipments" },
  { step: 2, title: "Select or Create Route" },
  { step: 3, title: "Select Vehicle" },
  { step: 4, title: "Select Driver" },
  { step: 5, title: "Review and Confirm" }
];

const SIMPLE_COMPAT_LABELS = {
  COMPATIBLE: "Compatible",
  COMPATIBLE_WITH_WARNING: "Compatible (Minor Detour)",
  PAST_SCHEDULED_DATE: "Compatible (Date Updates to Today)",
  INCOMPATIBLE: "Different Geographic Area",
  FULL_CAPACITY: "Not Enough Vehicle Space",
  ROUTE_COMPLETED: "Route Already Completed",
  ROUTE_CANCELLED: "Route Cancelled",
  INVALID_LOCATION_DATA: "Missing Location Coordinates"
};

function readGuideDismissed() {
  try {
    if (typeof localStorage === "undefined") return false;
    return localStorage.getItem(GUIDE_DISMISSED_KEY) === "true";
  } catch {
    return false;
  }
}

export const ShipmentAssignmentWizardPage = () => {
  const { success, error: toastError } = useToast();

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState("");
  const [completedRoute, setCompletedRoute] = useState(null);

  const [shipments, setShipments] = useState([]);
  const [routes, setRoutes] = useState([]);
  const [vehicles, setVehicles] = useState([]);
  const [drivers, setDrivers] = useState([]);
  const [warehouses, setWarehouses] = useState([]);

  const [currentStep, setCurrentStep] = useState(1);

  // Beginner Help Guide
  const [guideOpen, setGuideOpen] = useState(false);
  const [guideDismissed, setGuideDismissed] = useState(readGuideDismissed);

  // Step 1
  const [shipmentSearch, setShipmentSearch] = useState("");
  const [cityFilter, setCityFilter] = useState("");
  const [priorityFilter, setPriorityFilter] = useState("");
  const [selectedShipmentIds, setSelectedShipmentIds] = useState([]);
  const [showUnavailableShipments, setShowUnavailableShipments] = useState(false);

  // Step 2
  const [routeMode, setRouteMode] = useState("create"); // "create" | "existing"
  const [selectedExistingRouteId, setSelectedExistingRouteId] = useState("");
  const [showUnavailableRoutes, setShowUnavailableRoutes] = useState(false);
  const [selectedWarehouseId, setSelectedWarehouseId] = useState("");
  const [returnWarehouseId, setReturnWarehouseId] = useState("");
  const [routeName, setRouteName] = useState("");
  const [routeNameEdited, setRouteNameEdited] = useState(false);
  const [scheduledDate, setScheduledDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [departureTime, setDepartureTime] = useState("09:00");
  const [routePriority, setRoutePriority] = useState("STANDARD");
  const [routeDescription, setRouteDescription] = useState("");
  const [orderedStops, setOrderedStops] = useState([]);
  const [optimizing, setOptimizing] = useState(false);
  const [optimizationPreview, setOptimizationPreview] = useState(null);
  const [routeOptimizedApplied, setRouteOptimizedApplied] = useState(false);
  const [locatingStopId, setLocatingStopId] = useState(null);
  const [persistedDraftRoute, setPersistedDraftRoute] = useState(null);
  const [showCreateDraftConfirm, setShowCreateDraftConfirm] = useState(false);
  const [savingDraft, setSavingDraft] = useState(false);
  const [serverCompatibility, setServerCompatibility] = useState({});
  const [compatibilityLoading, setCompatibilityLoading] = useState(false);
  const [osrmMetrics, setOsrmMetrics] = useState({
    distanceKm: 0,
    durationMin: 0,
    existingDistanceKm: 0,
    additionalDistanceKm: 0,
    legs: [],
    source: "insufficient",
    errorReason: null,
    loading: false,
    invalidStopCount: 0
  });

  // Step 3, 4 & Final Confirm Modal
  const [selectedVehicleId, setSelectedVehicleId] = useState("");
  const [selectedDriverId, setSelectedDriverId] = useState("");
  const [showConfirmDialog, setShowConfirmDialog] = useState(false);

  const fetchAllData = useCallback(async () => {
    setLoading(true);
    setLoadError("");
    try {
      const [shipmentRes, routeRes, vehicleRes, driverRes, warehouseRes] = await Promise.all([
        shipmentService.getAll(),
        routeService.getAll(),
        vehicleService.getAll(),
        driverService.getAll(),
        warehouseService.getAll()
      ]);

      const whList = Array.isArray(warehouseRes) ? warehouseRes : [];
      setShipments(Array.isArray(shipmentRes) ? shipmentRes : []);
      setRoutes(Array.isArray(routeRes) ? routeRes : []);
      setVehicles(Array.isArray(vehicleRes) ? vehicleRes : []);
      setDrivers(Array.isArray(driverRes) ? driverRes : []);
      setWarehouses(whList);

      if (whList.length > 0) {
        const firstActiveWh = whList.find((w) => !w.status || w.status === "ACTIVE") || whList[0];
        setSelectedWarehouseId((prev) => prev || firstActiveWh.id);
      }
    } catch (err) {
      setLoadError(
        err?.response?.data?.message ||
          "Unable to load dispatch records. Please check your connection and retry."
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchAllData();
  }, [fetchAllData]);

  const handleToggleGuideDismiss = (checked) => {
    setGuideDismissed(checked);
    try {
      if (typeof localStorage !== "undefined") {
        localStorage.setItem(GUIDE_DISMISSED_KEY, String(checked));
      }
    } catch {
      // Ignore storage failures
    }
  };

  // Maps & Lookups
  const openRoutesById = useMemo(() => {
    const map = new Map();
    for (const r of routes) {
      if (r.status === "PLANNED" || r.status === "ACTIVE") {
        map.set(r.id, r);
      }
    }
    return map;
  }, [routes]);

  const shipmentsById = useMemo(
    () => new Map(shipments.map((s) => [s.id, s])),
    [shipments]
  );

  const vehiclesById = useMemo(
    () => new Map(vehicles.map((v) => [v.id, v])),
    [vehicles]
  );

  const cityOptions = useMemo(() => {
    const set = new Set();
    for (const s of shipments) {
      const city = extractShipmentCity(s);
      if (city && city !== "—") set.add(city);
    }
    return Array.from(set).sort();
  }, [shipments]);

  // Step 1 Classification + Search/City/Priority Filters
  const classifiedShipments = useMemo(() => {
    const q = shipmentSearch.trim().toLowerCase();
    const eligible = [];
    const unavailable = [];

    for (const s of shipments) {
      const attachedOpenRoute = s.routeId ? openRoutesById.get(s.routeId) : null;
      const city = extractShipmentCity(s);

      let exclusionReason = null;
      if (s.status === "DELIVERED") {
        exclusionReason = "Already delivered.";
      } else if (s.status === "CANCELLED") {
        exclusionReason = "Cancelled.";
      } else if (s.status === "RETURNED") {
        exclusionReason = "Returned shipment.";
      } else if (s.routeId && attachedOpenRoute) {
        exclusionReason = `Already assigned (${attachedOpenRoute.name || s.routeId}).`;
      } else if (s.status && s.status !== "PENDING") {
        exclusionReason = "Not ready for dispatch.";
      }

      if (exclusionReason) {
        unavailable.push({ ...s, exclusionReason });
        continue;
      }

      if (cityFilter && city.toLowerCase() !== cityFilter.toLowerCase()) continue;
      if (priorityFilter && (s.priority || "STANDARD") !== priorityFilter) continue;

      const haystack = [
        s.id,
        s.trackingNumber,
        s.customerName,
        city,
        s.deliveryAddress
      ]
        .filter(Boolean)
        .join(" ")
        .toLowerCase();
      if (q && !haystack.includes(q)) continue;

      eligible.push(s);
    }
    return { eligible, unavailable };
  }, [shipments, shipmentSearch, cityFilter, priorityFilter, openRoutesById]);

  const selectedShipments = useMemo(
    () => shipments.filter((s) => selectedShipmentIds.includes(s.id)),
    [shipments, selectedShipmentIds]
  );

  const selectedTotals = useMemo(
    () =>
      selectedShipments.reduce(
        (acc, s) => ({
          weightKg: acc.weightKg + Number(s.weightKg || 0),
          volumeM3: acc.volumeM3 + Number(s.volumeM3 || 0)
        }),
        { weightKg: 0, volumeM3: 0 }
      ),
    [selectedShipments]
  );

  const selectedExistingRoute = useMemo(
    () => routes.find((r) => r.id === selectedExistingRouteId) || null,
    [routes, selectedExistingRouteId]
  );

  // Backend compatibility check for existing routes
  useEffect(() => {
    if (
      selectedShipmentIds.length === 0 ||
      currentStep !== 2 ||
      routeMode !== "existing" ||
      typeof routeService.evaluateCompatibility !== "function"
    ) {
      return;
    }

    let cancelled = false;
    setCompatibilityLoading(true);
    routeService
      .evaluateCompatibility({ shipmentIds: selectedShipmentIds })
      .then((items) => {
        if (cancelled || !Array.isArray(items)) return;
        const map = {};
        items.forEach((item) => {
          if (item?.routeId) map[item.routeId] = item;
        });
        setServerCompatibility(map);
      })
      .catch(() => {
        if (!cancelled) setServerCompatibility({});
      })
      .finally(() => {
        if (!cancelled) setCompatibilityLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [selectedShipmentIds, currentStep, routeMode]);

  const routeCompatibilityList = useMemo(() => {
    const clientList = evaluateRoutesCompatibilityClient({
      routes,
      selectedShipments,
      vehicles
    });
    return clientList.map((item) => {
      const serverItem = serverCompatibility[item.routeId];
      return serverItem ? { ...item, ...serverItem } : item;
    });
  }, [routes, selectedShipments, vehicles, serverCompatibility]);

  const compatibleExistingRoutes = useMemo(
    () => routeCompatibilityList.filter((item) => item.selectable),
    [routeCompatibilityList]
  );

  const unavailableExistingRoutes = useMemo(
    () => routeCompatibilityList.filter((item) => !item.selectable),
    [routeCompatibilityList]
  );

  const selectedExistingCompat = useMemo(
    () => routeCompatibilityList.find((item) => item.routeId === selectedExistingRouteId) || null,
    [routeCompatibilityList, selectedExistingRouteId]
  );

  // Sync orderedStops cleanly across both modes
  useEffect(() => {
    if (routeMode === "existing" && selectedExistingRoute) {
      const existingStops = [...(selectedExistingRoute.stops || [])]
        .sort((a, b) => (a.sequence || a.sequenceOrder || 0) - (b.sequence || b.sequenceOrder || 0))
        .map((st, idx) => {
          const linkedShipment = st.shipmentId ? shipmentsById.get(st.shipmentId) : null;
          const sid = st.shipmentId || `EXISTING-STOP-${idx + 1}`;
          return {
            shipmentId: sid,
            customerName: linkedShipment?.customerName || st.city || "Existing Stop",
            address: st.address || linkedShipment?.deliveryAddress || st.city || "Existing Stop",
            city: st.city || "",
            lat: Number(st.lat || linkedShipment?.deliveryLat || 0),
            lng: Number(st.lng || linkedShipment?.deliveryLng || 0),
            weightKg: Number(linkedShipment?.weightKg || 0),
            volumeM3: Number(linkedShipment?.volumeM3 || 0),
            isExisting: true,
            status: st.status || "PENDING",
            estimatedArrival: st.estimatedArrival || null,
            notes: st.notes || null
          };
        });

      const existingShipmentKeys = new Set(existingStops.map((s) => s.shipmentId));
      const newStopEntries = selectedShipments
        .filter((s) => !existingShipmentKeys.has(s.id))
        .map((s) => ({
          shipmentId: s.id,
          customerName: s.customerName || "Customer",
          address: s.deliveryAddress || s.deliveryCity || "Delivery Stop",
          city: extractShipmentCity(s),
          lat: Number(s.deliveryLat || 0),
          lng: Number(s.deliveryLng || 0),
          weightKg: Number(s.weightKg || 0),
          volumeM3: Number(s.volumeM3 || 0),
          isExisting: false,
          status: "PENDING"
        }));

      const desiredByKey = new Map(
        [...existingStops, ...newStopEntries].map((st) => [st.shipmentId, st])
      );

      setOrderedStops((prev) => {
        const prevExistingCount = prev.filter((p) => p.isExisting).length;
        const canKeepCustomOrder =
          prevExistingCount > 0 &&
          prev.every((p) => desiredByKey.has(p.shipmentId)) &&
          prev.length === desiredByKey.size;
        const merged = canKeepCustomOrder
          ? prev.map((p) => desiredByKey.get(p.shipmentId))
          : [...existingStops, ...newStopEntries];
        return merged.map((item, idx) => ({ ...item, sequence: idx + 1 }));
      });
      return;
    }

    setOrderedStops((prev) => {
      const existingByShipmentId = new Map(
        prev.filter((st) => !st.isExisting).map((st) => [st.shipmentId, st])
      );
      const next = [];
      for (const st of prev) {
        if (!st.isExisting && selectedShipmentIds.includes(st.shipmentId)) {
          next.push(st);
        }
      }
      for (const s of selectedShipments) {
        if (!existingByShipmentId.has(s.id)) {
          const stopCity = extractShipmentCity(s);
          const stopAddr = s.deliveryAddress || s.deliveryCity || "Delivery Stop";
          const rawLat = Number(s.deliveryLat || 0);
          const rawLng = Number(s.deliveryLng || 0);
          const suspectCoords = isStopCoordinateInvalidOrMismatched(
            stopAddr,
            stopCity,
            rawLat,
            rawLng
          );
          next.push({
            shipmentId: s.id,
            customerName: s.customerName || "Customer",
            address: stopAddr,
            city: stopCity,
            lat: suspectCoords ? 0 : rawLat,
            lng: suspectCoords ? 0 : rawLng,
            weightKg: Number(s.weightKg || 0),
            volumeM3: Number(s.volumeM3 || 0),
            priority: s.priority || "STANDARD",
            expectedDeliveryDate: s.expectedDeliveryDate || null,
            pinned: false,
            geocodeFailed: false,
            isExisting: false,
            status: "PENDING"
          });
        }
      }
      return next.map((item, idx) => ({ ...item, sequence: idx + 1 }));
    });
  }, [routeMode, selectedExistingRoute, selectedShipmentIds, selectedShipments, shipmentsById]);

  const autoGeocodedRef = useRef(new Set());

  // Automatically resolve missing or city-mismatched shipment coordinates via Nominatim
  useEffect(() => {
    if (currentStep !== 2) return undefined;
    const candidates = orderedStops.filter(
      (st) =>
        !hasValidCoords(st.lat, st.lng) &&
        st.address &&
        !st.geocodeFailed &&
        !autoGeocodedRef.current.has(st.shipmentId)
    );
    if (candidates.length === 0) return undefined;

    const controller = new AbortController();
    let active = true;

    (async () => {
      for (const st of candidates) {
        if (!active) break;
        autoGeocodedRef.current.add(st.shipmentId);
        setLocatingStopId(st.shipmentId);
        try {
          const query =
            st.city && !String(st.address).toLowerCase().includes(String(st.city).toLowerCase())
              ? `${st.address}, ${st.city}`
              : st.address;
          const resolved = await geocodeAddressCached(query, controller.signal);
          if (!active) break;
          if (resolved && hasValidCoords(resolved.lat, resolved.lng)) {
            setOrderedStops((prev) =>
              prev.map((item) =>
                item.shipmentId === st.shipmentId
                  ? { ...item, lat: resolved.lat, lng: resolved.lng, geocodeFailed: false }
                  : item
              )
            );
          } else {
            setOrderedStops((prev) =>
              prev.map((item) =>
                item.shipmentId === st.shipmentId ? { ...item, geocodeFailed: true } : item
              )
            );
          }
        } catch (err) {
          if (err?.name === "AbortError") break;
          if (active) {
            setOrderedStops((prev) =>
              prev.map((item) =>
                item.shipmentId === st.shipmentId ? { ...item, geocodeFailed: true } : item
              )
            );
          }
        }
      }
      if (active) setLocatingStopId(null);
    })();

    return () => {
      active = false;
      controller.abort();
    };
  }, [currentStep, orderedStops]);

  const selectedWarehouse = useMemo(
    () => warehouses.find((w) => w.id === selectedWarehouseId) || null,
    [warehouses, selectedWarehouseId]
  );

  const returnWarehouse = useMemo(
    () => warehouses.find((w) => w.id === returnWarehouseId) || null,
    [warehouses, returnWarehouseId]
  );

  const returnWarehouseDetails = useMemo(() => {
    if (!returnWarehouse) return null;
    return {
      name: returnWarehouse.name,
      address: `${returnWarehouse.address || ""}${returnWarehouse.city ? `, ${returnWarehouse.city}` : ""}`.replace(/^,\s*/, ""),
      lat: Number(returnWarehouse.lat || 0),
      lng: Number(returnWarehouse.lng || 0),
      isReturnWarehouse: true
    };
  }, [returnWarehouse]);

  useEffect(() => {
    if (routeMode === "existing" && selectedExistingRoute) {
      if (selectedExistingRoute.vehicleId) {
        setSelectedVehicleId(selectedExistingRoute.vehicleId);
      }
      if (selectedExistingRoute.driverId) {
        setSelectedDriverId(selectedExistingRoute.driverId);
      }
      if (selectedExistingRoute.scheduledDate) {
        setScheduledDate(selectedExistingRoute.scheduledDate);
      }
    }
  }, [routeMode, selectedExistingRoute]);

  const originDetails = useMemo(() => {
    if (routeMode === "existing" && selectedExistingRoute) {
      return {
        name: selectedExistingRoute.originName || "Route Origin",
        address: selectedExistingRoute.originAddress || "",
        lat: Number(selectedExistingRoute.originLat || 0),
        lng: Number(selectedExistingRoute.originLng || 0)
      };
    }
    if (selectedWarehouse) {
      return {
        name: selectedWarehouse.name,
        address: `${selectedWarehouse.address || ""}${selectedWarehouse.city ? `, ${selectedWarehouse.city}` : ""}`.replace(/^,\s*/, ""),
        lat: Number(selectedWarehouse.lat || 0),
        lng: Number(selectedWarehouse.lng || 0)
      };
    }
    const first = selectedShipments[0];
    return {
      name: "Pickup Origin",
      address: first?.pickupAddress || "",
      lat: Number(first?.pickupLat || 0),
      lng: Number(first?.pickupLng || 0)
    };
  }, [routeMode, selectedExistingRoute, selectedWarehouse, selectedShipments]);

  const todayIso = useMemo(() => new Date().toISOString().slice(0, 10), []);

  const suggestedRouteName = useMemo(() => {
    const cityNames = [];
    for (const st of orderedStops) {
      const candidate = st.city && st.city !== "—" ? st.city : "";
      if (candidate && !cityNames.includes(candidate)) {
        cityNames.push(candidate);
      }
    }
    const destSummary =
      cityNames.length === 0
        ? "Dispatch"
        : cityNames.length === 1
          ? cityNames[0]
          : cityNames.length === 2
            ? `${cityNames[0]} & ${cityNames[1]}`
            : `${cityNames[0]} → ${cityNames[cityNames.length - 1]}`;
    return `${originDetails.name || "Hub"} → ${destSummary}`;
  }, [orderedStops, originDetails.name]);

  useEffect(() => {
    if (!routeNameEdited && routeMode === "create") {
      setRouteName(suggestedRouteName);
    }
  }, [suggestedRouteName, routeNameEdited, routeMode]);

  const routeSchedule = useMemo(
    () =>
      computeRouteSchedule({
        origin: originDetails,
        stops: orderedStops,
        destination: routeMode === "create" ? returnWarehouseDetails : null,
        osrmLegs: osrmMetrics.legs || [],
        osrmDistanceKm: osrmMetrics.distanceKm || 0,
        osrmDurationMin: osrmMetrics.durationMin || 0,
        source: osrmMetrics.source || "insufficient",
        departureTime,
        serviceMinutesPerStop: 15
      }),
    [originDetails, orderedStops, routeMode, returnWarehouseDetails, osrmMetrics, departureTime]
  );

  const routeMetrics = useMemo(() => {
    const fallbackExistingKm = Number(
      (routeMode === "existing" && selectedExistingCompat
        ? selectedExistingCompat.existingDistanceKm || 0
        : 0
      ).toFixed(1)
    );
    const totalDistanceKm = routeSchedule.totalDistanceKm;
    const existingDistanceKm =
      osrmMetrics.existingDistanceKm > 0 ? osrmMetrics.existingDistanceKm : fallbackExistingKm;
    const additionalDistanceKm =
      routeMode === "existing"
        ? osrmMetrics.distanceKm > 0
          ? osrmMetrics.additionalDistanceKm
          : Number(Math.max(0, totalDistanceKm - existingDistanceKm).toFixed(1))
        : totalDistanceKm;

    return {
      totalDistanceKm,
      existingDistanceKm,
      additionalDistanceKm,
      drivingDurationMin: routeSchedule.drivingDurationMin,
      serviceDurationMin: routeSchedule.serviceDurationMin,
      estimatedDurationMin: routeSchedule.operationalDurationMin,
      estimatedCompletionTime: routeSchedule.estimatedCompletionTime,
      source: routeSchedule.source,
      errorReason: osrmMetrics.errorReason || null,
      loading: Boolean(osrmMetrics.loading)
    };
  }, [routeSchedule, routeMode, selectedExistingCompat, osrmMetrics]);

  // Step 3: Simplified Vehicle Evaluation + Recommended Sorting
  const effectiveTargetDate =
    routeMode === "existing" && selectedExistingRoute?.scheduledDate
      ? selectedExistingRoute.scheduledDate
      : scheduledDate;

  const existingRoutePayload = useMemo(() => {
    if (routeMode !== "existing" || !selectedExistingRoute) {
      return { weightKg: 0, volumeM3: 0 };
    }
    const existingIds = new Set(selectedExistingRoute.shipmentIds || []);
    return shipments
      .filter((s) => existingIds.has(s.id) && !selectedShipmentIds.includes(s.id))
      .reduce(
        (acc, s) => ({
          weightKg: acc.weightKg + Number(s.weightKg || 0),
          volumeM3: acc.volumeM3 + Number(s.volumeM3 || 0)
        }),
        { weightKg: 0, volumeM3: 0 }
      );
  }, [routeMode, selectedExistingRoute, shipments, selectedShipmentIds]);

  const vehicleEvaluations = useMemo(() => {
    const eligible = [];
    const ineligible = [];

    for (const v of vehicles) {
      const reasons = [];
      let reasonCategory = "NOT_SUITABLE";

      const currentRouteVehicleId =
        routeMode === "existing" ? selectedExistingRoute?.vehicleId : null;
      const isSameRouteVehicle = Boolean(currentRouteVehicleId && currentRouteVehicleId === v.id);

      if (
        v.status === "UNDER_MAINTENANCE" ||
        v.status === "MAINTENANCE" ||
        v.status === "OUT_OF_SERVICE" ||
        v.status === "INACTIVE"
      ) {
        reasonCategory = v.status;
        reasons.push(
          `This vehicle is ${v.status.replace(/_/g, " ").toLowerCase()} and cannot be dispatched.`
        );
      } else if (!isSameRouteVehicle && v.status !== "AVAILABLE") {
        reasonCategory = "ALREADY_ASSIGNED";
        reasons.push("This vehicle is currently busy on another dispatch.");
      }

      const conflictingRoute = routes.find(
        (r) =>
          r.vehicleId === v.id &&
          r.id !== selectedExistingRoute?.id &&
          (r.status === "ACTIVE" ||
            (r.status === "PLANNED" &&
              (!effectiveTargetDate || !r.scheduledDate || r.scheduledDate === effectiveTargetDate)))
      );
      if (conflictingRoute) {
        reasonCategory = "ALREADY_ASSIGNED";
        reasons.push(
          `Already assigned to ${conflictingRoute.name || conflictingRoute.id} (${conflictingRoute.status}).`
        );
      }

      const existingLoadKg = isSameRouteVehicle
        ? Number(v.currentWeightKg || 0)
        : Number(v.currentWeightKg || 0) + existingRoutePayload.weightKg;
      const existingLoadM3 = isSameRouteVehicle
        ? Number(v.currentVolumeM3 || 0)
        : Number(v.currentVolumeM3 || 0) + existingRoutePayload.volumeM3;
      const projectedWeightKg = existingLoadKg + selectedTotals.weightKg;
      const projectedVolumeM3 = existingLoadM3 + selectedTotals.volumeM3;

      const maxW = Number(v.maxWeightKg || 0);
      const maxV = Number(v.maxVolumeM3 || 0);

      if (maxW > 0 && projectedWeightKg > maxW) {
        reasons.push(
          `This vehicle cannot carry your shipments because the required weight exceeds its capacity by ${(
            projectedWeightKg - maxW
          ).toFixed(1)} kg.`
        );
      }
      if (maxV > 0 && projectedVolumeM3 > maxV) {
        reasons.push(
          `This vehicle cannot carry your shipments because the required volume exceeds its capacity by ${(
            projectedVolumeM3 - maxV
          ).toFixed(2)} m³.`
        );
      }

      const weightUtilPct = maxW > 0 ? Math.min(100, Math.round((projectedWeightKg / maxW) * 100)) : 0;
      const volumeUtilPct = maxV > 0 ? Math.min(100, Math.round((projectedVolumeM3 / maxV) * 100)) : 0;

      const item = {
        ...v,
        projectedWeightKg,
        projectedVolumeM3,
        remainingWeightKg: maxW > 0 ? Math.max(0, maxW - projectedWeightKg) : null,
        remainingVolumeM3: maxV > 0 ? Math.max(0, maxV - projectedVolumeM3) : null,
        weightUtilPct,
        volumeUtilPct,
        recommended: reasons.length === 0 && (isSameRouteVehicle || (weightUtilPct <= 85 && volumeUtilPct <= 85)),
        reasonCategory,
        reasons
      };

      if (reasons.length === 0) eligible.push(item);
      else ineligible.push(item);
    }

    // Sort recommended and tighter-fitting available vehicles first
    eligible.sort((a, b) => {
      if (Boolean(a.recommended) !== Boolean(b.recommended)) return a.recommended ? -1 : 1;
      return b.weightUtilPct - a.weightUtilPct;
    });

    return { eligible, ineligible };
  }, [vehicles, routes, routeMode, selectedExistingRoute, effectiveTargetDate, selectedTotals, existingRoutePayload]);

  // Step 4: Simplified Driver Evaluation
  const driverEvaluations = useMemo(() => {
    const eligible = [];
    const ineligible = [];

    for (const d of drivers) {
      const reasons = [];
      let simpleAvailability = "Available";
      const currentRouteDriverId =
        routeMode === "existing" ? selectedExistingRoute?.driverId : null;
      const isSameRouteDriver = Boolean(currentRouteDriverId && currentRouteDriverId === d.id);

      if (d.verificationStatus !== "VERIFIED") {
        simpleAvailability = "Not Verified";
        reasons.push(
          d.verificationStatus === "REJECTED"
            ? "Licence verification was rejected."
            : "Driver licence is not yet verified by Admin."
        );
      }

      if (d.licenseExpiry && String(d.licenseExpiry).slice(0, 10) < todayIso) {
        simpleAvailability = "Unavailable";
        reasons.push(`Driving licence expired on ${String(d.licenseExpiry).slice(0, 10)}.`);
      }

      if (d.status === "ON_LEAVE" || d.status === "INACTIVE") {
        simpleAvailability = "Unavailable";
        reasons.push(`Driver is currently ${d.status.replace(/_/g, " ").toLowerCase()}.`);
      } else if (!isSameRouteDriver && d.status === "ON_DELIVERY") {
        simpleAvailability = "On Duty";
        reasons.push("Driver is currently on duty on another active delivery.");
      } else if (!isSameRouteDriver && d.status !== "AVAILABLE") {
        simpleAvailability = "Assigned";
        reasons.push("Driver is already assigned to another dispatch.");
      }

      const conflictingRoute = routes.find(
        (r) =>
          r.driverId === d.id &&
          r.id !== selectedExistingRoute?.id &&
          (r.status === "ACTIVE" ||
            (r.status === "PLANNED" &&
              (!effectiveTargetDate || !r.scheduledDate || r.scheduledDate === effectiveTargetDate)))
      );
      if (conflictingRoute) {
        simpleAvailability = "Assigned";
        reasons.push(
          `Driver has a conflicting route (${conflictingRoute.name || conflictingRoute.id}).`
        );
      }

      const assignedVeh = d.vehicleId ? vehiclesById.get(d.vehicleId) : null;
      if (
        assignedVeh &&
        selectedVehicleId &&
        assignedVeh.id !== selectedVehicleId &&
        (assignedVeh.status === "ASSIGNED" || assignedVeh.status === "IN_TRANSIT")
      ) {
        simpleAvailability = "Assigned";
        reasons.push(
          `Driver is currently operating assigned vehicle ${assignedVeh.registrationNumber}.`
        );
      }

      const pairedWithChosenVehicle = Boolean(selectedVehicleId && d.vehicleId === selectedVehicleId);
      const workload = Array.isArray(d.currentShipmentIds) ? d.currentShipmentIds.length : 0;

      const item = {
        ...d,
        simpleAvailability:
          reasons.length === 0 ? (isSameRouteDriver ? "Assigned" : "Available") : simpleAvailability,
        recommended: reasons.length === 0 && (pairedWithChosenVehicle || workload === 0),
        reasons
      };
      if (reasons.length === 0) eligible.push(item);
      else ineligible.push(item);
    }

    eligible.sort((a, b) => {
      if (Boolean(a.recommended) !== Boolean(b.recommended)) return a.recommended ? -1 : 1;
      const wA = Array.isArray(a.currentShipmentIds) ? a.currentShipmentIds.length : 0;
      const wB = Array.isArray(b.currentShipmentIds) ? b.currentShipmentIds.length : 0;
      return wA - wB;
    });

    return { eligible, ineligible };
  }, [drivers, routes, routeMode, selectedExistingRoute, effectiveTargetDate, todayIso, selectedVehicleId, vehiclesById]);

  const selectedVehicle = useMemo(
    () => vehicleEvaluations.eligible.find((v) => v.id === selectedVehicleId) || null,
    [vehicleEvaluations.eligible, selectedVehicleId]
  );

  const selectedDriver = useMemo(
    () => driverEvaluations.eligible.find((d) => d.id === selectedDriverId) || null,
    [driverEvaluations.eligible, selectedDriverId]
  );

  // Handlers
  const toggleShipment = (id) => {
    setSelectedShipmentIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const selectAllEligibleShipments = () => {
    const eligibleIds = classifiedShipments.eligible.map((s) => s.id);
    setSelectedShipmentIds((prev) => Array.from(new Set([...prev, ...eligibleIds])));
  };

  const clearShipmentSelection = () => {
    setSelectedShipmentIds([]);
  };

  const moveStop = (index, direction) => {
    const targetIndex = index + direction;
    if (targetIndex < 0 || targetIndex >= orderedStops.length) return;
    setOptimizationPreview(null);
    setRouteOptimizedApplied(false);
    setOrderedStops((prev) => {
      const next = [...prev];
      const temp = next[index];
      next[index] = next[targetIndex];
      next[targetIndex] = temp;
      return next.map((stop, idx) => ({ ...stop, sequence: idx + 1 }));
    });
  };

  const handleAddShipmentStop = (shipmentId) => {
    if (!shipmentId || selectedShipmentIds.includes(shipmentId)) return;
    setOptimizationPreview(null);
    setRouteOptimizedApplied(false);
    setSelectedShipmentIds((prev) => [...prev, shipmentId]);
  };

  const handleRemoveShipmentStop = (shipmentId) => {
    if (selectedShipmentIds.length <= 1) return;
    setOptimizationPreview(null);
    setRouteOptimizedApplied(false);
    setSelectedShipmentIds((prev) => prev.filter((id) => id !== shipmentId));
  };

  const handleLocateStopCoords = async (stop) => {
    if (!stop?.address) {
      toastError("No street address available to locate.");
      return;
    }
    setLocatingStopId(stop.shipmentId);
    try {
      const coords = await geocodeAddressCached(stop.address);
      if (!coords || !hasValidCoords(coords.lat, coords.lng)) {
        toastError("Could not find coordinates for this address.");
        return;
      }
      setOrderedStops((prev) =>
        prev.map((st) =>
          st.shipmentId === stop.shipmentId
            ? { ...st, lat: coords.lat, lng: coords.lng }
            : st
        )
      );
      success(`Located ${stop.shipmentId} on map.`);
    } catch {
      toastError("Map lookup failed.");
    } finally {
      setLocatingStopId(null);
    }
  };

  const handleOptimizeRoute = async () => {
    if (orderedStops.length < 2) return;
    setOptimizing(true);
    try {
      let optRes = null;
      if (typeof routeService.optimize === "function") {
        optRes = await routeService.optimize({
          warehouseId: selectedWarehouseId || null,
          returnWarehouseId: returnWarehouseId || null,
          departureTime,
          serviceMinutesPerStop: 15,
          stops: orderedStops.map((st, idx) => ({
            sequence: idx + 1,
            sequenceOrder: idx + 1,
            shipmentId: st.shipmentId,
            address: st.address,
            city: st.city,
            lat: st.lat,
            lng: st.lng
          }))
        });
      } else {
        const free = [...orderedStops];
        const ordered = [];
        let curLat = originDetails.lat;
        let curLng = originDetails.lng;
        while (free.length > 0) {
          let bestIdx = 0;
          let bestDist = Infinity;
          free.forEach((cand, idx) => {
            const d =
              hasValidCoords(curLat, curLng) && hasValidCoords(cand.lat, cand.lng)
                ? haversineKm(curLat, curLng, cand.lat, cand.lng)
                : idx;
            if (d < bestDist) {
              bestDist = d;
              bestIdx = idx;
            }
          });
          const [picked] = free.splice(bestIdx, 1);
          ordered.push(picked);
          curLat = picked.lat;
          curLng = picked.lng;
        }
        optRes = {
          optimizedStops: ordered.map((s, idx) => ({ ...s, sequence: idx + 1 })),
          originalDistanceKm: routeMetrics.totalDistanceKm,
          optimizedDistanceKm: routeMetrics.totalDistanceKm,
          distanceSavedKm: 0
        };
      }
      setOptimizationPreview(optRes);
    } catch (err) {
      toastError(err?.response?.data?.message || "Could not optimize stop order.");
    } finally {
      setOptimizing(false);
    }
  };

  const handleApplyOptimization = () => {
    if (!optimizationPreview?.optimizedStops?.length) return;
    const stopById = new Map(orderedStops.map((s) => [s.shipmentId, s]));
    const reordered = optimizationPreview.optimizedStops
      .map((optStop, idx) => {
        const current = stopById.get(optStop.shipmentId);
        return current ? { ...current, sequence: idx + 1 } : null;
      })
      .filter(Boolean);
    if (reordered.length > 0) {
      setOrderedStops(reordered);
      setRouteOptimizedApplied(true);
      success("Stop order updated.");
    }
    setOptimizationPreview(null);
  };

  const addableShipments = useMemo(
    () => classifiedShipments.eligible.filter((s) => !selectedShipmentIds.includes(s.id)),
    [classifiedShipments.eligible, selectedShipmentIds]
  );

  const effectiveRouteName = useMemo(() => {
    if (routeName.trim()) return routeName.trim();
    return suggestedRouteName;
  }, [routeName, suggestedRouteName]);

  const createRouteValidation = useMemo(() => {
    const fieldErrors = {};
    const errors = [];
    const nameTrimmed = effectiveRouteName.trim();

    if (!nameTrimmed) {
      fieldErrors.routeName = "Please enter a route name.";
      errors.push("Route name is required.");
    } else {
      const duplicateRoute = routes.find(
        (r) =>
          r.id !== persistedDraftRoute?.id &&
          (r.status === "PLANNED" || r.status === "ACTIVE") &&
          String(r.name || "").trim().toLowerCase() === nameTrimmed.toLowerCase()
      );
      if (duplicateRoute) {
        fieldErrors.routeName = "An active or planned route with this name already exists.";
        errors.push(fieldErrors.routeName);
      }
    }

    if (selectedWarehouse && selectedWarehouse.status && selectedWarehouse.status !== "ACTIVE") {
      fieldErrors.originWarehouse = `Origin warehouse ${selectedWarehouse.name} is not active.`;
      errors.push(fieldErrors.originWarehouse);
    }

    if (returnWarehouse && returnWarehouse.status && returnWarehouse.status !== "ACTIVE") {
      fieldErrors.returnWarehouse = `Return warehouse ${returnWarehouse.name} is not active.`;
      errors.push(fieldErrors.returnWarehouse);
    }

    if (!scheduledDate) {
      fieldErrors.scheduledDate = "Choose a departure date.";
      errors.push("Departure date is required.");
    } else if (scheduledDate < todayIso) {
      fieldErrors.scheduledDate = "Departure date cannot be in the past.";
      errors.push(fieldErrors.scheduledDate);
    }

    if (parseClockMinutes(departureTime) === null) {
      fieldErrors.departureTime = "Enter a valid departure time.";
      errors.push(fieldErrors.departureTime);
    }

    if (orderedStops.length === 0) {
      errors.push("At least one delivery stop is required.");
    }

    return {
      valid: errors.length === 0,
      errors,
      fieldErrors
    };
  }, [
    effectiveRouteName,
    routes,
    persistedDraftRoute?.id,
    selectedWarehouse,
    returnWarehouse,
    scheduledDate,
    todayIso,
    departureTime,
    orderedStops.length
  ]);

  const canProceedFromStep = (stepNum) => {
    if (stepNum === 1) return selectedShipmentIds.length > 0;
    if (stepNum === 2) {
      if (routeMode === "existing") {
        return Boolean(selectedExistingRoute && selectedExistingCompat?.selectable);
      }
      return createRouteValidation.valid;
    }
    if (stepNum === 3) return Boolean(selectedVehicle);
    if (stepNum === 4) return Boolean(selectedDriver);
    return true;
  };

  const handleNext = () => {
    if (!canProceedFromStep(currentStep)) return;
    setSubmitError("");
    setCurrentStep((s) => Math.min(5, s + 1));
  };

  const handleBack = () => {
    setSubmitError("");
    setCurrentStep((s) => Math.max(1, s - 1));
  };

  const buildCreateRoutePayload = (overrideDriver = null, overrideVehicle = null) => {
    const lastStop = orderedStops[orderedStops.length - 1];
    const schedByShipment = new Map(
      (routeSchedule.stopSchedules || []).map((st) => [st.shipmentId, st])
    );
    const destObj = returnWarehouseDetails
      ? {
          address: `${returnWarehouse.name} — ${returnWarehouse.address || returnWarehouse.city || ""}`.trim(),
          lat: returnWarehouseDetails.lat,
          lng: returnWarehouseDetails.lng
        }
      : {
          address: lastStop?.address || originDetails.address,
          lat: lastStop?.lat || 0,
          lng: lastStop?.lng || 0
        };

    return {
      name: effectiveRouteName,
      warehouseId: selectedWarehouse?.id || null,
      returnWarehouseId: returnWarehouse?.id || null,
      originName: originDetails.name || "Dispatch Warehouse",
      originAddress: originDetails.address || "Dispatch Hub",
      originLat: originDetails.lat || 0,
      originLng: originDetails.lng || 0,
      destinationAddress: destObj.address,
      destinationLat: destObj.lat,
      destinationLng: destObj.lng,
      totalDistanceKm: routeMetrics.totalDistanceKm,
      originalDistanceKm: optimizationPreview?.originalDistanceKm || routeMetrics.totalDistanceKm,
      estimatedDurationMin: routeMetrics.estimatedDurationMin,
      drivingDurationMin: routeMetrics.drivingDurationMin,
      serviceDurationMin: routeMetrics.serviceDurationMin,
      departureTime,
      estimatedCompletionTime:
        routeMetrics.estimatedCompletionTime !== "—"
          ? routeMetrics.estimatedCompletionTime
          : null,
      priority: routePriority,
      description: routeDescription.trim() || null,
      distanceSource:
        routeMetrics.source === "osrm" ? "CLIENT_OSRM" : "CLIENT_STRAIGHT_LINE_FALLBACK",
      optimized: routeOptimizedApplied,
      scheduledDate,
      driverId: overrideDriver?.id || null,
      vehicleId: overrideVehicle?.id || null,
      shipmentIds: selectedShipmentIds,
      stops: orderedStops.map((stop, idx) => ({
        sequence: idx + 1,
        sequenceOrder: idx + 1,
        shipmentId: stop.shipmentId,
        address: stop.address,
        city: stop.city,
        lat: stop.lat,
        lng: stop.lng,
        estimatedArrival: schedByShipment.get(stop.shipmentId)?.estimatedArrival || null
      }))
    };
  };

  const handleSavePlannedRouteDraft = async () => {
    if (!createRouteValidation.valid) return;
    setSavingDraft(true);
    try {
      const created = await routeService.create(buildCreateRoutePayload(null, null));
      setPersistedDraftRoute(created);
      setRoutes((prev) => [created, ...prev]);
      setShowCreateDraftConfirm(false);
      success(`Planned route ${created.id} saved. Select a vehicle and driver next.`);
    } catch (err) {
      toastError(err?.response?.data?.message || "Could not save planned route.");
    } finally {
      setSavingDraft(false);
    }
  };

  const handleConfirmAssignment = async () => {
    if (submitting || !selectedVehicle || !selectedDriver || selectedShipmentIds.length === 0) {
      return;
    }

    setSubmitting(true);
    setSubmitError("");

    try {
      let resultRoute;
      if (routeMode === "existing" && selectedExistingRoute) {
        const isPastPlanned = selectedExistingCompat?.compatibilityStatus === "PAST_SCHEDULED_DATE";
        resultRoute = await routeService.assign(selectedExistingRoute.id, {
          routeId: selectedExistingRoute.id,
          driverId: selectedDriver.id,
          vehicleId: selectedVehicle.id,
          shipmentIds: selectedShipmentIds,
          appendShipments: true,
          totalDistanceKm: routeMetrics.totalDistanceKm,
          estimatedDurationMin: routeMetrics.estimatedDurationMin,
          ...(isPastPlanned ? { scheduledDate: todayIso } : {}),
          stops: orderedStops.map((stop, idx) => ({
            sequence: idx + 1,
            sequenceOrder: idx + 1,
            shipmentId:
              stop.isExisting && String(stop.shipmentId || "").startsWith("EXISTING-STOP-")
                ? null
                : stop.shipmentId,
            address: stop.address,
            city: stop.city,
            lat: stop.lat,
            lng: stop.lng,
            status: stop.status || "PENDING",
            estimatedArrival: stop.estimatedArrival || null,
            notes: stop.notes || `${stop.customerName} (${stop.shipmentId})`
          }))
        });
      } else if (persistedDraftRoute?.id) {
        resultRoute = await routeService.assign(persistedDraftRoute.id, {
          routeId: persistedDraftRoute.id,
          driverId: selectedDriver.id,
          vehicleId: selectedVehicle.id,
          shipmentIds: selectedShipmentIds,
          totalDistanceKm: routeMetrics.totalDistanceKm,
          estimatedDurationMin: routeMetrics.estimatedDurationMin
        });
      } else {
        resultRoute = await routeService.create(
          buildCreateRoutePayload(selectedDriver, selectedVehicle)
        );
      }

      emitOpsSync("SHIPMENT_ASSIGNED", resultRoute?.id || "");
      setShowConfirmDialog(false);
      setCompletedRoute(resultRoute);
      success("Shipments assigned to route, vehicle & driver successfully.");
    } catch (err) {
      setShowConfirmDialog(false);
      const msg =
        err?.response?.data?.message ||
        "Could not complete assignment. Please verify shipments, capacity, and driver availability.";
      setSubmitError(msg);
      toastError(msg);
    } finally {
      setSubmitting(false);
    }
  };

  const resetWizard = () => {
    setCompletedRoute(null);
    setPersistedDraftRoute(null);
    setSelectedShipmentIds([]);
    setSelectedExistingRouteId("");
    setRouteMode("create");
    setRouteName("");
    setRouteNameEdited(false);
    setReturnWarehouseId("");
    setDepartureTime("09:00");
    setRoutePriority("STANDARD");
    setRouteDescription("");
    setOptimizationPreview(null);
    setRouteOptimizedApplied(false);
    setSelectedVehicleId("");
    setSelectedDriverId("");
    setSubmitError("");
    setCurrentStep(1);
    fetchAllData();
  };

  if (loading) return <LoadingSpinner />;

  if (completedRoute) {
    return (
      <div className="max-w-3xl mx-auto py-4 space-y-5">
        <div className="rounded-3xl border border-emerald-200 bg-white p-6 sm:p-8 shadow-sm text-center space-y-4">
          <div className="w-14 h-14 rounded-2xl bg-emerald-100 text-emerald-600 flex items-center justify-center mx-auto">
            <CheckCircle2 className="w-8 h-8" />
          </div>
          <div className="space-y-1">
            <span className="inline-flex px-3 py-1 rounded-full bg-emerald-50 text-emerald-700 text-xs font-bold">
              Assignment Confirmed
            </span>
            <h2 className="text-xl sm:text-2xl font-extrabold text-slate-900">
              {completedRoute.name || "Route Dispatched"}
            </h2>
            <p className="text-sm text-slate-600 max-w-xl mx-auto">
              {selectedShipmentIds.length} shipment{selectedShipmentIds.length === 1 ? "" : "s"}, vehicle{" "}
              <strong>{selectedVehicle?.registrationNumber}</strong>, and driver{" "}
              <strong>{selectedDriver?.name}</strong> are now saved and synced.
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 text-left pt-2">
            <div className="rounded-2xl bg-slate-50 border border-slate-200 p-3.5">
              <p className="text-[11px] font-semibold text-slate-500">Route ID</p>
              <p className="text-sm font-bold text-slate-900 mt-0.5 truncate">{completedRoute.id}</p>
            </div>
            <div className="rounded-2xl bg-slate-50 border border-slate-200 p-3.5">
              <p className="text-[11px] font-semibold text-slate-500">Vehicle</p>
              <p className="text-sm font-bold text-slate-900 mt-0.5">
                {selectedVehicle?.registrationNumber || completedRoute.vehicleId}
              </p>
            </div>
            <div className="rounded-2xl bg-slate-50 border border-slate-200 p-3.5">
              <p className="text-[11px] font-semibold text-slate-500">Driver Notified</p>
              <p className="text-sm font-bold text-slate-900 mt-0.5">
                {selectedDriver?.name || completedRoute.driverId}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-center gap-3 pt-2">
            <Link
              to={`/routes/${completedRoute.id}`}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-primary hover:bg-blue-700 text-white text-xs sm:text-sm font-bold"
            >
              View Route Details
              <ArrowRight className="w-4 h-4" />
            </Link>
            <Link
              to="/deliveries"
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-slate-800 text-xs sm:text-sm font-bold"
            >
              Track Deliveries
            </Link>
            <button
              type="button"
              onClick={resetWizard}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl border border-slate-200 bg-slate-100 hover:bg-slate-200 text-slate-800 text-xs sm:text-sm font-bold"
            >
              Assign More Shipments
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="max-w-5xl mx-auto space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-xl sm:text-2xl font-extrabold text-slate-900 flex items-center gap-2">
              <Compass className="w-6 h-6 text-primary" />
              Shipment Assignment Wizard
            </h1>
            <button
              type="button"
              onClick={() => setGuideOpen(true)}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-blue-200 bg-blue-50 hover:bg-blue-100 text-primary text-xs font-bold"
            >
              <HelpCircle className="w-3.5 h-3.5" />
              How to Assign Shipments
            </button>
          </div>
          <p className="text-xs sm:text-sm text-slate-500 mt-1">
            Assign shipments to a route, vehicle, and driver in five simple steps.
          </p>
        </div>

        <button
          type="button"
          onClick={fetchAllData}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-semibold text-slate-700 self-start sm:self-auto"
        >
          <RefreshCw className="w-3.5 h-3.5" />
          Refresh
        </button>
      </div>

      {loadError && (
        <div className="rounded-2xl border border-rose-200 bg-rose-50 px-4 py-3 flex items-center justify-between gap-3 text-xs text-rose-800">
          <span className="font-medium">{loadError}</span>
          <button
            type="button"
            onClick={fetchAllData}
            className="px-3 py-1 rounded-lg bg-rose-600 text-white font-bold"
          >
            Retry
          </button>
        </div>
      )}

      {/* Progress Indicator */}
      <div className="rounded-2xl border border-slate-200 bg-white p-3.5 sm:p-4 shadow-2xs">
        <WorkflowStepper
          steps={WIZARD_STEPS}
          currentStep={currentStep}
          onStepClick={(stepNum) => {
            if (stepNum < currentStep) setCurrentStep(stepNum);
          }}
        />
      </div>

      {/* Main Step Card */}
      <div className="rounded-3xl border border-slate-200 bg-white p-4 sm:p-6 shadow-2xs space-y-5">
        {/* STEP 1 */}
        {currentStep === 1 && (
          <WizardStep1Shipments
            eligible={classifiedShipments.eligible}
            unavailable={classifiedShipments.unavailable}
            selectedShipmentIds={selectedShipmentIds}
            selectedTotals={selectedTotals}
            shipmentSearch={shipmentSearch}
            setShipmentSearch={setShipmentSearch}
            cityFilter={cityFilter}
            setCityFilter={setCityFilter}
            priorityFilter={priorityFilter}
            setPriorityFilter={setPriorityFilter}
            cityOptions={cityOptions}
            showUnavailableShipments={showUnavailableShipments}
            setShowUnavailableShipments={setShowUnavailableShipments}
            onToggleShipment={toggleShipment}
            onSelectAllEligible={selectAllEligibleShipments}
            onClearSelection={clearShipmentSelection}
          />
        )}

        {/* STEP 2 */}
        {currentStep === 2 && (
          <div className="space-y-5">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div>
                <h2 className="text-base sm:text-lg font-extrabold text-slate-900">
                  Choose a Delivery Route
                </h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  Select an existing route or create a new route for your shipments.
                </p>
              </div>
              <div className="inline-flex rounded-xl border border-slate-200 bg-slate-100 p-1 self-start sm:self-auto">
                <button
                  type="button"
                  onClick={() => setRouteMode("existing")}
                  className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors ${
                    routeMode === "existing"
                      ? "bg-white text-slate-900 shadow-2xs"
                      : "text-slate-600 hover:text-slate-900"
                  }`}
                >
                  Use Existing Route ({compatibleExistingRoutes.length})
                </button>
                <button
                  type="button"
                  onClick={() => setRouteMode("create")}
                  className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors ${
                    routeMode === "create"
                      ? "bg-white text-slate-900 shadow-2xs"
                      : "text-slate-600 hover:text-slate-900"
                  }`}
                >
                  Create New Route
                </button>
              </div>
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
              <div className="lg:col-span-7 space-y-4">
                {routeMode === "existing" ? (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between">
                      <p className="text-xs font-bold text-slate-700">
                        Compatible Existing Routes ({compatibleExistingRoutes.length})
                      </p>
                      {compatibilityLoading && (
                        <span className="text-[11px] font-semibold text-primary">
                          Checking route fit...
                        </span>
                      )}
                    </div>

                    {compatibleExistingRoutes.length === 0 ? (
                      <div className="rounded-2xl border border-dashed border-slate-300 bg-slate-50 p-5 text-center space-y-2.5">
                        <p className="text-xs font-bold text-slate-800">
                          No existing route matches these shipments
                        </p>
                        <p className="text-[11px] text-slate-600">
                          Open routes are either in a different geographic area, full, or already closed.
                        </p>
                        <button
                          type="button"
                          onClick={() => setRouteMode("create")}
                          className="px-4 py-2 rounded-xl bg-primary hover:bg-blue-700 text-white text-xs font-bold"
                        >
                          Create New Route Instead
                        </button>
                      </div>
                    ) : (
                      <div className="space-y-2">
                        {compatibleExistingRoutes.map((item) => {
                          const cfg =
                            COMPATIBILITY_BADGE_CONFIG[item.compatibilityStatus] ||
                            COMPATIBILITY_BADGE_CONFIG.COMPATIBLE;
                          const isChosen = selectedExistingRouteId === item.routeId;
                          return (
                            <button
                              key={item.routeId}
                              type="button"
                              onClick={() => setSelectedExistingRouteId(item.routeId)}
                              className={`w-full text-left rounded-2xl border p-3.5 transition-all space-y-1.5 ${
                                isChosen
                                  ? "border-primary bg-blue-50/70 ring-2 ring-primary/20"
                                  : cfg.cardClass
                              }`}
                            >
                              <div className="flex flex-wrap items-start justify-between gap-2">
                                <div className="min-w-0">
                                  <p className="text-xs font-extrabold text-slate-900">
                                    {item.routeName || item.routeId}
                                  </p>
                                  <p className="text-[11px] text-slate-600 mt-0.5">
                                    Origin: <strong>{item.originName || item.originAddress || "Hub"}</strong> •{" "}
                                    Scheduled: {item.scheduledDate || "Today"}
                                  </p>
                                </div>
                                <div className="flex flex-wrap items-center gap-1.5 shrink-0">
                                  <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 text-[10px] font-bold">
                                    {item.routeStatus}
                                  </span>
                                  <span
                                    className={`px-2 py-0.5 rounded-full border text-[10px] font-bold ${cfg.pillClass}`}
                                  >
                                    {SIMPLE_COMPAT_LABELS[item.compatibilityStatus] || cfg.label}
                                  </span>
                                </div>
                              </div>
                              <p className="text-[11px] text-slate-600">
                                Assigned shipments: {item.existingShipmentCount} (+{item.additionalShipmentCount} new)
                              </p>
                            </button>
                          );
                        })}
                      </div>
                    )}

                    {unavailableExistingRoutes.length > 0 && (
                      <div className="pt-1 border-t border-slate-100">
                        <button
                          type="button"
                          onClick={() => setShowUnavailableRoutes((v) => !v)}
                          className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-600 hover:text-slate-900 py-1"
                        >
                          {showUnavailableRoutes ? (
                            <ChevronUp className="w-4 h-4" />
                          ) : (
                            <ChevronDown className="w-4 h-4" />
                          )}
                          View Unavailable Routes ({unavailableExistingRoutes.length})
                        </button>

                        {showUnavailableRoutes && (
                          <div className="mt-2 space-y-1.5">
                            {unavailableExistingRoutes.map((item) => {
                              const cfg =
                                COMPATIBILITY_BADGE_CONFIG[item.compatibilityStatus] ||
                                COMPATIBILITY_BADGE_CONFIG.INCOMPATIBLE;
                              return (
                                <div
                                  key={item.routeId}
                                  aria-disabled="true"
                                  className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 flex flex-wrap items-center justify-between gap-2 text-xs opacity-85"
                                >
                                  <div className="min-w-0">
                                    <p className="font-bold text-slate-700 truncate">
                                      {item.routeName || item.routeId}
                                    </p>
                                    <p className="text-[11px] text-rose-700 font-medium">
                                      {item.summaryReason}
                                    </p>
                                  </div>
                                  <span
                                    className={`px-2 py-0.5 rounded-full border text-[10px] font-bold shrink-0 ${cfg.pillClass}`}
                                  >
                                    {SIMPLE_COMPAT_LABELS[item.compatibilityStatus] || cfg.label}
                                  </span>
                                </div>
                              );
                            })}
                          </div>
                        )}
                      </div>
                    )}
                  </div>
                ) : (
                  <CreateRouteConfigFields
                    routeName={routeName}
                    setRouteName={setRouteName}
                    suggestedRouteName={suggestedRouteName}
                    routeNameEdited={routeNameEdited}
                    setRouteNameEdited={setRouteNameEdited}
                    warehouses={warehouses}
                    selectedWarehouseId={selectedWarehouseId}
                    setSelectedWarehouseId={setSelectedWarehouseId}
                    returnWarehouseId={returnWarehouseId}
                    setReturnWarehouseId={setReturnWarehouseId}
                    scheduledDate={scheduledDate}
                    setScheduledDate={setScheduledDate}
                    departureTime={departureTime}
                    setDepartureTime={setDepartureTime}
                    routePriority={routePriority}
                    setRoutePriority={setRoutePriority}
                    routeDescription={routeDescription}
                    setRouteDescription={setRouteDescription}
                    todayIso={todayIso}
                    fieldErrors={createRouteValidation.fieldErrors}
                    persistedDraftRoute={persistedDraftRoute}
                    orderedStopsCount={orderedStops.length}
                    onOptimizeClick={handleOptimizeRoute}
                    optimizing={optimizing}
                    onRequestSaveDraft={() => setShowCreateDraftConfirm(true)}
                    savingDraft={savingDraft}
                    validationErrors={createRouteValidation.errors}
                  />
                )}

                <RouteStopSequencePanel
                  originDetails={originDetails}
                  returnWarehouse={routeMode === "create" ? returnWarehouse : null}
                  orderedStops={orderedStops}
                  routeMode={routeMode}
                  routeSchedule={routeSchedule}
                  addableShipments={addableShipments}
                  onAddShipmentStop={handleAddShipmentStop}
                  onRemoveShipmentStop={handleRemoveShipmentStop}
                  onMoveStop={moveStop}
                  onLocateStopCoords={handleLocateStopCoords}
                  locatingStopId={locatingStopId}
                  optimizationPreview={optimizationPreview}
                  onApplyOptimization={handleApplyOptimization}
                  onDiscardOptimization={() => setOptimizationPreview(null)}
                />
              </div>

              {/* Right Column: Secondary Map & 3 Core Metrics Only */}
              <div className="lg:col-span-5 space-y-3">
                <RouteThreeMetricStrip
                  routeSchedule={routeSchedule}
                  osrmLoading={osrmMetrics.loading}
                  stopsCount={orderedStops.length}
                />

                <CorridorRouteMap
                  origin={originDetails}
                  stops={orderedStops}
                  destination={routeMode === "create" ? returnWarehouseDetails : null}
                  heightClass="h-60 sm:h-72"
                  onMetricsChange={setOsrmMetrics}
                  simplified
                />
              </div>
            </div>

            <ConfirmModal
              isOpen={showCreateDraftConfirm}
              onClose={() => setShowCreateDraftConfirm(false)}
              onConfirm={handleSavePlannedRouteDraft}
              isLoading={savingDraft}
              title="Save Planned Route?"
              message={`Save "${effectiveRouteName}" with ${orderedStops.length} delivery stops so you can assign a vehicle and driver in the next steps?`}
              confirmText="Save Planned Route"
              variant="primary"
            />
          </div>
        )}

        {/* STEP 3 */}
        {currentStep === 3 && (
          <WizardStep3Vehicle
            eligible={vehicleEvaluations.eligible}
            ineligible={vehicleEvaluations.ineligible}
            selectedVehicleId={selectedVehicleId}
            selectedVehicle={selectedVehicle}
            onSelectVehicle={setSelectedVehicleId}
            selectedShipmentsCount={selectedShipments.length}
            selectedTotals={selectedTotals}
          />
        )}

        {/* STEP 4 */}
        {currentStep === 4 && (
          <WizardStep4Driver
            eligible={driverEvaluations.eligible}
            ineligible={driverEvaluations.ineligible}
            selectedDriverId={selectedDriverId}
            onSelectDriver={setSelectedDriverId}
            vehiclesById={vehiclesById}
          />
        )}

        {/* STEP 5 */}
        {currentStep === 5 && (
          <WizardStep5Review
            submitError={submitError}
            selectedShipments={selectedShipments}
            selectedTotals={selectedTotals}
            orderedStops={orderedStops}
            routeName={routeMode === "existing" ? selectedExistingRoute?.name : effectiveRouteName}
            originName={originDetails.name}
            effectiveTargetDate={effectiveTargetDate}
            departureTime={departureTime}
            routeMode={routeMode}
            routeMetrics={routeMetrics}
            selectedVehicle={selectedVehicle}
            selectedDriver={selectedDriver}
            onEditStep={(stepNum) => setCurrentStep(stepNum)}
          />
        )}

        {/* Footer Controls */}
        <div className="pt-4 border-t border-slate-200 flex items-center justify-between gap-3">
          <button
            type="button"
            disabled={currentStep === 1 || submitting}
            onClick={handleBack}
            className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 disabled:opacity-40 text-xs sm:text-sm font-bold text-slate-700"
          >
            <ArrowLeft className="w-4 h-4" />
            Previous Step
          </button>

          {currentStep < 5 ? (
            <button
              type="button"
              disabled={!canProceedFromStep(currentStep)}
              onClick={handleNext}
              className="inline-flex items-center gap-1.5 px-5 py-2.5 rounded-xl bg-primary hover:bg-blue-700 disabled:opacity-45 text-white text-xs sm:text-sm font-bold shadow-xs"
            >
              Continue
              <ArrowRight className="w-4 h-4" />
            </button>
          ) : (
            <button
              type="button"
              disabled={submitting || !selectedVehicle || !selectedDriver}
              onClick={() => setShowConfirmDialog(true)}
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-primary hover:bg-blue-700 disabled:opacity-50 text-white text-xs sm:text-sm font-bold shadow-sm"
            >
              <CheckCircle2 className="w-4 h-4" />
              {submitting ? "Assigning..." : "CONFIRM ASSIGNMENT"}
            </button>
          )}
        </div>
      </div>

      {/* Confirmation Dialog before Final Assignment */}
      <ConfirmModal
        isOpen={showConfirmDialog}
        onClose={() => !submitting && setShowConfirmDialog(false)}
        onConfirm={handleConfirmAssignment}
        isLoading={submitting}
        title="Confirm Assignment"
        message={`Assign ${selectedShipments.length} shipment(s) to route "${
          routeMode === "existing" ? selectedExistingRoute?.name : effectiveRouteName
        }" using vehicle ${selectedVehicle?.registrationNumber || ""} and driver ${
          selectedDriver?.name || ""
        }?`}
        confirmText="Confirm Assignment"
        variant="primary"
      />

      {/* New User Step Guide Modal */}
      <WizardGuideModal
        isOpen={guideOpen}
        onClose={() => setGuideOpen(false)}
        dontShowAgain={guideDismissed}
        onToggleDontShow={handleToggleGuideDismiss}
      />
    </div>
  );
};
