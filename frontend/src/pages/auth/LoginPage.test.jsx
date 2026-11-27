// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { LoginPage } from "./LoginPage";

const authMocks = vi.hoisted(() => ({
  login: vi.fn(),
  success: vi.fn(),
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({ login: authMocks.login }),
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: authMocks.success }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;

const mountedRoots = new Set();

const renderLoginPage = () => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>
    );
  });
  return container;
};

describe("LoginPage", () => {
  beforeEach(() => {
    authMocks.login.mockReset().mockResolvedValue({ name: "Ravi Kumar", role: "DRIVER" });
    authMocks.success.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
    vi.useRealTimers();
  });

  it("renders role choices and login controls", () => {
    const container = renderLoginPage();

    expect(container.querySelectorAll(".login-role-card")).toHaveLength(3);
    expect(container.querySelector("#login-email")).not.toBeNull();
    expect(container.querySelector("#login-password")).not.toBeNull();
    expect(container.querySelector("#remember-me")).not.toBeNull();
    expect(container.querySelector(".login-submit")).not.toBeNull();
  });

});
