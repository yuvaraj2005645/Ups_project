import api from "./api";
import { emitOpsSync } from "../utils/opsSync";

export const driverService = {
  getAll: async (params) => {
    const res = await api.get("/drivers", { params });
    return res.data.data;
  },
  getById: async (id) => {
    const res = await api.get(`/drivers/${id}`);
    return res.data.data;
  },
  // Get the authenticated driver's own profile
  getMe: async () => {
    const res = await api.get("/drivers/me");
    return res.data.data;
  },
  // Update own profile / onboarding credentials
  updateMe: async (data) => {
    const res = await api.patch("/drivers/me", data);
    emitOpsSync("DRIVER_PROFILE_UPDATED");
    return res.data.data;
  },
  submitCredentials: async (data) => {
    const res = await api.post("/drivers/me/credentials", data);
    emitOpsSync("DRIVER_CREDENTIALS_SUBMITTED");
    return res.data.data;
  },
  getSubmissions: async (status) => {
    const res = await api.get("/drivers/submissions", { params: status ? { status } : {} });
    return res.data.data;
  },
  verifyDriver: async (id, data) => {
    const res = await api.patch(`/drivers/${id}/verify`, data);
    emitOpsSync("DRIVER_VERIFIED", id);
    return res.data.data;
  },
  create: async (data) => {
    const res = await api.post("/drivers", data);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/drivers/${id}`, data);
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/drivers/${id}`);
  },
  updateStatus: async (id, status) => {
    const res = await api.patch(`/drivers/${id}/status`, { status });
    emitOpsSync("DRIVER_STATUS_UPDATED", id);
    return res.data.data;
  },
  assignVehicle: async (driverId, vehicleId) => {
    const res = await api.post(`/drivers/${driverId}/assign-vehicle`, { vehicleId });
    emitOpsSync("DRIVER_VEHICLE_ASSIGNED", driverId);
    return res.data.data;
  },
  getAvailable: async () => {
    const res = await api.get("/drivers/available");
    return res.data.data;
  },
  getDriverShipments: async (driverId) => {
    const res = await api.get(`/drivers/${driverId}/shipments`);
    return res.data.data;
  },
  getDashboard: async () => {
    const res = await api.get("/driver/dashboard");
    return res.data.data;
  },
  getMyRoutes: async () => {
    const res = await api.get("/driver/routes");
    return res.data.data;
  },
  getMyRouteById: async (routeId) => {
    const res = await api.get(`/driver/routes/${routeId}`);
    return res.data.data;
  },
  updateMyRouteStatus: async (routeId, status) => {
    const res = await api.patch(`/driver/routes/${routeId}/status`, { status });
    emitOpsSync("ROUTE_STATUS_UPDATED", routeId);
    return res.data.data;
  },
  updateMyStopStatus: async (routeId, sequence, status) => {
    const res = await api.patch(`/driver/routes/${routeId}/stops/${sequence}/status`, { status });
    emitOpsSync("ROUTE_STOP_UPDATED", routeId);
    return res.data.data;
  },
  getMyShipments: async () => {
    const res = await api.get("/driver/shipments");
    return res.data.data;
  },
  getMyDeliveries: async () => {
    const res = await api.get("/driver/deliveries");
    return res.data.data;
  },
  submitCustomerFeedback: async (deliveryId, feedback) => {
    const res = await api.post(`/driver/deliveries/${deliveryId}/feedback`, feedback);
    emitOpsSync("DELIVERY_FEEDBACK_SUBMITTED", deliveryId);
    return res.data.data;
  },
  reportDeliveryException: async (deliveryId, data) => {
    const res = await api.post(`/driver/deliveries/${deliveryId}/exception`, data);
    emitOpsSync("DELIVERY_EXCEPTION", deliveryId);
    return res.data.data;
  },
  getMyInspections: async () => {
    const res = await api.get("/driver/inspections");
    return res.data.data;
  },
  getAllInspections: async () => {
    const res = await api.get("/driver/inspections/all");
    return res.data.data;
  },
  submitInspection: async (data) => {
    const res = await api.post("/driver/inspections", data);
    emitOpsSync("INSPECTION_SUBMITTED");
    return res.data.data;
  },
  getMyBreakdowns: async () => {
    const res = await api.get("/driver/breakdowns");
    return res.data.data;
  },
  reportBreakdown: async (data) => {
    const res = await api.post("/driver/breakdowns", data);
    emitOpsSync("BREAKDOWN_REPORTED");
    return res.data.data;
  },
  getAllBreakdowns: async () => {
    const res = await api.get("/driver/breakdowns/all");
    return res.data.data;
  },
  updateBreakdownStatus: async (id, data) => {
    const res = await api.patch(`/driver/breakdowns/${id}/status`, data);
    emitOpsSync("BREAKDOWN_UPDATED", id);
    return res.data.data;
  },
  getMyTripLogs: async () => {
    const res = await api.get("/driver/trip-logs");
    return res.data.data;
  },
  getAllTripLogs: async () => {
    const res = await api.get("/driver/trip-logs/all");
    return res.data.data;
  },
  createTripLog: async (data) => {
    const res = await api.post("/driver/trip-logs", data);
    emitOpsSync("TRIP_LOG_CREATED");
    return res.data.data;
  },
  getMyProfileActivity: async () => {
    const res = await api.get("/driver/profile-activity");
    return res.data.data;
  }
};
