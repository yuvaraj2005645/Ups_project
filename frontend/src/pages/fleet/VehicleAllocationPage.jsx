import { useState, useEffect } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import {
  Cpu,
  Search,
  CheckCircle2,
  Sparkles,
  ArrowRight,
  Package
} from "lucide-react";
import { vehicleService } from "../../services/vehicleService";
import { shipmentService } from "../../services/shipmentService";
import { aiService } from "../../services/aiService";
import { ProgressBar } from "../../components/ProgressBar";
import { ConfirmModal } from "../../components/ConfirmModal";
import { Breadcrumb } from "../../components/Breadcrumb";
import { useToast } from "../../components/Toast";
import { ConflictDetectorBanner } from "../../components/ai/ConflictDetectorBanner";
import { AiBadge } from "../../components/ai/AiBadge";
import { ContextualHelpButton } from "../../components/help/ContextualHelpButton";

export const VehicleAllocationPage = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const requestedVehicleId = searchParams.get("vehicleId") || "";
  const requestedShipmentId = searchParams.get("shipmentId") || "";

  const { success, error } = useToast();
  const [shipments, setShipments] = useState([]);
  const [selectedShipmentId, setSelectedShipmentId] = useState(requestedShipmentId);
  const [weightKg, setWeightKg] = useState(250);
  const [volumeM3, setVolumeM3] = useState(2.5);
  const [priority, setPriority] = useState("STANDARD");
  const [vehicleType, setVehicleType] = useState("");
  const [isSearching, setIsSearching] = useState(false);
  const [recommendations, setRecommendations] = useState([]);
  const [searched, setSearched] = useState(false);
  const [selectedRec, setSelectedRec] = useState(null);
  const [isConfirming, setIsConfirming] = useState(false);
  const [allocatedCapacity, setAllocatedCapacity] = useState(null);
  const [conflictData, setConflictData] = useState(null);
  const [isCheckingConflict, setIsCheckingConflict] = useState(false);

  useEffect(() => {
    let active = true;
    shipmentService
      .getAll()
      .then((list) => {
        if (!active || !Array.isArray(list)) return;
        const assignable = list.filter(
          (s) =>
            s.status === "PENDING" ||
            s.status === "SCHEDULED" ||
            s.status === "DELAYED" ||
            s.status === "ASSIGNED" ||
            s.id === requestedShipmentId
        );
        setShipments(assignable);
        if (requestedShipmentId) {
          const match = assignable.find((s) => s.id === requestedShipmentId);
          if (match) {
            setWeightKg(Number(match.weightKg) || 250);
            setVolumeM3(Number(match.volumeM3) || 2.5);
            if (match.priority) setPriority(match.priority);
          }
        }
      })
      .catch((err) => console.error("Failed to load assignable shipments:", err));
    return () => {
      active = false;
    };
  }, [requestedShipmentId]);

  const handleShipmentChange = (shipmentId) => {
    setSelectedShipmentId(shipmentId);
    const chosen = shipments.find((s) => s.id === shipmentId);
    if (chosen) {
      setWeightKg(Number(chosen.weightKg) || 0);
      setVolumeM3(Number(chosen.volumeM3) || 0);
      if (chosen.priority) setPriority(chosen.priority);
    }
  };

  useEffect(() => {
    if (!selectedRec) {
      setConflictData(null);
      setIsCheckingConflict(false);
      return;
    }

    let isMounted = true;
    const runConflictCheck = async () => {
      setIsCheckingConflict(true);
      try {
        const result = await aiService.checkAssignmentConflicts({
          vehicleId: selectedRec.vehicle.id,
          shipmentIds: selectedShipmentId ? [selectedShipmentId] : [],
          weightKg: Number(weightKg),
          volumeM3: Number(volumeM3),
          scheduledDate: new Date().toISOString().slice(0, 10)
        });
        if (isMounted) setConflictData(result);
      } catch (err) {
        console.error("Conflict check failed:", err);
        if (isMounted) setConflictData({ hasConflict: false, blocking: false, conflicts: [] });
      } finally {
        if (isMounted) setIsCheckingConflict(false);
      }
    };

    runConflictCheck();
    return () => {
      isMounted = false;
    };
  }, [selectedRec, selectedShipmentId, weightKg, volumeM3]);

  const handleSearch = async (e) => {
    e.preventDefault();
    setIsSearching(true);
    setSearched(true);
    setAllocatedCapacity(null);
    try {
      const results = await vehicleService.allocate({
        shipmentId: selectedShipmentId || undefined,
        weightKg: Number(weightKg),
        volumeM3: Number(volumeM3),
        priority,
        vehicleType: vehicleType || undefined
      });
      const sorted = Array.isArray(results) ? [...results] : [];
      if (requestedVehicleId) {
        sorted.sort((a, b) =>
          a.vehicle?.id === requestedVehicleId ? -1 : b.vehicle?.id === requestedVehicleId ? 1 : 0
        );
      }
      setRecommendations(sorted);
    } catch (err) {
      console.error(err);
      error("Allocation search failed", err.response?.data?.message || "Failed to calculate allocation");
    } finally {
      setIsSearching(false);
    }
  };

  const handleConfirmAllocation = async () => {
    if (!selectedRec) return;
    if (!selectedShipmentId) {
      error("Shipment Required", "Select a target shipment before confirming vehicle allocation.");
      return;
    }
    setIsConfirming(true);
    try {
      const updatedCap = await vehicleService.confirmAllocation({
        vehicleId: selectedRec.vehicle.id,
        shipmentId: selectedShipmentId
      });
      setAllocatedCapacity(updatedCap);
      success(
        "Capacity Allocated!",
        `Shipment ${selectedShipmentId} assigned to vehicle ${selectedRec.vehicle.registrationNumber}`
      );
      setSelectedRec(null);
      const refreshed = await vehicleService
        .allocate({
          shipmentId: selectedShipmentId || undefined,
          weightKg: Number(weightKg),
          volumeM3: Number(volumeM3),
          priority,
          vehicleType: vehicleType || undefined
        })
        .catch(() => []);
      setRecommendations(refreshed || []);
    } catch (err) {
      console.error(err);
      error("Confirmation failed", err.response?.data?.message || "Could not allocate vehicle");
    } finally {
      setIsConfirming(false);
    }
  };

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      <Breadcrumb items={[{ label: "Fleet", path: "/fleet" }, { label: "Capacity Allocation Engine" }]} />

      <div className="flex flex-wrap items-start sm:items-center justify-between gap-3">
        <div className="flex items-start sm:items-center space-x-3">
          <div className="w-10 h-10 rounded-xl bg-indigo-50 text-indigo-600 flex items-center justify-center shadow-sm shrink-0">
            <Cpu className="w-6 h-6" />
          </div>
          <div className="min-w-0">
            <h2 className="text-xl font-bold text-slate-900 tracking-tight">
              Intelligent Vehicle Capacity Allocation Engine
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Match payload weight and volume against available fleet space without exceeding truck capacity.
            </p>
          </div>
        </div>
        <ContextualHelpButton topicId="dispatcher-capacity-vehicles" label="Capacity Rules" />
      </div>

      <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
        <h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2">
          <Sparkles className="w-4 h-4 text-indigo-600" />
          <span>Cargo Payload Parameters</span>
        </h3>
        <form onSubmit={handleSearch} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-6 gap-4 items-end">
          <div className="lg:col-span-2">
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">
              Target Shipment
            </label>
            <div className="relative">
              <select
                value={selectedShipmentId}
                onChange={(e) => handleShipmentChange(e.target.value)}
                className="w-full px-3.5 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-600 text-slate-800"
              >
                <option value="">-- Select shipment to allocate --</option>
                {shipments.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.id} • {s.customerName || "Customer"} ({s.weightKg}kg / {s.volumeM3}m³)
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">Weight (Kg)</label>
            <input
              type="number"
              step="1"
              required
              min="0.1"
              value={weightKg}
              onChange={(e) => setWeightKg(Number(e.target.value))}
              placeholder="e.g. 350"
              className="w-full px-3.5 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-600 text-slate-800"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">Volume (m&sup3;)</label>
            <input
              type="number"
              step="0.1"
              required
              min="0.1"
              value={volumeM3}
              onChange={(e) => setVolumeM3(Number(e.target.value))}
              placeholder="e.g. 3.2"
              className="w-full px-3.5 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-600 text-slate-800"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">Vehicle Type</label>
            <select
              value={vehicleType}
              onChange={(e) => setVehicleType(e.target.value)}
              className="w-full px-3.5 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm focus:bg-white focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-600 text-slate-800"
            >
              <option value="">Any Type</option>
              <option value="MINI_TRUCK">Mini Truck</option>
              <option value="DELIVERY_VAN">Delivery Van</option>
              <option value="PICKUP_TRUCK">Pickup Truck</option>
              <option value="HEAVY_TRUCK">Heavy Truck</option>
              <option value="CONTAINER_TRUCK">Container Truck</option>
            </select>
          </div>

          <div>
            <button
              type="submit"
              disabled={isSearching}
              className="w-full py-2.5 px-4 bg-indigo-600 hover:bg-indigo-700 text-white text-sm font-semibold rounded-xl shadow-md shadow-indigo-600/25 transition-all flex items-center justify-center space-x-2 disabled:opacity-50"
            >
              {isSearching ? (
                <span className="w-5 h-5 border-2 border-white border-t-transparent rounded-full animate-spin" />
              ) : (
                <>
                  <Search className="w-4 h-4" />
                  <span>Find Vehicles</span>
                </>
              )}
            </button>
          </div>
        </form>
      </div>

      {allocatedCapacity && (
        <div className="p-4 bg-emerald-50 border border-emerald-200 rounded-2xl flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs text-emerald-900">
          <div className="flex items-start sm:items-center space-x-3 min-w-0">
            <CheckCircle2 className="w-6 h-6 text-emerald-600 shrink-0" />
            <div className="min-w-0">
              <p className="font-bold text-sm">Allocation Confirmed &amp; Vehicle Load Synchronized</p>
              <p className="mt-0.5 text-emerald-700 break-words">
                New Load: {allocatedCapacity.currentWeightKg} / {allocatedCapacity.maxWeightKg} kg (
                {allocatedCapacity.weightUtilizationPct}%) &bull; Volume: {allocatedCapacity.currentVolumeM3} /{" "}
                {allocatedCapacity.maxVolumeM3} m&sup3; ({allocatedCapacity.volumeUtilizationPct}%)
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate(`/fleet/${allocatedCapacity.vehicleId}`)}
            className="px-3.5 py-2 min-h-[38px] bg-emerald-600 text-white font-semibold rounded-lg hover:bg-emerald-700 transition-colors shrink-0 self-start sm:self-auto"
          >
            View Vehicle &rarr;
          </button>
        </div>
      )}

      {searched && (
        <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
          <div className="p-4 sm:p-5 border-b border-slate-100 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 className="text-base font-bold text-slate-900">
                Ranked Allocation Recommendations ({recommendations.length})
              </h3>
              <p className="text-xs text-slate-500">
                Sorted by optimal load factor and spare capacity availability.
              </p>
            </div>
            {!selectedShipmentId && (
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-amber-50 border border-amber-200 text-amber-800 text-xs font-semibold">
                <Package className="w-3.5 h-3.5" />
                Select a Target Shipment above to confirm allocation
              </span>
            )}
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-slate-50/80 border-b border-slate-200 text-xs font-semibold text-slate-600 uppercase tracking-wider">
                  <th className="py-3 px-4">Score &amp; Fit</th>
                  <th className="py-3 px-4">Vehicle Details</th>
                  <th className="py-3 px-4">Max Payload</th>
                  <th className="py-3 px-4">Remaining Space</th>
                  <th className="py-3 px-4">Projected Weight %</th>
                  <th className="py-3 px-4">Projected Volume %</th>
                  <th className="py-3 px-4 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 text-sm">
                {recommendations.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="text-center py-12 text-slate-400 text-xs">
                      No vehicles found capable of accommodating the required weight ({weightKg} kg) and volume ({volumeM3} m&sup3;).
                    </td>
                  </tr>
                ) : (
                  recommendations.map((rec) => {
                    const isFit = rec.canAccommodate;
                    const isRequested = requestedVehicleId && rec.vehicle?.id === requestedVehicleId;
                    return (
                      <tr
                        key={rec.vehicle.id}
                        className={`hover:bg-slate-50/70 transition-colors ${!isFit ? "opacity-60 bg-slate-50/30" : ""} ${
                          isRequested ? "bg-indigo-50/40" : ""
                        }`}
                      >
                        <td className="py-3.5 px-4">
                          <div className="flex items-center space-x-2">
                            <span
                              className={`w-7 h-7 rounded-full flex items-center justify-center font-bold text-xs ${
                                rec.recommendationScore >= 80
                                  ? "bg-emerald-100 text-emerald-800"
                                  : rec.recommendationScore >= 60
                                  ? "bg-blue-100 text-blue-800"
                                  : "bg-amber-100 text-amber-800"
                              }`}
                            >
                              {rec.recommendationScore || 90}
                            </span>
                            <span className="text-xs font-semibold text-slate-800">
                              {rec.recommendationLabel || (isFit ? "Optimal Fit" : "Exceeds Limit")}
                            </span>
                          </div>
                        </td>
                        <td className="py-3.5 px-4">
                          <span className="font-mono font-bold text-slate-900 text-xs">
                            {rec.vehicle.registrationNumber}
                          </span>
                          <span className="block text-[11px] text-slate-400">
                            {rec.vehicle.manufacturer} {rec.vehicle.model} ({rec.vehicle.type?.replace("_", " ")})
                          </span>
                        </td>
                        <td className="py-3.5 px-4 text-xs font-semibold text-slate-700">
                          {rec.vehicle.maxWeightKg} kg / {rec.vehicle.maxVolumeM3} m&sup3;
                        </td>
                        <td className="py-3.5 px-4 text-xs">
                          <span className="font-bold text-emerald-700">{rec.remainingWeight} kg</span>
                          <span className="block text-slate-400 text-[11px]">{rec.remainingVolume} m&sup3;</span>
                        </td>
                        <td className="py-3.5 px-4 w-36">
                          <ProgressBar value={rec.weightUtilizationPct} size="sm" />
                        </td>
                        <td className="py-3.5 px-4 w-36">
                          <ProgressBar value={rec.volumeUtilizationPct} size="sm" />
                        </td>
                        <td className="py-3.5 px-4 text-right">
                          <button
                            type="button"
                            disabled={!isFit || !selectedShipmentId}
                            onClick={() => setSelectedRec(rec)}
                            title={!selectedShipmentId ? "Select a shipment above first" : "Allocate selected shipment"}
                            className="inline-flex items-center px-3.5 py-1.5 rounded-lg text-xs font-semibold bg-indigo-600 hover:bg-indigo-700 text-white shadow-sm transition-all disabled:opacity-30 disabled:cursor-not-allowed"
                          >
                            <span>Allocate</span>
                            <ArrowRight className="w-3.5 h-3.5 ml-1" />
                          </button>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {selectedRec && isCheckingConflict && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl p-6 max-w-sm w-full shadow-xl text-center space-y-3">
            <div className="w-8 h-8 border-2 border-indigo-600 border-t-transparent rounded-full animate-spin mx-auto" />
            <p className="text-sm font-semibold text-slate-800">Checking capacity &amp; schedule conflicts...</p>
          </div>
        </div>
      )}

      {selectedRec && !isCheckingConflict && conflictData && (
        <div className="fixed inset-0 z-50 overflow-y-auto bg-slate-900/50 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
          <div className="bg-white rounded-2xl max-w-lg w-full max-h-[90dvh] flex flex-col overflow-hidden shadow-2xl">
            <div className="p-4 sm:p-6 pb-3 flex items-start justify-between gap-2 border-b border-slate-100 shrink-0">
              <div className="flex flex-wrap items-center gap-2 min-w-0">
                <h3 className="text-base font-bold text-slate-900">Confirm Vehicle Allocation</h3>
                <AiBadge metadata={conflictData?.metadata} />
              </div>
              <button
                type="button"
                onClick={() => setSelectedRec(null)}
                aria-label="Close modal"
                className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-slate-600 hover:bg-slate-100 text-sm font-semibold shrink-0"
              >
                ✕
              </button>
            </div>

            <div className="p-4 sm:p-6 space-y-4 overflow-y-auto flex-1">
              <ConflictDetectorBanner conflictResponse={conflictData} />

              <p className="text-xs text-slate-600 break-words">
                Assign shipment <strong className="text-slate-900">{selectedShipmentId}</strong> ({weightKg} kg, {volumeM3} m&sup3;) to vehicle{" "}
                <strong className="text-slate-900">{selectedRec.vehicle.registrationNumber}</strong> ({selectedRec.vehicle.model})?
                Projected load: {selectedRec.weightUtilizationPct}% weight capacity.
              </p>
            </div>

            <div className="flex flex-wrap items-center justify-end gap-2.5 p-4 sm:px-6 bg-slate-50 border-t border-slate-100 shrink-0">
              <button
                type="button"
                onClick={() => setSelectedRec(null)}
                className="px-4 py-2.5 min-h-[40px] border border-slate-200 text-slate-600 font-semibold text-xs rounded-xl hover:bg-slate-50 transition"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isConfirming || conflictData?.blocking}
                onClick={handleConfirmAllocation}
                className={`px-4 py-2.5 min-h-[40px] text-white font-semibold text-xs rounded-xl transition ${
                  conflictData?.blocking
                    ? "bg-slate-400 cursor-not-allowed"
                    : "bg-indigo-600 hover:bg-indigo-700 shadow-sm"
                }`}
              >
                {isConfirming ? "Allocating..." : conflictData?.blocking ? "Blocked by Capacity Policy" : "Confirm & Allocate"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
