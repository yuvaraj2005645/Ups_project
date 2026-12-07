import { useState, useEffect } from "react";
import { FileText, Sparkles, CheckCircle2, AlertCircle, RefreshCw } from "lucide-react";
import { aiService } from "../../services/aiService";
import { AiBadge } from "./AiBadge";

export const ReportSummaryCard = ({ dateRange = "today", syncNonce = 0 }) => {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    let mounted = true;
    const fetchSummary = async () => {
      setLoading(true);
      setError(null);
      try {
        const res = await aiService.getReportSummary({ dateRange });
        if (mounted) setData(res);
      } catch (err) {
        console.error("Failed to load report summary:", err);
        if (mounted) {
          setError("Unable to synthesize live executive summary from database metrics.");
        }
      } finally {
        if (mounted) setLoading(false);
      }
    };
    fetchSummary();
    return () => { mounted = false; };
  }, [dateRange, syncNonce]);

  if (loading) {
    return (
      <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center justify-center gap-2 min-h-[120px] text-xs font-medium text-slate-500">
        <RefreshCw className="w-4 h-4 text-blue-600 animate-spin" />
        Generating AI Executive Report Summary...
      </div>
    );
  }

  if (error || !data) {
    return (
      <div className="bg-white p-4 rounded-2xl border border-rose-200 shadow-sm flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5 text-xs text-rose-700 min-w-0">
          <AlertCircle className="w-4 h-4 shrink-0 text-rose-600" />
          <span className="break-words">{error || "Executive report summary unavailable for this window."}</span>
        </div>
        <AiBadge label="Executive Synthesis" />
      </div>
    );
  }

  return (
    <div className="bg-gradient-to-br from-slate-900 via-slate-900 to-blue-950 text-white rounded-2xl p-4 sm:p-5 shadow-sm border border-slate-800 space-y-3.5">
      <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-800/80">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="p-2 bg-blue-600/30 rounded-xl text-blue-300 border border-blue-500/20 shrink-0">
            <FileText className="w-4 h-4" />
          </div>
          <div className="min-w-0">
            <h3 className="text-sm font-bold text-white">AI Executive Report Summary</h3>
            <span className="text-[11px] text-slate-400">Window: {data.dateRange?.toUpperCase() || "ALL"}</span>
          </div>
        </div>
        <AiBadge label="Executive Synthesis" className="bg-blue-900/60 text-blue-200 border-blue-700" />
      </div>

      <p className="text-xs text-slate-200 leading-relaxed bg-white/5 px-3.5 py-2.5 rounded-xl border border-white/10">
        {data.executiveSummary}
      </p>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs">
        <div className="p-3 bg-white/5 rounded-xl border border-white/10 space-y-1.5">
          <span className="text-[11px] font-bold text-emerald-400 uppercase tracking-wider block">
            Operational Highlights
          </span>
          {data.keyHighlights?.map((h, i) => (
            <div key={i} className="flex items-start gap-1.5 text-slate-300 text-[11px]">
              <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400 shrink-0 mt-0.5" />
              <span>{h}</span>
            </div>
          ))}
        </div>

        <div className="p-3 bg-white/5 rounded-xl border border-white/10 space-y-1.5">
          <span className="text-[11px] font-bold text-blue-400 uppercase tracking-wider block">
            Recommended Actions
          </span>
          {data.actionableRecommendations?.map((r, i) => (
            <div key={i} className="flex items-start gap-1.5 text-slate-300 text-[11px]">
              <Sparkles className="w-3.5 h-3.5 text-blue-400 shrink-0 mt-0.5" />
              <span>{r}</span>
            </div>
          ))}
        </div>
      </div>

      {data.dataBasis && (
        <p className="text-[11px] text-slate-400 pt-1">{data.dataBasis}</p>
      )}
    </div>
  );
};
