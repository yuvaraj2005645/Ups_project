import api from "./api";

export const aiService = {
  // Driver AI APIs
  getDayPlan: async (driverId) => {
    const res = await api.get("/ai/driver/day-plan", { params: driverId ? { driverId } : {} });
    return res.data?.data;
  },

  parseVoiceUpdate: async (payload) => {
    const res = await api.post("/ai/driver/voice-update/parse", payload);
    return res.data?.data;
  },

  confirmVoiceUpdate: async (payload) => {
    const res = await api.post("/ai/driver/voice-update/confirm", payload);
    return res.data?.data;
  },

  reportException: async (payload) => {
    const res = await api.post("/ai/driver/exceptions", payload);
    return res.data?.data;
  },

  checkSmartPod: async (payload) => {
    const res = await api.post("/ai/driver/smart-pod/check", payload);
    return res.data?.data;
  },

  getDriverSafetyAlerts: async (driverId) => {
    const res = await api.get("/ai/driver/safety-alerts", { params: driverId ? { driverId } : {} });
    return res.data?.data;
  },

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

  getPrioritization: async () => {
    const res = await api.get("/ai/dispatcher/prioritization");
    return res.data?.data;
  },

  getWorkloadSummary: async () => {
    const res = await api.get("/ai/dispatcher/workload-summary");
    return res.data?.data;
  },

  // Admin AI APIs
  getReportSummary: async (payload = {}) => {
    const res = await api.post("/ai/admin/report-summary", payload);
    return res.data?.data;
  },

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
