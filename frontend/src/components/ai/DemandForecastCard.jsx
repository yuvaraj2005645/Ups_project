import { useState, useEffect } from "react";
import { TrendingUp, Calendar, AlertCircle, RefreshCw } from "lucide-react";
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, Tooltip, CartesianGrid } from "recharts";
import { aiService } from "../../services/aiService";
import { AiBadge } from "./AiBadge";

export const DemandForecastCard = () => {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    const fetchForecast = async () => {
      try {
        const res = await aiService.getDemandForecast();
        if (mounted) setData(res);
      } catch (err) {
        console.error("Failed to load demand forecast:", err);
      } finally {
        if (mounted) setLoading(false);
      }
    };
    fetchForecast();
    return () => { mounted = false; };
  }, []);

  if (loading) {
    return (
      <div className="bg-white p-6 rounded-3xl border border-slate-200 shadow-sm flex items-center justify-center min-h-[220px]">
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
            <TrendingUp className="w-5 h-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-slate-900">Fleet Demand Forecasting</h3>
            <span className="text-xs text-slate-400">{data.forecastPeriod} · Projected Drop Volume</span>
          </div>
        </div>
        <AiBadge
          label={data.demonstrationForecast ? "Demonstration Forecast" : "Fleet Forecast"}
          prototype={data.demonstrationForecast}
        />
      </div>

      <div className="h-56 w-full">
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={data.projections} margin={{ top: 10, right: 10, left: -20, bottom: 0 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#F1F5F9" />
            <XAxis dataKey="dayOfWeek" stroke="#94A3B8" fontSize={11} tickFormatter={(val) => val.slice(0, 3)} />
            <YAxis stroke="#94A3B8" fontSize={11} />
            <Tooltip
              content={({ active, payload }) => {
                if (active && payload && payload.length) {
                  const p = payload[0].payload;
                  return (
                    <div className="bg-slate-900 text-white p-3 rounded-xl text-xs space-y-1 shadow-lg">
                      <p className="font-bold text-blue-400">{p.dayOfWeek} ({p.date})</p>
                      <p>Projected Drops: <span className="font-bold">{p.projectedShipmentCount}</span></p>
                      <p>Est. Weight: <span className="font-bold">{Math.round(p.projectedWeightKg)} kg</span></p>
                      <p className="text-[10px] text-slate-400">Confidence: {p.confidenceBandLow} - {p.confidenceBandHigh} drops</p>
                    </div>
                  );
                }
                return null;
              }}
            />
            <Bar dataKey="projectedShipmentCount" fill="#2563EB" radius={[6, 6, 0, 0]} />
          </BarChart>
        </ResponsiveContainer>
      </div>

      <div className="p-3 bg-slate-50 border border-slate-200 rounded-2xl text-[11px] text-slate-500 space-y-1">
        <div className="flex items-start gap-1.5">
          <AlertCircle className="w-3.5 h-3.5 text-slate-400 shrink-0 mt-0.5" />
          <span>{data.disclaimer}</span>
        </div>
      </div>
    </div>
  );
};
