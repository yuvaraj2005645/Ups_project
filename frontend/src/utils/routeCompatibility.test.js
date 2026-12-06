import { describe, expect, it } from "vitest";
import {
  evaluateRoutesCompatibilityClient,
  pointToSegmentDistanceKm
} from "./routeCompatibility";

describe("routeCompatibility corridor and business rules", () => {
  const salemShipment = {
    id: "SH-DEMO-52",
    customerName: "Kavitha Natarajan",
    deliveryAddress: "63 Fairlands Market Street, Salem",
    deliveryLat: 11.6643,
    deliveryLng: 78.1460,
    weightKg: 120,
    volumeM3: 1.2
  };

  const trichyShipment = {
    id: "SH-DEMO-54",
    customerName: "Janani Venkatesh",
    deliveryAddress: "24 Thillai Nagar 4th Cross, Tiruchirappalli",
    deliveryLat: 10.7905,
    deliveryLng: 78.7047,
    weightKg: 150,
    volumeM3: 1.5
  };

  it("computes perpendicular corridor deviation accurately", () => {
    // Midpoint near Tiruchirappalli between Coimbatore & Thanjavur
    const dist = pointToSegmentDistanceKm(10.7905, 78.7047, 11.0698, 77.0928, 10.7870, 79.1378);
    expect(dist).toBeLessThan(15);
  });

  it("blocks Mumbai shuttle while allowing Coimbatore-Trichy-Madurai spur for Salem/Trichy shipments", () => {
    const routes = [
      {
        id: "RT-DEMO-05",
        name: "Mumbai – Bhiwandi Metro Shuttle",
        status: "PLANNED",
        scheduledDate: "2026-12-10",
        originLat: 19.2813,
        originLng: 73.0483,
        stops: [{ sequence: 1, address: "Andheri East, Mumbai", lat: 19.1136, lng: 72.8697 }],
        shipmentIds: []
      },
      {
        id: "RT-DEMO-06",
        name: "Madurai – Trichy Southern Spur",
        status: "PLANNED",
        scheduledDate: "2026-12-10",
        originLat: 11.0698,
        originLng: 77.0928,
        stops: [
          { sequence: 1, address: "Trichy", lat: 10.7905, lng: 78.7047, shipmentId: "SH-OLD-1" },
          { sequence: 2, address: "Madurai", lat: 9.8551, lng: 78.0211, shipmentId: "SH-OLD-2" }
        ],
        shipmentIds: ["SH-OLD-1", "SH-OLD-2"]
      }
    ];

    const res = evaluateRoutesCompatibilityClient({
      routes,
      selectedShipments: [salemShipment, trichyShipment],
      vehicles: [],
      todayIso: "2026-12-06"
    });
    const byId = Object.fromEntries(res.map((r) => [r.routeId, r]));

    expect(byId["RT-DEMO-05"].compatibilityStatus).toBe("INCOMPATIBLE");
    expect(byId["RT-DEMO-05"].selectable).toBe(false);
    expect(byId["RT-DEMO-05"].maxCorridorDeviationKm).toBeGreaterThan(700);

    expect(["COMPATIBLE", "COMPATIBLE_WITH_WARNING"]).toContain(
      byId["RT-DEMO-06"].compatibilityStatus
    );
    expect(byId["RT-DEMO-06"].compatible).toBe(true);
    expect(byId["RT-DEMO-06"].selectable).toBe(true);
  });

  it("enforces COMPLETED, CANCELLED, FULL_CAPACITY, PAST_SCHEDULED_DATE, and INVALID_LOCATION_DATA rules", () => {
    const routes = [
      {
        id: "RT-COMP",
        name: "Done",
        status: "COMPLETED",
        originLat: 11.0,
        originLng: 77.0,
        stops: [{ sequence: 1, lat: 10.8, lng: 78.7 }]
      },
      {
        id: "RT-CANC",
        name: "Cancelled",
        status: "CANCELLED",
        originLat: 11.0,
        originLng: 77.0,
        stops: [{ sequence: 1, lat: 10.8, lng: 78.7 }]
      },
      {
        id: "RT-FULL",
        name: "Overweight",
        status: "ACTIVE",
        vehicleId: "VH-1",
        originLat: 11.0698,
        originLng: 77.0928,
        stops: [{ sequence: 1, lat: 10.7905, lng: 78.7047 }]
      },
      {
        id: "RT-PAST-PLANNED",
        name: "Old Plan",
        status: "PLANNED",
        scheduledDate: "2026-12-01",
        originLat: 11.0698,
        originLng: 77.0928,
        stops: [{ sequence: 1, lat: 11.6643, lng: 78.1460 }]
      },
      {
        id: "RT-PAST-ACTIVE",
        name: "Running Active",
        status: "ACTIVE",
        scheduledDate: "2026-12-01",
        originLat: 11.0698,
        originLng: 77.0928,
        stops: [{ sequence: 1, lat: 11.6643, lng: 78.1460 }]
      },
      {
        id: "RT-ZERO",
        name: "Broken Coords",
        status: "PLANNED",
        originLat: 0,
        originLng: 0,
        stops: []
      }
    ];

    const res = evaluateRoutesCompatibilityClient({
      routes,
      selectedShipments: [salemShipment],
      vehicles: [{ id: "VH-1", registrationNumber: "TN01", currentWeightKg: 950, maxWeightKg: 1000, currentVolumeM3: 2, maxVolumeM3: 20 }],
      todayIso: "2026-12-06"
    });
    const byId = Object.fromEntries(res.map((r) => [r.routeId, r]));

    expect(byId["RT-COMP"].compatibilityStatus).toBe("ROUTE_COMPLETED");
    expect(byId["RT-COMP"].selectable).toBe(false);
    expect(byId["RT-CANC"].compatibilityStatus).toBe("ROUTE_CANCELLED");
    expect(byId["RT-CANC"].selectable).toBe(false);
    expect(byId["RT-FULL"].compatibilityStatus).toBe("FULL_CAPACITY");
    expect(byId["RT-FULL"].selectable).toBe(false);
    expect(byId["RT-PAST-PLANNED"].compatibilityStatus).toBe("PAST_SCHEDULED_DATE");
    expect(byId["RT-PAST-PLANNED"].selectable).toBe(true);
    expect(byId["RT-PAST-ACTIVE"].compatibilityStatus).toBe("COMPATIBLE");
    expect(byId["RT-PAST-ACTIVE"].selectable).toBe(true);
    expect(byId["RT-ZERO"].compatibilityStatus).toBe("INVALID_LOCATION_DATA");
    expect(byId["RT-ZERO"].selectable).toBe(false);
  });
});
