import { useState, useEffect } from "react";
import { Link } from "react-router-dom";
import { AlertTriangle, ChevronRight, ShieldAlert, RefreshCw } from "lucide-react";
import { aiService } from "../../services/aiService";
import { AiBadge } from "./AiBadge";

export const AnomalyDetectionCard = () => {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    const fetchAnomalies = async () => {
      try {
        const res = await aiService.getAnomalies();
        if (mounted) setData(res);
      } catch (err) {
        console.error("Failed to load anomalies:", err);
      } finally {
        if (mounted) setLoading(false);
      }
    };
    fetchAnomalies();
    return () => { mounted = false; };
  }, []);

  if (loading) {
    return (
      <div className="bg-white p-6 rounded-3xl border border-slate-200 shadow-sm flex items-center justify-center min-h-[160px]">
        <RefreshCw className="w-5 h-5 text-blue-600 animate-spin" />
      </div>
    );
  }

  if (!data || data.anomaliesFound === 0) {
    return (
      <div className="bg-white rounded-3xl border border-slate-200 shadow-sm p-6 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <div className="p-2.5 bg-emerald-50 text-emerald-600 rounded-xl">
            <ShieldAlert className="w-5 h-5" />
          </div>
          <div>
            <h4 className="text-xs font-bold text-slate-900">Operational Discrepancy Radar</h4>
            <p className="text-[11px] text-slate-500">Zero unusual route deviations or repeated failure patterns detected.</p>
          </div>
        </div>
        <AiBadge label="Nominal" />
      </div>
    );
  }

  return (
    <div className="bg-white rounded-3xl border border-slate-200 shadow-sm p-6 space-y-4">
      <div className="flex items-center justify-between gap-2 pb-3 border-b border-slate-100">
        <div className="flex items-center gap-2.5">
          <div className="p-2.5 bg-amber-50 text-amber-600 rounded-xl">
            <AlertTriangle className="w-5 h-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-slate-900">Operational Anomaly Radar</h3>
            <span className="text-xs text-slate-400">{data.anomaliesFound} active patterns flagged for review</span>
          </div>
        </div>
        <AiBadge label="Anomaly Detection" />
      </div>

      <div className="space-y-2.5">
        {data.anomalies.map((anom) => (
          <Link
            key={anom.id}
            to={anom.targetUrl}
            className="flex items-center justify-between p-3.5 rounded-2xl border border-slate-200 hover:border-amber-400 hover:bg-amber-50/40 transition-all text-xs group"
          >
            <div className="space-y-1">
              <div className="flex items-center gap-2">
                <span
                  className={`px-2 py-0.5 rounded text-[10px] font-bold ${
                    anom.severity === "CRITICAL"
                      ? "bg-red-100 text-red-800"
                      : "bg-amber-100 text-amber-900"
                  }`}
                >
                  {anom.severity}
                </span>
                <span className="font-bold text-slate-900 group-hover:text-blue-600">
                  {anom.title}
                </span>
              </div>
              <p className="text-[11px] text-slate-600">{anom.description}</p>
              <p className="text-[10px] text-slate-400 font-mono">{anom.evidence}</p>
            </div>
            <ChevronRight className="w-4 h-4 text-slate-400 group-hover:translate-x-1 group-hover:text-blue-600 transition-transform shrink-0" />
          </Link>
        ))}
      </div>
    </div>
  );
};
