import api from "./api";
import { buildCacheKey, cachedGet, invalidateApiCache } from "./apiCache";

export const customerService = {
  getAll: async (params) =>
    cachedGet(
      buildCacheKey("customers:all", params),
      async () => {
        const res = await api.get("/customers", { params });
        return res.data.data;
      },
      { ttlMs: 15000, namespaces: ["customers", "shipments"] }
    ),
  getById: async (id) =>
    cachedGet(
      `customers:id:${id}`,
      async () => {
        const res = await api.get(`/customers/${id}`);
        return res.data.data;
      },
      { ttlMs: 10000, namespaces: ["customers", "shipments"] }
    ),
  create: async (data) => {
    const res = await api.post("/customers", data);
    invalidateApiCache(["customers", "dashboard"]);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/customers/${id}`, data);
    invalidateApiCache(["customers", "dashboard"]);
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/customers/${id}`);
    invalidateApiCache(["customers", "dashboard"]);
  },
  getShipments: async (id) => {
    const res = await api.get(`/customers/${id}/shipments`);
    return res.data.data;
  }
};
