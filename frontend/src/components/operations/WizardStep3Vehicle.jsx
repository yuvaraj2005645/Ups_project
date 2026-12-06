import React, { useState } from "react";
import { Link } from "react-router-dom";
import { AlertTriangle, CheckCircle2, ChevronDown, ChevronUp, Truck } from "lucide-react";

const INELIGIBLE_BADGE_MAP = {
  UNDER_MAINTENANCE: { label: "UNDER MAINTENANCE", cls: "bg-amber-100 text-amber-800" },
  MAINTENANCE: { label: "UNDER MAINTENANCE", cls: "bg-amber-100 text-amber-800" },
  OUT_OF_SERVICE: { label: "UNDER MAINTENANCE", cls: "bg-amber-100 text-amber-800" },
  INACTIVE: { label: "UNDER MAINTENANCE", cls: "bg-slate-200 text-slate-700" },
  ALREADY_ASSIGNED: { label: "ALREADY ASSIGNED", cls: "bg-slate-200 text-slate-700" },
  NOT_SUITABLE: { label: "NOT SUITABLE", cls: "bg-rose-100 text-rose-700" }
};

export function WizardStep3Vehicle({
  eligible = [],
  ineligible = [],
  selectedVehicleId,
  selectedVehicle,
  onSelectVehicle,
  selectedShipmentsCount = 0,
  selectedTotals = { weightKg: 0, volumeM3: 0 }
}) {
  const [expandedVehicleIds, setExpandedVehicleIds] = useState({});
  const [showUnsuitable, setShowUnsuitable] = useState(eligible.length === 0);

  const toggleDetails = (e, id) => {
    e.stopPropagation();
    setExpandedVehicleIds((prev) => ({ ...prev, [id]: !prev[id] }));
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-2">
        <div>
          <h2 className="text-base sm:text-lg font-extrabold text-slate-900">
            Choose a Vehicle
          </h2>
          <p className="text-xs text-slate-500 mt-0.5">
            Select a vehicle that can carry all your selected shipments.
          </p>
        </div>
        <Link
          to="/fleet/new"
          className="text-xs font-semibold text-primary hover:underline self-start sm:self-auto"
        >
          + Register New Vehicle
        </Link>
      </div>

      {/* Small Requirement Summary Strip */}
      <div className="rounded-2xl border border-slate-200 bg-slate-50 px-4 py-2.5 flex flex-wrap items-center gap-x-5 gap-y-1 text-xs text-slate-700">
        <span>
          Selected Shipments: <strong className="text-slate-900">{selectedShipmentsCount}</strong>
        </span>
        <span>
          Required Weight:{" "}
          <strong className="text-slate-900">{selectedTotals.weightKg.toLocaleString()} kg</strong>
        </span>
        <span>
          Required Volume:{" "}
          <strong className="text-slate-900">{selectedTotals.volumeM3.toFixed(2)} m³</strong>
        </span>
        <span>
          Selected Vehicle:{" "}
          <strong className="text-primary">
            {selectedVehicle ? selectedVehicle.registrationNumber : "None selected"}
          </strong>
        </span>
      </div>

      {/* Suitable Vehicle Rows */}
      {eligible.length === 0 ? (
        <div className="rounded-2xl border border-amber-200 bg-amber-50 p-5 text-center space-y-2">
          <AlertTriangle className="w-7 h-7 text-amber-600 mx-auto" />
          <p className="text-sm font-bold text-amber-950">
            No available vehicle can carry all {selectedShipmentsCount} selected shipments
          </p>
          <p className="text-xs text-amber-800 max-w-lg mx-auto">
            Go back to Step 1 to split your shipments into smaller loads, or see why vehicles were unsuitable below.
          </p>
        </div>
      ) : (
        <div className="space-y-2.5">
          {eligible.map((v) => {
            const chosen = selectedVehicleId === v.id;
            const showDetails = Boolean(expandedVehicleIds[v.id]);
            const maxW = Number(v.maxWeightKg || 0);
            const maxV = Number(v.maxVolumeM3 || 0);
            const availW = Math.max(0, maxW - Number(v.currentWeightKg || 0));
            const availV = Math.max(0, maxV - Number(v.currentVolumeM3 || 0));

            return (
              <div
                key={v.id}
                className={`rounded-2xl border transition-all ${
                  chosen
                    ? "border-primary bg-blue-50/70 ring-2 ring-primary/20"
                    : "border-slate-200 bg-white hover:border-blue-300"
                }`}
              >
                <button
                  type="button"
                  onClick={() => onSelectVehicle(v.id)}
                  className="w-full text-left p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                >
                  <div className="flex items-start sm:items-center gap-3 min-w-0">
                    <div
                      className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 border ${
                        chosen
                          ? "bg-primary text-white border-primary"
                          : "bg-emerald-50 text-emerald-700 border-emerald-200"
                      }`}
                    >
                      {chosen ? <CheckCircle2 className="w-5 h-5" /> : <Truck className="w-5 h-5" />}
                    </div>
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="text-sm font-extrabold text-slate-900">
                          {v.registrationNumber}
                        </p>
                        <span className="text-xs text-slate-500">
                          {String(v.type || "Truck").replace(/_/g, " ")}
                        </span>
                      </div>
                      <div className="flex flex-wrap items-center gap-x-4 gap-y-0.5 text-xs text-slate-600 mt-1">
                        <span>
                          Weight: Max {maxW.toLocaleString()} kg • Available{" "}
                          <strong className="text-slate-900">{availW.toLocaleString()} kg</strong>
                        </span>
                        <span>
                          Volume: Max {maxV.toFixed(1)} m³ • Available{" "}
                          <strong className="text-slate-900">{availV.toFixed(2)} m³</strong>
                        </span>
                      </div>
                    </div>
                  </div>

                  <div className="flex items-center gap-2 shrink-0 self-end sm:self-center">
                    <span
                      className={`px-2.5 py-1 rounded-full text-[10px] font-extrabold ${
                        v.recommended
                          ? "bg-emerald-100 text-emerald-800"
                          : "bg-blue-50 text-blue-700"
                      }`}
                    >
                      {v.recommended ? "RECOMMENDED" : "AVAILABLE"}
                    </span>
                  </div>
                </button>

                {/* Optional Progressive Disclosure Capacity Details */}
                <div className="px-4 pb-3 border-t border-slate-100/80 pt-2">
                  <button
                    type="button"
                    onClick={(e) => toggleDetails(e, v.id)}
                    className="inline-flex items-center gap-1 text-[11px] font-semibold text-slate-500 hover:text-slate-800"
                  >
                    {showDetails ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
                    View Capacity Details
                  </button>
                  {showDetails && (
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 mt-2 text-[11px]">
                      <div>
                        <div className="flex justify-between font-semibold text-slate-700 mb-1">
                          <span>
                            After loading: {v.projectedWeightKg.toFixed(1)} / {maxW} kg
                          </span>
                          <span>{v.weightUtilPct}%</span>
                        </div>
                        <div className="h-1.5 rounded-full bg-slate-200 overflow-hidden">
                          <div
                            className={`h-full rounded-full ${
                              v.weightUtilPct > 85 ? "bg-amber-500" : "bg-emerald-500"
                            }`}
                            style={{ width: `${v.weightUtilPct}%` }}
                          />
                        </div>
                      </div>
                      <div>
                        <div className="flex justify-between font-semibold text-slate-700 mb-1">
                          <span>
                            After loading: {v.projectedVolumeM3.toFixed(2)} / {maxV} m³
                          </span>
                          <span>{v.volumeUtilPct}%</span>
                        </div>
                        <div className="h-1.5 rounded-full bg-slate-200 overflow-hidden">
                          <div
                            className={`h-full rounded-full ${
                              v.volumeUtilPct > 85 ? "bg-amber-500" : "bg-blue-500"
                            }`}
                            style={{ width: `${v.volumeUtilPct}%` }}
                          />
                        </div>
                      </div>
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Unavailable / Unsuitable Vehicles */}
      {ineligible.length > 0 && (
        <div className="pt-1 border-t border-slate-100">
          <button
            type="button"
            onClick={() => setShowUnsuitable((s) => !s)}
            className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-600 hover:text-slate-900 py-1"
          >
            {showUnsuitable ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
            View Unsuitable / Unavailable Vehicles ({ineligible.length})
          </button>

          {showUnsuitable && (
            <div className="mt-2 space-y-2">
              {ineligible.map((v) => {
                const badge =
                  INELIGIBLE_BADGE_MAP[v.reasonCategory] || INELIGIBLE_BADGE_MAP.NOT_SUITABLE;
                return (
                  <div
                    key={v.id}
                    aria-disabled="true"
                    className="rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs opacity-85"
                  >
                    <div className="min-w-0">
                      <p className="font-bold text-slate-800">
                        {v.registrationNumber} ({String(v.type || "Truck").replace(/_/g, " ")})
                      </p>
                      <p className="text-[11px] text-rose-700 font-medium mt-0.5">
                        {v.reasons[0]}
                      </p>
                    </div>
                    <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold shrink-0 ${badge.cls}`}>
                      {badge.label}
                    </span>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
