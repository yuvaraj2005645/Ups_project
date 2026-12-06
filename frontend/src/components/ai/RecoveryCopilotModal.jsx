import { useState, useEffect, useCallback } from "react";
import { Truck, User, ArrowRight, CheckCircle2, ShieldAlert, X, RefreshCw } from "lucide-react";
import { aiService } from "../../services/aiService";
import { useToast } from "../Toast";
import { AiBadge } from "./AiBadge";

export const RecoveryCopilotModal = ({ isOpen, onClose, shipmentId, onActionApplied }) => {
  const { success, error: toastError } = useToast();
  const [loading, setLoading] = useState(false);
  const [data, setData] = useState(null);
  const [applying, setApplying] = useState(false);

  const fetchRecommendations = useCallback(async () => {
    if (!shipmentId) return;
    setLoading(true);
    try {
      const res = await aiService.getRecoveryRecommendations({ shipmentId });
      setData(res);
    } catch (err) {
      toastError(err.response?.data?.message || err.message || "Failed to load recovery actions");
    } finally {
      setLoading(false);
    }
  }, [shipmentId, toastError]);

  useEffect(() => {
    if (isOpen && shipmentId) {
      setData(null);
      fetchRecommendations();
    } else if (!isOpen) {
      setData(null);
    }
  }, [isOpen, shipmentId, fetchRecommendations]);

  const handleApply = async (suggestion) => {
    setApplying(true);
    try {
      await aiService.applyRecoveryAction({
        shipmentId: data.targetEntityId,
        newDriverId: suggestion.targetDriverId !== "DR-PENDING" ? suggestion.targetDriverId : null,
        newVehicleId: suggestion.targetVehicleId,
        remarks: "Approved AI recovery suggestion #" + suggestion.rank + " (" + suggestion.actionType + ")"
      });
      success("Recovery action approved and applied to shipment " + data.targetEntityId);
      if (onActionApplied) onActionApplied();
      onClose();
    } catch (err) {
      toastError(err.response?.data?.message || err.message || "Failed to apply recovery action");
    } finally {
      setApplying(false);
    }
  };

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-900/60 backdrop-blur-sm animate-fadeIn">
      <div className="bg-white rounded-3xl shadow-2xl border border-slate-100 w-full max-w-2xl max-h-[90dvh] flex flex-col overflow-hidden">
        {/* Header */}
        <div className="p-4 sm:p-6 bg-slate-900 text-white flex items-start justify-between gap-3 border-b border-slate-800 shrink-0">
          <div className="flex items-start gap-3 min-w-0">
            <div className="p-2.5 bg-blue-600 rounded-xl text-white shrink-0">
              <Truck className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="text-base font-bold text-white">AI Delivery Recovery Copilot</h3>
                <AiBadge label="Dispatcher Copilot" />
              </div>
              <p className="text-xs text-slate-300 mt-0.5 break-words">
                Target: {shipmentId || "Distressed Consignment"} · Ranked feasible reallocation options
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center text-slate-400 hover:text-white rounded-xl hover:bg-slate-800 shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Body */}
        <div className="p-4 sm:p-6 overflow-y-auto space-y-4 flex-1">
          {!data && !loading && (
            <div className="p-8 text-center space-y-3">
              <p className="text-xs text-slate-600">
                Analyze live fleet availability, spare payload capacity, and nearby routes to generate recovery plans.
              </p>
              <button
                onClick={fetchRecommendations}
                className="px-5 py-2.5 bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold rounded-xl shadow-md transition-all inline-flex items-center gap-2"
              >
                <RefreshCw className="w-4 h-4" />
                Generate Recovery Solutions
              </button>
            </div>
          )}

          {loading && (
            <div className="p-12 text-center space-y-2">
              <RefreshCw className="w-6 h-6 animate-spin text-blue-600 mx-auto" />
              <p className="text-xs text-slate-500">Evaluating fleet payload matrices and candidate drivers...</p>
            </div>
          )}

          {data && (
            <div className="space-y-4">
              <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-2xl text-xs text-slate-800">
                <span className="font-bold text-slate-900 block mb-0.5">Problem Diagnosis:</span>
                <span>{data.issueDescription}</span>
              </div>

              <div className="space-y-3">
                <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500">
                  Ranked Feasible Recovery Options
                </h4>

                {data.rankedSuggestions?.map((s) => (
                  <div
                    key={s.rank}
                    className="p-4 rounded-2xl border border-slate-200 hover:border-blue-400 bg-white shadow-sm space-y-3 transition-all"
                  >
                    <div className="flex flex-wrap items-start justify-between gap-2.5">
                      <div className="flex items-center gap-2.5 min-w-0">
                        <span className="w-6 h-6 rounded-full bg-blue-100 text-blue-800 font-bold text-xs flex items-center justify-center shrink-0">
                          #{s.rank}
                        </span>
                        <div className="min-w-0">
                          <span className="text-xs font-bold text-slate-900 block break-words">
                            {s.actionType.replace(/_/g, " ")}
                          </span>
                          <span className="text-[11px] text-slate-500 block break-words">
                            Vehicle: <strong className="text-slate-700">{s.targetVehicleRegistration}</strong> · Driver: <strong className="text-slate-700">{s.targetDriverName}</strong>
                          </span>
                        </div>
                      </div>

                      {s.estimatedDelayMitigationMin && (
                        <span className="text-[10px] font-bold bg-emerald-50 text-emerald-700 border border-emerald-200 px-2 py-0.5 rounded-full shrink-0">
                          Save ~{s.estimatedDelayMitigationMin} min
                        </span>
                      )}
                    </div>

                    <p className="text-xs text-slate-600 bg-slate-50 p-2.5 rounded-xl">
                      {s.reason}
                    </p>

                    <div className="flex justify-end gap-2 pt-1">
                      <button
                        onClick={() => handleApply(s)}
                        disabled={applying}
                        className="px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-bold shadow-sm transition-all flex items-center gap-1.5"
                      >
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        Approve & Apply Solution
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="p-4 bg-slate-50 border-t border-slate-200 flex justify-end">
          <button
            onClick={onClose}
            className="px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-200/60 rounded-xl"
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
};
