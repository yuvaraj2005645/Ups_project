import { AlertTriangle, ShieldCheck, CheckCircle2 } from "lucide-react";
import { AiBadge } from "./AiBadge";

export const ConflictDetectorBanner = ({ conflictResponse }) => {
  if (!conflictResponse || !conflictResponse.hasConflict) return null;

  const isBlocking = conflictResponse.blocking;

  return (
    <div
      className={`p-4 rounded-2xl border transition-all ${
        isBlocking
          ? "bg-red-50/90 border-red-300 text-red-950"
          : "bg-amber-50/90 border-amber-300 text-amber-950"
      }`}
    >
      <div className="flex flex-wrap items-center justify-between gap-2 pb-2 border-b border-red-200/60 min-w-0">
        <div className="flex items-center gap-2 min-w-0">
          <AlertTriangle className={`w-4 h-4 shrink-0 ${isBlocking ? "text-red-600" : "text-amber-600"}`} />
          <span className="text-xs font-bold break-words">
            {isBlocking ? "Assignment Blocked by Hard Constraints" : "Assignment Scheduling Warnings"}
          </span>
        </div>
        <AiBadge
          label={isBlocking ? "Hard Block" : "Schedule Warning"}
          prototype={true}
        />
      </div>

      <div className="mt-2.5 space-y-2">
        {conflictResponse.conflicts?.map((c, idx) => (
          <div key={idx} className="p-2.5 bg-white/80 rounded-xl text-xs space-y-1 border border-red-100">
            <div className="font-bold text-red-800 flex flex-wrap items-center justify-between gap-2">
              <span>{c.type.replace(/_/g, " ")}</span>
              <span className="text-[10px] uppercase font-bold text-red-600 shrink-0">{c.severity}</span>
            </div>
            <p className="text-slate-700">{c.message}</p>
            {c.suggestedAlternative && (
              <p className="text-[11px] text-blue-700 font-medium">
                Suggestion: {c.suggestedAlternative}
              </p>
            )}
          </div>
        ))}
      </div>
    </div>
  );
};
