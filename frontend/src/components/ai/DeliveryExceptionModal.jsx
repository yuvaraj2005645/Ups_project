import { useState } from "react";
import { AlertTriangle, ShieldAlert, Send, CheckCircle2, RefreshCw, X } from "lucide-react";
import { aiService } from "../../services/aiService";
import { useToast } from "../Toast";
import { AiBadge } from "./AiBadge";

const ISSUE_OPTIONS = [
  { value: "BLOCKED_ROAD", label: "Road Blocked / Traffic Diversion" },
  { value: "CUSTOMER_UNAVAILABLE", label: "Customer Unavailable / Door Locked" },
  { value: "VEHICLE_ISSUE", label: "Vehicle Mechanical / Flat Tire Issue" },
  { value: "DAMAGED_PARCEL", label: "Damaged Packaging / Suspect Goods" },
  { value: "WEATHER", label: "Severe Weather Hazard" },
  { value: "OTHER", label: "Other Operational Obstruction" }
];

export const DeliveryExceptionModal = ({ isOpen, onClose, shipmentId, onExceptionLogged }) => {
  const { success, error: toastError } = useToast();
  const [issueType, setIssueType] = useState("BLOCKED_ROAD");
  const [description, setDescription] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [response, setResponse] = useState(null);

  if (!isOpen) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!description.trim()) {
      toastError("Please provide a description of the issue.");
      return;
    }

    setSubmitting(true);
    try {
      const res = await aiService.reportException({
        shipmentId,
        issueType,
        driverDescription: description
      });
      setResponse(res);
      success("Exception reported and dispatch notified.");
      if (onExceptionLogged) onExceptionLogged();
    } catch (err) {
      toastError(err.response?.data?.message || err.message || "Failed to log exception");
    } finally {
      setSubmitting(false);
    }
  };

  const handleClose = () => {
    setDescription("");
    setResponse(null);
    onClose();
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-900/60 backdrop-blur-sm animate-fadeIn">
      <div className="bg-white rounded-3xl shadow-2xl border border-slate-100 w-full max-w-lg max-h-[90dvh] flex flex-col overflow-hidden">
        {/* Header */}
        <div className="p-4 sm:p-6 bg-slate-900 text-white flex items-start justify-between gap-3 border-b border-slate-800 shrink-0">
          <div className="flex items-start gap-3 min-w-0">
            <div className="p-2.5 bg-amber-500 rounded-xl text-slate-950 font-bold shrink-0">
              <AlertTriangle className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="text-base font-bold text-white">Delivery Exception Assistant</h3>
                <AiBadge label="Safety Advisor" />
              </div>
              <p className="text-xs text-slate-300 mt-0.5 break-words">
                Shipment {shipmentId} · Instant dispatch notification & safety guidance
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={handleClose}
            aria-label="Close modal"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center text-slate-400 hover:text-white rounded-xl hover:bg-slate-800 transition-colors shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Content */}
        <div className="p-4 sm:p-6 space-y-4 overflow-y-auto flex-1">
          {!response ? (
            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label className="text-xs font-semibold text-slate-700 block mb-1">
                  Exception Category
                </label>
                <select
                  value={issueType}
                  onChange={(e) => setIssueType(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-xs font-medium focus:ring-2 focus:ring-blue-500 focus:outline-none"
                >
                  {ISSUE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label className="text-xs font-semibold text-slate-700 block mb-1">
                  Describe the Situation
                </label>
                <textarea
                  rows={4}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="e.g. Access road is blocked by municipal tree cutting. Customer cannot be reached by phone."
                  className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-xs focus:ring-2 focus:ring-blue-500 focus:outline-none resize-none"
                />
              </div>

              <div className="p-3 bg-blue-50 border border-blue-200 rounded-xl text-[11px] text-blue-900 flex items-start gap-2">
                <ShieldAlert className="w-4 h-4 text-blue-600 shrink-0 mt-0.5" />
                <span>
                  Notice: Reporting this incident notifies the central dispatch operations team.
                  Routes will not be automatically altered without dispatcher verification and approval.
                </span>
              </div>

              <div className="flex flex-col-reverse sm:flex-row sm:justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={handleClose}
                  className="px-4 py-2.5 min-h-[42px] rounded-xl text-xs font-semibold text-slate-600 hover:bg-slate-100"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-5 py-2.5 min-h-[42px] bg-amber-500 hover:bg-amber-600 text-slate-950 font-bold rounded-xl text-xs shadow-md transition-all flex items-center justify-center gap-1.5"
                >
                  {submitting ? (
                    <>
                      <RefreshCw className="w-3.5 h-3.5 animate-spin" />
                      Notifying Dispatch...
                    </>
                  ) : (
                    <>
                      <Send className="w-3.5 h-3.5" />
                      Submit & Notify Dispatch
                    </>
                  )}
                </button>
              </div>
            </form>
          ) : (
            <div className="space-y-4">
              <div className="p-4 bg-emerald-50 border border-emerald-200 rounded-2xl flex items-center gap-3">
                <CheckCircle2 className="w-6 h-6 text-emerald-600 shrink-0" />
                <div>
                  <h4 className="text-xs font-bold text-emerald-900">Dispatcher Successfully Notified</h4>
                  <p className="text-[11px] text-emerald-700 break-words">
                    Incident logged under broadcast ID: <span className="font-mono break-all">{response.notificationId}</span>
                  </p>
                </div>
              </div>

              {response.safetyAdvisory && (
                <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-2xl text-xs text-slate-700">
                  <span className="font-bold text-slate-900 block mb-0.5">Safety Advisory:</span>
                  <span>{response.safetyAdvisory}</span>
                </div>
              )}

              <div className="space-y-2">
                <h5 className="text-xs font-bold uppercase tracking-wider text-slate-500">
                  Recommended Safe Next Steps
                </h5>
                <div className="space-y-2">
                  {response.suggestedSafeNextSteps?.map((step, idx) => (
                    <div
                      key={idx}
                      className="p-3 bg-white border border-slate-200 rounded-xl text-xs text-slate-800 flex items-start gap-2.5"
                    >
                      <span className="w-5 h-5 rounded-full bg-blue-100 text-blue-800 font-bold flex items-center justify-center text-[10px] shrink-0 mt-0.5">
                        {idx + 1}
                      </span>
                      <span>{step}</span>
                    </div>
                  ))}
                </div>
              </div>

              <div className="pt-2 flex justify-end">
                <button
                  onClick={handleClose}
                  className="px-5 py-2.5 bg-slate-900 hover:bg-slate-800 text-white font-bold rounded-xl text-xs"
                >
                  Close & Continue Manifest
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
