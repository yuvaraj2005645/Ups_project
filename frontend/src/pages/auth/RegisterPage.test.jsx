// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { RegisterPage } from "./RegisterPage";

const mocks = vi.hoisted(() => ({
  register: vi.fn(),
  success: vi.fn(),
}));

vi.mock("../../services/authService", () => ({
  authService: { register: mocks.register },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: mocks.success }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;

const mountedRoots = new Set();

const renderRegisterPage = () => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <MemoryRouter>
        <RegisterPage />
      </MemoryRouter>
    );
  });
  return container;
};

describe("RegisterPage (Separate Dispatcher & Driver Approval Flow)", () => {
  beforeEach(() => {
    mocks.register.mockReset();
    mocks.success.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("allows only Dispatcher and Driver registration (never Admin) and displays pending approval state", async () => {
    mocks.register.mockResolvedValue({
      success: true,
      message:
        "Registration successful! Your account is awaiting Admin approval, and an email confirmation has been queued for delivery.",
      data: {
        id: "USR-900",
        email: "new.driver@fleetops.com",
        role: "DRIVER",
        confirmationEmailStatus: "QUEUED",
      },
    });

    const container = renderRegisterPage();
    expect(container.textContent).not.toContain("Register as Admin");
    expect(container.textContent).toContain("Dispatcher");
    expect(container.textContent).toContain("Driver");

    const setVal = (el, val) => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
      setter.call(el, val);
      el.dispatchEvent(new Event("input", { bubbles: true }));
    };

    act(() => {
      setVal(container.querySelector("#register-name"), "New Driver");
      setVal(container.querySelector("#register-email"), "new.driver@fleetops.com");
      setVal(container.querySelector("#register-phone"), "+91 9876543210");
      setVal(container.querySelector("#register-password"), "DriverPass@123");
      setVal(container.querySelector("#register-confirm-password"), "DriverPass@123");
    });

    await act(async () => {
      container.querySelector("form").dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(mocks.register).toHaveBeenCalledTimes(1);
    expect(container.querySelector('[data-testid="registration-pending-screen"]')).not.toBeNull();
    expect(container.textContent).toContain("Registration Successful!");
    expect(container.textContent).toContain("Pending Admin Approval");
    expect(container.textContent).toContain("new.driver@fleetops.com");
    expect(container.textContent).toContain("Return to Login");
  });
});
