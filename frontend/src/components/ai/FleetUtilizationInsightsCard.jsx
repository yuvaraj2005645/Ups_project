import { useState, useEffect } from "react";
import { Link } from "react-router-dom";
import { Gauge, Truck, ArrowUpRight, ArrowDownRight, RefreshCw } from "lucide-react";
import { aiService } from "../../services/aiService";
import { AiBadge } from "./AiBadge";

export const FleetUtilizationInsightsCard = () => {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    const fetchInsights = async () => {
      try {
        const res = await aiService.getFleetUtilization();
        if (mounted) setData(res);
      } catch (err) {
        console.error("Failed to load fleet utilization insights:", err);
      } finally {
        if (mounted) setLoading(false);
      }
    };
    fetchInsights();
    return () => { mounted = false; };
  }, []);

  if (loading) {
    return (
      <div className="bg-white p-6 rounded-3xl border border-slate-200 shadow-sm flex items-center justify-center min-h-[180px]">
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
            <Gauge className="w-5 h-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-slate-900">Fleet Utilization Insights</h3>
            <span className="text-xs text-slate-400">
              Avg Weight Load: {data.averageFleetWeightUtilization}% · Avg Volume: {data.averageFleetVolumeUtilization}%
            </span>
          </div>
        </div>
        <AiBadge label="Payload Optimization" />
      </div>

      <p className="text-xs text-slate-600 bg-slate-50 p-3 rounded-2xl">
        {data.administrativeRecommendation}
      </p>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs">
        {/* Underutilized Assets */}
        <div className="p-3.5 rounded-2xl bg-slate-50 border border-slate-200 space-y-2">
          <span className="text-[11px] font-bold text-slate-700 uppercase flex items-center gap-1.5">
            <ArrowDownRight className="w-3.5 h-3.5 text-blue-600" />
            Underutilized Assets ({data.underutilizedVehicles?.length || 0})
          </span>
          {data.underutilizedVehicles?.length === 0 ? (
            <p className="text-[11px] text-slate-400">All available vehicles have balanced payload assignments.</p>
          ) : (
            data.underutilizedVehicles.slice(0, 3).map((v) => (
              <div key={v.vehicleId} className="p-2 bg-white rounded-xl border border-slate-200 space-y-1">
                <div className="flex justify-between items-center">
                  <span className="font-bold text-slate-900">{v.registrationNumber}</span>
                  <span className="text-[10px] bg-blue-50 text-blue-700 px-1.5 py-0.2 rounded font-semibold">
                    {v.weightUtilizationPercent}% load
                  </span>
                </div>
                <p className="text-[10px] text-slate-500">{v.suggestion}</p>
              </div>
            ))
          )}
        </div>

        {/* Heavily Loaded Assets */}
        <div className="p-3.5 rounded-2xl bg-amber-50/60 border border-amber-200 space-y-2">
          <span className="text-[11px] font-bold text-amber-900 uppercase flex items-center gap-1.5">
            <ArrowUpRight className="w-3.5 h-3.5 text-amber-600" />
            Near-Capacity Assets ({data.heavilyLoadedVehicles?.length || 0})
          </span>
          {data.heavilyLoadedVehicles?.length === 0 ? (
            <p className="text-[11px] text-amber-800">No vehicles exceed the 85% overload warning threshold.</p>
          ) : (
            data.heavilyLoadedVehicles.slice(0, 3).map((v) => (
              <div key={v.vehicleId} className="p-2 bg-white rounded-xl border border-amber-200 space-y-1">
                <div className="flex justify-between items-center">
                  <span className="font-bold text-slate-900">{v.registrationNumber}</span>
                  <span className="text-[10px] bg-amber-100 text-amber-900 px-1.5 py-0.2 rounded font-semibold">
                    {v.weightUtilizationPercent}% payload
                  </span>
                </div>
                <p className="text-[10px] text-slate-500">{v.suggestion}</p>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
