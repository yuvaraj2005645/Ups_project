import { useState, useEffect } from "react";
import { Link } from "react-router-dom";
import { AlertCircle, AlertTriangle, Truck, Clock, Package, ChevronRight, RefreshCw } from "lucide-react";
import { aiService } from "../../services/aiService";
import { AiBadge } from "./AiBadge";

export const DispatcherWorkloadSummaryCard = () => {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  const fetchSummary = async () => {
    setLoading(true);
    try {
      const res = await aiService.getWorkloadSummary();
      setData(res);
    } catch (err) {
      console.error("Failed to load workload summary:", err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchSummary();
  }, []);

  if (loading) {
    return (
      <div className="bg-white p-6 rounded-3xl border border-slate-200 shadow-sm flex items-center justify-center min-h-[140px]">
        <RefreshCw className="w-5 h-5 text-blue-600 animate-spin" />
      </div>
    );
  }

  if (!data) return null;

  return (
    <div className="bg-white rounded-3xl border border-slate-200 shadow-sm p-6 space-y-4">
      <div className="flex items-center justify-between gap-2 pb-3 border-b border-slate-100">
        <div className="flex items-center gap-2.5">
          <div className="p-2.5 bg-blue-50 text-blue-600 rounded-xl">
            <Clock className="w-5 h-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-slate-900">Dispatcher Operations Copilot</h3>
            <span className="text-xs text-slate-400">Real-time bottleneck radar & actionable items</span>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <AiBadge label="Workload Assistant" />
          <button
            onClick={fetchSummary}
            className="p-1.5 text-slate-400 hover:text-blue-600 hover:bg-slate-100 rounded-lg transition-colors"
            title="Refresh summary"
          >
            <RefreshCw className="w-3.5 h-3.5" />
          </button>
        </div>
      </div>

      <p className="text-xs text-slate-600 bg-slate-50 p-3 rounded-2xl">
        {data.executiveSummary}
      </p>

      {/* 4 Counter Pills */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-center">
        <div className="p-2.5 bg-red-50 border border-red-200 rounded-2xl">
          <span className="text-lg font-bold text-red-700 block">{data.delayedShipmentsCount}</span>
          <span className="text-[10px] text-red-600 font-semibold uppercase">Delayed Drops</span>
        </div>
        <div className="p-2.5 bg-amber-50 border border-amber-200 rounded-2xl">
          <span className="text-lg font-bold text-amber-700 block">{data.unavailableVehiclesCount}</span>
          <span className="text-[10px] text-amber-600 font-semibold uppercase">Maintenance Fleet</span>
        </div>
        <div className="p-2.5 bg-blue-50 border border-blue-200 rounded-2xl">
          <span className="text-lg font-bold text-blue-700 block">{data.unresolvedConflictsCount}</span>
          <span className="text-[10px] text-blue-600 font-semibold uppercase">Unassigned Urgent</span>
        </div>
        <div className="p-2.5 bg-slate-100 border border-slate-200 rounded-2xl">
          <span className="text-lg font-bold text-slate-700 block">{data.incompletePodDeliveriesCount}</span>
          <span className="text-[10px] text-slate-500 font-semibold uppercase">Pending PODs</span>
        </div>
      </div>

      {/* Action Items List */}
      {data.urgentActionItems?.length > 0 && (
        <div className="space-y-2 pt-2">
          <h4 className="text-xs font-bold text-slate-500 uppercase tracking-wider">
            Urgent Dispatch Action Items
          </h4>
          <div className="space-y-2">
            {data.urgentActionItems.slice(0, 4).map((item) => (
              <Link
                key={item.id}
                to={item.targetUrl}
                className="flex items-center justify-between p-3 rounded-2xl border border-slate-200 hover:border-blue-400 hover:bg-blue-50/40 transition-all text-xs group"
              >
                <div className="flex items-center gap-2.5">
                  <span
                    className={`w-2 h-2 rounded-full ${
                      item.severity === "HIGH" ? "bg-red-500" : "bg-amber-500"
                    }`}
                  />
                  <div>
                    <span className="font-bold text-slate-900 group-hover:text-blue-600 block">
                      {item.title}
                    </span>
                    <span className="text-[11px] text-slate-500">{item.description}</span>
                  </div>
                </div>
                <ChevronRight className="w-4 h-4 text-slate-400 group-hover:translate-x-1 group-hover:text-blue-600 transition-transform" />
              </Link>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
