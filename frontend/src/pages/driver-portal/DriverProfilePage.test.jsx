// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { DriverProfilePage } from "./DriverProfilePage";

const driverMocks = vi.hoisted(() => ({
  getMe: vi.fn(),
  updateMe: vi.fn(),
  getVehicle: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/driverService", () => ({
  driverService: {
    getMe: driverMocks.getMe,
    updateMe: driverMocks.updateMe,
  },
}));

vi.mock("../../services/vehicleService", () => ({
  vehicleService: {
    getById: driverMocks.getVehicle,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: driverMocks.success, error: driverMocks.error }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

const renderProfilePage = () => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <MemoryRouter>
        <DriverProfilePage />
      </MemoryRouter>
    );
  });
  return container;
};

describe("DriverProfilePage", () => {
  beforeEach(() => {
    driverMocks.getMe.mockReset();
    driverMocks.updateMe.mockReset();
    driverMocks.getVehicle.mockReset();
    driverMocks.success.mockReset();
    driverMocks.error.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("renders incomplete profile without 1970 date or hardcoded 4.9/96.8% metrics", async () => {
    driverMocks.getMe.mockResolvedValue({
      id: "DR-101",
      name: "Arjun Kumar",
      email: "arjun@fleetops.com",
      phone: "+91 9876543210",
      city: null,
      licenseNumber: null,
      licenseExpiry: null,
      experienceYears: 0,
      verificationStatus: "PROFILE_INCOMPLETE",
      status: "INACTIVE",
      performanceRating: 0,
      totalDeliveries: 0,
      successfulDeliveries: 0,
    });

    const container = renderProfilePage();
    await act(async () => {
      await Promise.resolve();
    });

    const text = container.textContent || "";
    expect(text).toContain("Driver Onboarding Incomplete");
    expect(text).toContain("Not submitted");
    expect(text).toContain("Not provided");
    expect(text).toContain("Not rated");
    expect(text).toContain("No trips yet");
    expect(text).not.toContain("1/1/1970");
    expect(text).not.toContain("96.8%");
  });
});
