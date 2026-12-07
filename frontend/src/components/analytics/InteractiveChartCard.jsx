import { Maximize2 } from "lucide-react";

const BADGE_TONES = {
  slate: "bg-slate-100 text-slate-600 border-slate-200/80",
  blue: "bg-blue-50 text-blue-700 border-blue-200/80",
  amber: "bg-amber-50 text-amber-700 border-amber-200/80",
  emerald: "bg-emerald-50 text-emerald-700 border-emerald-200/80",
  indigo: "bg-indigo-50 text-indigo-700 border-indigo-200/80"
};

export const InteractiveChartCard = ({
  chartId,
  title,
  subtitle,
  icon: Icon,
  badge,
  badgeTone = "slate",
  heightClass = "h-[210px]",
  headerRight,
  onSelect,
  children,
  className = "",
  footer
}) => {
  const handleSelect = () => {
    if (typeof onSelect === "function") {
      onSelect(chartId);
    }
  };

  const handleKeyDown = (e) => {
    if (e.key === "Enter" || e.key === " ") {
      if (e.target.closest("a, button, input, select")) {
        return;
      }
      e.preventDefault();
      handleSelect();
    }
  };

  const handleCardClick = (e) => {
    if (e.target.closest("[data-stop-chart-expand='true'], a")) {
      return;
    }
    handleSelect();
  };

  return (
    <div
      role="button"
      tabIndex={0}
      aria-label={`Expand ${title} analytics`}
      data-testid={`chart-card-${chartId}`}
      onClick={handleCardClick}
      onKeyDown={handleKeyDown}
      className={`group bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm hover:border-blue-300 hover:shadow-md transition-all cursor-pointer focus:outline-none focus:ring-2 focus:ring-blue-500/40 flex flex-col min-w-0 ${className}`}
    >
      <div className="flex items-start justify-between gap-2.5 mb-3">
        <div className="flex items-start gap-2 min-w-0">
          {Icon && (
            <div className="p-1.5 rounded-lg bg-blue-50 text-blue-600 shrink-0 mt-0.5 group-hover:bg-blue-600 group-hover:text-white transition-colors">
              <Icon className="w-4 h-4" />
            </div>
          )}
          <div className="min-w-0">
            <h3 className="text-sm font-bold text-slate-900 group-hover:text-blue-700 transition-colors truncate">
              {title}
            </h3>
            {subtitle && (
              <p className="text-[11px] text-slate-500 mt-0.5 line-clamp-1">{subtitle}</p>
            )}
          </div>
        </div>

        <div className="flex items-center gap-1.5 shrink-0">
          {badge && (
            <span
              className={`hidden sm:inline-flex items-center px-2 py-0.5 rounded-md text-[10px] font-semibold border ${
                BADGE_TONES[badgeTone] || BADGE_TONES.slate
              }`}
            >
              {badge}
            </span>
          )}
          {headerRight}
          <button
            type="button"
            data-stop-chart-expand="true"
            onClick={(e) => {
              e.stopPropagation();
              handleSelect();
            }}
            aria-label={`Open ${title} expanded analytics`}
            className="inline-flex items-center gap-1 min-h-[34px] min-w-[34px] sm:min-h-[28px] sm:min-w-0 justify-center px-2 py-1 rounded-lg text-[11px] font-semibold bg-slate-100 text-slate-600 group-hover:bg-blue-50 group-hover:text-blue-700 border border-transparent group-hover:border-blue-200 transition-all"
            title="Expand analytics view"
          >
            <Maximize2 className="w-3.5 h-3.5" />
            <span className="hidden sm:inline">Expand</span>
          </button>
        </div>
      </div>

      <div className={`w-full ${heightClass} min-w-0 overflow-hidden`}>
        {children}
      </div>

      {footer}
    </div>
  );
};
