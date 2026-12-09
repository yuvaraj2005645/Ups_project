// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { SettingsPage } from "./SettingsPage";

const settingsMocks = vi.hoisted(() => ({
  get: vi.fn(),
  update: vi.fn(),
  getGmailOAuthStatus: vi.fn(),
  authorizeGmailOAuth: vi.fn(),
  sendGmailTestEmail: vi.fn(),
  revokeGmailOAuth: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/settingsService", () => ({
  settingsService: {
    get: settingsMocks.get,
    update: settingsMocks.update,
    getGmailOAuthStatus: settingsMocks.getGmailOAuthStatus,
    authorizeGmailOAuth: settingsMocks.authorizeGmailOAuth,
    sendGmailTestEmail: settingsMocks.sendGmailTestEmail,
    revokeGmailOAuth: settingsMocks.revokeGmailOAuth,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: settingsMocks.success, error: settingsMocks.error }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

describe("SettingsPage", () => {
  beforeEach(() => {
    settingsMocks.get.mockReset();
    settingsMocks.update.mockReset();
    settingsMocks.getGmailOAuthStatus.mockReset();
    settingsMocks.authorizeGmailOAuth.mockReset();
    settingsMocks.sendGmailTestEmail.mockReset();
    settingsMocks.revokeGmailOAuth.mockReset();
    settingsMocks.success.mockReset();
    settingsMocks.error.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("loads persisted settings from backend and submits updates", async () => {
    settingsMocks.get.mockResolvedValue({
      companyName: "FleetOps India",
      supportEmail: "dispatch@fleetops.com",
      timezone: "UTC",
      currency: "USD ($)",
      unitSystem: "METRIC",
      emailNotifications: true,
      capacityThresholdAlert: 85,
      licenseExpiryWarningDays: 45,
      defaultMapLat: 13.0827,
      defaultMapLng: 80.2707,
      defaultMapZoom: 11,
    });
    settingsMocks.update.mockResolvedValue({
      companyName: "FleetOps India",
      supportEmail: "dispatch@fleetops.com",
      timezone: "UTC",
      currency: "USD ($)",
      unitSystem: "METRIC",
      emailNotifications: true,
      capacityThresholdAlert: 92,
      licenseExpiryWarningDays: 45,
      defaultMapLat: 13.0827,
      defaultMapLng: 80.2707,
      defaultMapZoom: 11,
    });

    const container = document.createElement("div");
    document.body.append(container);
    const root = createRoot(container);
    mountedRoots.add(root);

    await act(async () => {
      root.render(<SettingsPage />);
    });

    expect(settingsMocks.get).toHaveBeenCalledTimes(1);
    expect(container.textContent).toContain("System Configuration");

    const form = container.querySelector("form");
    await act(async () => {
      form.dispatchEvent(new Event("submit", { bubbles: true, cancelable: true }));
    });

    expect(settingsMocks.update).toHaveBeenCalledTimes(1);
    expect(settingsMocks.success).toHaveBeenCalledWith(
      "Settings Saved",
      "System configurations persisted to database."
    );
  });

  it("displays Gmail OAuth status, triggers authorization flow, and sends test email", async () => {
    settingsMocks.get.mockResolvedValue({ companyName: "FleetOps India" });
    settingsMocks.getGmailOAuthStatus.mockResolvedValue({
      enabled: true,
      configured: false,
      hasClientId: true,
      hasClientSecret: true,
      hasRefreshToken: false,
      refreshTokenSource: "NONE",
      senderEmail: "sender@gmail.com",
      redirectUri: "https://fleetops-backend-q27d.onrender.com/api/admin/email/oauth/callback",
      scope: "https://www.googleapis.com/auth/gmail.send",
    });
    settingsMocks.authorizeGmailOAuth.mockResolvedValue({
      authorizationUrl: "https://accounts.google.com/o/oauth2/v2/auth?scope=gmail.send&state=xyz",
    });

    const openSpy = vi.spyOn(window, "open").mockReturnValue({ closed: false });

    const container = document.createElement("div");
    document.body.append(container);
    const root = createRoot(container);
    mountedRoots.add(root);

    await act(async () => {
      root.render(<SettingsPage />);
    });

    expect(container.textContent).toContain("Gmail API OAuth2 Email Delivery");
    expect(container.textContent).toContain("Authorization Required");
    expect(container.textContent).toContain("sender@gmail.com");

    const authBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Authorize Gmail")
    );
    expect(authBtn).toBeTruthy();

    await act(async () => {
      authBtn.click();
    });

    expect(settingsMocks.authorizeGmailOAuth).toHaveBeenCalledTimes(1);
    expect(openSpy).toHaveBeenCalledWith(
      "https://accounts.google.com/o/oauth2/v2/auth?scope=gmail.send&state=xyz",
      "fleetops-gmail-oauth",
      expect.any(String)
    );
    openSpy.mockRestore();

    // Now render connected state and test "Test Email"
    settingsMocks.getGmailOAuthStatus.mockResolvedValue({
      enabled: true,
      configured: true,
      hasClientId: true,
      hasClientSecret: true,
      hasRefreshToken: true,
      refreshTokenSource: "DATABASE",
      senderEmail: "sender@gmail.com",
      scope: "https://www.googleapis.com/auth/gmail.send",
    });
    settingsMocks.sendGmailTestEmail.mockResolvedValue({
      success: true,
      message: "Gmail API test email dispatched successfully.",
      data: { sent: true, messageId: "msg-123", recipient: "admin@fleetops.com" },
    });

    const refreshBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Refresh")
    );
    await act(async () => {
      refreshBtn.click();
    });

    expect(container.textContent).toContain("Connected");
    expect(container.textContent).toContain("DATABASE (Encrypted in Neon)");

    const input = container.querySelector("#gmail-test-recipient");
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
      setter.call(input, "admin@fleetops.com");
      input.dispatchEvent(new Event("input", { bubbles: true }));
    });

    const testBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Test Email")
    );
    await act(async () => {
      testBtn.click();
    });

    expect(settingsMocks.sendGmailTestEmail).toHaveBeenCalledWith("admin@fleetops.com");
    expect(container.textContent).toContain("msg-123");
    expect(settingsMocks.success).toHaveBeenCalledWith(
      "Test Email Sent",
      expect.stringContaining("admin@fleetops.com")
    );
  });

  it("displays specific diagnostic badges for token decryption failure and expired/revoked refresh token", async () => {
    settingsMocks.get.mockResolvedValue({ companyName: "FleetOps India" });
    settingsMocks.getGmailOAuthStatus.mockResolvedValue({
      enabled: true,
      configured: false,
      hasClientId: true,
      hasClientSecret: true,
      hasRefreshToken: true,
      refreshTokenSource: "DATABASE",
      authorizationStatus: "REAUTHORIZATION_REQUIRED",
      senderEmail: "sender@gmail.com",
      lastError: "Google OAuth2 refresh token is expired or revoked (invalid_grant).",
    });

    const container = document.createElement("div");
    document.body.append(container);
    const root = createRoot(container);
    mountedRoots.add(root);

    await act(async () => {
      root.render(<SettingsPage />);
    });

    expect(container.textContent).toContain("Re-authorization Required");

    settingsMocks.getGmailOAuthStatus.mockResolvedValue({
      enabled: true,
      configured: false,
      hasClientId: true,
      hasClientSecret: true,
      hasRefreshToken: false,
      refreshTokenSource: "NONE",
      authorizationStatus: "TOKEN_DECRYPTION_FAILED",
      senderEmail: "sender@gmail.com",
      lastError: "Stored refresh token decryption failed.",
    });

    const refreshBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Refresh")
    );
    await act(async () => {
      refreshBtn.click();
    });

    expect(container.textContent).toContain("Token Decryption Failed");
  });
});
