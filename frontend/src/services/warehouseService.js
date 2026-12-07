import api from "./api";
import { buildCacheKey, cachedGet, invalidateApiCache } from "./apiCache";

export const warehouseService = {
  getAll: async (params) =>
    cachedGet(
      buildCacheKey("warehouses:all", params),
      async () => {
        const res = await api.get("/warehouses", { params });
        return res.data.data;
      },
      { ttlMs: 15000, namespaces: ["warehouses", "shipments"] }
    ),
  getById: async (id) =>
    cachedGet(
      `warehouses:id:${id}`,
      async () => {
        const res = await api.get(`/warehouses/${id}`);
        return res.data.data;
      },
      { ttlMs: 10000, namespaces: ["warehouses", "shipments"] }
    ),
  create: async (data) => {
    const res = await api.post("/warehouses", data);
    invalidateApiCache(["warehouses", "dashboard"]);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/warehouses/${id}`, data);
    invalidateApiCache(["warehouses", "dashboard"]);
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/warehouses/${id}`);
    invalidateApiCache(["warehouses", "dashboard"]);
  },
  getShipments: async (id) => {
    const res = await api.get(`/warehouses/${id}/shipments`);
    return res.data.data;
  }
};
