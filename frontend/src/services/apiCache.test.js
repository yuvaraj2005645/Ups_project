import { describe, it, expect, beforeEach, vi } from "vitest";
import {
  buildCacheKey,
  cachedGet,
  clearApiCache,
  invalidateApiCache,
  invalidateBySyncEvent
} from "./apiCache";

describe("apiCache", () => {
  beforeEach(() => {
    clearApiCache();
  });

  it("builds stable parameter keys regardless of property order", () => {
    const a = buildCacheKey("shipments:all", { status: "DELAYED", page: 1, empty: "" });
    const b = buildCacheKey("shipments:all", { page: 1, status: "DELAYED", skip: undefined });
    expect(a).toBe("shipments:all?page=1&status=DELAYED");
    expect(b).toBe(a);
  });

  it("caches responses, deduplicates in-flight requests, and evicts on sync/namespace invalidation", async () => {
    let callCount = 0;
    const fetcher = vi.fn(async () => {
      callCount += 1;
      return { items: [callCount] };
    });

    const opts = { ttlMs: 10000, namespaces: ["shipments"], bypassTestGuard: true };
    // Concurrent in-flight calls share a single promise
    const [r1, r2] = await Promise.all([
      cachedGet("shipments:all", fetcher, opts),
      cachedGet("shipments:all", fetcher, opts)
    ]);
    expect(r1).toEqual({ items: [1] });
    expect(r2).toEqual({ items: [1] });
    expect(fetcher).toHaveBeenCalledTimes(1);

    // Subsequent read hits memory cache
    const r3 = await cachedGet("shipments:all", fetcher, opts);
    expect(r3).toEqual({ items: [1] });
    expect(fetcher).toHaveBeenCalledTimes(1);

    // Unrelated namespace leaves shipments intact
    invalidateApiCache(["warehouses"]);
    await cachedGet("shipments:all", fetcher, opts);
    expect(fetcher).toHaveBeenCalledTimes(1);

    // Matching sync event invalidates cache immediately
    invalidateBySyncEvent("SHIPMENT_STATUS_UPDATED");
    const r4 = await cachedGet("shipments:all", fetcher, opts);
    expect(r4).toEqual({ items: [2] });
    expect(fetcher).toHaveBeenCalledTimes(2);
  });
});
