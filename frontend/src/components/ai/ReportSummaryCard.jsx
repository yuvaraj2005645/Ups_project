import { useState, useEffect } from "react";
import { FileText, Sparkles, CheckCircle2, AlertCircle, RefreshCw } from "lucide-react";
import { aiService } from "../../services/aiService";
import { AiBadge } from "./AiBadge";

export const ReportSummaryCard = ({ dateRange = "today" }) => {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    const fetchSummary = async () => {
      setLoading(true);
      try {
        const res = await aiService.getReportSummary({ dateRange });
        if (mounted) setData(res);
      } catch (err) {
        console.error("Failed to load report summary:", err);
      } finally {
        if (mounted) setLoading(false);
      }
    };
    fetchSummary();
    return () => { mounted = false; };
  }, [dateRange]);

  if (loading) {
    return (
      <div className="bg-white p-6 rounded-3xl border border-slate-200 shadow-sm flex items-center justify-center min-h-[160px]">
        <RefreshCw className="w-5 h-5 text-blue-600 animate-spin" />
      </div>
    );
  }

  if (!data) return null;

  return (
    <div className="bg-gradient-to-br from-slate-900 via-slate-900 to-blue-950 text-white rounded-3xl p-6 shadow-xl space-y-4">
      <div className="flex items-center justify-between gap-2 pb-3 border-b border-slate-800">
        <div className="flex items-center gap-2.5">
          <div className="p-2 bg-blue-600/50 rounded-xl text-blue-300">
            <FileText className="w-5 h-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-white">AI Executive Report Summary</h3>
            <span className="text-xs text-slate-400">Date Range: {data.dateRange?.toUpperCase()}</span>
          </div>
        </div>
        <AiBadge label="Executive Synthesis" className="bg-blue-900/60 text-blue-300 border-blue-700" />
      </div>

      <p className="text-xs text-slate-200 leading-relaxed bg-white/5 p-3 rounded-2xl border border-white/10">
        {data.executiveSummary}
      </p>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs">
        {/* Key Highlights */}
        <div className="p-3 bg-white/5 rounded-2xl border border-white/10 space-y-1.5">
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

        {/* Actionable Recommendations */}
        <div className="p-3 bg-white/5 rounded-2xl border border-white/10 space-y-1.5">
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
    </div>
  );
};
