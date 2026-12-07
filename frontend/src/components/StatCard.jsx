import { TrendingUp, TrendingDown } from "lucide-react";

const COLOR_STYLES = {
  blue: { bg: "bg-blue-50", text: "text-blue-600" },
  indigo: { bg: "bg-indigo-50", text: "text-indigo-600" },
  emerald: { bg: "bg-emerald-50", text: "text-emerald-600" },
  rose: { bg: "bg-rose-50", text: "text-rose-600" },
  amber: { bg: "bg-amber-50", text: "text-amber-600" },
  purple: { bg: "bg-purple-50", text: "text-purple-600" },
  slate: { bg: "bg-slate-100", text: "text-slate-700" }
};

export const StatCard = ({
  title,
  value,
  icon: Icon,
  color,
  iconBgColor,
  iconColor,
  subtitle,
  trend,
  onClick,
  className = ""
}) => {
  const palette = (color && COLOR_STYLES[color]) || {};
  const resolvedBg = iconBgColor || palette.bg || "bg-blue-50";
  const resolvedIconColor = iconColor || palette.text || "text-primary";

  return (
    <div
      onClick={onClick}
      className={`bg-white rounded-xl p-4 sm:p-5 border border-slate-200 shadow-sm transition-all hover:shadow-md min-w-0 ${
        onClick ? "cursor-pointer hover:border-blue-300" : ""
      } ${className}`}
    >
      <div className="flex items-center justify-between">
        <div className={`p-2.5 sm:p-3 rounded-xl shrink-0 ${resolvedBg} ${resolvedIconColor}`}>
          <Icon className="w-5 h-5 sm:w-6 sm:h-6" />
        </div>
      </div>
      <div className="mt-3 sm:mt-4 min-w-0">
        <h3 className="text-xl sm:text-2xl font-bold text-slate-900 tracking-tight break-words">
          {value}
        </h3>
        <p className="text-sm font-medium text-slate-600 mt-1 break-words">{title}</p>
        {subtitle && (
          <p className="text-[11px] text-slate-400 mt-0.5 truncate" title={subtitle}>
            {subtitle}
          </p>
        )}
      </div>
      {trend && (
        <div className="mt-3 flex flex-wrap items-center gap-x-1.5 gap-y-0.5 text-xs font-medium min-w-0">
          {trend.isPositive !== false ? (
            <span className="text-emerald-600 flex items-center shrink-0">
              <TrendingUp className="w-3.5 h-3.5 mr-1" />
              {trend.value}
            </span>
          ) : (
            <span className="text-rose-600 flex items-center shrink-0">
              <TrendingDown className="w-3.5 h-3.5 mr-1" />
              {trend.value}
            </span>
          )}
          <span className="text-slate-400 truncate">{trend.label || "vs last month"}</span>
        </div>
      )}
    </div>
  );
};
