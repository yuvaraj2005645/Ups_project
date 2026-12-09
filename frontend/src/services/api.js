import axios from "axios";
import { clearApiCache } from "./apiCache";
import { API_BASE_URL } from "../config/apiBase";

const getStoredToken = () =>
  localStorage.getItem("fleetops_token") || sessionStorage.getItem("fleetops_token");

const clearStoredSession = () => {
  localStorage.removeItem("fleetops_token");
  localStorage.removeItem("fleetops_user");
  sessionStorage.removeItem("fleetops_token");
  sessionStorage.removeItem("fleetops_user");
};

const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 30000,
  headers: {
    "Content-Type": "application/json"
  }
});

const PUBLIC_AUTH_PATHS = [
  "/login",
  "/register",
  "/forgot-password",
  "/reset-password",
  "/accept-invitation",
  "/unauthorized",
];

api.interceptors.request.use(
  (config) => {
    const token = getStoredToken();
    if (token && token !== "null" && token !== "undefined" && config.headers) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

export const extractApiErrorMessage = (error, fallback = "An unexpected error occurred. Please try again.") => {
  const serverMsg = error?.response?.data?.message;
  if (typeof serverMsg === "string" && serverMsg.trim()) {
    return serverMsg.trim();
  }
  const rawMessage = typeof error?.message === "string" ? error.message : "";
  if (error?.code === "ECONNABORTED" || /timeout/i.test(rawMessage)) {
    return "The server is taking longer than expected to respond (it may be waking up from inactivity). Please wait a few seconds and try again.";
  }
  if (error?.code === "ERR_NETWORK" || (!error?.response && /network error/i.test(rawMessage))) {
    return "Unable to reach the FleetOps server right now. Please check your connection or try again in a few seconds.";
  }
  return rawMessage.trim() || fallback;
};

let lastWarmupAt = 0;
const WARMUP_THROTTLE_MS = 60000;

export const warmUpBackend = () => {
  if (import.meta.env.MODE === "test" || typeof fetch !== "function") {
    return;
  }
  const now = Date.now();
  if (now - lastWarmupAt < WARMUP_THROTTLE_MS) {
    return;
  }
  lastWarmupAt = now;
  const healthUrl = API_BASE_URL.endsWith("/api")
    ? `${API_BASE_URL.slice(0, -4)}/actuator/health`
    : `${API_BASE_URL}/actuator/health`;
  fetch(healthUrl, { method: "GET", cache: "no-store", mode: "cors" }).catch(() => {});
};

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error && typeof error === "object") {
      error.userMessage = extractApiErrorMessage(error);
    }
    if (error.response && error.response.status === 401) {
      clearApiCache();
      clearStoredSession();
      const pathname = window.location.pathname;
      if (!PUBLIC_AUTH_PATHS.some((p) => pathname.startsWith(p))) {
        window.location.href = "/login";
      }
    }
    return Promise.reject(error);
  }
);

export default api;
