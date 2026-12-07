import api from "./api";
import { emitOpsSync } from "../utils/opsSync";
import { buildCacheKey, cachedGet } from "./apiCache";

export const routeService = {
  getAll: async (params) =>
    cachedGet(
      buildCacheKey("routes:all", params),
      async () => {
        const res = await api.get("/routes", { params });
        return res.data.data;
      },
      { ttlMs: 15000, namespaces: ["routes"] }
    ),
  getById: async (id) =>
    cachedGet(
      `routes:id:${id}`,
      async () => {
        const res = await api.get(`/routes/${id}`);
        return res.data.data;
      },
      { ttlMs: 10000, namespaces: ["routes"] }
    ),
  create: async (data) => {
    const res = await api.post("/routes", data);
    emitOpsSync("ROUTE_CREATED", res.data.data?.id);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/routes/${id}`, data);
    emitOpsSync("ROUTE_UPDATED", id);
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/routes/${id}`);
    emitOpsSync("ROUTE_DELETED", id);
  },
  optimize: async (payload) => {
    const res = await api.post("/routes/optimize", payload);
    return res.data.data;
  },
  evaluateCompatibility: async (payload) => {
    const res = await api.post("/routes/compatibility", payload);
    return res.data.data;
  },
  assign: async (routeId, payload) => {
    const res = await api.post(`/routes/${routeId}/assign`, payload);
    emitOpsSync("ROUTE_ASSIGNED", routeId);
    return res.data.data;
  },
  updateStatus: async (id, status) => {
    const res = await api.patch(`/routes/${id}/status`, { status });
    emitOpsSync("ROUTE_STATUS_UPDATED", id);
    return res.data.data;
  },
  updateStopStatus: async (routeId, sequence, status) => {
    const res = await api.patch(`/routes/${routeId}/stops/${sequence}/status`, { status });
    emitOpsSync("ROUTE_STOP_UPDATED", routeId);
    return res.data.data;
  },
  getByDriverId: async (driverId) => {
    const res = await api.get("/routes", { params: { driverId } });
    return res.data.data;
  }
};
