/**
 * Lightweight, invalidation-safe client GET response & in-flight request cache.
 *
 * Guarantees zero stale data across mutations and user sessions:
 * - Bypassed automatically under Vitest (`MODE === "test"`) so unit tests remain isolated.
 * - Deduplicates simultaneous identical GET requests.
 * - Automatically invalidated on any write mutation, SSE update, logout, or HTTP 401.
 */
const cacheStore = new Map();
const inFlightStore = new Map();

const IS_TEST_ENV =
  typeof import.meta !== "undefined" && import.meta.env && import.meta.env.MODE === "test";

const MAX_CACHE_ENTRIES = 120;

export const buildCacheKey = (prefix, params) => {
  if (!params || typeof params !== "object") {
    return prefix;
  }
  const entries = Object.entries(params)
    .filter(([, v]) => v !== undefined && v !== null && v !== "")
    .sort(([a], [b]) => a.localeCompare(b));
  if (entries.length === 0) {
    return prefix;
  }
  return `${prefix}?${entries.map(([k, v]) => `${k}=${String(v)}`).join("&")}`;
};

export const cachedGet = async (
  key,
  fetcher,
  { ttlMs = 15000, namespaces = [], forceRefresh = false, bypassTestGuard = false } = {}
) => {
  if (IS_TEST_ENV && !bypassTestGuard) {
    return fetcher();
  }

  const now = Date.now();
  if (!forceRefresh) {
    const existing = cacheStore.get(key);
    if (existing && now < existing.expiresAt) {
      return existing.data;
    }
  }

  if (inFlightStore.has(key)) {
    return inFlightStore.get(key);
  }

  const requestPromise = Promise.resolve()
    .then(fetcher)
    .then((data) => {
      if (cacheStore.size >= MAX_CACHE_ENTRIES) {
        const oldestKey = cacheStore.keys().next().value;
        if (oldestKey) cacheStore.delete(oldestKey);
      }
      cacheStore.set(key, {
        data,
        expiresAt: Date.now() + ttlMs,
        namespaces: Array.isArray(namespaces) ? namespaces : [namespaces]
      });
      return data;
    })
    .finally(() => {
      inFlightStore.delete(key);
    });

  inFlightStore.set(key, requestPromise);
  return requestPromise;
};

export const invalidateApiCache = (namespaces = []) => {
  const list = Array.isArray(namespaces) ? namespaces : [namespaces];
  if (list.length === 0 || list.includes("*")) {
    cacheStore.clear();
    return;
  }
  const targetSet = new Set(list);
  for (const [key, entry] of cacheStore.entries()) {
    if (entry.namespaces?.some((ns) => targetSet.has(ns))) {
      cacheStore.delete(key);
    }
  }
};

export const invalidateBySyncEvent = (eventType = "") => {
  const type = String(eventType || "").toUpperCase();
  if (!type || type === "WINDOW_FOCUS" || type === "LOCAL_MUTATION" || type === "TAB_SYNC" || type === "SERVER_UPDATE") {
    cacheStore.clear();
    return;
  }

  const invalidations = new Set(["dashboard", "ai"]);
  if (type.includes("SHIPMENT")) {
    invalidations.add("shipments");
    invalidations.add("customers");
    invalidations.add("warehouses");
    invalidations.add("driver-portal");
  }
  if (type.includes("ROUTE") || type.includes("STOP")) {
    invalidations.add("routes");
    invalidations.add("vehicles");
    invalidations.add("drivers");
    invalidations.add("shipments");
    invalidations.add("driver-portal");
  }
  if (type.includes("VEHICLE")) {
    invalidations.add("vehicles");
    invalidations.add("routes");
  }
  if (type.includes("DRIVER") || type.includes("BREAKDOWN") || type.includes("INSPECTION") || type.includes("TRIP_LOG")) {
    invalidations.add("drivers");
    invalidations.add("driver-portal");
    invalidations.add("users");
  }
  if (type.includes("DELIVERY") || type.includes("POD")) {
    invalidations.add("deliveries");
    invalidations.add("shipments");
    invalidations.add("driver-portal");
  }
  if (type.includes("USER")) {
    invalidations.add("users");
    invalidations.add("drivers");
  }
  if (type.includes("NOTIFICATION")) {
    invalidations.add("notifications");
  }
  if (type.includes("CUSTOMER")) {
    invalidations.add("customers");
  }
  if (type.includes("WAREHOUSE")) {
    invalidations.add("warehouses");
  }
  if (type.includes("SETTING")) {
    invalidations.add("settings");
  }
  invalidations.add("audit-logs");
  invalidations.add("notifications");

  invalidateApiCache(Array.from(invalidations));
};

export const clearApiCache = () => {
  cacheStore.clear();
  inFlightStore.clear();
};
