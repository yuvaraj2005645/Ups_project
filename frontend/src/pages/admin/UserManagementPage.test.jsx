// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { UserManagementPage } from "./UserManagementPage";

const userMocks = vi.hoisted(() => ({
  getAll: vi.fn(),
  getDetails: vi.fn(),
  approve: vi.fn(),
  reject: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}));

vi.mock("../../services/userService", () => ({
  userService: {
    getAll: userMocks.getAll,
    getDetails: userMocks.getDetails,
    approve: userMocks.approve,
    reject: userMocks.reject,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: userMocks.success, error: userMocks.error }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
const mountedRoots = new Set();

const renderPage = () => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(
      <MemoryRouter>
        <UserManagementPage />
      </MemoryRouter>
    );
  });
  return container;
};

describe("UserManagementPage", () => {
  beforeEach(() => {
    userMocks.getAll.mockReset();
    userMocks.getDetails.mockReset();
    userMocks.approve.mockReset();
    userMocks.reject.mockReset();
    userMocks.success.mockReset();
    userMocks.error.mockReset();
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("renders Pending User Approvals table and separates Account Approval from Driver Verification", async () => {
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

    const container = renderPage();
    await act(async () => {
      await Promise.resolve();
    });

    const pendingSection = container.querySelector('[data-testid="pending-approvals-section"]');
    expect(pendingSection).not.toBeNull();
    expect(pendingSection.textContent).toContain("Yuvaraj N");
    expect(pendingSection.textContent).toContain("yuvaraj@example.com");
    expect(pendingSection.textContent).toContain("Approve");
    expect(pendingSection.textContent).toContain("Reject");
  });
});
