export const normalizeApiBaseUrl = (rawUrl) => {
  if (typeof rawUrl !== "string") return "";
  const trimmed = rawUrl.trim().replace(/\/+$/, "");
  if (!trimmed) return "";
  return trimmed.endsWith("/api") ? trimmed : `${trimmed}/api`;
};

const envBase = normalizeApiBaseUrl(
  import.meta.env.VITE_API_BASE_URL || import.meta.env.VITE_API_URL || ""
);

export const API_BASE_URL =
  envBase || (import.meta.env.DEV || import.meta.env.MODE === "test" ? "http://localhost:8080/api" : "/api");
