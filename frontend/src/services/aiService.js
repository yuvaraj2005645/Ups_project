import api from "./api";
import { emitOpsSync } from "../utils/opsSync";
import { cachedGet } from "./apiCache";

export const aiService = {
  // Driver AI APIs
  getDayPlan: async (driverId) =>
    cachedGet(
      `ai:driver:day-plan:${driverId || "me"}`,
      async () => {
        const res = await api.get("/ai/driver/day-plan", { params: driverId ? { driverId } : {} });
        return res.data?.data;
      },
      { ttlMs: 20000, namespaces: ["ai", "driver-portal", "routes", "shipments"] }
    ),

  reportException: async (payload) => {
    const res = await api.post("/ai/driver/exceptions", payload);
    emitOpsSync("DELIVERY_EXCEPTION", payload?.shipmentId || "");
    return res.data?.data;
  },

  checkSmartPod: async (payload) => {
    const res = await api.post("/ai/driver/smart-pod/check", payload);
    return res.data?.data;
  },

  getDriverSafetyAlerts: async (driverId) =>
    cachedGet(
      `ai:driver:safety-alerts:${driverId || "me"}`,
      async () => {
        const res = await api.get("/ai/driver/safety-alerts", { params: driverId ? { driverId } : {} });
        return res.data?.data;
      },
      { ttlMs: 20000, namespaces: ["ai", "driver-portal", "drivers"] }
    ),

  // Dispatcher AI APIs
  getRecoveryRecommendations: async (payload = {}) => {
    const res = await api.post("/ai/dispatcher/recovery/recommendations", payload);
    return res.data?.data;
  },

  applyRecoveryAction: async (payload) => {
    const res = await api.post("/ai/dispatcher/recovery/apply", payload);
    return res.data?.data;
  },

  checkAssignmentConflicts: async (payload) => {
    const res = await api.post("/ai/dispatcher/conflicts/check", payload);
    return res.data?.data;
  },

  getDelayRisk: async (shipmentId) => {
    const res = await api.get(`/ai/dispatcher/delay-risk/${shipmentId}`);
    return res.data?.data;
  },

  getPrioritization: async () =>
    cachedGet(
      "ai:dispatcher:prioritization",
      async () => {
        const res = await api.get("/ai/dispatcher/prioritization");
        return res.data?.data;
      },
      { ttlMs: 20000, namespaces: ["ai", "shipments"] }
    ),

  getWorkloadSummary: async () =>
    cachedGet(
      "ai:dispatcher:workload-summary",
      async () => {
        const res = await api.get("/ai/dispatcher/workload-summary");
        return res.data?.data;
      },
      { ttlMs: 20000, namespaces: ["ai", "shipments", "vehicles", "deliveries"] }
    ),

  // Admin AI APIs
  getReportSummary: async (payload = {}) =>
    cachedGet(
      `ai:admin:report-summary:${payload?.dateRange || "today"}`,
      async () => {
        const res = await api.post("/ai/admin/report-summary", payload);
        return res.data?.data;
      },
      { ttlMs: 25000, namespaces: ["ai", "dashboard", "shipments", "deliveries"] }
    ),

  askOperationsQuery: async (payload) => {
    const res = await api.post("/ai/assistant/query", payload);
    return res.data?.data;
  },

  askAdminQuery: async (payload) => {
    const res = await api.post("/ai/admin/query", payload);
    return res.data?.data;
  },

  askDispatcherQuery: async (payload) => {
    const res = await api.post("/ai/dispatcher/query", payload);
    return res.data?.data;
  },

  askDriverQuery: async (payload) => {
    const res = await api.post("/ai/driver/query", payload);
    return res.data?.data;
  }
};
