import api from "./api";

export const dashboardService = {
  getOverview: async (range = "today", params = {}) => {
    const cleanParams = Object.fromEntries(
      Object.entries({ range, ...params }).filter(
        ([, value]) => value !== undefined && value !== null && value !== ""
      )
    );
    const res = await api.get("/dashboard/overview", {
      params: cleanParams
    });
    return res.data.data;
  },

  getChartAnalytics: async (chartId, params = {}) => {
    const cleanParams = Object.fromEntries(
      Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== "")
    );
    const res = await api.get(`/dashboard/analytics/${encodeURIComponent(chartId)}`, {
      params: cleanParams
    });
    return res.data.data;
  }
};
