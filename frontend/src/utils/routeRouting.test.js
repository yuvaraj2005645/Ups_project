import { afterEach, describe, expect, it, vi } from "vitest";
import {
  computeRouteSchedule,
  fetchOsrmRouteGeometry,
  formatClockFromMinutes,
  hasValidCoords,
  isStopCoordinateInvalidOrMismatched
} from "./routeRouting";

describe("routeRouting OSRM geometry, tuple support, fallback errors, and schedules", () => {
  afterEach(() => {
    vi.restoreAllMocks();
    if (typeof sessionStorage !== "undefined") {
      sessionStorage.clear();
    }
  });

  it("handles both [lat, lng] tuples and {lat, lng} objects and extracts real OSRM road metrics", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        routes: [
          {
            distance: 342500, // 342.5 km
            duration: 18600, // 310 min
            legs: [
              { distance: 140200, duration: 7500 },
              { distance: 202300, duration: 11100 }
            ],
            geometry: {
              coordinates: [
                [80.2707, 13.0827],
                [79.1325, 12.9165],
                [78.146, 11.6643]
              ]
            }
          }
        ]
      })
    });

    const res = await fetchOsrmRouteGeometry([
      [13.0827, 80.2707],
      { lat: 12.9165, lng: 79.1325 },
      [11.6643, 78.146]
    ]);

    expect(res.source).toBe("osrm");
    expect(res.distanceKm).toBe(342.5);
    expect(res.durationMin).toBe(310);
    expect(res.legs).toHaveLength(2);
    expect(res.coordinates).toHaveLength(3);

    const schedule = computeRouteSchedule({
      origin: { lat: 13.0827, lng: 80.2707 },
      stops: [
        { shipmentId: "SH-1", lat: 12.9165, lng: 79.1325 },
        { shipmentId: "SH-2", lat: 11.6643, lng: 78.146 }
      ],
      osrmLegs: res.legs,
      osrmDistanceKm: res.distanceKm,
      osrmDurationMin: res.durationMin,
      source: res.source,
      departureTime: "08:00",
      serviceMinutesPerStop: 15
    });

    expect(schedule.drivingDurationMin).toBe(310);
    expect(schedule.serviceDurationMin).toBe(30);
    expect(schedule.operationalDurationMin).toBe(340);
    expect(schedule.stopSchedules[0].estimatedArrival).toBe("10:05"); // 08:00 + 125 min
    expect(schedule.estimatedCompletionTime).toBe("13:40"); // 08:00 + 340 min
  });

  it("reports explicit rate-limit or network failure cleanly without faking 15m or claiming road geometry", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue({
      ok: false,
      status: 429
    });

    const rateLimited = await fetchOsrmRouteGeometry([
      [13.0827, 80.2707],
      [11.6643, 78.146]
    ]);

    expect(rateLimited.source).toBe("straight_line");
    expect(rateLimited.errorType).toBe("rate_limit");
    expect(rateLimited.errorReason).toContain("429");
    expect(rateLimited.durationMin).toBeGreaterThan(200); // ~277 km / 45 kmh, never bogus 15m
  });

  it("handles missing (0, 0) coords, city-coordinate mismatches like Salem->Kolar, and overnight clock formatting", () => {
    expect(hasValidCoords(0, 0)).toBe(false);
    expect(hasValidCoords(13.0827, 80.2707)).toBe(true);
    // Kolar coords (13.4716, 78.0346) on a Salem shipment must be flagged as mismatched
    expect(
      isStopCoordinateInvalidOrMismatched("63 Fairlands Market Street, Salem", "Salem", 13.4716, 78.0346)
    ).toBe(true);
    // Valid Salem coords pass cleanly
    expect(
      isStopCoordinateInvalidOrMismatched("63 Fairlands Market Street, Salem", "Salem", 11.6643, 78.146)
    ).toBe(false);
    expect(formatClockFromMinutes(25 * 60 + 10)).toBe("01:10 (+1d)");
  });
});
