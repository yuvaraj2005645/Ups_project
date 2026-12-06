// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { AcceptInvitationPage } from "./AcceptInvitationPage";

const mocks = vi.hoisted(() => ({
  verifyAdminInvitation: vi.fn(),
  acceptAdminInvitation: vi.fn(),
  rejectAdminInvitation: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/authService", () => ({
  authService: {
    verifyAdminInvitation: mocks.verifyAdminInvitation,
    acceptAdminInvitation: mocks.acceptAdminInvitation,
    rejectAdminInvitation: mocks.rejectAdminInvitation,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: mocks.success, error: mocks.error }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

const renderAcceptPage = (route = "/accept-invitation?token=test-token") => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <MemoryRouter initialEntries={[route]}>
        <AcceptInvitationPage />
      </MemoryRouter>
    );
  });
  return container;
};

describe("AcceptInvitationPage", () => {
  beforeEach(() => {
    Object.values(mocks).forEach((fn) => fn.mockReset());
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("verifies valid invitation token and activates admin account on password submit", async () => {
    mocks.verifyAdminInvitation.mockResolvedValue({
      valid: true,
      status: "PENDING",
      fullName: "Friend Admin",
      email: "friend@fleetops.com",
      role: "ADMIN",
      invitedByName: "Primary Super Admin",
      invitedByEmail: "admin@fleetops.com",
      expiresAt: "2026-12-07T10:00:00",
    });
    mocks.acceptAdminInvitation.mockResolvedValue({
      message: "Administrator account activated successfully.",
      data: { id: "USR-2", email: "friend@fleetops.com", role: "ADMIN" },
    });

    const container = renderAcceptPage("/accept-invitation?token=abc-token");
    await act(async () => {
      await Promise.resolve();
    });

    expect(container.textContent).toContain("Friend Admin");
    expect(container.textContent).toContain("Primary Super Admin");

    const passInput = container.querySelector('input[placeholder="Enter a strong password"]');
    const confirmInput = container.querySelector('input[placeholder="Re-enter your password"]');
    const setValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;

    act(() => {
      setValue.call(passInput, "FriendPass#2026");
      passInput.dispatchEvent(new Event("input", { bubbles: true }));
      setValue.call(confirmInput, "FriendPass#2026");
      confirmInput.dispatchEvent(new Event("input", { bubbles: true }));
    });

    const submitBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Accept & Activate Account")
    );
    await act(async () => {
      submitBtn.click();
      await Promise.resolve();
    });

    expect(mocks.acceptAdminInvitation).toHaveBeenCalledWith({
      token: "abc-token",
      email: "friend@fleetops.com",
      password: "FriendPass#2026",
    });
    expect(container.querySelector('[data-testid="invitation-activated"]')).not.toBeNull();
  });

  it("shows clear error state for expired or already-used invitation links", async () => {
    mocks.verifyAdminInvitation.mockResolvedValue({
      valid: false,
      status: "EXPIRED",
      message: "This invitation link has expired. Ask a Super Administrator to resend it.",
    });

    const container = renderAcceptPage("/accept-invitation?token=expired-token");
    await act(async () => {
      await Promise.resolve();
    });

    const invalidCard = container.querySelector('[data-testid="invitation-invalid"]');
    expect(invalidCard).not.toBeNull();
    expect(invalidCard.textContent).toContain("expired");
  });
});
