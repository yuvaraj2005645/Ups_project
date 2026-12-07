import { AlertTriangle, Clock, CheckCircle } from "lucide-react";

export const DelayRiskBadge = ({ riskLevel = "LOW", score = 15, factors = [] }) => {
  const isHigh = riskLevel === "HIGH";
  const isMedium = riskLevel === "MEDIUM";

  return (
    <div
      title={factors?.join("; ") || "Delay risk calculation"}
      className={`inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-[10px] font-bold border whitespace-nowrap shrink-0 transition-colors ${
        isHigh
          ? "bg-red-50 text-red-700 border-red-200"
          : isMedium
          ? "bg-amber-50 text-amber-800 border-amber-200"
          : "bg-emerald-50 text-emerald-700 border-emerald-200"
      }`}
    >
      {isHigh ? (
        <AlertTriangle className="w-3 h-3 text-red-600" />
      ) : isMedium ? (
        <Clock className="w-3 h-3 text-amber-600" />
      ) : (
        <CheckCircle className="w-3 h-3 text-emerald-600" />
      )}
      <span>{riskLevel} Delay Risk</span>
    </div>
  );
};
