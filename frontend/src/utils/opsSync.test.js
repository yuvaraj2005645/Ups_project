// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { emitOpsSync, subscribeOpsSync } from "./opsSync";

describe("opsSync", () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("dispatches local ops update events to subscribers", () => {
    const received = [];
    const unsubscribe = subscribeOpsSync((evt) => received.push(evt));

    emitOpsSync("SHIPMENT_CREATED", "SH-900");
    unsubscribe();

    expect(received.some((e) => e.type === "SHIPMENT_CREATED" && e.entityId === "SH-900")).toBe(true);
  });

  it("stops retrying SSE stream when server rejects with 401 or 403", async () => {
    localStorage.setItem("fleetops_token", "valid-or-expired-jwt");
    const fetchMock = vi.fn().mockResolvedValue({
      ok: false,
      status: 401,
      body: null
    });
    vi.stubGlobal("fetch", fetchMock);

    const states = [];
    const unsubscribe = subscribeOpsSync(() => {}, (state) => states.push(state));

    await Promise.resolve();
    await Promise.resolve();
    unsubscribe();

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(states).toContain("standby");
    expect(states).not.toContain("reconnecting");
  });
});
