// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { AdminDashboard } from "./AdminDashboard";
import { ToastProvider } from "../../components/Toast";

globalThis.IS_REACT_ACT_ENVIRONMENT = true;

class ResizeObserverMock {
  observe() {}
  unobserve() {}
  disconnect() {}
}
globalThis.ResizeObserver = ResizeObserverMock;

const mocks = vi.hoisted(() => ({
  getOverview: vi.fn(),
  getChartAnalytics: vi.fn(),
  getVehicles: vi.fn(),
  getDrivers: vi.fn(),
  getReportSummary: vi.fn(),
  getWorkloadSummary: vi.fn(),
  navigate: vi.fn()
}));

vi.mock("../../services/dashboardService", () => ({
  dashboardService: {
    getOverview: mocks.getOverview,
    getChartAnalytics: mocks.getChartAnalytics
  }
}));

vi.mock("../../services/vehicleService", () => ({
  vehicleService: {
    getAll: mocks.getVehicles
  }
}));

vi.mock("../../services/driverService", () => ({
  driverService: {
    getAll: mocks.getDrivers
  }
}));

vi.mock("../../services/aiService", () => ({
  aiService: {
    getReportSummary: mocks.getReportSummary,
    getWorkloadSummary: mocks.getWorkloadSummary
  }
}));

vi.mock("../../utils/opsSync", () => ({
  emitOpsSync: vi.fn(),
  subscribeOpsSync: () => () => {}
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({
    hasRole: (r) => r === "ADMIN",
    user: { id: "USR-ADM", name: "Admin", role: "ADMIN" }
  })
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual("react-router-dom");
  return {
    ...actual,
    useNavigate: () => mocks.navigate
  };
});

const mountedRoots = new Set();
const flush = () => new Promise((resolve) => setTimeout(resolve, 15));

const sampleOverview = {
  totalShipments: 4,
  activeShipments: 2,
  deliveredShipments: 2,
  delayedShipments: 0,
  allTimeTotalShipments: 60,
  allTimeActiveShipments: 18,
  allTimeDeliveredShipments: 36,
  allTimeDelayedShipments: 4,
  totalVehicles: 15,
  availableVehicles: 6,
  vehiclesUnderMaintenance: 2,
  totalDrivers: 7,
  availableDrivers: 4,
  activeRoutes: 5,
  completedRoutes: 4,
  plannedRoutes: 3,
  avgVehicleUtilization: 62.5,
  avgWeightUtilizationPct: 68.0,
  avgVolumeUtilizationPct: 57.0,
  resolvedRangeLabel: "Today",
  shipmentsToday: 4,
  shipmentsInTransit: 9,
  deliveriesCompletedToday: 2,
  delayedDeliveries: 3,
  periodShipments: 4,
  periodDeliveries: 2,
  routeOnTimeRatePct: 91.5,
  recentShipments: [
    {
      id: "SH-DEMO-01",
      customerName: "Apex Retail",
      pickupAddress: "Chennai Hub",
      deliveryAddress: "Velachery",
      weightKg: 80,
      priority: "HIGH",
      status: "DELIVERED",
      createdAt: "2026-12-01T10:00:00"
    }
  ],
  recentDeliveries: [],
  delayedAlerts: [],
  recentActivity: [
    {
      id: "AUD-1",
      eventType: "SHIPMENT_CREATED",
      entityType: "SHIPMENT",
      relatedId: "SH-DEMO-01",
      actor: "FleetOps Admin",
      description: "Booked SH-DEMO-01 to Velachery",
      targetUrl: "/shipments/SH-DEMO-01",
      timestamp: "2026-12-01T10:05:00"
    }
  ],
  pendingActions: [
    {
      id: "ACT-DELAYED-SHIPMENTS",
      title: "Delayed Shipments",
      count: 4,
      severity: "CRITICAL",
      description: "4 shipments delayed beyond target ETA.",
      targetUrl: "/shipments"
    }
  ],
  shipmentActivityData: [
    { date: "2026-12-01", day: "Dec 1", shipments: 6, delivered: 4, exceptions: 1 },
    { date: "2026-12-02", day: "Dec 2", shipments: 8, delivered: 6, exceptions: 1 }
  ],
  shipmentStatusDistribution: {
    PENDING: 3,
    IN_TRANSIT: 5,
    DELIVERED: 10
  },
  monthlyDeliveriesData: [
    { monthKey: "2026-10", month: "Oct", count: 14 },
    { monthKey: "2026-11", month: "Nov", count: 22 }
  ],
  vehicleUtilizationData: [
    {
      vehicleId: "VH-1",
      registrationNumber: "TN01AB1234",
      regNumber: "TN01AB1234",
      model: "Tata Ace",
      type: "MINI_TRUCK",
      maxWeightKg: 1000,
      currentWeightKg: 850,
      utilization: 85,
      utilizationPct: 85,
      volumeUtilizationPct: 75,
      assignedRouteName: "Chennai North",
      status: "IN_TRANSIT"
    },
    {
      vehicleId: "VH-2",
      registrationNumber: "TN02CD5678",
      regNumber: "TN02CD5678",
      model: "Ashok Dost",
      type: "PICKUP_TRUCK",
      maxWeightKg: 1500,
      currentWeightKg: 300,
      utilization: 20,
      utilizationPct: 20,
      volumeUtilizationPct: 18,
      assignedRouteName: "Unassigned",
      status: "AVAILABLE"
    }
  ],
  driverPerformanceData: [
    {
      driverId: "DR-1",
      name: "Arun",
      fullName: "Arun Kumar",
      deliveries: 15,
      successful: 14,
      failed: 1,
      successRate: 93.3,
      rating: 4.8,
      status: "ON_DELIVERY"
    },
    {
      driverId: "DR-2",
      name: "Karthik",
      fullName: "Karthik Raj",
      deliveries: 5,
      successful: 5,
      failed: 0,
      successRate: 100,
      rating: null,
      status: "AVAILABLE"
    }
  ],
  routePerformanceData: [
    {
      routeId: "RT-1",
      routeName: "Chennai Loop",
      day: "Chennai Loop",
      onTime: 95,
      distance: 42.5,
      driverName: "Arun Kumar",
      vehicleRegNumber: "TN01AB1234",
      estimatedDurationMin: 120,
      actualDurationMin: 110,
      status: "COMPLETED"
    }
  ],
  pendingApprovalsCount: 0,
  pendingDriverRegistrations: 0,
  pendingDispatcherRegistrations: 0
};

const renderDashboard = async () => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  await act(async () => {
    root.render(
      <MemoryRouter>
        <ToastProvider>
          <AdminDashboard />
        </ToastProvider>
      </MemoryRouter>
    );
    await flush();
  });
  return container;
};

describe("AdminDashboard enterprise redesign and analytics", () => {
  beforeEach(() => {
    mocks.getOverview.mockReset().mockResolvedValue(sampleOverview);
    mocks.getVehicles.mockReset().mockResolvedValue([]);
    mocks.getDrivers.mockReset().mockResolvedValue([]);
    mocks.getReportSummary.mockReset().mockResolvedValue({
      dateRange: "today",
      executiveSummary: "60 total shipments tracked across FleetOps.",
      keyHighlights: ["On-time performance rate: 91.5%."],
      operationalIssues: ["4 shipments delayed."],
      actionableRecommendations: ["Reallocate 6 free vehicles."],
      dataBasis: "Computed strictly from Neon PostgreSQL."
    });
    mocks.getWorkloadSummary.mockReset().mockResolvedValue(null);
    mocks.navigate.mockReset();

    mocks.getChartAnalytics.mockReset().mockImplementation(async (chartId, params) => {
      if (chartId === "vehicle-utilization") {
        return {
          chartId: "vehicle-utilization",
          range: "all",
          resolvedRangeLabel: "Current Fleet Load Snapshot",
          dateFilterSupported: false,
          summary: {
            totalVehicles: 2,
            avgUtilizationPct: 52.5,
            highestUtilizationPct: 85,
            lowestUtilizationPct: 20,
            underutilizedVehicles: 1,
            overloadedVehicles: 0
          },
          seriesData: sampleOverview.vehicleUtilizationData,
          records: sampleOverview.vehicleUtilizationData,
          availableStatuses: ["AVAILABLE", "IN_TRANSIT"],
          availableCategories: ["MINI_TRUCK", "PICKUP_TRUCK"]
        };
      }
      if (chartId === "monthly-deliveries") {
        const list =
          params?.range === "year"
            ? [
                { monthKey: "2026-10", month: "Oct 26", fullMonth: "October 2026", count: 14, failed: 1 },
                { monthKey: "2026-11", month: "Nov 26", fullMonth: "November 2026", count: 32, failed: 2 }
              ]
            : [
                { monthKey: "2026-10", month: "Oct 26", fullMonth: "October 2026", count: 14, failed: 1 },
                { monthKey: "2026-11", month: "Nov 26", fullMonth: "November 2026", count: 22, failed: 1 }
              ];
        return {
          chartId: "monthly-deliveries",
          range: params?.range || "half_year",
          resolvedRangeLabel: params?.range === "year" ? "This Year" : "Last 6 Months",
          dateFilterSupported: true,
          summary: {
            totalCompletedDeliveries: list.reduce((a, m) => a + m.count, 0),
            currentMonthDeliveries: list[1].count,
            previousMonthDeliveries: list[0].count,
            monthlyChangePct: 57.1,
            bestPerformingMonth: "November 2026",
            bestPerformingMonthCount: list[1].count
          },
          seriesData: list,
          records: [
            {
              id: "DL-99",
              shipmentId: "SH-101",
              driverName: "Arun Kumar",
              destinationCity: "Chennai",
              receiverName: "Priya",
              deliveryDate: "2026-11-18",
              monthKey: "2026-11",
              status: "DELIVERED"
            }
          ],
          availableStatuses: ["DELIVERED", "FAILED"]
        };
      }
      return {
        chartId,
        range: params?.range || "week",
        resolvedRangeLabel: "This Week",
        dateFilterSupported: true,
        summary: {
          totalShipments: 18,
          activeShipments: 6,
          completedShipments: 10,
          delayedShipments: 2,
          failedShipments: 0
        },
        seriesData: sampleOverview.shipmentActivityData,
        records: sampleOverview.recentShipments,
        availableStatuses: ["DELIVERED", "DELAYED"]
      };
    });
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("renders top 10 KPIs in exact order, organized sections, and removes forecast/utilization/anomaly cards", async () => {
    const container = await renderDashboard();

    const kpiGrid = container.querySelector('[data-testid="top-kpi-grid"]');
    expect(kpiGrid).not.toBeNull();
    const kpiTitles = Array.from(kpiGrid.querySelectorAll("p.text-sm")).map((el) => el.textContent.trim());
    expect(kpiTitles).toEqual([
      "Total Shipments",
      "Active Shipments",
      "Delivered Shipments",
      "Delayed Alerts",
      "Total Vehicles",
      "Available Vehicles",
      "Total Drivers",
      "Available Drivers",
      "Active Routes",
      "Average Fleet Capacity"
    ]);
    expect(kpiGrid.textContent).toContain("60");
    expect(kpiGrid.textContent).toContain("62.5%");

    // Organized sections
    expect(container.textContent).toContain("Operations Overview");
    expect(container.textContent).toContain("Shipment Analytics");
    expect(container.textContent).toContain("Fleet & Delivery Analytics");
    expect(container.textContent).toContain("Route & Driver Performance");
    expect(container.textContent).toContain("Recent Operational Activity");
    expect(container.textContent).toContain("Pending Operational Actions");
    expect(container.textContent).toContain("Booked SH-DEMO-01 to Velachery");
    expect(container.textContent).toContain("4 shipments delayed beyond target ETA.");
    expect(container.textContent).toContain("AI Executive Report Summary");

    // Deprecated AI sections permanently removed
    expect(container.textContent).not.toContain("Fleet Demand Forecasting");
    expect(container.textContent).not.toContain("Fleet Utilization Insights");
    expect(container.textContent).not.toContain("Operational Discrepancy Radar");
    expect(container.querySelector('[data-testid="chart-card-demand-forecast"]')).toBeNull();
  });

  it("isolates selected chart on click and restores dashboard without re-fetching overview", async () => {
    const container = await renderDashboard();
    expect(mocks.getOverview).toHaveBeenCalledTimes(1);

    const chartIds = [
      "shipment-activity",
      "shipment-status",
      "monthly-deliveries",
      "vehicle-utilization",
      "driver-performance",
      "route-performance"
    ];
    for (const id of chartIds) {
      expect(container.querySelector(`[data-testid="chart-card-${id}"]`)).not.toBeNull();
    }

    await act(async () => {
      container.querySelector('[data-testid="chart-card-vehicle-utilization"]').click();
      await flush();
    });

    expect(container.querySelector('[data-testid="expanded-chart-view"]')).not.toBeNull();
    expect(container.textContent).toContain("TN01AB1234");
    expect(container.textContent).toContain("52.5%");
    for (const id of chartIds) {
      expect(container.querySelector(`[data-testid="chart-card-${id}"]`)).toBeNull();
    }

    const backBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Back to Dashboard")
    );
    await act(async () => {
      backBtn.click();
      await flush();
    });

    expect(container.querySelector('[data-testid="expanded-chart-view"]')).toBeNull();
    for (const id of chartIds) {
      expect(container.querySelector(`[data-testid="chart-card-${id}"]`)).not.toBeNull();
    }
    expect(mocks.getOverview).toHaveBeenCalledTimes(1);
  });

  it("supports custom dashboard date range and displays explicit empty period states", async () => {
    mocks.getOverview.mockResolvedValue({
      ...sampleOverview,
      totalShipments: 0,
      shipmentActivityData: [],
      shipmentStatusDistribution: {},
      recentActivity: [],
      pendingActions: []
    });

    const container = await renderDashboard();
    expect(container.textContent).toContain("No shipment activity available for this period.");
    expect(container.textContent).toContain("All operational queues are clear.");

    const customTab = Array.from(container.querySelectorAll("button")).find(
      (b) => b.textContent.trim() === "Custom"
    );
    await act(async () => {
      customTab.click();
      await flush();
    });

    const fromInput = container.querySelector('input[aria-label="Custom start date"]');
    const toInput = container.querySelector('input[aria-label="Custom end date"]');
    expect(fromInput).not.toBeNull();
    expect(toInput).not.toBeNull();

    const setNativeValue = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
    await act(async () => {
      setNativeValue.call(fromInput, "2026-11-01");
      fromInput.dispatchEvent(new Event("input", { bubbles: true }));
      fromInput.dispatchEvent(new Event("change", { bubbles: true }));
      setNativeValue.call(toInput, "2026-11-30");
      toInput.dispatchEvent(new Event("input", { bubbles: true }));
      toInput.dispatchEvent(new Event("change", { bubbles: true }));
      await flush();
    });

    expect(mocks.getOverview).toHaveBeenCalledWith("custom", {
      from: "2026-11-01",
      to: "2026-11-30"
    });
  });

  it("supports date filtering and validation in Monthly Deliveries expanded analytics", async () => {
    const container = await renderDashboard();

    await act(async () => {
      container.querySelector('[data-testid="chart-card-monthly-deliveries"]').click();
      await flush();
    });

    expect(container.textContent).toContain("November 2026");
    expect(container.textContent).toContain("DL-99");

    const yearBtn = Array.from(container.querySelectorAll("button")).find(
      (b) => b.textContent.trim() === "This Year"
    );
    await act(async () => {
      yearBtn.click();
      await flush();
    });

    expect(mocks.getChartAnalytics).toHaveBeenCalledWith(
      "monthly-deliveries",
      expect.objectContaining({ range: "year" })
    );
    expect(container.textContent).toContain("46");
  });

  it("handles pie drill-down and CSV export cleanly", async () => {
    const createObjectUrlSpy = vi.fn(() => "blob:mock");
    const revokeObjectUrlSpy = vi.fn();
    globalThis.URL.createObjectURL = createObjectUrlSpy;
    globalThis.URL.revokeObjectURL = revokeObjectUrlSpy;

    const container = await renderDashboard();

    await act(async () => {
      container.querySelector('[data-testid="chart-card-shipment-status"]').click();
      await flush();
    });
    const deliveredPill = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("DELIVERED:")
    );
    if (deliveredPill) {
      await act(async () => {
        deliveredPill.click();
        await flush();
      });
      expect(container.querySelector('[data-testid="drilldown-inspector"]')).not.toBeNull();
    }

    const csvBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Export CSV")
    );
    await act(async () => {
      csvBtn.click();
      await flush();
    });
    expect(createObjectUrlSpy).toHaveBeenCalledTimes(1);
  });
});
