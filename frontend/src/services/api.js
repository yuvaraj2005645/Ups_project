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

api.interceptors.response.use(
  (response) => response,
  (error) => {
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
