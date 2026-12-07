export const ProgressBar = ({
  value,
  max,
  label,
  currentValue,
  unit = "",
  showPercent = true,
  size = "md",
  className = ""
}) => {
  const percentage = max ? Math.min(100, Math.max(0, Math.round(value / max * 100))) : Math.min(100, Math.max(0, Math.round(value)));
  let colorClass = "bg-emerald-500";
  if (percentage >= 85) {
    colorClass = "bg-rose-500";
  } else if (percentage >= 70) {
    colorClass = "bg-amber-500";
  }
  const heightClass = {
    sm: "h-1.5",
    md: "h-2.5",
    lg: "h-4"
  }[size];
  return <div className={`w-full min-w-0 ${className}`}>{(label || showPercent || max !== void 0) && <div className="flex flex-wrap justify-between items-center gap-1 text-xs font-medium text-slate-700 mb-1.5 min-w-0">{label && <span className="min-w-0 break-words">{label}</span>}<div className="ml-auto flex items-center space-x-1.5 shrink-0">{max !== void 0 && currentValue !== void 0 && <span className="text-slate-500 font-normal">{currentValue} / {max} {unit}</span>}{showPercent && <span className={`font-semibold ${percentage >= 85 ? "text-rose-600" : percentage >= 70 ? "text-amber-600" : "text-emerald-600"}`}>{percentage}%
              </span>}</div></div>}<div className={`w-full bg-slate-100 rounded-full overflow-hidden ${heightClass}`}><div
    className={`${heightClass} rounded-full transition-all duration-500 ${colorClass}`}
    style={{ width: `${percentage}%` }}
  /></div></div>;
};
