// @vitest-environment jsdom
import React, { act, useEffect } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter, Routes, Route } from "react-router-dom";
import { AuthProvider, useAuth } from "./AuthContext";
import { PrivateRoute } from "../components/PrivateRoute";

const authMocks = vi.hoisted(() => ({
  login: vi.fn(),
  getCurrentUser: vi.fn(),
}));

vi.mock("../services/authService", () => ({
  authService: {
    login: authMocks.login,
    getCurrentUser: authMocks.getCurrentUser,
  },
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

const Probe = () => {
  const { user, isAuthenticated, login, logout } = useAuth();
  return (
    <div>
      <span data-testid="auth-state">{isAuthenticated ? user?.role : "ANON"}</span>
      <button onClick={() => login("disp@fleetops.com", "pass", false)}>LoginSession</button>
      <button onClick={logout}>Logout</button>
    </div>
  );
};

const renderTree = (initialPath = "/") => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <MemoryRouter initialEntries={[initialPath]} future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <AuthProvider>
          <Routes>
            <Route path="/login" element={<div>Login View</div>} />
            <Route
              path="/admin-only"
              element={
                <PrivateRoute allowedRoles={["ADMIN"]}>
                  <div>Secret Admin View</div>
                </PrivateRoute>
              }
            />
            <Route path="/" element={<Probe />} />
          </Routes>
        </AuthProvider>
      </MemoryRouter>
    );
  });
  return container;
};

describe("AuthContext and PrivateRoute", () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    authMocks.login.mockReset();
    authMocks.getCurrentUser.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("clears stale storage when /me returns 401", async () => {
    localStorage.setItem("fleetops_token", "expired-jwt");
    localStorage.setItem("fleetops_user", JSON.stringify({ id: "U1", role: "ADMIN" }));
    authMocks.getCurrentUser.mockRejectedValue({ response: { status: 401 } });

    const container = renderTree("/");
    await act(async () => {
      await Promise.resolve();
    });

    expect(localStorage.getItem("fleetops_token")).toBeNull();
    expect(container.textContent).toContain("ANON");
  });

  it("stores session token in sessionStorage when rememberMe=false", async () => {
    authMocks.login.mockResolvedValue({
      token: "session-jwt",
      user: { id: "U2", role: "DISPATCHER", email: "disp@fleetops.com" },
    });

    const container = renderTree("/");
    await act(async () => {
      await Promise.resolve();
    });

    const loginBtn = Array.from(container.querySelectorAll("button")).find((b) => b.textContent === "LoginSession");
    await act(async () => {
      loginBtn.click();
    });

    expect(sessionStorage.getItem("fleetops_token")).toBe("session-jwt");
    expect(localStorage.getItem("fleetops_token")).toBeNull();
    expect(container.textContent).toContain("DISPATCHER");
  });

  it("redirects unauthenticated access on PrivateRoute to /login", async () => {
    const container = renderTree("/admin-only");
    await act(async () => {
      await Promise.resolve();
    });

    expect(container.textContent).toContain("Login View");
  });

  it("keeps updateUser reference stable when updating user state", async () => {
    let updateEffectRuns = 0;
    const StableProbe = () => {
      const { user, updateUser } = useAuth();
      useEffect(() => {
        updateEffectRuns += 1;
        updateUser({ id: "U1", role: "ADMIN", name: "Stable Admin" });
      }, [updateUser]);
      return <div>{user?.name}</div>;
    };

    const container = document.createElement("div");
    document.body.append(container);
    const root = createRoot(container);
    mountedRoots.add(root);

    await act(async () => {
      root.render(
        <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
          <AuthProvider>
            <StableProbe />
          </AuthProvider>
        </MemoryRouter>
      );
    });

    expect(updateEffectRuns).toBe(1);
    expect(container.textContent).toContain("Stable Admin");
  });
});
