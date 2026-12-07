import api from "./api";
import { buildCacheKey, cachedGet } from "./apiCache";

export const dashboardService = {
  getOverview: async (range = "today", params = {}) => {
    const cleanParams = Object.fromEntries(
      Object.entries({ range, ...params }).filter(
        ([, value]) => value !== undefined && value !== null && value !== ""
      )
    );
    return cachedGet(
      buildCacheKey("dashboard:overview", cleanParams),
      async () => {
        const res = await api.get("/dashboard/overview", {
          params: cleanParams
        });
        return res.data.data;
      },
      { ttlMs: 20000, namespaces: ["dashboard", "shipments", "vehicles", "drivers", "routes", "deliveries"] }
    );
  },

  getChartAnalytics: async (chartId, params = {}) => {
    const cleanParams = Object.fromEntries(
      Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== "")
    );
    return cachedGet(
      buildCacheKey(`dashboard:analytics:${chartId}`, cleanParams),
      async () => {
        const res = await api.get(`/dashboard/analytics/${encodeURIComponent(chartId)}`, {
          params: cleanParams
        });
        return res.data.data;
      },
      { ttlMs: 20000, namespaces: ["dashboard", "shipments", "vehicles", "drivers", "routes", "deliveries"] }
    );
  }
};
