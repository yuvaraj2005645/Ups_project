// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { MemoryRouter } from "react-router-dom";
import { CompleteDriverProfilePage } from "./CompleteDriverProfilePage";

const mocks = vi.hoisted(() => ({
  getMe: vi.fn(),
  submitCredentials: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
  navigate: vi.fn(),
}));

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual("react-router-dom");
  return {
    ...actual,
    useNavigate: () => mocks.navigate,
  };
});

vi.mock("../../services/driverService", () => ({
  driverService: {
    getMe: mocks.getMe,
    submitCredentials: mocks.submitCredentials,
  },
}));

vi.mock("../../components/Toast", () => ({
  useToast: () => ({ success: mocks.success, error: mocks.error }),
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
        <CompleteDriverProfilePage />
      </MemoryRouter>
    );
  });
  return container;
};

describe("CompleteDriverProfilePage", () => {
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

  it("validates missing/expired license fields, preserves form inputs on failure, and submits cleanly once valid", async () => {
    mocks.getMe
      .mockResolvedValueOnce({
        id: "DR-1",
        name: "Yuvaraj N",
        phone: "+91 9876543210",
        city: "Chennai",
        address: "12 Anna Salai",
        emergencyContact: "+91 9000011111",
        licenseNumber: "",
        licenseType: "LMV / HMV",
        licenseExpiry: "",
        experienceYears: 3,
        licenseDocumentData: "data:image/png;base64,iVBORw0KGgo=",
        licenseDocumentName: "license.png",
        licenseDocumentType: "image/png",
        verificationStatus: "PROFILE_INCOMPLETE",
      })
      .mockResolvedValueOnce({
        id: "DR-1",
        name: "Yuvaraj N",
        phone: "+91 9876543210",
        city: "Chennai",
        address: "12 Anna Salai",
        emergencyContact: "+91 9000011111",
        licenseNumber: "TN-01-20261234",
        licenseType: "LMV / HMV",
        licenseExpiry: "2030-01-01",
        experienceYears: 3,
        licenseDocumentData: "data:image/png;base64,iVBORw0KGgo=",
        licenseDocumentName: "license.png",
        licenseDocumentType: "image/png",
        verificationStatus: "PENDING_VERIFICATION",
      });

    const container = renderPage();
    await act(async () => {
      await Promise.resolve();
    });

    const submitBtn = Array.from(container.querySelectorAll("button[type='submit']")).find((b) =>
      b.textContent.includes("Submit for Admin Verification")
    );
    expect(submitBtn).not.toBeNull();

    // Missing license number shows inline error and avoids backend call
    act(() => {
      submitBtn.click();
    });
    expect(container.querySelector('[data-testid="submission-error-alert"]').textContent).toContain(
      "Driving license number is required"
    );
    expect(mocks.submitCredentials).not.toHaveBeenCalled();

    // Populate expired license date first
    const setValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    const licInput = container.querySelector('input[placeholder="e.g. TN-01-2021004512"]');
    const expiryInput = container.querySelector('input[type="date"]');
    act(() => {
      setValue.call(licInput, "TN-01-20261234");
      licInput.dispatchEvent(new Event("input", { bubbles: true }));
      setValue.call(expiryInput, "2020-01-01");
      expiryInput.dispatchEvent(new Event("input", { bubbles: true }));
    });
    act(() => {
      submitBtn.click();
    });
    expect(container.querySelector('[data-testid="submission-error-alert"]').textContent).toContain(
      "future"
    );

    // Fix date to future and simulate conflict error once -> form values preserved
    mocks.submitCredentials.mockRejectedValueOnce({
      response: { status: 409, data: { message: "This driving license number is already registered to another driver." } },
    });
    act(() => {
      setValue.call(expiryInput, "2030-01-01");
      expiryInput.dispatchEvent(new Event("input", { bubbles: true }));
    });
    await act(async () => {
      submitBtn.click();
      await Promise.resolve();
    });
    expect(container.querySelector('[data-testid="submission-error-alert"]').textContent).toContain("already registered");
    expect(licInput.value).toBe("TN-01-20261234");

    // Successful submit updates status to PENDING_VERIFICATION
    mocks.submitCredentials.mockResolvedValueOnce({
      id: "DR-1",
      name: "Yuvaraj N",
      phone: "+91 9876543210",
      city: "Chennai",
      address: "12 Anna Salai",
      emergencyContact: "+91 9000011111",
      licenseNumber: "TN-01-20261234",
      licenseType: "LMV / HMV",
      licenseExpiry: "2030-01-01",
      experienceYears: 3,
      licenseDocumentData: "data:image/png;base64,iVBORw0KGgo=",
      licenseDocumentName: "license.png",
      licenseDocumentType: "image/png",
      verificationStatus: "PENDING_VERIFICATION",
    });

    await act(async () => {
      submitBtn.click();
      await Promise.resolve();
    });
    expect(container.querySelector('[data-testid="pending-verification-banner"]')).not.toBeNull();
    expect(mocks.success).toHaveBeenCalled();
  });
});
