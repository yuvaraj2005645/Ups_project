import { useState } from "react";
import { X, ShieldCheck, AlertTriangle, CheckCircle2, Loader2 } from "lucide-react";
import { driverService } from "../../services/driverService";
import { useToast } from "../Toast";

const CHECKLIST_FIELDS = [
  { key: "tyresStatus", label: "Tyres & Tread Pressure" },
  { key: "brakesStatus", label: "Brakes & Parking Brake" },
  { key: "headlightsStatus", label: "Headlights & High Beams" },
  { key: "indicatorsStatus", label: "Turn Indicators & Hazard Lights" },
  { key: "fuelLevelStatus", label: "Fuel / Charge Level Sufficient" },
  { key: "mirrorsStatus", label: "Mirrors & Windshield Visibility" },
  { key: "vehicleConditionStatus", label: "Body, Doors & Cargo Restraints" },
  { key: "documentsStatus", label: "RC, Insurance & Permit Documents" },
];

const INITIAL_CHECKS = CHECKLIST_FIELDS.reduce((acc, f) => ({ ...acc, [f.key]: "PASS" }), {});

export const PreTripInspectionModal = ({ isOpen, onClose, route, vehicleId, onSubmitted }) => {
  const { success, error } = useToast();
  const [checks, setChecks] = useState(INITIAL_CHECKS);
  const [notes, setNotes] = useState("");
  const [saving, setSaving] = useState(false);

  if (!isOpen) return null;

  const hasFailed = Object.values(checks).includes("FAILED");

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const result = await driverService.submitInspection({
        routeId: route?.id || null,
        vehicleId: route?.vehicleId || vehicleId || null,
        ...checks,
        notes: notes.trim() || null,
      });
      if (result.overallStatus === "FAILED") {
        error("Inspection Failed", "Dispatch & Admin have been alerted. Route start is blocked until resolved.");
      } else {
        success("Inspection Recorded", "Pre-trip vehicle safety checklist passed.");
      }
      onSubmitted?.(result);
      onClose();
    } catch (err) {
      error("Submission Failed", err.response?.data?.message || "Could not submit pre-trip inspection.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-900/60 backdrop-blur-sm flex items-center justify-center p-3 sm:p-4">
      <div className="bg-white rounded-2xl border border-slate-200 shadow-2xl w-full max-w-xl max-h-[90dvh] flex flex-col overflow-hidden">
        <div className="px-4 sm:px-6 py-4 bg-slate-900 text-white flex items-center justify-between gap-2 shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <ShieldCheck className="w-5 h-5 text-emerald-400 shrink-0" />
            <div className="min-w-0">
              <h2 className="text-sm font-bold truncate">Pre-Trip Vehicle Safety Inspection</h2>
              <p className="text-[11px] text-slate-300 truncate">
                {route ? `Route ${route.name} (${route.id})` : "Assigned Vehicle Check"}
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

        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-4 sm:p-6 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <p className="text-xs text-slate-500">Verify all 8 safety checkpoints before departure.</p>
            <button
              type="button"
              onClick={() => setChecks(INITIAL_CHECKS)}
              className="text-xs font-semibold text-emerald-600 hover:text-emerald-700 py-1 px-2 rounded-lg hover:bg-emerald-50 shrink-0"
            >
              Mark All Pass
            </button>
          </div>

          <div className="space-y-2.5">
            {CHECKLIST_FIELDS.map((item) => (
              <div key={item.key} className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 p-3 rounded-xl border border-slate-200 bg-slate-50/70">
                <span className="text-sm font-medium text-slate-800">{item.label}</span>
                <div className="flex items-center gap-1.5 shrink-0">
                  {[
                    { val: "PASS", label: "Pass", cls: "bg-emerald-600 text-white border-emerald-600" },
                    { val: "NEEDS_ATTENTION", label: "Attention", cls: "bg-amber-500 text-white border-amber-500" },
                    { val: "FAILED", label: "Failed", cls: "bg-rose-600 text-white border-rose-600" },
                  ].map((opt) => {
                    const active = checks[item.key] === opt.val;
                    return (
                      <button
                        key={opt.val}
                        type="button"
                        onClick={() => setChecks((prev) => ({ ...prev, [item.key]: opt.val }))}
                        className={`px-3 py-1.5 min-h-[34px] rounded-lg text-[11px] font-semibold border transition-colors ${
                          active ? opt.cls : "bg-white text-slate-600 border-slate-200 hover:bg-slate-100"
                        }`}
                      >
                        {opt.label}
                      </button>
                    );
                  })}
                </div>
              </div>
            ))}
          </div>

          {hasFailed && (
            <div className="p-3 rounded-xl bg-rose-50 border border-rose-200 flex items-start gap-2.5 text-xs text-rose-800">
              <AlertTriangle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
              <span>
                One or more safety items failed. Submitting this inspection will alert Dispatch & Admin and block starting this route until resolved.
              </span>
            </div>
          )}

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Inspection Remarks / Defects</label>
            <textarea
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Optional notes on tyre wear, oil level, or warning lights..."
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
              disabled={saving}
              className={`px-4 py-2.5 min-h-[40px] text-xs font-semibold text-white rounded-xl flex items-center gap-1.5 ${
                hasFailed ? "bg-rose-600 hover:bg-rose-700" : "bg-emerald-600 hover:bg-emerald-700"
              }`}
            >
              {saving ? <Loader2 className="w-3.5 h-3.5 animate-spin" /> : <CheckCircle2 className="w-3.5 h-3.5" />}
              {saving ? "Saving..." : "Submit Checklist"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
