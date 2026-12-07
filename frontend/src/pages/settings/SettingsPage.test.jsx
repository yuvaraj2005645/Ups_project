// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { SettingsPage } from "./SettingsPage";

const settingsMocks = vi.hoisted(() => ({
  get: vi.fn(),
  update: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/settingsService", () => ({
  settingsService: {
    get: settingsMocks.get,
    update: settingsMocks.update,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: settingsMocks.success, error: settingsMocks.error }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

describe("SettingsPage", () => {
  beforeEach(() => {
    settingsMocks.get.mockReset();
    settingsMocks.update.mockReset();
    settingsMocks.success.mockReset();
    settingsMocks.error.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("loads persisted settings from backend and submits updates", async () => {
    settingsMocks.get.mockResolvedValue({
      companyName: "FleetOps India",
      supportEmail: "dispatch@fleetops.com",
      timezone: "UTC",
      currency: "USD ($)",
      unitSystem: "METRIC",
      emailNotifications: true,
      capacityThresholdAlert: 85,
      licenseExpiryWarningDays: 45,
      defaultMapLat: 13.0827,
      defaultMapLng: 80.2707,
      defaultMapZoom: 11,
    });
    settingsMocks.update.mockResolvedValue({
      companyName: "FleetOps India",
      supportEmail: "dispatch@fleetops.com",
      timezone: "UTC",
      currency: "USD ($)",
      unitSystem: "METRIC",
      emailNotifications: true,
      capacityThresholdAlert: 92,
      licenseExpiryWarningDays: 45,
      defaultMapLat: 13.0827,
      defaultMapLng: 80.2707,
      defaultMapZoom: 11,
    });

    const container = document.createElement("div");
    document.body.append(container);
    const root = createRoot(container);
    mountedRoots.add(root);

    await act(async () => {
      root.render(<SettingsPage />);
    });

    expect(settingsMocks.get).toHaveBeenCalledTimes(1);
    expect(container.textContent).toContain("System Configuration");

    const form = container.querySelector("form");
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(settingsMocks.update).toHaveBeenCalledTimes(1);
    expect(settingsMocks.success).toHaveBeenCalledWith(
      "Settings Saved",
      "System configurations persisted to database."
    );
  });
});
