// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { LoginPage } from "./LoginPage";

const authMocks = vi.hoisted(() => ({
  login: vi.fn(),
  register: vi.fn(),
  success: vi.fn(),
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({ login: authMocks.login }),
}));

vi.mock("../../services/authService", () => ({
  authService: { register: authMocks.register },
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
    authMocks.register.mockReset();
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

  it("displays backend confirmation email message after registration", async () => {
    vi.useFakeTimers();
    authMocks.register.mockResolvedValue({
      success: true,
      message:
        "Your account has been created successfully. A confirmation email has been sent to your registered email address.",
      data: {
        id: "USR-123",
        email: "new.driver@fleetops.com",
        role: "DRIVER",
        confirmationEmailSent: true,
        confirmationEmailStatus: "SENT",
      },
    });

    const container = renderLoginPage();
    const roleCards = container.querySelectorAll(".login-role-card");
    act(() => {
      roleCards[2].click();
      vi.advanceTimersByTime(300);
    });

    const registerBtn = Array.from(container.querySelectorAll("button")).find((btn) =>
      btn.textContent?.includes("Register as Driver")
    );
    expect(registerBtn).not.toBeUndefined();
    act(() => {
      registerBtn.click();
    });

    const nameInput = container.querySelector("#register-name");
    const emailInput = container.querySelector("#register-email");
    const pwdInput = container.querySelector("#register-password");
    const confirmInput = container.querySelector("#register-confirm-password");

    const setVal = (el, val) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
      setter.call(el, val);
      el.dispatchEvent(new Event("input", { bubbles: true }));
    };

    act(() => {
      setVal(nameInput, "New Driver");
      setVal(emailInput, "new.driver@fleetops.com");
      setVal(pwdInput, "DriverPass@123");
      setVal(confirmInput, "DriverPass@123");
    });

    const form = container.querySelector("form");
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(authMocks.register).toHaveBeenCalledTimes(1);
    expect(container.textContent).toContain(
      "Your account has been created successfully. A confirmation email has been sent to your registered email address."
    );
  });

});
