// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { DriverProfilePage } from "./DriverProfilePage";

const driverMocks = vi.hoisted(() => ({
  getMe: vi.fn(),
  updateMe: vi.fn(),
  getMyDeliveries: vi.fn(),
  getMyInspections: vi.fn(),
  getMyBreakdowns: vi.fn(),
  getMyTripLogs: vi.fn(),
  getMyProfileActivity: vi.fn(),
  getVehicle: vi.fn(),
  getTwoFactorStatus: vi.fn(),
  setupTwoFactor: vi.fn(),
  getSessions: vi.fn(),
  getLoginHistory: vi.fn(),
  logout: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/driverService", () => ({
  driverService: {
    getMe: driverMocks.getMe,
    updateMe: driverMocks.updateMe,
    getMyDeliveries: driverMocks.getMyDeliveries,
    getMyInspections: driverMocks.getMyInspections,
    getMyBreakdowns: driverMocks.getMyBreakdowns,
    getMyTripLogs: driverMocks.getMyTripLogs,
    getMyProfileActivity: driverMocks.getMyProfileActivity,
  },
}));

vi.mock("../../services/vehicleService", () => ({
  vehicleService: {
    getById: driverMocks.getVehicle,
  },
}));

vi.mock("../../services/authService", () => ({
  authService: {
    getTwoFactorStatus: driverMocks.getTwoFactorStatus,
    setupTwoFactor: driverMocks.setupTwoFactor,
    getSessions: driverMocks.getSessions,
    getLoginHistory: driverMocks.getLoginHistory,
  },
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({
    logout: driverMocks.logout,
  }),
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: driverMocks.success, error: driverMocks.error }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();
const flush = () => new Promise((resolve) => setTimeout(resolve, 15));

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
    driverMocks.getMyDeliveries.mockReset().mockResolvedValue([]);
    driverMocks.getMyInspections.mockReset().mockResolvedValue([]);
    driverMocks.getMyBreakdowns.mockReset().mockResolvedValue([]);
    driverMocks.getMyTripLogs.mockReset().mockResolvedValue([]);
    driverMocks.getMyProfileActivity.mockReset().mockResolvedValue([]);
    driverMocks.getVehicle.mockReset();
    driverMocks.getTwoFactorStatus.mockReset().mockResolvedValue({ enabled: false });
    driverMocks.setupTwoFactor.mockReset().mockResolvedValue({
      method: "EMAIL_OTP",
      message: "Verification code sent to arjun@fleetops.com",
    });
    driverMocks.getSessions.mockReset().mockResolvedValue({
      activeSessions: [{ id: "SES-1", device: "Chrome on Windows", current: true, createdAt: "2026-12-06T06:00:00" }],
    });
    driverMocks.getLoginHistory.mockReset().mockResolvedValue([
      { id: "LH-1", ipAddress: "127.0.0.1", status: "FAILED", loginAt: "2026-12-06T05:30:00" },
    ]);
    driverMocks.logout.mockReset();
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
      await flush();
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

  it("correctly renders sessions object, login history status/loginAt, Email OTP 2FA, and inspection/trip-log contract fields", async () => {
    driverMocks.getMe.mockResolvedValue({
      id: "DR-202",
      name: "Karthik Verified",
      email: "karthik@fleetops.com",
      verificationStatus: "VERIFIED",
      status: "AVAILABLE",
      totalDeliveries: 3,
      successfulDeliveries: 3,
      performanceRating: 4.9,
    });
    driverMocks.getMyInspections.mockResolvedValue([
      { id: "INS-1", vehicleId: "VH-1", routeId: "RT-1", overallStatus: "PASSED" },
    ]);
    driverMocks.getMyTripLogs.mockResolvedValue([
      { id: "TRP-1", distanceTravelledKm: 142.5, fuelQuantityLiters: 18.2, loggedAt: "2026-12-06T06:00:00" },
    ]);

    const container = renderProfilePage();
    await act(async () => {
      await flush();
    });

    const secBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Security & 2FA")
    );
    await act(async () => {
      secBtn.click();
      await flush();
    });

    expect(container.textContent).toContain("Active Sessions (1)");
    expect(container.textContent).toContain("Chrome on Windows");
    expect(container.textContent).toContain("127.0.0.1 · Failed");
    expect(container.textContent).toContain("email OTP two-factor verification");

    const actBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Activity & Ops Logs")
    );
    act(() => {
      actBtn.click();
    });

    expect(container.textContent).toContain("VH-1 · Route RT-1");
    expect(container.textContent).toContain("142.5 km · 18.2 L");
  });
});
