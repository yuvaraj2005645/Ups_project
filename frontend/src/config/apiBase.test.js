import { describe, it, expect } from "vitest";
import { normalizeApiBaseUrl } from "./apiBase";

describe("apiBase", () => {
  it("normalizes trailing slashes and appends /api when missing", () => {
    expect(normalizeApiBaseUrl("https://fleetops-api.onrender.com")).toBe(
      "https://fleetops-api.onrender.com/api"
    );
    expect(normalizeApiBaseUrl("https://fleetops-api.onrender.com/")).toBe(
      "https://fleetops-api.onrender.com/api"
    );
    expect(normalizeApiBaseUrl("https://fleetops-api.onrender.com/api/")).toBe(
      "https://fleetops-api.onrender.com/api"
    );
    expect(normalizeApiBaseUrl("  ")).toBe("");
  });
});
