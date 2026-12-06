// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter, Route, Routes } from "react-router-dom";

const mocks = vi.hoisted(() => ({
  navigate: vi.fn(),
  toast: { success: vi.fn(), error: vi.fn(), info: vi.fn(), warning: vi.fn() },
  getMe: vi.fn(),
  updateMe: vi.fn(),
  getDashboard: vi.fn(),
  getMyRoutes: vi.fn(),
  getMyShipments: vi.fn(),
  getMyDeliveries: vi.fn(),
  getMyInspections: vi.fn(),
  getMyBreakdowns: vi.fn(),
  getMyTripLogs: vi.fn(),
  getMyProfileActivity: vi.fn(),
  startRoute: vi.fn(),
  completeRoute: vi.fn(),
  updateMyRouteStatus: vi.fn(),
  updateMyStopStatus: vi.fn(),
  submitCustomerFeedback: vi.fn(),
  getDeliveryById: vi.fn(),
  submitProof: vi.fn(),
  updateDeliveryStatus: vi.fn(),
  getShipmentHistory: vi.fn(),
  updateShipmentStatus: vi.fn(),
  getVehicleById: vi.fn(),
  getTwoFactorStatus: vi.fn(),
  getSessions: vi.fn(),
  getLoginHistory: vi.fn(),
  changePassword: vi.fn(),
  checkSmartPod: vi.fn(),
  getDriverSafetyAlerts: vi.fn(),
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual("react-router-dom");
  return {
    ...actual,
    useNavigate: () => mocks.navigate,
  };
});

vi.mock("../../components/Toast", () => ({
  useToast: () => mocks.toast,
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({
    user: { id: "USR-DRV-1", email: "driver@fleetops.com", role: "DRIVER", name: "Alex Driver" },
    hasRole: (r) => r === "DRIVER",
  }),
}));

vi.mock("../../components/driver/DriverRouteMap", () => {
  const MockMap = () => <div data-testid="mock-driver-route-map">Route Map</div>;
  return {
    default: MockMap,
    DriverRouteMap: MockMap,
  };
});

vi.mock("../../utils/opsSync", () => ({
  emitOpsSync: vi.fn(),
  subscribeOpsSync: () => vi.fn(),
}));

vi.mock("../../services/driverService", () => ({
  driverService: {
    getMe: mocks.getMe,
    updateMe: mocks.updateMe,
    getDashboard: mocks.getDashboard,
    getMyRoutes: mocks.getMyRoutes,
    getMyShipments: mocks.getMyShipments,
    getMyDeliveries: mocks.getMyDeliveries,
    getMyInspections: mocks.getMyInspections,
    getMyBreakdowns: mocks.getMyBreakdowns,
    getMyTripLogs: mocks.getMyTripLogs,
    getMyProfileActivity: mocks.getMyProfileActivity,
    startRoute: mocks.startRoute,
    completeRoute: mocks.completeRoute,
    updateMyRouteStatus: mocks.updateMyRouteStatus,
    updateMyStopStatus: mocks.updateMyStopStatus,
    submitCustomerFeedback: mocks.submitCustomerFeedback,
  },
}));

vi.mock("../../services/shipmentService", () => ({
  shipmentService: {
    getHistory: mocks.getShipmentHistory,
    updateStatus: mocks.updateShipmentStatus,
  },
}));

vi.mock("../../services/deliveryService", () => ({
  deliveryService: {
    getById: mocks.getDeliveryById,
    submitProof: mocks.submitProof,
    updateStatus: mocks.updateDeliveryStatus,
  },
}));

vi.mock("../../services/vehicleService", () => ({
  vehicleService: {
    getById: mocks.getVehicleById,
  },
}));

vi.mock("../../services/authService", () => ({
  authService: {
    getTwoFactorStatus: mocks.getTwoFactorStatus,
    getSessions: mocks.getSessions,
    getLoginHistory: mocks.getLoginHistory,
    changePassword: mocks.changePassword,
  },
}));

vi.mock("../../services/aiService", () => ({
  aiService: {
    checkSmartPod: mocks.checkSmartPod,
    getDriverSafetyAlerts: mocks.getDriverSafetyAlerts,
  },
}));

import { DriverDashboard } from "./DriverDashboard";
import { MyRoute } from "./MyRoute";
import { MyShipments } from "./MyShipments";
import { ProofOfDelivery } from "./ProofOfDelivery";
import { DeliveryHistory } from "./DeliveryHistory";
import { DriverProfilePage } from "./DriverProfilePage";

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

const renderElement = (element) => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(element);
  });
  return container;
};

const flush = async (ticks = 6) => {
  for (let i = 0; i < ticks; i += 1) {
    await act(async () => {
      await Promise.resolve();
    });
  }
};

const clickButtonByText = (container, textRegex) => {
  const btn = Array.from(container.querySelectorAll("button")).find((b) =>
    textRegex.test(b.textContent || "") || textRegex.test(b.getAttribute("title") || "")
  );
  if (!btn) {
    throw new Error(`Button matching ${textRegex} not found`);
  }
  act(() => {
    btn.dispatchEvent(new MouseEvent("click", { bubbles: true }));
  });
  return btn;
};

describe("Driver Portal Upgrade Workflows", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mocks.getShipmentHistory.mockResolvedValue([]);
    mocks.updateShipmentStatus.mockResolvedValue({});
    mocks.getVehicleById.mockResolvedValue(null);
    mocks.getTwoFactorStatus.mockResolvedValue({ enabled: false });
    mocks.getSessions.mockResolvedValue([]);
    mocks.getLoginHistory.mockResolvedValue([]);
    mocks.changePassword.mockResolvedValue("ok");
    mocks.checkSmartPod.mockResolvedValue({ score: 95, status: "READY", missingFields: [] });
  });

  afterEach(() => {
    mountedRoots.forEach((root) => {
      act(() => root.unmount());
    });
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("DriverDashboard renders Overview, Next Scheduled Delivery, Current Route, and Safety Card", async () => {
    mocks.getDashboard.mockResolvedValue({
      driver: { id: "DRV-1", name: "Alex Driver", status: "ON_DELIVERY", verificationStatus: "VERIFIED", performanceRating: 4.8 },
      vehicle: { id: "VEH-1", registrationNumber: "TN-01-AB-1234", maxWeightKg: 1000, maxVolumeM3: 12, currentWeightKg: 250, currentVolumeM3: 3, fuelType: "DIESEL", status: "ACTIVE" },
      assignedShipments: [
        { id: "SHP-1", status: "OUT_FOR_DELIVERY", customerName: "Acme Corp", customerPhone: "9876543210", deliveryAddress: "12 Anna Salai, Chennai", weightKg: 25 },
      ],
      deliveries: [
        { id: "DEL-1", shipmentId: "SHP-1", receiverName: "Ravi", receiverPhone: "9876543210", destinationAddress: "12 Anna Salai", destinationCity: "Chennai", status: "OUT_FOR_DELIVERY" },
      ],
      assignedRoutes: [
        {
          id: "RTE-1",
          name: "Chennai Express",
          status: "ACTIVE",
          originAddress: "Guindy Hub",
          destinationAddress: "T Nagar",
          totalDistanceKm: 18,
          estimatedDurationMinutes: 45,
          stops: [{ sequence: 1, address: "12 Anna Salai", status: "ARRIVED", shipmentId: "SHP-1" }],
        },
      ],
      pendingShipmentsCount: 0,
      inTransitShipmentsCount: 1,
      completedShipmentsCount: 4,
      recentHistory: [
        { id: "HIS-1", shipmentId: "SHP-1", toStatus: "OUT_FOR_DELIVERY", timestamp: "2026-12-05T08:00:00" },
      ],
    });
    mocks.getMyInspections.mockResolvedValue([
      { id: "INS-1", vehicleId: "VEH-1", routeId: "RTE-1", status: "PASSED", inspectedAt: "2026-12-05T07:30:00" },
    ]);

    const container = renderElement(
      <MemoryRouter>
        <DriverDashboard />
      </MemoryRouter>
    );
    await flush();

    expect(container.textContent).toContain("Hello, Alex Driver!");
    expect(container.textContent).toContain("Next Scheduled Delivery");
    expect(container.textContent).toContain("Chennai Express");
    expect(container.textContent).toContain("Safety & Vehicle");
    expect(container.textContent).toContain("Pre-Trip Inspection");
    expect(container.textContent).toContain("TN-01-AB-1234");
    expect(container.textContent).toContain("Active Delivery Manifest");
  });

  it("MyRoute displays stop timeline, percentage progress, and calls updateMyStopStatus on arrival", async () => {
    mocks.getMyRoutes.mockResolvedValue([
      {
        id: "RTE-10",
        name: "North Corridor",
        status: "ACTIVE",
        originAddress: "Warehouse A",
        destinationAddress: "Drop Hub B",
        totalDistanceKm: 24,
        estimatedDurationMinutes: 55,
        vehicleRegistration: "TN-09-XY-4444",
        vehicleMaxWeightKg: 1200,
        vehicleCurrentWeightKg: 300,
        stops: [
          { sequence: 1, address: "Stop One Rd", status: "COMPLETED", shipmentId: "SHP-100", actualArrival: "2026-12-05T09:10:00" },
          { sequence: 2, address: "Stop Two Ave", status: "PENDING", shipmentId: "SHP-101", customerName: "Priya", deliveryStatus: "OUT_FOR_DELIVERY", deliveryId: "DEL-101" },
        ],
      },
    ]);
    mocks.updateMyStopStatus.mockResolvedValue({
      id: "RTE-10",
      status: "ACTIVE",
      stops: [
        { sequence: 1, address: "Stop One Rd", status: "COMPLETED", shipmentId: "SHP-100", actualArrival: "2026-12-05T09:10:00" },
        { sequence: 2, address: "Stop Two Ave", status: "ARRIVED", shipmentId: "SHP-101", customerName: "Priya", deliveryStatus: "OUT_FOR_DELIVERY", deliveryId: "DEL-101", actualArrival: "2026-12-05T09:40:00" },
      ],
    });

    const container = renderElement(
      <MemoryRouter>
        <MyRoute />
      </MemoryRouter>
    );
    await flush();

    expect(container.textContent).toContain("North Corridor");
    expect(container.textContent).toContain("50%");
    expect(container.textContent).toContain("Stop Two Ave");

    clickButtonByText(container, /Mark Arrived/i);
    await flush();

    expect(mocks.updateMyStopStatus).toHaveBeenCalledWith("RTE-10", 2, "ARRIVED");
  });

  it("MyShipments sorts by Priority (URGENT before LOW)", async () => {
    mocks.getMyShipments.mockResolvedValue([
      {
        id: "SHP-LOW",
        customerName: "Slow Buyer",
        pickupAddress: "Hub 1",
        deliveryAddress: "Addr Low",
        weightKg: 10,
        volumeM3: 0.2,
        priority: "LOW",
        status: "ASSIGNED",
        expectedDeliveryDate: "2026-12-10",
        routeId: "RTE-1",
      },
      {
        id: "SHP-URGENT",
        customerName: "Fast Buyer",
        pickupAddress: "Hub 1",
        deliveryAddress: "Addr Urgent",
        weightKg: 15,
        volumeM3: 0.3,
        priority: "URGENT",
        status: "OUT_FOR_DELIVERY",
        expectedDeliveryDate: "2026-12-05",
        routeId: "RTE-2",
        deliveryId: "DEL-URG",
      },
    ]);

    const container = renderElement(
      <MemoryRouter>
        <MyShipments />
      </MemoryRouter>
    );
    await flush();

    const sortSelect = container.querySelector('select[aria-label="Sort shipments"]');
    expect(sortSelect).toBeTruthy();

    act(() => {
      sortSelect.value = "PRIORITY";
      sortSelect.dispatchEvent(new Event("change", { bubbles: true }));
    });

    const bodyRows = container.querySelectorAll("tbody tr");
    expect(bodyRows.length).toBe(2);
    expect(bodyRows[0].textContent).toContain("SHP-URGENT");
    expect(bodyRows[1].textContent).toContain("SHP-LOW");
  });

  it("ProofOfDelivery reads route :id param and pre-selects requested delivery", async () => {
    mocks.getMe.mockResolvedValue({ id: "DRV-1", name: "Alex Driver" });
    mocks.getMyShipments.mockResolvedValue([
      { id: "SHP-A", status: "OUT_FOR_DELIVERY", customerId: "CUST-1", customerName: "Alpha", customerPhone: "9999999999", deliveryAddress: "Street A" },
      { id: "SHP-B", status: "OUT_FOR_DELIVERY", customerId: "CUST-2", customerName: "Beta", customerPhone: "8888888888", deliveryAddress: "Street B" },
    ]);
    mocks.getMyDeliveries.mockResolvedValue([
      { id: "DEL-A", shipmentId: "SHP-A", status: "OUT_FOR_DELIVERY", destinationAddress: "Street A" },
      { id: "DEL-B", shipmentId: "SHP-B", status: "OUT_FOR_DELIVERY", destinationAddress: "Street B" },
    ]);
    mocks.getDeliveryById.mockResolvedValue({
      id: "DEL-B",
      shipmentId: "SHP-B",
      status: "OUT_FOR_DELIVERY",
      destinationAddress: "Street B",
    });

    const container = renderElement(
      <MemoryRouter initialEntries={["/driver/pod/DEL-B"]}>
        <Routes>
          <Route path="/driver/pod/:id" element={<ProofOfDelivery />} />
        </Routes>
      </MemoryRouter>
    );
    await flush();

    expect(mocks.getDeliveryById).toHaveBeenCalledWith("DEL-B");
    const inputs = Array.from(container.querySelectorAll("input"));
    expect(inputs.some((input) => input.value === "Beta")).toBe(true);
  });

  it("DeliveryHistory opens Customer Feedback modal and calls submitCustomerFeedback", async () => {
    mocks.getMyDeliveries.mockResolvedValue([
      {
        id: "DEL-HIST-1",
        shipmentId: "SHP-90",
        receiverName: "Kiran",
        customerName: "Kiran",
        destinationAddress: "45 Mount Rd",
        destinationCity: "Chennai",
        status: "DELIVERED",
        scheduledDate: "2026-12-04",
        deliveryDate: "2026-12-04T15:30:00",
        customerRating: 4,
      },
    ]);
    mocks.submitCustomerFeedback.mockResolvedValue({
      id: "DEL-HIST-1",
      customerRating: 5,
      customerFeedback: "ON_TIME_COURTEOUS",
      customerFeedbackRemarks: "Smooth handover",
    });

    const container = renderElement(
      <MemoryRouter>
        <DeliveryHistory />
      </MemoryRouter>
    );
    await flush();

    expect(container.textContent).toContain("DEL-HIST-1");
    clickButtonByText(container, /Rate \/ Feedback/i);

    expect(container.textContent).toContain("Customer Rating & Feedback");
    clickButtonByText(container, /^5★$/);

    const form = container.querySelector("form");
    act(() => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    await flush();

    expect(mocks.submitCustomerFeedback).toHaveBeenCalledWith(
      "DEL-HIST-1",
      expect.objectContaining({ customerRating: 5 })
    );
  });

  it("DriverProfilePage switches cleanly across Personal, Performance, Security & Activity tabs", async () => {
    mocks.getMe.mockResolvedValue({
      id: "DRV-99",
      name: "Alex Driver",
      email: "alex@fleetops.com",
      phone: "+91 9876543210",
      address: "10 Anna Nagar",
      city: "Chennai",
      status: "AVAILABLE",
      verificationStatus: "VERIFIED",
      totalDeliveries: 10,
      successfulDeliveries: 9,
      performanceRating: 4.9,
      experienceYears: 6,
      licenseNumber: "TN-01-998877",
      licenseType: "HMV",
      licenseExpiry: "2030-12-31",
    });
    mocks.getMyDeliveries.mockResolvedValue([]);
    mocks.getMyInspections.mockResolvedValue([]);
    mocks.getMyBreakdowns.mockResolvedValue([]);
    mocks.getMyTripLogs.mockResolvedValue([]);
    mocks.getMyProfileActivity.mockResolvedValue([
      { id: "ACT-1", action: "PROFILE_VERIFIED", details: "Approved by Admin", createdAt: "2026-12-01T10:00:00" },
    ]);

    const container = renderElement(
      <MemoryRouter>
        <DriverProfilePage />
      </MemoryRouter>
    );
    await flush();

    expect(container.textContent).toContain("Alex Driver");

    clickButtonByText(container, /Personal & Employment/i);
    expect(container.textContent).toContain("Employment & Verification Record");

    clickButtonByText(container, /Performance/i);
    expect(container.textContent).toContain("Recent Rated Deliveries");

    clickButtonByText(container, /Security & 2FA/i);
    await flush();
    expect(container.textContent).toContain("Two-Factor Authentication");

    clickButtonByText(container, /Activity & Ops Logs/i);
    expect(container.textContent).toContain("Approved by Admin");
  });
});
