// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { DataTable } from "./DataTable";
import { ToastProvider, useToast } from "./Toast";
import { AdminLayout } from "../layouts/AdminLayout";
import { DriverLayout } from "../layouts/DriverLayout";

const layoutMocks = vi.hoisted(() => ({
  user: { id: "USR-1", name: "Alex Mercer", role: "ADMIN" },
  logout: vi.fn(),
  unreadCount: 3,
}));

vi.mock("../contexts/AuthContext", () => ({
  useAuth: () => ({
    user: layoutMocks.user,
    logout: layoutMocks.logout,
  }),
}));

vi.mock("../hooks/useNotifications", () => ({
  useNotifications: () => ({ unreadCount: layoutMocks.unreadCount }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();
const originalMatchMedia = window.matchMedia;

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

const mockMatchMedia = (matchesMobile) => {
  window.matchMedia = vi.fn().mockImplementation((query) => ({
    matches: matchesMobile,
    media: query,
    onchange: null,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
    dispatchEvent: vi.fn(),
  }));
};

describe("Responsive UI components & layouts", () => {
  beforeEach(() => {
    layoutMocks.user = { id: "USR-1", name: "Alex Mercer", role: "ADMIN" };
    layoutMocks.logout.mockReset();
    layoutMocks.unreadCount = 3;
    window.matchMedia = originalMatchMedia;
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
    window.matchMedia = originalMatchMedia;
  });

  it("DataTable renders desktop table when viewport is not mobile and mobile cards on <768px", () => {
    const columns = [
      { key: "code", header: "Shipment", sortable: true },
      { key: "city", header: "Destination", sortable: true },
      {
        key: "actions",
        header: "Actions",
        render: (row) => <button type="button">Inspect {row.code}</button>,
      },
    ];
    const data = [
      { id: "1", code: "SHP-101", city: "Chennai" },
      { id: "2", code: "SHP-102", city: "Bengaluru" },
    ];

    mockMatchMedia(false);
    const desktopMount = mount(<DataTable columns={columns} data={data} />);
    expect(desktopMount.container.querySelector("table")).not.toBeNull();
    expect(desktopMount.container.querySelectorAll("tbody tr")).toHaveLength(2);

    act(() => desktopMount.root.unmount());

    mockMatchMedia(true);
    const onRowClick = vi.fn();
    const mobileMount = mount(
      <DataTable columns={columns} data={data} onRowClick={onRowClick} />
    );
    expect(mobileMount.container.querySelector("table")).toBeNull();
    expect(mobileMount.container.querySelectorAll("dl")).toHaveLength(2);
    expect(mobileMount.container.textContent).toContain("SHP-101");
    expect(mobileMount.container.textContent).toContain("Destination");

    const sortButtons = [...mobileMount.container.querySelectorAll("button")].filter((b) =>
      b.textContent?.includes("Shipment")
    );
    expect(sortButtons.length).toBe(1);
    act(() => {
      sortButtons[0].dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    const firstCardHeader = mobileMount.container.querySelector("dl")?.previousElementSibling;
    expect(firstCardHeader?.textContent).toContain("SHP-101");
  });

  it("AdminLayout toggles mobile navigation drawer, locks main scroll, handles Escape, and expands tablet rail", () => {
    const { container } = mount(
      <MemoryRouter initialEntries={["/dashboard"]}>
        <Routes>
          <Route element={<AdminLayout />}>
            <Route path="/dashboard" element={<div>Dashboard Content</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    const aside = container.querySelector("aside");
    const main = container.querySelector("main");
    expect(aside?.className).toContain("md:w-20");
    expect(aside?.className).toContain("xl:w-64");
    expect(aside?.className).toContain("-translate-x-full");
    expect(main?.className).toContain("overflow-y-auto");

    const openMenuBtn = container.querySelector('button[aria-label="Open navigation menu"]');
    expect(openMenuBtn).not.toBeNull();

    act(() => {
      openMenuBtn.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    expect(aside?.className).toContain("translate-x-0");
    expect(main?.className).toContain("overflow-hidden");

    act(() => {
      window.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape" }));
    });
    expect(aside?.className).toContain("-translate-x-full");

    const expandBtns = container.querySelectorAll('button[aria-label="Expand sidebar"]');
    expect(expandBtns.length).toBeGreaterThan(0);
    act(() => {
      expandBtns[0].dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    expect(aside?.className).toContain("md:w-64");
  });

  it("DriverLayout toggles mobile drawer, handles Escape, and switches tablet rail width", () => {
    layoutMocks.user = { id: "USR-2", name: "Rohan Driver", role: "DRIVER" };
    const { container } = mount(
      <MemoryRouter initialEntries={["/driver/dashboard"]}>
        <Routes>
          <Route element={<DriverLayout />}>
            <Route path="/driver/dashboard" element={<div>Driver Home</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    const aside = container.querySelector("aside");
    expect(aside?.className).toContain("md:w-20");
    expect(aside?.className).toContain("xl:w-64");

    const openMenuBtn = container.querySelector('button[aria-label="Open navigation menu"]');
    act(() => {
      openMenuBtn.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    expect(aside?.className).toContain("translate-x-0");

    act(() => {
      window.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape" }));
    });
    expect(aside?.className).toContain("-translate-x-full");

    const expandBtns = container.querySelectorAll('button[aria-label="Expand sidebar"]');
    act(() => {
      expandBtns[0].dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    expect(aside?.className).toContain("md:w-64");
  });

  it("ToastProvider renders edge-safe mobile toast container classes and dismisses on click", () => {
    function Trigger() {
      const { success } = useToast();
      return (
        <button type="button" onClick={() => success("Saved", "Route updated cleanly.")}>
          Trigger Toast
        </button>
      );
    }

    const { container } = mount(
      <ToastProvider>
        <Trigger />
      </ToastProvider>
    );

    const toastWrapper = container.querySelector(".fixed.bottom-4");
    expect(toastWrapper?.className).toContain("left-4");
    expect(toastWrapper?.className).toContain("right-4");
    expect(toastWrapper?.className).toContain("sm:max-w-sm");

    const btn = [...container.querySelectorAll("button")].find((b) =>
      b.textContent?.includes("Trigger Toast")
    );
    act(() => {
      btn.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    expect(container.textContent).toContain("Route updated cleanly.");

    const closeBtn = container.querySelector('button[aria-label="Dismiss notification"]');
    expect(closeBtn).not.toBeNull();
    act(() => {
      closeBtn.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    });
    expect(container.textContent).not.toContain("Route updated cleanly.");
  });
});
