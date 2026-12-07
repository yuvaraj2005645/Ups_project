// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { ShipmentAssignmentWizardPage } from "./ShipmentAssignmentWizardPage";

globalThis.IS_REACT_ACT_ENVIRONMENT = true;

const mocks = vi.hoisted(() => ({
  getShipments: vi.fn(),
  getRoutes: vi.fn(),
  getVehicles: vi.fn(),
  getDrivers: vi.fn(),
  getWarehouses: vi.fn(),
  createRoute: vi.fn(),
  assignRoute: vi.fn(),
  optimizeRoute: vi.fn(),
  toastSuccess: vi.fn(),
  toastError: vi.fn()
}));

vi.mock("react-leaflet", () => ({
  MapContainer: ({ children }) => <div data-testid="mock-leaflet-map">{children}</div>,
  TileLayer: () => null,
  Marker: ({ children }) => <div>{children}</div>,
  Popup: ({ children }) => <div>{children}</div>,
  Polyline: () => null,
  useMap: () => ({ fitBounds: vi.fn(), setView: vi.fn() })
}));

vi.mock("../../services/shipmentService", () => ({
  shipmentService: { getAll: mocks.getShipments }
}));

vi.mock("../../services/routeService", () => ({
  routeService: {
    getAll: mocks.getRoutes,
    create: mocks.createRoute,
    assign: mocks.assignRoute,
    optimize: mocks.optimizeRoute
  }
}));

vi.mock("../../services/vehicleService", () => ({
  vehicleService: { getAll: mocks.getVehicles }
}));

vi.mock("../../services/driverService", () => ({
  driverService: { getAll: mocks.getDrivers }
}));

vi.mock("../../services/warehouseService", () => ({
  warehouseService: { getAll: mocks.getWarehouses }
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({
    success: mocks.toastSuccess,
    error: mocks.toastError
  })
}));

const mountedRoots = new Set();
const flush = () => new Promise((resolve) => setTimeout(resolve, 20));

const mount = (node) => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(node);
  });
  return { container, root };
};

describe("Simplified ShipmentAssignmentWizardPage 5-step flow", () => {
  beforeEach(() => {
    localStorage.clear();
    mocks.getShipments.mockResolvedValue([
      {
        id: "SH-101",
        trackingNumber: "SH-101",
        customerName: "Apex Medical",
        deliveryAddress: "14 Anna Salai, Chennai",
        deliveryCity: "Chennai",
        deliveryLat: 13.06,
        deliveryLng: 80.25,
        weightKg: 600,
        volumeM3: 4,
        priority: "HIGH",
        status: "PENDING"
      },
      {
        id: "SH-DONE",
        trackingNumber: "SH-DONE",
        customerName: "Old Customer",
        deliveryAddress: "Salem",
        weightKg: 100,
        volumeM3: 1,
        status: "DELIVERED"
      }
    ]);

    mocks.getWarehouses.mockResolvedValue([
      {
        id: "WH-1",
        name: "Chennai Hub",
        address: "Guindy Industrial Estate",
        city: "Chennai",
        lat: 13.01,
        lng: 80.21,
        status: "ACTIVE"
      }
    ]);

    mocks.getRoutes.mockResolvedValue([]);

    mocks.getVehicles.mockResolvedValue([
      {
        id: "VH-LARGE",
        registrationNumber: "TN-01-LG-9000",
        type: "HEAVY_TRUCK",
        makeModel: "Tata Prima",
        maxWeightKg: 2500,
        maxVolumeM3: 20,
        currentWeightKg: 0,
        currentVolumeM3: 0,
        status: "AVAILABLE"
      },
      {
        id: "VH-SMALL",
        registrationNumber: "TN-01-SM-1000",
        type: "VAN",
        makeModel: "Mini Van",
        maxWeightKg: 400,
        maxVolumeM3: 3,
        currentWeightKg: 0,
        currentVolumeM3: 0,
        status: "AVAILABLE"
      }
    ]);

    mocks.getDrivers.mockResolvedValue([
      {
        id: "DR-VERIFIED",
        name: "Arjun Verified",
        city: "Chennai",
        phone: "9876543210",
        verificationStatus: "VERIFIED",
        status: "AVAILABLE",
        licenseClass: "HMV",
        licenseExpiry: "2029-12-31"
      },
      {
        id: "DR-PENDING",
        name: "Unverified Ravi",
        city: "Chennai",
        phone: "9998887776",
        verificationStatus: "PENDING_VERIFICATION",
        status: "AVAILABLE"
      }
    ]);

    mocks.createRoute.mockResolvedValue({
      id: "RT-CREATED-1",
      name: "Chennai Hub → Chennai",
      vehicleId: "VH-LARGE",
      driverId: "DR-VERIFIED"
    });
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
    vi.clearAllMocks();
  });

  it("enforces simplified table selection, beginner capacity & driver rules, confirmation dialog, and atomic submit", async () => {
    const { container } = mount(
      <MemoryRouter>
        <ShipmentAssignmentWizardPage />
      </MemoryRouter>
    );

    await act(async () => {
      await flush();
    });

    // Step 1: Select Shipments (clean table, unavailable collapsed by default)
    expect(container.textContent).toContain("Select Shipments");
    expect(container.textContent).toContain("Choose the shipments you want to send together.");
    expect(container.textContent).toContain("SH-101");
    expect(container.textContent).not.toContain("Already delivered.");

    const toggleUnavailBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("View Unavailable Shipments")
    );
    act(() => {
      toggleUnavailBtn.click();
    });
    expect(container.textContent).toContain("Already delivered.");

    const continueBtn = () =>
      Array.from(container.querySelectorAll("button")).find((b) =>
        b.textContent?.trim() === "Continue"
      );
    expect(continueBtn().disabled).toBe(true);

    const desktopCheckbox = container.querySelector('input[aria-label="Select shipment SH-101"]');
    act(() => {
      desktopCheckbox.click();
    });
    expect(continueBtn().disabled).toBe(false);

    // Help guide modal opens on demand
    const guideBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("How to Assign Shipments")
    );
    act(() => {
      guideBtn.click();
    });
    expect(container.textContent).toContain("Select the shipments");
    const gotItBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Got It")
    );
    act(() => {
      gotItBtn.click();
    });

    // Step 2: Choose a Delivery Route (simple essential fields, no refetch)
    act(() => {
      continueBtn().click();
    });
    expect(container.textContent).toContain("Choose a Delivery Route");
    expect(container.textContent).toContain("SH-101 • Apex Medical");
    expect(mocks.getShipments).toHaveBeenCalledTimes(1);

    // Step 3: Choose a Vehicle (VH-SMALL blocked with plain explanation)
    act(() => {
      continueBtn().click();
    });
    expect(container.textContent).toContain("Choose a Vehicle");
    expect(container.textContent).toContain("TN-01-LG-9000");

    const toggleUnsuitableVehBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("View Unsuitable / Unavailable Vehicles")
    );
    act(() => {
      toggleUnsuitableVehBtn.click();
    });
    expect(container.textContent).toContain(
      "This vehicle cannot carry your shipments because the required weight exceeds its capacity by 200.0 kg."
    );

    const vehicleBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("TN-01-LG-9000")
    );
    act(() => {
      vehicleBtn.click();
    });
    act(() => {
      continueBtn().click();
    });

    // Step 4: Choose a Driver (DR-PENDING blocked cleanly)
    expect(container.textContent).toContain("Choose a Driver");
    expect(container.textContent).toContain("Arjun Verified");

    const toggleUnavailDriverBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("View Unavailable Drivers")
    );
    act(() => {
      toggleUnavailDriverBtn.click();
    });
    expect(container.textContent).toContain("Driver licence is not yet verified by Admin.");

    const driverBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Arjun Verified")
    );
    act(() => {
      driverBtn.click();
    });
    act(() => {
      continueBtn().click();
    });

    // Step 5: Review Your Assignment -> CONFIRM ASSIGNMENT -> Confirm Dialog
    expect(container.textContent).toContain("Review Your Assignment");
    expect(container.textContent).toContain("A. Shipment Details");
    expect(container.textContent).toContain("B. Route Details");
    expect(container.textContent).toContain("C. Vehicle Details");
    expect(container.textContent).toContain("D. Driver Details");

    const primaryConfirmBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("CONFIRM ASSIGNMENT")
    );
    act(() => {
      primaryConfirmBtn.click();
    });
    expect(container.textContent).toContain("Confirm Assignment");

    const dialogConfirmBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.trim() === "Confirm Assignment"
    );
    await act(async () => {
      dialogConfirmBtn.click();
      await flush();
    });

    expect(mocks.createRoute).toHaveBeenCalledTimes(1);
    const payload = mocks.createRoute.mock.calls[0][0];
    expect(payload.vehicleId).toBe("VH-LARGE");
    expect(payload.driverId).toBe("DR-VERIFIED");
    expect(payload.shipmentIds).toEqual(["SH-101"]);
    expect(container.textContent).toContain("Assignment Confirmed");
    expect(container.textContent).toContain("RT-CREATED-1");
  });

  it("shows only compatible routes upfront in Use Existing Route, allows reordering, and preserves selections on API failure", async () => {
    mocks.getShipments.mockResolvedValue([
      {
        id: "SH-DEMO-52",
        customerName: "Kavitha Natarajan",
        deliveryAddress: "63 Fairlands Market Street, Salem",
        deliveryCity: "Salem",
        deliveryLat: 11.6643,
        deliveryLng: 78.146,
        weightKg: 120,
        volumeM3: 1.2,
        priority: "STANDARD",
        status: "PENDING"
      },
      {
        id: "SH-DEMO-54",
        customerName: "Janani Venkatesh",
        deliveryAddress: "24 Thillai Nagar 4th Cross, Tiruchirappalli",
        deliveryCity: "Tiruchirappalli",
        deliveryLat: 10.7905,
        deliveryLng: 78.7047,
        weightKg: 150,
        volumeM3: 1.5,
        priority: "HIGH",
        status: "PENDING"
      }
    ]);
    mocks.getRoutes.mockResolvedValue([
      {
        id: "RT-DEMO-05",
        name: "Mumbai – Bhiwandi Metro Shuttle",
        status: "PLANNED",
        scheduledDate: "2026-12-10",
        originName: "Bhiwandi Fulfilment Hub",
        originLat: 19.2813,
        originLng: 73.0483,
        stops: [{ sequence: 1, address: "Andheri East, Mumbai", lat: 19.1136, lng: 72.8697 }],
        shipmentIds: []
      },
      {
        id: "RT-DEMO-06",
        name: "Madurai – Trichy Southern Spur",
        status: "PLANNED",
        scheduledDate: "2026-12-10",
        originName: "Coimbatore Logistics Park",
        originLat: 11.0698,
        originLng: 77.0928,
        stops: [
          { sequence: 1, shipmentId: "SH-EXT-1", address: "Trichy Hub", city: "Tiruchirappalli", lat: 10.7905, lng: 78.7047 },
          { sequence: 2, shipmentId: "SH-EXT-2", address: "Madurai Depot", city: "Madurai", lat: 9.8551, lng: 78.0211 }
        ],
        shipmentIds: ["SH-EXT-1", "SH-EXT-2"]
      }
    ]);
    mocks.assignRoute.mockRejectedValueOnce({
      response: { data: { message: "Temporary database conflict" } }
    });
    mocks.assignRoute.mockResolvedValueOnce({
      id: "RT-DEMO-06",
      name: "Madurai – Trichy Southern Spur",
      status: "ACTIVE"
    });

    const { container } = mount(
      <MemoryRouter>
        <ShipmentAssignmentWizardPage />
      </MemoryRouter>
    );

    await act(async () => {
      await flush();
    });

    // Test Priority filter + Select All Eligible
    const prioritySelect = container.querySelector('select[aria-label="Filter by priority"]');
    act(() => {
      const setter = Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, "value").set;
      setter.call(prioritySelect, "HIGH");
      prioritySelect.dispatchEvent(new Event("change", { bubbles: true }));
    });
    expect(container.textContent).not.toContain("Kavitha Natarajan");
    act(() => {
      const setter = Object.getOwnPropertyDescriptor(HTMLSelectElement.prototype, "value").set;
      setter.call(prioritySelect, "");
      prioritySelect.dispatchEvent(new Event("change", { bubbles: true }));
    });

    const selectAllBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Select All Eligible")
    );
    act(() => {
      selectAllBtn.click();
    });

    const continueBtn = () =>
      Array.from(container.querySelectorAll("button")).find((b) =>
        b.textContent?.trim() === "Continue"
      );

    act(() => {
      continueBtn().click();
    });

    // Switch to Use Existing Route: only Madurai Spur is upfront; Mumbai is tucked under collapsible Unavailable Routes
    const existingTab = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Use Existing Route")
    );
    act(() => {
      existingTab.click();
    });

    expect(container.textContent).toContain("Madurai – Trichy Southern Spur");
    expect(container.textContent).not.toContain("Mumbai – Bhiwandi Metro Shuttle");

    const maduraiBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Madurai – Trichy Southern Spur")
    );
    act(() => {
      maduraiBtn.click();
    });

    // Combined stop order displays and reorders cleanly
    expect(container.textContent).toContain("SH-EXT-1");
    expect(container.textContent).toContain("SH-DEMO-52 • Kavitha Natarajan");

    const moveUp3Btn = container.querySelector('button[aria-label="Move stop 3 up"]');
    act(() => {
      moveUp3Btn.click();
    });

    // Advance to Step 3 -> Step 4 -> Step 5
    act(() => {
      continueBtn().click();
    });
    const vehicleBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("TN-01-LG-9000")
    );
    act(() => {
      vehicleBtn.click();
    });
    act(() => {
      continueBtn().click();
    });
    const driverBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Arjun Verified")
    );
    act(() => {
      driverBtn.click();
    });
    act(() => {
      continueBtn().click();
    });

    // Trigger API failure and ensure no false success + selections are preserved
    const openConfirmBtn = () =>
      Array.from(container.querySelectorAll("button")).find((b) =>
        b.textContent?.includes("CONFIRM ASSIGNMENT")
      );
    act(() => {
      openConfirmBtn().click();
    });
    const dialogConfirmBtn = () =>
      Array.from(container.querySelectorAll("button")).find((b) =>
        b.textContent?.trim() === "Confirm Assignment"
      );
    await act(async () => {
      dialogConfirmBtn().click();
      await flush();
    });

    expect(container.textContent).toContain("Temporary database conflict");
    expect(container.textContent).not.toContain("Assignment Confirmed");

    // Retry cleanly and succeed
    act(() => {
      openConfirmBtn().click();
    });
    await act(async () => {
      dialogConfirmBtn().click();
      await flush();
    });

    expect(mocks.assignRoute).toHaveBeenCalledTimes(2);
    expect(mocks.assignRoute.mock.calls[1][0]).toBe("RT-DEMO-06");
    expect(container.textContent).toContain("Assignment Confirmed");
  });

  it("supports More Options optimization proposal with confirmation and Edit jumps from Step 5", async () => {
    mocks.getShipments.mockResolvedValue([
      {
        id: "SH-A",
        customerName: "Kaveri Foods",
        deliveryAddress: "14 Greenways Road, Vellore 632004",
        deliveryCity: "Vellore",
        deliveryLat: 12.9165,
        deliveryLng: 79.1325,
        weightKg: 200,
        volumeM3: 1.5,
        priority: "HIGH",
        status: "PENDING"
      },
      {
        id: "SH-B",
        customerName: "Southern Spares",
        deliveryAddress: "48 Bypass Road, Madurai 625010",
        deliveryCity: "Madurai",
        deliveryLat: 9.9252,
        deliveryLng: 78.1198,
        weightKg: 250,
        volumeM3: 2.0,
        priority: "STANDARD",
        status: "PENDING"
      }
    ]);
    mocks.optimizeRoute.mockResolvedValue({
      optimizedStops: [
        { shipmentId: "SH-A", city: "Vellore", sequence: 1 },
        { shipmentId: "SH-B", city: "Madurai", sequence: 2 }
      ],
      originalDistanceKm: 520.0,
      optimizedDistanceKm: 450.0,
      distanceSavedKm: 70.0
    });

    const { container } = mount(
      <MemoryRouter>
        <ShipmentAssignmentWizardPage />
      </MemoryRouter>
    );

    await act(async () => {
      await flush();
    });

    act(() => {
      container.querySelector('input[aria-label="Select shipment SH-A"]').click();
      container.querySelector('input[aria-label="Select shipment SH-B"]').click();
    });

    const continueBtn = () =>
      Array.from(container.querySelectorAll("button")).find((b) =>
        b.textContent?.trim() === "Continue"
      );
    act(() => {
      continueBtn().click();
    });

    // Open collapsible More Options to access Optimize Stop Order
    expect(container.textContent).not.toContain("Optimize Stop Order");
    const moreOptsBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("More Options")
    );
    act(() => {
      moreOptsBtn.click();
    });

    const optBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Optimize Stop Order")
    );
    await act(async () => {
      optBtn.click();
      await flush();
    });
    expect(container.textContent).toContain("Suggested Stop Order Ready");

    const applyOptBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Apply Suggested Order")
    );
    act(() => {
      applyOptBtn.click();
    });

    // Proceed to Step 5 and verify Edit jumps back cleanly preserving choices
    act(() => {
      continueBtn().click();
    });
    act(() => {
      Array.from(container.querySelectorAll("button")).find((b) =>
        b.textContent?.includes("TN-01-LG-9000")
      ).click();
    });
    act(() => {
      continueBtn().click();
    });
    act(() => {
      Array.from(container.querySelectorAll("button")).find((b) =>
        b.textContent?.includes("Arjun Verified")
      ).click();
    });
    act(() => {
      continueBtn().click();
    });

    expect(container.textContent).toContain("Review Your Assignment");
    const editButtons = Array.from(container.querySelectorAll("button")).filter((b) =>
      b.textContent?.trim() === "Edit"
    );
    expect(editButtons.length).toBe(4);
    act(() => {
      editButtons[1].click(); // Edit Route -> Step 2
    });
    expect(container.textContent).toContain("Choose a Delivery Route");
  });
});
