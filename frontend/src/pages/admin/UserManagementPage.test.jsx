// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { UserManagementPage } from "./UserManagementPage";
import { AuthContext } from "../../contexts/AuthContext";

const userMocks = vi.hoisted(() => ({
  getAll: vi.fn(),
  getDetails: vi.fn(),
  approve: vi.fn(),
  reject: vi.fn(),
  getInvitations: vi.fn(),
  inviteAdmin: vi.fn(),
  resendInvitation: vi.fn(),
  revokeInvitation: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/userService", () => ({
  userService: {
    getAll: userMocks.getAll,
    getDetails: userMocks.getDetails,
    approve: userMocks.approve,
    reject: userMocks.reject,
    getInvitations: userMocks.getInvitations,
    inviteAdmin: userMocks.inviteAdmin,
    resendInvitation: userMocks.resendInvitation,
    revokeInvitation: userMocks.revokeInvitation,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: userMocks.success, error: userMocks.error }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

const renderPage = (currentUser = null) => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <AuthContext.Provider value={currentUser ? { user: currentUser, hasRole: () => true } : undefined}>
        <MemoryRouter>
          <UserManagementPage />
        </MemoryRouter>
      </AuthContext.Provider>
    );
  });
  return container;
};

describe("UserManagementPage", () => {
  beforeEach(() => {
    Object.values(userMocks).forEach((fn) => fn.mockReset());
    userMocks.getInvitations.mockResolvedValue([]);
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("renders Pending User Approvals table and hides admin invitations for standard ADMIN", async () => {
    userMocks.getAll.mockResolvedValue([
      {
        id: "USR-P1",
        name: "Yuvaraj N",
        email: "yuvaraj@example.com",
        role: "DRIVER",
        active: false,
        approvalStatus: "PENDING",
        createdAt: "2026-12-02T10:00:00",
      },
      {
        id: "USR-A1",
        name: "FleetOps Admin",
        email: "admin@fleetops.com",
        role: "ADMIN",
        active: true,
        approvalStatus: "APPROVED",
        createdAt: "2026-12-01T10:00:00",
      },
    ]);

    const container = renderPage({ id: "USR-A1", name: "FleetOps Admin", role: "ADMIN" });
    await act(async () => {
      await Promise.resolve();
    });

    const pendingSection = container.querySelector('[data-testid="pending-approvals-section"]');
    expect(pendingSection).not.toBeNull();
    expect(pendingSection.textContent).toContain("Yuvaraj N");
    expect(pendingSection.textContent).toContain("yuvaraj@example.com");
    expect(container.querySelector('[data-testid="invite-admin-button"]')).toBeNull();
    expect(container.querySelector('[data-testid="admin-invitations-section"]')).toBeNull();
  });

  it("displays Invite Administrator action and Administrator Invitations section for SUPER_ADMIN", async () => {
    userMocks.getAll.mockResolvedValue([
      {
        id: "USR-SA1",
        name: "Primary Super Admin",
        email: "admin@fleetops.com",
        role: "SUPER_ADMIN",
        active: true,
        approvalStatus: "APPROVED",
        createdAt: "2026-12-01T10:00:00",
      },
    ]);
    userMocks.getInvitations.mockResolvedValue([
      {
        id: "INV-1001",
        fullName: "Friend Admin",
        email: "friend@fleetops.com",
        role: "ADMIN",
        status: "PENDING",
        invitedByName: "Primary Super Admin",
        invitedByEmail: "admin@fleetops.com",
        emailStatus: "SENT",
        createdAt: "2026-12-05T10:00:00",
        lastSentAt: "2026-12-05T10:00:00",
        expiresAt: "2026-12-07T10:00:00",
      },
    ]);
    userMocks.inviteAdmin.mockResolvedValue({
      data: { id: "INV-1002", email: "newadmin@fleetops.com", emailStatus: "SENT" },
    });

    const container = renderPage({ id: "USR-SA1", name: "Primary Super Admin", role: "SUPER_ADMIN" });
    await act(async () => {
      await Promise.resolve();
    });

    const inviteBtn = container.querySelector('[data-testid="invite-admin-button"]');
    expect(inviteBtn).not.toBeNull();
    const invSection = container.querySelector('[data-testid="admin-invitations-section"]');
    expect(invSection).not.toBeNull();
    expect(invSection.textContent).toContain("Friend Admin");
    expect(invSection.textContent).toContain("friend@fleetops.com");

    act(() => {
      inviteBtn.click();
    });

    const nameInput = document.body.querySelector('input[placeholder="e.g. Priya Sharma"]');
    const emailInput = document.body.querySelector('input[placeholder="e.g. priya.sharma@company.com"]');
    expect(nameInput).not.toBeNull();
    expect(emailInput).not.toBeNull();

    const setValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    act(() => {
      setValue.call(nameInput, "New Admin");
      nameInput.dispatchEvent(new Event("input", { bubbles: true }));
      setValue.call(emailInput, "newadmin@fleetops.com");
      emailInput.dispatchEvent(new Event("input", { bubbles: true }));
    });

    const submitBtn = Array.from(document.body.querySelectorAll("button")).find((b) =>
      b.textContent.includes("Send Invitation")
    );
    await act(async () => {
      submitBtn.click();
      await Promise.resolve();
    });

    expect(userMocks.inviteAdmin).toHaveBeenCalledWith(
      expect.objectContaining({
        fullName: "New Admin",
        email: "newadmin@fleetops.com",
        role: "ADMIN",
      })
    );
  });
});
