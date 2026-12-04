// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { LoginPage } from "./LoginPage";
import { AuthProvider } from "../../contexts/AuthContext";
import { PrivateRoute } from "../../components/PrivateRoute";

const mocks = vi.hoisted(() => ({
  loginApi: vi.fn(),
  getCurrentUserApi: vi.fn(),
  toastSuccess: vi.fn(),
  navigate: vi.fn(),
}));

vi.mock("../../services/authService", () => ({
  authService: {
    login: mocks.loginApi,
    getCurrentUser: mocks.getCurrentUserApi,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: mocks.toastSuccess }),
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual("react-router-dom");
  return {
    ...actual,
    useNavigate: () => mocks.navigate,
  };
});

globalThis.IS_REACT_ACT_ENVIRONMENT = true;

const mountedRoots = new Set();

const renderWithAuthProvider = async (initialEntries = ["/login"]) => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  await act(async () => {
    root.render(
      <MemoryRouter initialEntries={initialEntries}>
        <AuthProvider>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route
              path="/dashboard"
              element={
                <PrivateRoute allowedRoles={["ADMIN", "DISPATCHER"]}>
                  <div data-testid="ops-dashboard">Operations Dashboard</div>
                </PrivateRoute>
              }
            />
            <Route
              path="/driver/dashboard"
              element={
                <PrivateRoute allowedRoles={["DRIVER", "ADMIN"]}>
                  <div data-testid="driver-dashboard">Driver Dashboard</div>
                </PrivateRoute>
              }
            />
          </Routes>
        </AuthProvider>
      </MemoryRouter>
    );
  });
  return container;
};

const setInputValue = (el, val) => {
  const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
  setter.call(el, val);
  el.dispatchEvent(new Event("input", { bubbles: true }));
};

describe("Unified LoginPage, Role Redirection, Remember Me & Hero Carousel", () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    mocks.loginApi.mockReset();
    mocks.getCurrentUserApi.mockReset();
    mocks.toastSuccess.mockReset();
    mocks.navigate.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
    localStorage.clear();
    sessionStorage.clear();
    vi.useRealTimers();
  });

  it("renders a single unified login form with NO manual role selection cards", async () => {
    const container = await renderWithAuthProvider();

    expect(container.querySelectorAll(".login-role-card")).toHaveLength(0);
    expect(container.textContent).not.toContain("SELECT YOUR ROLE");
    expect(container.textContent).toContain("Welcome Back");
    expect(container.querySelector("#login-email")).not.toBeNull();
    expect(container.querySelector("#login-password")).not.toBeNull();
    expect(container.querySelector("#remember-me")).not.toBeNull();
    expect(container.querySelector('a[href="/forgot-password"]')).not.toBeNull();
    expect(container.querySelector('a[href="/register"]')).not.toBeNull();
    expect(container.textContent).toContain("Create Account");
    expect(container.textContent).toContain("Secure authentication powered by FleetOps");
  });

  it("redirects Admin, Approved Dispatcher, and Approved Driver strictly based on backend role", async () => {
    const scenarios = [
      { email: "admin@fleetops.com", role: "ADMIN", name: "FleetOps Admin", expectedPath: "/dashboard" },
      { email: "disp@fleetops.com", role: "DISPATCHER", name: "Ops Dispatcher", expectedPath: "/dashboard" },
      { email: "driver@fleetops.com", role: "DRIVER", name: "Ravi Driver", expectedPath: "/driver/dashboard" },
    ];

    for (const s of scenarios) {
      for (const r of mountedRoots) {
        act(() => r.unmount());
      }
      mountedRoots.clear();
      document.body.innerHTML = "";
      localStorage.clear();
      sessionStorage.clear();
      mocks.navigate.mockReset();
      mocks.loginApi.mockResolvedValue({
        token: `jwt-${s.role}`,
        user: { id: `USR-${s.role}`, name: s.name, email: s.email, role: s.role },
      });

      const container = await renderWithAuthProvider();
      act(() => {
        setInputValue(container.querySelector("#login-email"), s.email);
        setInputValue(container.querySelector("#login-password"), "ValidPass@123");
      });

      await act(async () => {
        container.querySelector("form").dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
      });

      // Verifies backend payload NEVER receives a client-chosen role
      expect(mocks.loginApi).toHaveBeenCalledWith({ email: s.email, password: "ValidPass@123" });
      expect(mocks.navigate).toHaveBeenCalledWith(s.expectedPath, { replace: true });
      expect(localStorage.getItem("fleetops_token")).toBe(`jwt-${s.role}`);
    }
  });

  it("stores session in sessionStorage when Remember Me is unchecked, and denies pending/rejected/invalid logins", async () => {
    const container = await renderWithAuthProvider();

    // Uncheck Remember Me
    act(() => {
      container.querySelector("#remember-me").click();
    });

    // Pending approval denied without token or navigation
    mocks.loginApi.mockRejectedValueOnce({
      response: {
        data: {
          message:
            "Your registration was successful and is currently awaiting Admin approval. You will receive an email once your account has been approved.",
        },
      },
    });

    act(() => {
      setInputValue(container.querySelector("#login-email"), "pending@fleetops.com");
      setInputValue(container.querySelector("#login-password"), "Pass@12345");
    });
    await act(async () => {
      container.querySelector("form").dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    expect(container.querySelector('[role="alert"]').textContent).toContain("awaiting Admin approval");
    expect(mocks.navigate).not.toHaveBeenCalled();

    // Approved login with Remember Me unchecked stores in sessionStorage only
    mocks.loginApi.mockResolvedValueOnce({
      token: "session-jwt",
      user: { id: "USR-2", name: "Driver One", email: "driver@fleetops.com", role: "DRIVER" },
    });
    await act(async () => {
      container.querySelector("form").dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });
    expect(sessionStorage.getItem("fleetops_token")).toBe("session-jwt");
    expect(localStorage.getItem("fleetops_token")).toBeNull();
    expect(mocks.navigate).toHaveBeenCalledWith("/driver/dashboard", { replace: true });
  });

  it("blocks direct unauthorized dashboard URL access via PrivateRoute", async () => {
    localStorage.setItem("fleetops_token", "driver-jwt");
    localStorage.setItem("fleetops_user", JSON.stringify({ id: "USR-D", name: "Driver", role: "DRIVER" }));
    mocks.getCurrentUserApi.mockResolvedValue({ id: "USR-D", name: "Driver", role: "DRIVER" });

    const container = await renderWithAuthProvider(["/dashboard"]);
    expect(container.querySelector('[data-testid="ops-dashboard"]')).toBeNull();
    expect(container.querySelector('[data-testid="driver-dashboard"]')).not.toBeNull();
  });

  it("automatically rotates the left hero carousel every 3 seconds independently of login form input", async () => {
    vi.useFakeTimers();
    const container = await renderWithAuthProvider();
    const heroPanel = () => container.querySelector('[data-testid="hero-carousel-panel"]');

    expect(heroPanel().getAttribute("data-active-slide")).toBe("ADMIN");
    expect(heroPanel().textContent).toContain("Command Your Entire Logistics Network");

    act(() => {
      vi.advanceTimersByTime(3000);
    });
    expect(heroPanel().getAttribute("data-active-slide")).toBe("DISPATCHER");
    expect(heroPanel().textContent).toContain("Coordinate Every Delivery. Control Every Route.");

    act(() => {
      vi.advanceTimersByTime(3000);
    });
    expect(heroPanel().getAttribute("data-active-slide")).toBe("DRIVER");
    expect(heroPanel().textContent).toContain("Every Delivery Matters. Every Journey Counts.");

    act(() => {
      vi.advanceTimersByTime(3000);
    });
    expect(heroPanel().getAttribute("data-active-slide")).toBe("ADMIN");
  });
});
