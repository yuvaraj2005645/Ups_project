import { useState, useEffect } from "react";
import { ShieldAlert, AlertTriangle, CheckCircle2, Clock, MapPin, Gauge } from "lucide-react";
import { aiService } from "../../services/aiService";
import { AiBadge } from "./AiBadge";

export const DriverSafetyCard = ({ driverId }) => {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let isMounted = true;
    const fetchAlerts = async () => {
      try {
        const res = await aiService.getDriverSafetyAlerts(driverId);
        if (isMounted) setData(res);
      } catch (err) {
        console.error("Failed to load driver safety alerts:", err);
      } finally {
        if (isMounted) setLoading(false);
      }
    };
    fetchAlerts();
    return () => { isMounted = false; };
  }, [driverId]);

  if (loading || !data) return null;

  const isElevated = data.riskLevel === "ELEVATED_FATIGUE_RISK";
  const isModerate = data.riskLevel === "MODERATE_WORKLOAD";

  return (
    <div
      className={`p-4 sm:p-5 rounded-3xl border transition-all ${
        isElevated
          ? "bg-amber-50/80 border-amber-300 shadow-sm shadow-amber-500/10"
          : isModerate
          ? "bg-blue-50/60 border-blue-200"
          : "bg-white border-slate-200"
      }`}
    >
      <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-200/60">
        <div className="flex items-center gap-2.5 min-w-0">
          <div
            className={`p-2 rounded-xl text-white shrink-0 ${
              isElevated ? "bg-amber-500" : isModerate ? "bg-blue-600" : "bg-emerald-600"
            }`}
          >
            {isElevated ? <AlertTriangle className="w-4 h-4 text-slate-950 font-bold" /> : <ShieldAlert className="w-4 h-4" />}
          </div>
          <div className="min-w-0">
            <h4 className="text-xs font-bold text-slate-900 break-words">Driver Workload & Safety Monitor</h4>
            <span className="text-[10px] text-slate-500 block">
              Shift analysis: {data.plannedStopsCount} stops · {Math.round(data.totalDistanceKm)} km planned
            </span>
          </div>
        </div>
        <AiBadge
          label={isElevated ? "Fatigue Warning" : isModerate ? "Moderate Workload" : "Safe Schedule"}
          prototype={true}
        />
      </div>

      <div className="mt-3.5 space-y-2">
        <div className="text-xs text-slate-700 space-y-1">
          {data.contributingFactors?.map((factor, idx) => (
            <div key={idx} className="flex items-start gap-2">
              <span className="text-blue-500 font-bold">•</span>
              <span>{factor}</span>
            </div>
          ))}
        </div>

        <p className="text-[11px] text-slate-500 italic pt-2 border-t border-slate-200/50">
          {data.advisoryNote}
        </p>
      </div>
    </div>
  );
};
