import api from "./api";
import { emitOpsSync } from "../utils/opsSync";

export const shipmentService = {
  getAll: async (params) => {
    const res = await api.get("/shipments", { params });
    return res.data.data;
  },
  getById: async (id) => {
    const res = await api.get(`/shipments/${id}`);
    return res.data.data;
  },
  create: async (data) => {
    const res = await api.post("/shipments", data);
    emitOpsSync("SHIPMENT_CREATED", res.data.data?.id);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/shipments/${id}`, data);
    emitOpsSync("SHIPMENT_UPDATED", id);
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/shipments/${id}`);
    emitOpsSync("SHIPMENT_DELETED", id);
  },
  updateStatus: async (id, status, remarks) => {
    const res = await api.patch(`/shipments/${id}/status`, {
      status,
      remarks
    });
    emitOpsSync("SHIPMENT_STATUS_UPDATED", id);
    return res.data.data;
  },
  assign: async (id, assignment) => {
    const res = await api.post(`/shipments/${id}/assign`, assignment);
    emitOpsSync("SHIPMENT_ASSIGNED", id);
    return res.data.data;
  },
  getHistory: async (id) => {
    const res = await api.get(`/shipments/${id}/history`);
    return res.data.data;
  },
  getByDriverId: async (driverId) => {
    const res = await api.get(`/drivers/${driverId}/shipments`);
    return res.data.data;
  }
};
