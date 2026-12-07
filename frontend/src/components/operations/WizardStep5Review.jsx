import React from "react";
import { AlertTriangle, Edit2, Package, Route as RouteIcon, ShieldCheck, Truck, UserCheck } from "lucide-react";
import { formatDistance, formatDuration } from "../../utils/formatters";

export function WizardStep5Review({
  submitError,
  selectedShipments = [],
  selectedTotals = { weightKg: 0, volumeM3: 0 },
  orderedStops = [],
  routeName,
  originName,
  effectiveTargetDate,
  departureTime,
  routeMode,
  routeMetrics,
  selectedVehicle,
  selectedDriver,
  onEditStep
}) {
  return (
    <div className="space-y-4">
      <div>
        <h2 className="text-base sm:text-lg font-extrabold text-slate-900">
          Review Your Assignment
        </h2>
        <p className="text-xs text-slate-500 mt-0.5">
          Check the details before assigning the shipments.
        </p>
      </div>

      {submitError && (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 flex items-start gap-2 text-xs font-semibold text-rose-800"
        >
          <AlertTriangle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
          <span>{submitError}</span>
        </div>
      )}

      {routeMetrics?.source === "straight_line" && (
        <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5 flex items-center gap-2 text-xs font-medium text-amber-900">
          <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0" />
          Road routing data is currently unavailable; assignment can proceed and road telemetry will update once connected.
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {/* A. Shipment Details */}
        <div className="rounded-2xl border border-slate-200 bg-slate-50/60 p-4 space-y-2">
          <div className="flex items-center justify-between gap-2">
            <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
              <Package className="w-3.5 h-3.5 text-primary" />
              A. Shipment Details ({selectedShipments.length})
            </p>
            <button
              type="button"
              onClick={() => onEditStep(1)}
              className="inline-flex items-center gap-1 text-xs font-bold text-primary hover:underline"
            >
              <Edit2 className="w-3 h-3" /> Edit
            </button>
          </div>
          <p className="text-sm font-extrabold text-slate-900">
            Total Weight: {selectedTotals.weightKg.toFixed(1)} kg • Total Volume:{" "}
            {selectedTotals.volumeM3.toFixed(2)} m³
          </p>
          <ul className="space-y-1 text-xs text-slate-700 max-h-36 overflow-y-auto">
            {selectedShipments.map((s) => (
              <li key={s.id} className="truncate">
                <strong>{s.id}</strong> ({s.customerName || "Customer"}) →{" "}
                {s.deliveryCity || s.deliveryAddress}
              </li>
            ))}
          </ul>
        </div>

        {/* B. Route Details */}
        <div className="rounded-2xl border border-slate-200 bg-slate-50/60 p-4 space-y-2">
          <div className="flex items-center justify-between gap-2">
            <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
              <RouteIcon className="w-3.5 h-3.5 text-primary" />
              B. Route Details
            </p>
            <button
              type="button"
              onClick={() => onEditStep(2)}
              className="inline-flex items-center gap-1 text-xs font-bold text-primary hover:underline"
            >
              <Edit2 className="w-3 h-3" /> Edit
            </button>
          </div>
          <p className="text-sm font-extrabold text-slate-900">{routeName}</p>
          <p className="text-xs text-slate-600">
            Origin Warehouse: <strong>{originName}</strong> • {orderedStops.length} stop
            {orderedStops.length === 1 ? "" : "s"}
          </p>
          <p className="text-xs text-slate-600">
            Departure: <strong>{effectiveTargetDate}</strong>
            {routeMode === "create" && departureTime ? ` at ${departureTime}` : ""}
            {routeMetrics?.source === "osrm"
              ? ` • ${formatDistance(routeMetrics.totalDistanceKm)} (${formatDuration(routeMetrics.estimatedDurationMin)})`
              : ""}
          </p>
        </div>

        {/* C. Vehicle Details */}
        <div className="rounded-2xl border border-slate-200 bg-slate-50/60 p-4 space-y-1.5">
          <div className="flex items-center justify-between gap-2">
            <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
              <Truck className="w-3.5 h-3.5 text-emerald-600" />
              C. Vehicle Details
            </p>
            <button
              type="button"
              onClick={() => onEditStep(3)}
              className="inline-flex items-center gap-1 text-xs font-bold text-primary hover:underline"
            >
              <Edit2 className="w-3 h-3" /> Edit
            </button>
          </div>
          <p className="text-sm font-extrabold text-slate-900">
            {selectedVehicle?.registrationNumber} ({String(selectedVehicle?.type || "Truck").replace(/_/g, " ")})
          </p>
          <p className="text-xs text-emerald-700 font-semibold">
            Fits {selectedTotals.weightKg.toFixed(1)} kg / {Number(selectedVehicle?.maxWeightKg || 0)} kg max &amp;{" "}
            {selectedTotals.volumeM3.toFixed(2)} m³ / {Number(selectedVehicle?.maxVolumeM3 || 0)} m³ max
          </p>
        </div>

        {/* D. Driver Details */}
        <div className="rounded-2xl border border-slate-200 bg-slate-50/60 p-4 space-y-1.5">
          <div className="flex items-center justify-between gap-2">
            <p className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
              <UserCheck className="w-3.5 h-3.5 text-violet-600" />
              D. Driver Details
            </p>
            <button
              type="button"
              onClick={() => onEditStep(4)}
              className="inline-flex items-center gap-1 text-xs font-bold text-primary hover:underline"
            >
              <Edit2 className="w-3 h-3" /> Edit
            </button>
          </div>
          <p className="text-sm font-extrabold text-slate-900">{selectedDriver?.name}</p>
          <p className="text-xs text-slate-600">
            Contact: <strong>{selectedDriver?.phone || selectedDriver?.email || "—"}</strong>
          </p>
          <p className="text-xs text-emerald-700 font-semibold inline-flex items-center gap-1">
            <ShieldCheck className="w-3.5 h-3.5" /> Verified &amp; Available
          </p>
        </div>
      </div>
    </div>
  );
}
