import { CheckCircle2, AlertCircle, FileCheck, ShieldCheck } from "lucide-react";
import { AiBadge } from "./AiBadge";

export const SmartPodCheckerCard = ({ checkResult }) => {
  if (!checkResult) return null;

  const score = checkResult.readinessScorePercent ?? 0;
  const isComplete = checkResult.complete;

  return (
    <div
      className={`p-4 rounded-2xl border transition-all ${
        isComplete
          ? "bg-emerald-50/70 border-emerald-200"
          : "bg-amber-50/70 border-amber-300"
      }`}
    >
      <div className="flex flex-wrap items-center justify-between gap-2 pb-2.5 border-b border-slate-200/60 min-w-0">
        <div className="flex items-center gap-2 min-w-0">
          {isComplete ? (
            <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
          ) : (
            <AlertCircle className="w-4 h-4 text-amber-600 shrink-0" />
          )}
          <span className="text-xs font-bold text-slate-900 break-words">Smart POD Completeness Check</span>
        </div>
        <span
          className={`text-[10px] font-bold px-2 py-0.5 rounded-full whitespace-nowrap shrink-0 ${
            isComplete ? "bg-emerald-100 text-emerald-800" : "bg-amber-100 text-amber-900"
          }`}
        >
          {score}% Readiness
        </span>
      </div>

      <div className="mt-2.5 space-y-2">
        {/* Progress meter */}
        <div className="w-full bg-slate-200 rounded-full h-1.5 overflow-hidden">
          <div
            className={`h-full transition-all duration-300 ${
              isComplete ? "bg-emerald-500" : "bg-amber-500"
            }`}
            style={{ width: `${score}%` }}
          />
        </div>

        <p className="text-xs text-slate-700">{checkResult.readinessAssessment}</p>

        {checkResult.missingFields?.length > 0 && (
          <div className="space-y-1 pt-1">
            <span className="text-[11px] font-semibold text-amber-900 block">Missing requirements:</span>
            {checkResult.missingFields.map((f, i) => (
              <div key={i} className="text-[11px] text-amber-800 flex items-center gap-1.5">
                <span className="w-1.5 h-1.5 rounded-full bg-amber-500" />
                <span>{f}</span>
              </div>
            ))}
          </div>
        )}

        <p className="text-[10px] text-slate-400 italic pt-2 border-t border-slate-200/50">
          {checkResult.verificationDisclaimer}
        </p>
      </div>
    </div>
  );
};
