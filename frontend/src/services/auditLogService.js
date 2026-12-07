import api from "./api";
import { buildCacheKey, cachedGet } from "./apiCache";

export const auditLogService = {
  getAll: async (params = {}) =>
    cachedGet(
      buildCacheKey("audit-logs:all", params),
      async () => {
        const res = await api.get("/audit-logs", { params });
        return res.data?.data || [];
      },
      { ttlMs: 10000, namespaces: ["audit-logs"] }
    )
};
