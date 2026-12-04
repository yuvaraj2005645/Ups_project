// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { ProfilePage } from "./ProfilePage";

const mocks = vi.hoisted(() => ({
  getProfile: vi.fn(),
  updateProfile: vi.fn(),
  changePassword: vi.fn(),
  getSessions: vi.fn(),
  logoutOtherSessions: vi.fn(),
  getTwoFactorStatus: vi.fn(),
  setupTwoFactor: vi.fn(),
  verifyTwoFactor: vi.fn(),
  disableTwoFactor: vi.fn(),
  getNotificationPreferences: vi.fn(),
  updateNotificationPreferences: vi.fn(),
  updateUser: vi.fn(),
  logout: vi.fn(),
  navigate: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/authService", () => ({
  authService: {
    getProfile: mocks.getProfile,
    updateProfile: mocks.updateProfile,
    changePassword: mocks.changePassword,
    getSessions: mocks.getSessions,
    logoutOtherSessions: mocks.logoutOtherSessions,
    getTwoFactorStatus: mocks.getTwoFactorStatus,
    setupTwoFactor: mocks.setupTwoFactor,
    verifyTwoFactor: mocks.verifyTwoFactor,
    disableTwoFactor: mocks.disableTwoFactor,
    getNotificationPreferences: mocks.getNotificationPreferences,
    updateNotificationPreferences: mocks.updateNotificationPreferences,
  },
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({
    user: {
      id: "USR-001",
      name: "FleetOps Admin",
      email: "admin@fleetops.com",
      role: "ADMIN",
      phone: "+91 98765 43210",
      active: true,
    },
    updateUser: mocks.updateUser,
    logout: mocks.logout,
  }),
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: mocks.success, error: mocks.error }),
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

const renderProfile = async () => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  await act(async () => {
    root.render(
      <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <ProfilePage />
      </MemoryRouter>
    );
  });
  return container;
};

describe("ProfilePage", () => {
  beforeEach(() => {
    Object.values(mocks).forEach((fn) => fn.mockReset());

    mocks.getProfile.mockResolvedValue({
      id: "USR-001",
      name: "FleetOps Admin",
      email: "admin@fleetops.com",
      role: "ADMIN",
      phone: "+91 98765 43210",
      active: true,
      createdAt: "2026-01-10T08:00:00",
      updatedAt: "2026-12-01T10:30:00",
      lastLogin: "2026-12-04T08:00:00",
    });
    mocks.getSessions.mockResolvedValue({
      lastSuccessfulLogin: "2026-12-04T08:00:00",
      lastLoginDevice: "Google Chrome on Windows",
      lastLoginIp: "203.0.113.5",
      activeSessionCount: 2,
      currentSessionId: "SES-1",
      activeSessions: [
        { id: "SES-1", device: "Google Chrome on Windows", current: true },
        { id: "SES-2", device: "Safari on iOS", current: false },
      ],
      recentLoginHistory: [
        {
          id: "LH-1",
          loginAt: "2026-12-04T08:00:00",
          device: "Google Chrome on Windows",
          ipAddress: "203.0.113.5",
          status: "SUCCESS",
          location: null,
        },
      ],
    });
    mocks.getTwoFactorStatus.mockResolvedValue({
      enabled: false,
      method: null,
      emailConfigured: true,
      otpPending: false,
    });
    mocks.getNotificationPreferences.mockResolvedValue({
      emailSecurityAlerts: true,
      accountActivityNotifications: true,
      systemNotifications: true,
      operationalNotifications: true,
      emailDeliveryConfigured: true,
    });
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("loads personal details, session activity, login history, 2FA, and notification preferences", async () => {
    const container = await renderProfile();

    expect(container.textContent).toContain("My Profile");
    expect(container.textContent).toContain("Google Chrome on Windows");
    expect(container.textContent).toContain("203.0.113.5");
    expect(container.textContent).toContain("Successful");
    expect(container.textContent).toContain("Email Security Alerts");
    expect(container.querySelector("#profile-email")?.disabled).toBe(true);
  });

  it("updates personal information and saves notification preferences", async () => {
    mocks.updateProfile.mockResolvedValue({
      id: "USR-001",
      name: "Updated Admin",
      email: "admin@fleetops.com",
      role: "ADMIN",
      phone: "+91 90000 11111",
      active: true,
    });
    mocks.updateNotificationPreferences.mockResolvedValue({
      emailSecurityAlerts: false,
      accountActivityNotifications: true,
      systemNotifications: true,
      operationalNotifications: true,
      emailDeliveryConfigured: true,
    });

    const container = await renderProfile();
    const nameInput = container.querySelector("#profile-name");
    const phoneInput = container.querySelector("#profile-phone");

    await act(async () => {
      const setVal = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
      setVal.call(nameInput, "Updated Admin");
      nameInput.dispatchEvent(new Event("input", { bubbles: true }));
      setVal.call(phoneInput, "+91 90000 11111");
      phoneInput.dispatchEvent(new Event("input", { bubbles: true }));
    });

    const profileForm = nameInput.closest("form");
    await act(async () => {
      profileForm.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(mocks.updateProfile).toHaveBeenCalledWith(
      expect.objectContaining({ name: "Updated Admin", phone: "+91 90000 11111" })
    );
    expect(mocks.success).toHaveBeenCalled();

    const emailAlertSwitch = container.querySelector('button[aria-label="Email Security Alerts"]');
    await act(async () => {
      emailAlertSwitch.click();
    });
    const prefForm = emailAlertSwitch.closest("form");
    await act(async () => {
      prefForm.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(mocks.updateNotificationPreferences).toHaveBeenCalledWith(
      expect.objectContaining({ emailSecurityAlerts: false })
    );
  });

  it("supports Logout from Other Devices confirmation modal", async () => {
    mocks.logoutOtherSessions.mockResolvedValue({
      revokedCount: 1,
      activeSessionCount: 1,
      currentSessionPreserved: true,
      message: "1 other session(s) signed out successfully.",
    });

    const container = await renderProfile();
    const triggerBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Logout from Other Devices")
    );

    await act(async () => {
      triggerBtn.click();
    });
    expect(container.textContent).toContain("Sign Out Other Devices?");

    const confirmBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Sign Out Other Devices")
    );
    await act(async () => {
      confirmBtn.click();
    });

    expect(mocks.logoutOtherSessions).toHaveBeenCalledTimes(1);
    expect(mocks.success).toHaveBeenCalled();
  });

  it("retries transient section failures once without surfacing Partial Profile Load", async () => {
    const existingImpl = mocks.getSessions.getMockImplementation();
    const resolvedSessions = await mocks.getSessions();
    mocks.getSessions.mockReset();
    mocks.getSessions
      .mockRejectedValueOnce(new Error("Network Error"))
      .mockResolvedValueOnce(resolvedSessions);

    const container = await renderProfile();
    await act(async () => {
      await new Promise((r) => setTimeout(r, 320));
    });

    expect(mocks.getSessions).toHaveBeenCalledTimes(2);
    expect(mocks.error).not.toHaveBeenCalled();
    expect(container.textContent).toContain("Google Chrome on Windows");
    if (existingImpl) mocks.getSessions.mockImplementation(existingImpl);
  });

  it("identifies failing section in Partial Profile Load and recovers via Retry Now", async () => {
    const resolvedSessions = await mocks.getSessions();
    mocks.getSessions.mockReset();
    mocks.getSessions
      .mockRejectedValueOnce({ response: { status: 404, data: { message: "Endpoint not found" } } })
      .mockResolvedValueOnce(resolvedSessions);

    const container = await renderProfile();

    expect(mocks.error).toHaveBeenCalledWith(
      "Partial Profile Load",
      expect.stringContaining("Login & Sessions: Endpoint not found")
    );
    expect(container.textContent).toContain("Some profile sections could not be loaded cleanly.");

    const retryBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Retry Now")
    );
    expect(retryBtn).toBeTruthy();

    await act(async () => {
      retryBtn.click();
    });

    expect(container.textContent).not.toContain("Some profile sections could not be loaded cleanly.");
    expect(container.textContent).toContain("Google Chrome on Windows");
  });
});
