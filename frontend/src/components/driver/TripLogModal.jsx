import { useState } from "react";
import { X, Fuel, Gauge, Loader2 } from "lucide-react";
import { driverService } from "../../services/driverService";
import { useToast } from "../Toast";

export const TripLogModal = ({ isOpen, onClose, route, vehicleId, onSubmitted }) => {
  const { success, error } = useToast();
  const [startOdometerKm, setStartOdometerKm] = useState("");
  const [endOdometerKm, setEndOdometerKm] = useState("");
  const [fuelQuantityLiters, setFuelQuantityLiters] = useState("");
  const [fuelExpense, setFuelExpense] = useState("");
  const [remarks, setRemarks] = useState("");
  const [submitting, setSubmitting] = useState(false);

  if (!isOpen) return null;

  const startNum = parseFloat(startOdometerKm);
  const endNum = parseFloat(endOdometerKm);
  const calcDistance = !Number.isNaN(startNum) && !Number.isNaN(endNum) && endNum >= startNum
    ? (endNum - startNum).toFixed(1)
    : null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (Number.isNaN(startNum) || Number.isNaN(endNum)) {
      return error("Invalid Readings", "Please enter valid starting and ending odometer readings.");
    }
    if (endNum < startNum) {
      return error("Invalid Odometer", "Ending odometer cannot be less than starting odometer.");
    }

    setSubmitting(true);
    try {
      const saved = await driverService.createTripLog({
        routeId: route?.id || null,
        vehicleId: route?.vehicleId || vehicleId || null,
        startOdometerKm: startNum,
        endOdometerKm: endNum,
        fuelQuantityLiters: fuelQuantityLiters ? parseFloat(fuelQuantityLiters) : 0,
        fuelExpense: fuelExpense ? parseFloat(fuelExpense) : 0,
        remarks: remarks.trim() || null,
      });
      success("Trip Log Saved", `Logged ${saved.distanceTravelledKm} km distance.`);
      setStartOdometerKm("");
      setEndOdometerKm("");
      setFuelQuantityLiters("");
      setFuelExpense("");
      setRemarks("");
      onSubmitted?.(saved);
      onClose();
    } catch (err) {
      error("Save Failed", err.response?.data?.message || "Could not record trip log.");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-900/60 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
      <div className="bg-white rounded-2xl border border-slate-200 shadow-2xl w-full max-w-md max-h-[90dvh] flex flex-col overflow-hidden">
        <div className="px-4 sm:px-6 py-4 bg-slate-900 text-white flex items-center justify-between gap-2 shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <Gauge className="w-5 h-5 text-emerald-400 shrink-0" />
            <div className="min-w-0">
              <h2 className="text-sm font-bold truncate">Record Trip & Fuel Log</h2>
              <p className="text-[11px] text-slate-300 truncate">
                {route ? `Route ${route.name}` : "Shift Odometer & Fuel Entry"}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="text-slate-400 hover:text-white min-w-[40px] min-h-[40px] flex items-center justify-center rounded-lg hover:bg-slate-800 shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-4 sm:p-6 space-y-4 overflow-y-auto flex-1">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Start Odometer (km) *</label>
              <input
                type="number"
                step="0.1"
                min="0"
                required
                value={startOdometerKm}
                onChange={(e) => setStartOdometerKm(e.target.value)}
                placeholder="45120"
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">End Odometer (km) *</label>
              <input
                type="number"
                step="0.1"
                min="0"
                required
                value={endOdometerKm}
                onChange={(e) => setEndOdometerKm(e.target.value)}
                placeholder="45198"
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
              />
            </div>
          </div>

          {calcDistance !== null && (
            <div className="p-2.5 rounded-xl bg-emerald-50 border border-emerald-200 text-xs text-emerald-800 flex flex-wrap items-center justify-between gap-2 font-semibold">
              <span>Calculated Distance Travelled:</span>
              <span>{calcDistance} km</span>
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Fuel Added (L)</label>
              <input
                type="number"
                step="0.1"
                min="0"
                value={fuelQuantityLiters}
                onChange={(e) => setFuelQuantityLiters(e.target.value)}
                placeholder="15.0"
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Fuel Expense (Rs.)</label>
              <input
                type="number"
                step="0.01"
                min="0"
                value={fuelExpense}
                onChange={(e) => setFuelExpense(e.target.value)}
                placeholder="1450"
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Remarks</label>
            <input
              type="text"
              value={remarks}
              onChange={(e) => setRemarks(e.target.value)}
              placeholder="Toll charges, refuel station, traffic notes..."
              className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
            />
          </div>

          <div className="pt-3 border-t border-slate-100 flex flex-wrap justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="px-4 py-2.5 min-h-[40px] text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="px-4 py-2.5 min-h-[40px] bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-xl flex items-center gap-1.5"
            >
              {submitting ? <Loader2 className="w-3.5 h-3.5 animate-spin" /> : <Fuel className="w-3.5 h-3.5" />}
              Save Trip Log
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
