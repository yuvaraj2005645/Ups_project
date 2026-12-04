import api from "./api";
import { emitOpsSync } from "../utils/opsSync";

export const deliveryService = {
  getAll: async (params) => {
    const res = await api.get("/deliveries", { params });
    return res.data.data;
  },
  getById: async (id) => {
    const res = await api.get(`/deliveries/${id}`);
    return res.data.data;
  },
  create: async (data) => {
    const res = await api.post("/deliveries", data);
    emitOpsSync("DELIVERY_CREATED", res.data.data?.id);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/deliveries/${id}`, data);
    emitOpsSync("DELIVERY_UPDATED", id);
    return res.data.data;
  },
  updateStatus: async (id, status, remarks, failureReason) => {
    const res = await api.patch(`/deliveries/${id}/status`, {
      status,
      remarks,
      failureReason
    });
    emitOpsSync("DELIVERY_STATUS_UPDATED", id);
    return res.data.data;
  },
  submitProof: async (id, proofData) => {
    const res = await api.post(`/deliveries/${id}/proof`, proofData);
    emitOpsSync("POD_SUBMITTED", id);
    return res.data.data;
  },
  reassign: async (id, exceptionData) => {
    const res = await api.post(`/deliveries/${id}/reassign`, exceptionData);
    emitOpsSync("DELIVERY_REASSIGNED", id);
    return res.data.data;
  },
  getByDriverId: async (driverId) => {
    const res = await api.get("/deliveries", { params: { driverId } });
    return res.data.data;
  }
};
