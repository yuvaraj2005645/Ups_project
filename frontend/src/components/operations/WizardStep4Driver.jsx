import React, { useState } from "react";
import { Link } from "react-router-dom";
import { CheckCircle2, ChevronDown, ChevronUp, Phone, ShieldAlert, ShieldCheck, Truck, UserCheck } from "lucide-react";

const STATUS_BADGE = {
  Available: "bg-emerald-100 text-emerald-800",
  "On Duty": "bg-amber-100 text-amber-800",
  Assigned: "bg-blue-100 text-blue-800",
  "Not Verified": "bg-rose-100 text-rose-800",
  Unavailable: "bg-slate-200 text-slate-700"
};

export function WizardStep4Driver({
  eligible = [],
  ineligible = [],
  selectedDriverId,
  onSelectDriver,
  vehiclesById = new Map()
}) {
  const [showUnavailable, setShowUnavailable] = useState(eligible.length === 0);

  return (
    <div className="space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-2">
        <div>
          <h2 className="text-base sm:text-lg font-extrabold text-slate-900">
            Choose a Driver
          </h2>
          <p className="text-xs text-slate-500 mt-0.5">
            Select an available and verified driver for this vehicle.
          </p>
        </div>
        <Link
          to="/drivers"
          className="text-xs font-semibold text-primary hover:underline self-start sm:self-auto"
        >
          Open Driver Directory
        </Link>
      </div>

      {eligible.length === 0 ? (
        <div className="rounded-2xl border border-amber-200 bg-amber-50 p-5 text-center space-y-2">
          <ShieldAlert className="w-7 h-7 text-amber-600 mx-auto" />
          <p className="text-sm font-bold text-amber-950">
            No verified, available drivers found for this vehicle
          </p>
          <p className="text-xs text-amber-800 max-w-lg mx-auto">
            Verify pending drivers in Drivers management or check unavailable driver reasons below.
          </p>
        </div>
      ) : (
        <div className="space-y-2.5">
          {eligible.map((d) => {
            const chosen = selectedDriverId === d.id;
            const assignedVeh = d.vehicleId ? vehiclesById.get(d.vehicleId) : null;
            const workloadCount = Array.isArray(d.currentShipmentIds)
              ? d.currentShipmentIds.length
              : 0;

            return (
              <button
                key={d.id}
                type="button"
                onClick={() => onSelectDriver(d.id)}
                className={`w-full text-left rounded-2xl border p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 transition-all ${
                  chosen
                    ? "border-primary bg-blue-50/70 ring-2 ring-primary/20"
                    : "border-slate-200 bg-white hover:border-blue-300"
                }`}
              >
                <div className="flex items-start sm:items-center gap-3 min-w-0">
                  <div
                    className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 border ${
                      chosen
                        ? "bg-primary text-white border-primary"
                        : "bg-emerald-50 text-emerald-700 border-emerald-200"
                    }`}
                  >
                    {chosen ? <CheckCircle2 className="w-5 h-5" /> : <UserCheck className="w-5 h-5" />}
                  </div>

                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-sm font-extrabold text-slate-900">{d.name}</p>
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 text-[10px] font-bold">
                        <ShieldCheck className="w-3 h-3" />
                        Verified
                      </span>
                      {d.recommended && (
                        <span className="px-2 py-0.5 rounded-full bg-blue-100 text-blue-800 text-[10px] font-extrabold">
                          RECOMMENDED
                        </span>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-0.5 text-xs text-slate-600 mt-1">
                      <span className="inline-flex items-center gap-1">
                        <Phone className="w-3 h-3 text-slate-400" />
                        {d.phone || d.email || "No contact listed"}
                      </span>
                      {assignedVeh && (
                        <span className="inline-flex items-center gap-1">
                          <Truck className="w-3 h-3 text-slate-400" />
                          Vehicle: {assignedVeh.registrationNumber}
                        </span>
                      )}
                      <span>Workload: {workloadCount} active shipment{workloadCount === 1 ? "" : "s"}</span>
                    </div>
                  </div>
                </div>

                <span
                  className={`px-2.5 py-1 rounded-full text-[11px] font-bold shrink-0 self-end sm:self-center ${
                    STATUS_BADGE[d.simpleAvailability] || STATUS_BADGE.Available
                  }`}
                >
                  {d.simpleAvailability || "Available"}
                </span>
              </button>
            );
          })}
        </div>
      )}

      {ineligible.length > 0 && (
        <div className="pt-1 border-t border-slate-100">
          <button
            type="button"
            onClick={() => setShowUnavailable((v) => !v)}
            className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-600 hover:text-slate-900 py-1"
          >
            {showUnavailable ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
            View Unavailable Drivers ({ineligible.length})
          </button>

          {showUnavailable && (
            <div className="mt-2 space-y-2">
              {ineligible.map((d) => (
                <div
                  key={d.id}
                  aria-disabled="true"
                  className="rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs opacity-85"
                >
                  <div className="min-w-0">
                    <p className="font-bold text-slate-800">{d.name}</p>
                    <p className="text-[11px] text-rose-700 font-medium mt-0.5">
                      {d.reasons[0]}
                    </p>
                  </div>
                  <span
                    className={`px-2 py-0.5 rounded-full text-[10px] font-bold shrink-0 ${
                      STATUS_BADGE[d.simpleAvailability] || STATUS_BADGE.Unavailable
                    }`}
                  >
                    {d.simpleAvailability || "Unavailable"}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
