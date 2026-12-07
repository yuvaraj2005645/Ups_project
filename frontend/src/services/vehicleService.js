import api from "./api";
import { emitOpsSync } from "../utils/opsSync";
import { buildCacheKey, cachedGet } from "./apiCache";

export const vehicleService = {
  getAll: async (params) =>
    cachedGet(
      buildCacheKey("vehicles:all", params),
      async () => {
        const res = await api.get("/vehicles", { params });
        return res.data.data;
      },
      { ttlMs: 15000, namespaces: ["vehicles"] }
    ),
  getById: async (id) =>
    cachedGet(
      `vehicles:id:${id}`,
      async () => {
        const res = await api.get(`/vehicles/${id}`);
        return res.data.data;
      },
      { ttlMs: 10000, namespaces: ["vehicles"] }
    ),
  create: async (data) => {
    const res = await api.post("/vehicles", data);
    emitOpsSync("VEHICLE_CREATED", res.data.data?.id);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/vehicles/${id}`, data);
    emitOpsSync("VEHICLE_UPDATED", id);
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/vehicles/${id}`);
    emitOpsSync("VEHICLE_DELETED", id);
  },
  getCapacity: async (id) => {
    const res = await api.get(`/vehicles/${id}/capacity`);
    return res.data.data;
  },
  allocate: async (criteria) => {
    const res = await api.post("/vehicles/allocate", criteria);
    return res.data.data;
  },
  confirmAllocation: async (payload) => {
    const res = await api.post("/vehicles/confirm-allocation", payload);
    emitOpsSync("VEHICLE_ALLOCATED", payload?.vehicleId);
    return res.data.data;
  },
  updateStatus: async (id, status) => {
    const res = await api.patch(`/vehicles/${id}/status`, { status });
    emitOpsSync("VEHICLE_STATUS_UPDATED", id);
    return res.data.data;
  }
};
