// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { DriverDetailPage } from "./DriverDetailPage";

const mocks = vi.hoisted(() => ({
  getById: vi.fn(),
  verifyDriver: vi.fn(),
  getVehicleById: vi.fn(),
  getShipments: vi.fn(),
  getDeliveries: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/driverService", () => ({
  driverService: {
    getById: mocks.getById,
    verifyDriver: mocks.verifyDriver,
  },
}));

vi.mock("../../services/vehicleService", () => ({
  vehicleService: { getById: mocks.getVehicleById },
}));

vi.mock("../../services/shipmentService", () => ({
  shipmentService: { getByDriverId: mocks.getShipments },
}));

vi.mock("../../services/deliveryService", () => ({
  deliveryService: { getByDriverId: mocks.getDeliveries },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: mocks.success, error: mocks.error }),
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({
    user: { id: "USR-SA1", name: "Super Admin", role: "SUPER_ADMIN" },
    hasRole: (r) => r === "ADMIN" || r === "SUPER_ADMIN",
  }),
}));

vi.mock("../../utils/opsSync", () => ({
  subscribeOpsSync: () => vi.fn(),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

const renderDetailPage = (driverId = "DR-1") => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <MemoryRouter initialEntries={[`/drivers/${driverId}`]}>
        <Routes>
          <Route path="/drivers/:id" element={<DriverDetailPage />} />
        </Routes>
      </MemoryRouter>
    );
  });
  return container;
};

describe("DriverDetailPage verification workflow", () => {
  beforeEach(() => {
    Object.values(mocks).forEach((fn) => fn.mockReset());
    mocks.getVehicleById.mockResolvedValue(null);
    mocks.getShipments.mockResolvedValue([]);
    mocks.getDeliveries.mockResolvedValue([]);
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("shows approval buttons when PENDING_VERIFICATION and removes them immediately once approved", async () => {
    const pendingDriver = {
      id: "DR-1",
      name: "Yuvaraj N",
      email: "driver1@fleetops.com",
      phone: "+91 9876543210",
      city: "Chennai",
      licenseNumber: "TN-01-20260001",
      licenseType: "LMV / HMV",
      licenseExpiry: "2030-01-01",
      verificationStatus: "PENDING_VERIFICATION",
      status: "INACTIVE",
      licenseDocumentData: "data:image/png;base64,iVBORw0KGgo=",
      licenseDocumentName: "dl.png",
    };
    const verifiedDriver = {
      ...pendingDriver,
      verificationStatus: "VERIFIED",
      status: "AVAILABLE",
      verifiedBy: "Super Admin (admin@fleetops.com)",
      verifiedAt: "2026-12-05T18:00:00",
    };

    mocks.getById
      .mockResolvedValueOnce(pendingDriver)
      .mockResolvedValueOnce(verifiedDriver);
    mocks.verifyDriver.mockResolvedValueOnce(verifiedDriver);

    const container = renderDetailPage("DR-1");
    await act(async () => {
      await Promise.resolve();
    });

    const actionPanel = container.querySelector('[data-testid="verification-action-panel"]');
    expect(actionPanel).not.toBeNull();
    expect(actionPanel.textContent).toContain("Approve & Verify");
    expect(actionPanel.textContent).toContain("Reject");

    const approveBtn = Array.from(actionPanel.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Approve & Verify")
    );
    await act(async () => {
      approveBtn.click();
      await Promise.resolve();
    });

    expect(mocks.verifyDriver).toHaveBeenCalledTimes(1);
    expect(container.querySelector('[data-testid="verification-action-panel"]')).toBeNull();
    const verifiedBanner = container.querySelector('[data-testid="driver-verified-banner"]');
    expect(verifiedBanner).not.toBeNull();
    expect(verifiedBanner.textContent).toContain("This driver's profile has been successfully verified.");
    expect(verifiedBanner.textContent).toContain("Super Admin (admin@fleetops.com)");
    expect(mocks.success).toHaveBeenCalledTimes(1);
  });

  it("keeps approval buttons hidden when opening an already VERIFIED or REJECTED driver", async () => {
    mocks.getById.mockResolvedValueOnce({
      id: "DR-2",
      name: "Ravi Kumar",
      email: "ravi@fleetops.com",
      verificationStatus: "VERIFIED",
      status: "AVAILABLE",
      verifiedBy: "Super Admin (admin@fleetops.com)",
      verifiedAt: "2026-12-05T17:45:00",
    });

    const verifiedView = renderDetailPage("DR-2");
    await act(async () => {
      await Promise.resolve();
    });

    expect(verifiedView.querySelector('[data-testid="verification-action-panel"]')).toBeNull();
    expect(verifiedView.querySelector('[data-testid="driver-verified-banner"]')).not.toBeNull();

    mocks.getById.mockResolvedValueOnce({
      id: "DR-3",
      name: "Suresh K",
      email: "suresh@fleetops.com",
      verificationStatus: "REJECTED",
      rejectionReason: "Blurry driving licence image",
      status: "INACTIVE",
    });

    const rejectedView = renderDetailPage("DR-3");
    await act(async () => {
      await Promise.resolve();
    });

    expect(rejectedView.querySelector('[data-testid="verification-action-panel"]')).toBeNull();
    const rejectedBanner = rejectedView.querySelector('[data-testid="driver-rejected-banner"]');
    expect(rejectedBanner).not.toBeNull();
    expect(rejectedBanner.textContent).toContain("Blurry driving licence image");
  });
});
