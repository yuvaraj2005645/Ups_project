import { useState } from "react";
import {
  Calendar, Clock, CheckCircle2, AlertCircle, Package, MapPin, FileCheck, X
} from "lucide-react";
import { AiBadge } from "./AiBadge";
import { formatStatus } from "../../utils/formatters";

export const DriverDayPlannerModal = ({ isOpen, onClose, dayPlan, loading }) => {
  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-900/60 backdrop-blur-sm animate-fadeIn">
      <div className="bg-white rounded-3xl shadow-2xl border border-slate-100 w-full max-w-3xl max-h-[90dvh] flex flex-col overflow-hidden">
        {/* Header */}
        <div className="p-4 sm:p-6 bg-slate-900 text-white flex items-start justify-between gap-3 border-b border-slate-800 shrink-0">
          <div className="flex items-start gap-3 min-w-0">
            <div className="p-2.5 bg-blue-600 rounded-xl text-white shrink-0">
              <Calendar className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="text-base sm:text-lg font-bold text-white">Driver Daily Route Planner</h3>
                <AiBadge label="Manifest Copilot" />
              </div>
              <p className="text-xs text-slate-300 mt-0.5 break-words">
                Driver: <span className="text-white font-semibold">{dayPlan?.driverName || "Driver"}</span> · {dayPlan?.shiftDate || "Today"}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center text-slate-400 hover:text-white rounded-xl hover:bg-slate-800 transition-colors shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Content body */}
        <div className="p-4 sm:p-6 overflow-y-auto space-y-5 flex-1">
          {loading ? (
            <div className="py-12 flex flex-col items-center justify-center gap-3 text-slate-500">
              <div className="w-8 h-8 border-2 border-primary border-t-transparent rounded-full animate-spin" />
              <p className="text-xs font-semibold">Generating your route &amp; stop schedule...</p>
            </div>
          ) : (
          <>
          {/* Quick Metrics Bar */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="p-3.5 bg-slate-50 border border-slate-200 rounded-2xl text-center">
              <span className="text-[11px] font-semibold text-slate-400 uppercase block">Total Manifest Stops</span>
              <span className="text-2xl font-bold text-slate-900">{dayPlan?.totalStops ?? 0}</span>
            </div>
            <div className="p-3.5 bg-emerald-50 border border-emerald-200 rounded-2xl text-center">
              <span className="text-[11px] font-semibold text-emerald-600 uppercase block">Completed Drops</span>
              <span className="text-2xl font-bold text-emerald-700">{dayPlan?.completedStops ?? 0}</span>
            </div>
            <div className="p-3.5 bg-amber-50 border border-amber-200 rounded-2xl text-center">
              <span className="text-[11px] font-semibold text-amber-600 uppercase block">Pending Remaining</span>
              <span className="text-2xl font-bold text-amber-700">{dayPlan?.pendingStops ?? 0}</span>
            </div>
          </div>

          {/* Schedule Notice if any */}
          {dayPlan?.scheduleNotice && (
            <div className="p-3.5 bg-amber-50 border border-amber-200 rounded-2xl flex items-start gap-3 text-xs text-amber-800">
              <AlertCircle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
              <span>{dayPlan.scheduleNotice}</span>
            </div>
          )}

          {/* Checklist of Deliveries */}
          <div className="space-y-3">
            <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500">
              Planned Stop Sequence & Delivery Windows
            </h4>

            {dayPlan?.stops?.length === 0 ? (
              <div className="p-8 text-center bg-slate-50 border border-dashed border-slate-300 rounded-2xl text-slate-400 text-xs">
                No assigned delivery shipments on your manifest for today.
              </div>
            ) : (
              <div className="space-y-3">
                {dayPlan?.stops?.map((stop, idx) => {
                  const isDelivered = stop.currentStatus === "DELIVERED" || stop.stopStatus === "COMPLETED";
                  return (
                    <div
                      key={stop.shipmentId + "-" + idx}
                      className={`p-4 rounded-2xl border transition-all ${
                        isDelivered
                          ? "bg-slate-50/70 border-slate-200 opacity-80"
                          : "bg-white border-slate-200 hover:border-blue-400 shadow-sm"
                      }`}
                    >
                      <div className="flex flex-wrap items-start justify-between gap-2.5">
                        <div className="flex items-start gap-3 min-w-0 flex-1">
                          <span
                            className={`w-7 h-7 rounded-xl flex items-center justify-center font-bold text-xs shrink-0 ${
                              isDelivered
                                ? "bg-emerald-100 text-emerald-800"
                                : "bg-blue-100 text-blue-800"
                            }`}
                          >
                            {stop.sequence}
                          </span>
                          <div className="min-w-0 flex-1">
                            <div className="flex flex-wrap items-center gap-1.5">
                              <span className="font-bold text-sm text-slate-900 break-words">{stop.customerName}</span>
                              <span className="text-[10px] bg-slate-100 text-slate-600 px-2 py-0.5 rounded font-mono font-semibold shrink-0">
                                {stop.shipmentId}
                              </span>
                            </div>
                            <div className="flex items-center gap-1.5 text-xs text-slate-500 mt-1">
                              <MapPin className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                              <span>{stop.destinationAddress} {stop.city ? `(${stop.city})` : ""}</span>
                            </div>
                          </div>
                        </div>

                        <div className="text-right shrink-0">
                          <span
                            className={`inline-block px-2.5 py-0.5 rounded-full text-[10px] font-bold ${
                              isDelivered
                                ? "bg-emerald-100 text-emerald-800"
                                : "bg-blue-50 text-blue-700 border border-blue-200"
                            }`}
                          >
                            {formatStatus(stop.currentStatus)}
                          </span>
                        </div>
                      </div>

                      {/* Time Window & Proof Requirements */}
                      <div className="mt-3 pt-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-2 text-xs">
                        <div className="flex items-center gap-1.5 text-slate-600">
                          <Clock className="w-3.5 h-3.5 text-blue-600" />
                          <span className="font-medium text-slate-700">Window:</span>
                          <span className="font-semibold text-slate-900">{stop.expectedTimeWindow}</span>
                        </div>

                        {stop.requiredProofItems?.length > 0 && (
                          <div className="flex items-center gap-1.5 text-slate-500 text-[11px]">
                            <FileCheck className="w-3.5 h-3.5 text-emerald-600" />
                            <span>Proof required:</span>
                            <span className="font-medium text-slate-700">
                              {stop.requiredProofItems.join(", ")}
                            </span>
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
          </>
          )}
        </div>

        {/* Footer */}
        <div className="p-4 bg-slate-50 border-t border-slate-200 flex justify-end shrink-0">
          <button
            onClick={onClose}
            className="px-5 py-2.5 bg-slate-900 hover:bg-slate-800 text-white rounded-xl text-xs font-semibold shadow-md transition-all"
          >
            Close Daily Plan
          </button>
        </div>
      </div>
    </div>
  );
};
