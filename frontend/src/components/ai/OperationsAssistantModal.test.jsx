// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { OperationsAssistantModal } from "./OperationsAssistantModal";

const mocks = vi.hoisted(() => ({
  askOperationsQuery: vi.fn(),
  toastError: vi.fn(),
  user: { id: "USR-002", name: "Priya Nair", role: "DISPATCHER" },
}));

vi.mock("../../services/aiService", () => ({
  aiService: {
    askOperationsQuery: mocks.askOperationsQuery,
  },
}));

vi.mock("../../contexts/AuthContext", () => ({
  useAuth: () => ({ user: mocks.user }),
}));

vi.mock("../Toast", () => ({
  useToast: () => ({ error: mocks.toastError }),
}));

globalThis.IS_REACT_ACT_ENVIRONMENT = true;
Element.prototype.scrollIntoView = vi.fn();

const mountedRoots = new Set();

const renderModal = (isOpen = true) => {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mountedRoots.add(root);
  act(() => {
    root.render(<OperationsAssistantModal isOpen={isOpen} onClose={() => {}} />);
  });
  return container;
};

describe("OperationsAssistantModal", () => {
  beforeEach(() => {
    mocks.askOperationsQuery.mockReset();
    mocks.toastError.mockReset();
    mocks.user = { id: "USR-002", name: "Priya Nair", role: "DISPATCHER" };
  });

  afterEach(() => {
    for (const root of mountedRoots) {
      act(() => root.unmount());
    }
    mountedRoots.clear();
    document.body.innerHTML = "";
  });

  it("renders role-specific engine badge and suggested questions for Dispatcher and Driver", () => {
    const dispatcherContainer = renderModal(true);
    expect(dispatcherContainer.textContent).toContain("Dispatcher Query Engine");
    expect(dispatcherContainer.textContent).toContain("Which shipments are delayed?");

    mocks.user = { id: "USR-003", name: "Ravi Kumar", role: "DRIVER" };
    const driverContainer = renderModal(true);
    expect(driverContainer.textContent).toContain("Driver Query Engine");
    expect(driverContainer.textContent).toContain("Which routes are assigned to me?");
  });

  it("submits question, prevents duplicate requests while loading, and displays answer + records", async () => {
    let resolvePromise;
    mocks.askOperationsQuery.mockImplementation(
      () =>
        new Promise((resolve) => {
          resolvePromise = resolve;
        })
    );

    const container = renderModal(true);
    const input = container.querySelector("input[type='text']");
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;

    act(() => {
      setter.call(input, "Which shipments are delayed?");
      input.dispatchEvent(new Event("input", { bubbles: true }));
    });

    const askBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Ask")
    );

    act(() => {
      askBtn.click();
      askBtn.click();
    });

    expect(mocks.askOperationsQuery).toHaveBeenCalledTimes(1);
    expect(container.textContent).toContain("Querying authorized FleetOps operational records...");

    await act(async () => {
      resolvePromise({
        originalQuery: "Which shipments are delayed?",
        answer: "There are 1 delayed or overdue shipment(s): SH-101.",
        dataContext: "Delayed or overdue shipments",
        supportingRecordsCount: 1,
        supportingData: [{ id: "SH-101", customer: "Apex", status: "DELAYED" }],
        metadata: { provider: "FleetOps Query Engine", executionMode: "DETERMINISTIC_ENGINE" },
      });
    });

    expect(container.textContent).toContain("There are 1 delayed or overdue shipment(s): SH-101.");
    expect(container.textContent).toContain("SH-101");
    expect(container.textContent).toContain("1 matching record(s)");
  });

  it("displays meaningful error and retry button when AI provider fails (503)", async () => {
    mocks.askOperationsQuery
      .mockRejectedValueOnce({
        response: {
          status: 503,
          data: { message: "The external AI provider is temporarily unavailable. Please retry." },
        },
      })
      .mockResolvedValueOnce({
        originalQuery: "Summarize fleet risks",
        answer: "Recovered operational summary.",
        dataContext: "FleetOps operational database",
        supportingRecordsCount: 0,
        supportingData: [],
      });

    const container = renderModal(true);
    const input = container.querySelector("input[type='text']");
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;

    act(() => {
      setter.call(input, "Summarize fleet risks");
      input.dispatchEvent(new Event("input", { bubbles: true }));
    });

    const askBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Ask")
    );

    await act(async () => {
      askBtn.click();
    });

    expect(container.textContent).toContain("The external AI provider is temporarily unavailable. Please retry.");
    const retryBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Retry")
    );
    expect(retryBtn).not.toBeUndefined();

    await act(async () => {
      retryBtn.click();
    });

    expect(mocks.askOperationsQuery).toHaveBeenCalledTimes(2);
    expect(container.textContent).toContain("Recovered operational summary.");
  });
});
