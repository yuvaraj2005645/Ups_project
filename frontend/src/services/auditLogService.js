import api from "./api";

export const auditLogService = {
  getAll: async (params = {}) => {
    const res = await api.get("/audit-logs", { params });
    return res.data?.data || [];
  }
};
