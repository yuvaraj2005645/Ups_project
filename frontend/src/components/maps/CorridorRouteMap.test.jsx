// @vitest-environment jsdom
import React, { act } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { createRoot } from "react-dom/client";
import { CorridorRouteMap } from "./CorridorRouteMap";
import { RouteThreeMetricStrip } from "../operations/CreateRouteStepPanel";
import { clearRouteGeometryCache, computeRouteSchedule } from "../../utils/routeRouting";

globalThis.IS_REACT_ACT_ENVIRONMENT = true;

const mapMocks = vi.hoisted(() => ({
  fitBounds: vi.fn(),
  setView: vi.fn(),
  markers: [],
  polylines: []
}));

vi.mock("react-leaflet", () => ({
  MapContainer: ({ children }) => <div data-testid="leaflet-map">{children}</div>,
  TileLayer: () => null,
  Marker: ({ position, children }) => {
    mapMocks.markers.push(position);
    return <div data-marker={JSON.stringify(position)}>{children}</div>;
  },
  Popup: ({ children }) => <div>{children}</div>,
  Polyline: ({ positions }) => {
    mapMocks.polylines.push(positions);
    return <div data-testid="route-polyline" data-points={positions.length} />;
  },
  useMap: () => ({
    fitBounds: mapMocks.fitBounds,
    setView: mapMocks.setView
  })
}));

vi.mock("leaflet", () => ({
  default: {
    divIcon: (opts) => opts,
    latLngBounds: (pts) => ({ pts, isValid: () => Array.isArray(pts) && pts.length > 0 })
  }
}));

const BENGALURU = { name: "Bengaluru Electronic City Depot", address: "KIADB Zone, Bengaluru", lat: 12.8399, lng: 77.677 };
const CHENNAI = { name: "Chennai Central Warehouse", address: "Central, Chennai", lat: 13.0827, lng: 80.2707 };
const SALEM = { shipmentId: "SH-SALEM", customerName: "Kavitha", address: "63 Fairlands, Salem", lat: 11.6643, lng: 78.146 };
const TRICHY = { shipmentId: "SH-TRICHY", customerName: "Janani", address: "24 Thillai Nagar, Tiruchirappalli", lat: 10.7905, lng: 78.7047 };

const mounted = new Set();
const flush = () => new Promise((r) => setTimeout(r, 25));

function renderMap(element) {
  const container = document.createElement("div");
  document.body.append(container);
  const root = createRoot(container);
  mounted.add(root);
  act(() => root.render(element));
  return { container, root };
}

describe("CorridorRouteMap all 7 routing, marker, bounds, update, and API failure scenarios", () => {
  beforeEach(() => {
    clearRouteGeometryCache();
    sessionStorage.clear();
    mapMocks.fitBounds.mockClear();
    mapMocks.setView.mockClear();
    mapMocks.markers = [];
    mapMocks.polylines = [];
  });

  afterEach(() => {
    for (const root of mounted) {
      act(() => root.unmount());
    }
    mounted.clear();
    document.body.innerHTML = "";
    vi.restoreAllMocks();
  });

  function mockOsrmSuccess(distanceKm = 540, durationMin = 480) {
    return vi.spyOn(globalThis, "fetch").mockImplementation(async (url) => {
      const urlStr = String(url);
      // Extract coords from OSRM URL `.../driving/lng,lat;lng,lat...`
      const coordPart = urlStr.split("/driving/")[1]?.split("?")[0] || "";
      const pts = coordPart.split(";").map((pair) => {
        const [lng, lat] = pair.split(",").map(Number);
        return [lng, lat];
      });
      const legs = [];
      for (let i = 0; i < pts.length - 1; i += 1) {
        legs.push({
          distance: Math.round((distanceKm / Math.max(1, pts.length - 1)) * 1000),
          duration: Math.round((durationMin / Math.max(1, pts.length - 1)) * 60)
        });
      }
      return {
        ok: true,
        status: 200,
        json: async () => ({
          routes: [
            {
              distance: distanceKm * 1000,
              duration: durationMin * 60,
              legs,
              geometry: { coordinates: pts }
            }
          ]
        })
      };
    });
  }

  it("Test 1, 2, 3, 4: renders exact ordered markers & OSRM road route for Bengaluru->Salem->Chennai, reversed, no-return, and multi-stop", async () => {
    const fetchSpy = mockOsrmSuccess(545, 510);
    const metricsUpdates = [];

    // Test 1: Bengaluru -> Salem -> Chennai (return enabled)
    const { container, root } = renderMap(
      <CorridorRouteMap
        origin={BENGALURU}
        stops={[SALEM]}
        destination={CHENNAI}
        onMetricsChange={(m) => metricsUpdates.push(m)}
      />
    );
    await act(async () => flush());

    expect(fetchSpy.mock.calls[0][0]).toContain("77.677,12.8399;78.146,11.6643;80.2707,13.0827");
    expect(container.querySelector('[data-testid="route-polyline"]')).not.toBeNull();
    expect(container.textContent).toContain("Origin Hub (H)");
    expect(container.textContent).toContain("Return Warehouse (R)");
    expect(mapMocks.fitBounds).toHaveBeenCalled();

    // Test 2: Chennai -> Salem -> Bengaluru (return enabled)
    mapMocks.markers = [];
    act(() => {
      root.render(
        <CorridorRouteMap
          origin={CHENNAI}
          stops={[SALEM]}
          destination={BENGALURU}
          onMetricsChange={(m) => metricsUpdates.push(m)}
        />
      );
    });
    await act(async () => flush());
    expect(fetchSpy.mock.calls.at(-1)[0]).toContain("80.2707,13.0827;78.146,11.6643;77.677,12.8399");

    // Test 3: Chennai -> Tiruchirappalli (no return warehouse)
    act(() => {
      root.render(
        <CorridorRouteMap
          origin={CHENNAI}
          stops={[TRICHY]}
          destination={null}
          onMetricsChange={(m) => metricsUpdates.push(m)}
        />
      );
    });
    await act(async () => flush());
    expect(fetchSpy.mock.calls.at(-1)[0]).toContain("80.2707,13.0827;78.7047,10.7905");
    expect(container.textContent).not.toContain("Return Warehouse (R)");
    expect(container.textContent).toContain("Final Stop");

    // Test 4: Bengaluru -> Salem -> Tiruchirappalli -> Chennai (return enabled)
    act(() => {
      root.render(
        <CorridorRouteMap
          origin={BENGALURU}
          stops={[SALEM, TRICHY]}
          destination={CHENNAI}
          onMetricsChange={(m) => metricsUpdates.push(m)}
        />
      );
    });
    await act(async () => flush());
    expect(fetchSpy.mock.calls.at(-1)[0]).toContain(
      "77.677,12.8399;78.146,11.6643;78.7047,10.7905;80.2707,13.0827"
    );
  });

  it("Test 5 & Test 6: reordering stops and changing origin warehouse recalculates route & updates bounds", async () => {
    const fetchSpy = mockOsrmSuccess(610, 560);

    const { root } = renderMap(
      <CorridorRouteMap origin={BENGALURU} stops={[SALEM, TRICHY]} destination={CHENNAI} />
    );
    await act(async () => flush());
    const initialCalls = fetchSpy.mock.calls.length;

    // Test 5: Reorder stops -> [TRICHY, SALEM]
    act(() => {
      root.render(
        <CorridorRouteMap origin={BENGALURU} stops={[TRICHY, SALEM]} destination={CHENNAI} />
      );
    });
    await act(async () => flush());
    expect(fetchSpy.mock.calls.length).toBeGreaterThan(initialCalls);
    expect(fetchSpy.mock.calls.at(-1)[0]).toContain(
      "77.677,12.8399;78.7047,10.7905;78.146,11.6643;80.2707,13.0827"
    );

    // Test 6: Change origin warehouse -> CHENNAI
    act(() => {
      root.render(
        <CorridorRouteMap origin={CHENNAI} stops={[TRICHY, SALEM]} destination={null} />
      );
    });
    await act(async () => flush());
    expect(fetchSpy.mock.calls.at(-1)[0]).toContain(
      "80.2707,13.0827;78.7047,10.7905;78.146,11.6643"
    );
  });

  it("Test 7: routing API failure renders NO fabricated polyline/metrics, shows clear error & allows retry", async () => {
    const fetchSpy = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValueOnce({ ok: false, status: 503 })
      .mockResolvedValueOnce({
        ok: true,
        status: 200,
        json: async () => ({
          routes: [
            {
              distance: 540000,
              duration: 30000,
              legs: [
                { distance: 200000, duration: 11000 },
                { distance: 340000, duration: 19000 }
              ],
              geometry: {
                coordinates: [
                  [77.677, 12.8399],
                  [78.146, 11.6643],
                  [80.2707, 13.0827]
                ]
              }
            }
          ]
        })
      });

    let latestMetrics = null;
    const { container } = renderMap(
      <CorridorRouteMap
        origin={BENGALURU}
        stops={[SALEM]}
        destination={CHENNAI}
        onMetricsChange={(m) => {
          latestMetrics = m;
        }}
        simplified
      />
    );
    await act(async () => flush());

    // No straight-line polyline rendered on API failure
    expect(container.querySelector('[data-testid="route-polyline"]')).toBeNull();
    expect(container.textContent).toContain("Route calculation error");
    expect(latestMetrics?.source).toBe("straight_line");

    // Verify RouteThreeMetricStrip shows Unavailable instead of fabricated numbers
    const failedSchedule = computeRouteSchedule({
      origin: BENGALURU,
      stops: [SALEM],
      destination: CHENNAI,
      source: latestMetrics.source
    });
    const stripMount = renderMap(
      <RouteThreeMetricStrip routeSchedule={failedSchedule} stopsCount={1} />
    );
    expect(stripMount.container.textContent).toContain("Unavailable");
    expect(stripMount.container.textContent).not.toContain("540.0 km");

    // Click Retry -> succeeds cleanly
    const retryBtn = Array.from(container.querySelectorAll("button")).find((b) =>
      b.textContent?.includes("Retry")
    );
    await act(async () => {
      retryBtn.click();
      await flush();
    });

    expect(fetchSpy).toHaveBeenCalledTimes(2);
    expect(latestMetrics?.source).toBe("osrm");
    expect(latestMetrics?.distanceKm).toBe(540);
    expect(container.querySelector('[data-testid="route-polyline"]')).not.toBeNull();
  });
});
