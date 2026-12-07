// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { AdminLayout } from "../../layouts/AdminLayout";
import { HelpModal } from "./HelpModal";
import { FirstTimeOnboarding } from "./FirstTimeOnboarding";
import { HowFleetOpsWorks } from "./HowFleetOpsWorks";
import { openFleetOpsHelp } from "./ContextualHelpButton";

globalThis.IS_REACT_ACT_ENVIRONMENT = true;

const authMocks = vi.hoisted(() => ({
  user: {
    id: "USR-1",
    name: "Dispatcher One",
    role: "DISPATCHER",
    onboardingCompleted: false
  },
  logout: vi.fn(),
  updateUser: vi.fn(),
  updateOnboardingStatus: vi.fn()
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({
    user: authMocks.user,
    logout: authMocks.logout,
    updateUser: authMocks.updateUser,
    hasRole: (r) =>
      r === authMocks.user.role ||
      (r === "ADMIN" &&
        (authMocks.user.role === "ADMIN" || authMocks.user.role === "SUPER_ADMIN"))
  })
}));

vi.mock("../../services/authService", () => ({
  authService: {
    updateOnboardingStatus: authMocks.updateOnboardingStatus
  }
}));

vi.mock("../../hooks/useNotifications", () => ({
  useNotifications: () => ({ unreadCount: 2 })
}));

const mountedRoots = new Set();
const flush = () => new Promise((resolve) => setTimeout(resolve, 15));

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

describe("Help & User Guide, First-Time Onboarding, and Dashboard Guidance", () => {
  beforeEach(() => {
    authMocks.user = {
      id: "USR-1",
      name: "Dispatcher One",
      role: "DISPATCHER",
      onboardingCompleted: false
    };
    authMocks.logout.mockReset();
    authMocks.updateUser.mockReset();
    authMocks.updateOnboardingStatus.mockReset().mockResolvedValue({
      ...authMocks.user,
      onboardingCompleted: true
    });
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("renders permanent Help & User Guide button in AdminLayout, opens FirstTimeOnboarding on false, and opens HelpModal via click or contextual event", async () => {
    const { container } = mount(
      <MemoryRouter initialEntries={["/dashboard"]}>
        <Routes>
          <Route path="/" element={<AdminLayout />}>
            <Route path="dashboard" element={<div data-testid="dash-body">Dashboard Content</div>} />
            <Route path="shipments" element={<div data-testid="ship-body">Shipments Page</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    await act(async () => {
      await flush();
    });

    // Onboarding automatically opened because onboardingCompleted === false
    expect(container.textContent).toContain("Welcome to FleetOps, Dispatcher One");

    // Finish onboarding via Skip -> persists backend status and closes
    const skipBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Skip tour")
    );
    expect(skipBtn).toBeTruthy();

    await act(async () => {
      skipBtn.click();
      await flush();
    });

    expect(authMocks.updateOnboardingStatus).toHaveBeenCalledWith(true);
    expect(authMocks.updateUser).toHaveBeenCalled();
    expect(container.textContent).not.toContain("Welcome to FleetOps, Dispatcher One");

    // Permanent Help & User Guide button opens HelpModal
    const helpBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Help & User Guide")
    );
    expect(helpBtn).toBeTruthy();

    act(() => {
      helpBtn.click();
    });

    expect(container.textContent).toContain("FleetOps User Guide");
    expect(container.textContent).toContain("Dispatcher Edition");
    // Dispatcher must NOT see Admin-only topics
    expect(container.textContent).not.toContain("Users, Roles & Permissions");
    expect(container.textContent).not.toContain("Reports & Audit Logs");

    // Contextual event opens specific topic directly
    act(() => {
      openFleetOpsHelp("dispatcher-capacity-vehicles");
    });
    expect(container.textContent).toContain("Checking Vehicle Capacity & Selecting Available Vehicles");
  });

  it("does not auto-open onboarding when user already completed onboarding", async () => {
    authMocks.user = {
      id: "USR-2",
      name: "Admin Two",
      role: "ADMIN",
      onboardingCompleted: true
    };

    const { container } = mount(
      <MemoryRouter initialEntries={["/dashboard"]}>
        <Routes>
          <Route path="/" element={<AdminLayout />}>
            <Route path="dashboard" element={<div>Admin Home</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    await act(async () => {
      await flush();
    });

    expect(container.textContent).not.toContain("First-Time Workspace Orientation");
  });

  it("HelpModal filters topics dynamically by search keyword and Admin sees Admin Edition topics", () => {
    const onClose = vi.fn();
    const { container } = mount(
      <MemoryRouter>
        <HelpModal isOpen onClose={onClose} userRole="ADMIN" />
      </MemoryRouter>
    );

    expect(container.textContent).toContain("Admin Edition");
    expect(container.textContent).toContain("Users, Permissions, Audit Logs & Settings");

    const searchInput = container.querySelector('input[aria-label="Search FleetOps help guide"]');
    expect(searchInput).toBeTruthy();

    act(() => {
      const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
      setter.call(searchInput, "overload");
      searchInput.dispatchEvent(new Event("input", { bubbles: true }));
    });

    expect(container.textContent).toContain("Guided Shipment Assignment Wizard");
    expect(container.textContent).not.toContain("Users, Permissions, Audit Logs & Settings");
  });

  it("HowFleetOpsWorks renders real overview counts without hardcoded completion percentages", () => {
    const overview = {
      allTimeActiveShipments: 7,
      allTimeTotalShipments: 21,
      allTimeDeliveredShipments: 12,
      plannedRoutes: 2,
      activeRoutes: 3,
      availableVehicles: 5,
      totalVehicles: 9,
      availableDrivers: 4,
      pendingDriverVerifications: 2
    };

    const { container } = mount(
      <MemoryRouter>
        <HowFleetOpsWorks overview={overview} isAdmin />
      </MemoryRouter>
    );

    expect(container.textContent).toContain("How FleetOps Works");
    expect(container.textContent).toContain("7 active / 21 total");
    expect(container.textContent).toContain("2 planned • 3 live");
    expect(container.textContent).toContain("5 of 9 vehicles free");
    expect(container.textContent).toContain("4 ready • 2 pending review");
    expect(container.textContent).toContain("12 delivered");
    expect(container.textContent).toContain("2 driver verifications");
  });
});
