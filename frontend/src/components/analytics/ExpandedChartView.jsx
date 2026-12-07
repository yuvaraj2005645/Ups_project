import { useState, useEffect, useMemo, useRef, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import {
  ArrowLeft,
  Calendar,
  Download,
  FileSpreadsheet,
  Image as ImageIcon,
  Printer,
  Maximize2,
  Minimize2,
  Search,
  RefreshCw,
  AlertTriangle,
  ExternalLink,
  X,
  Filter
} from "lucide-react";
import {
  ResponsiveContainer,
  LineChart,
  Line,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip
} from "recharts";
import { dashboardService } from "../../services/dashboardService";
import { StatusBadge } from "../StatusBadge";
import { EmptyState } from "../EmptyState";
import { exportAnalyticsCsv, exportChartAsPng, printAnalyticsView } from "../../utils/chartExport";
import { CHART_REGISTRY, DATE_RANGE_OPTIONS, PIE_COLORS } from "./chartRegistry";

const TONE_CLASSES = {
  blue: "bg-blue-50/70 border-blue-200 text-blue-900",
  indigo: "bg-indigo-50/70 border-indigo-200 text-indigo-900",
  emerald: "bg-emerald-50/70 border-emerald-200 text-emerald-900",
  amber: "bg-amber-50/70 border-amber-200 text-amber-900",
  rose: "bg-rose-50/70 border-rose-200 text-rose-900",
  slate: "bg-slate-50 border-slate-200 text-slate-900"
};

const formatDateInput = (date) => date.toISOString().slice(0, 10);

const formatAllOptionLabel = (label = "") => {
  if (!label) return "All";
  if (label.endsWith("Status Filter")) return "All Statuses";
  if (label.endsWith("Status")) return `All ${label}es`;
  if (label.endsWith("y")) return `All ${label.slice(0, -1)}ies`;
  return `All ${label}s`;
};

export const ExpandedChartView = ({
  chartId,
  overview,
  availableDriversList,
  demandForecast,
  initialDateRange = "today",
  onClose
}) => {
  const navigate = useNavigate();
  const chartContainerRef = useRef(null);
  const exportTimerRef = useRef(null);
  const config = CHART_REGISTRY[chartId];

  const resolveInitialRange = () => {
    if (!config?.supportsDateRange) return "all";
    if (config.defaultRange === "half_year") return "half_year";
    if (config.defaultRangeIncludesAll) return "all";
    return initialDateRange || config.defaultRange || "week";
  };

  const todayStr = useMemo(() => formatDateInput(new Date()), []);
  const defaultFromStr = useMemo(() => {
    const d = new Date();
    d.setDate(d.getDate() - 30);
    return formatDateInput(d);
  }, []);

  const [range, setRange] = useState(resolveInitialRange);
  const [customFrom, setCustomFrom] = useState(defaultFromStr);
  const [customTo, setCustomTo] = useState(todayStr);
  const [searchTerm, setSearchTerm] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [categoryFilter, setCategoryFilter] = useState("ALL");
  const [bandFilter, setBandFilter] = useState("ALL");
  const [selectedPoint, setSelectedPoint] = useState(null);
  const [hiddenSeries, setHiddenSeries] = useState({});
  const [isWideMode, setIsWideMode] = useState(false);
  const [exportStatus, setExportStatus] = useState("");

  const fallbackPayload = useMemo(() => {
    if (!config) return null;
    return config.buildFallbackFromOverview({
      overview,
      availableDriversList,
      demandForecast,
      initialRange: resolveInitialRange()
    });
  }, [config, overview, availableDriversList, demandForecast]);

  const [analytics, setAnalytics] = useState(fallbackPayload);
  const [loading, setLoading] = useState(Boolean(config?.usesBackendEndpoint));
  const [error, setError] = useState("");

  // Reset local state when chartId changes
  useEffect(() => {
    if (!config) return;
    setRange(resolveInitialRange());
    setSearchTerm("");
    setDebouncedSearch("");
    setStatusFilter("ALL");
    setCategoryFilter("ALL");
    setBandFilter("ALL");
    setSelectedPoint(null);
    setHiddenSeries({});
    setError("");
    setExportStatus("");
    setAnalytics(
      config.buildFallbackFromOverview({
        overview,
        availableDriversList,
        demandForecast,
        initialRange: resolveInitialRange()
      })
    );
  }, [chartId, initialDateRange]);

  useEffect(() => {
    return () => {
      if (exportTimerRef.current) clearTimeout(exportTimerRef.current);
    };
  }, []);

  // Escape key returns to dashboard seamlessly
  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.key === "Escape") {
        onClose?.();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [onClose]);

  useEffect(() => {
    const timer = setTimeout(() => setDebouncedSearch(searchTerm.trim()), 250);
    return () => clearTimeout(timer);
  }, [searchTerm]);

  const dateValidationError = useMemo(() => {
    if (!config?.supportsDateRange || range !== "custom") return "";
    if (!customFrom || !customTo) return "Please select both Start Date and End Date.";
    if (customFrom > customTo) return "Invalid date range: Start Date cannot be after End Date.";
    return "";
  }, [config, range, customFrom, customTo]);

  const fetchAnalytics = useCallback(async () => {
    if (!config) return;
    if (!config.usesBackendEndpoint) {
      setAnalytics(
        config.buildFallbackFromOverview({ overview, availableDriversList, demandForecast })
      );
      setLoading(false);
      setError("");
      return;
    }

    if (dateValidationError) {
      setError(dateValidationError);
      setLoading(false);
      return;
    }

    setLoading(true);
    setError("");
    try {
      const params = {
        range: config.supportsDateRange ? range : "all",
        ...(config.supportsDateRange && range === "custom" ? { from: customFrom, to: customTo } : {}),
        ...(statusFilter !== "ALL" ? { status: statusFilter } : {}),
        ...(categoryFilter !== "ALL" ? { category: categoryFilter } : {}),
        ...(debouncedSearch ? { search: debouncedSearch } : {})
      };
      const data = await dashboardService.getChartAnalytics(chartId, params);
      setAnalytics(data);
    } catch (err) {
      const msg = err?.response?.data?.message || "Unable to load detailed analytics right now.";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, [
    chartId,
    config,
    range,
    customFrom,
    customTo,
    statusFilter,
    categoryFilter,
    debouncedSearch,
    dateValidationError,
    overview,
    availableDriversList,
    demandForecast
  ]);

  useEffect(() => {
    fetchAnalytics();
  }, [fetchAnalytics]);

  // Apply client-side search for static forecast or Utilization Band filter on vehicles
  const effectiveSeriesData = useMemo(() => {
    const rawSeries = Array.isArray(analytics?.seriesData) ? analytics.seriesData : [];
    return rawSeries.filter((item) => {
      if (config?.supportsBandFilter && bandFilter !== "ALL") {
        const band = item.capacityBand || (
          Number(item.utilization) > 100
            ? "OVERLOADED"
            : Number(item.utilization) >= 85
            ? "NEAR_CAPACITY"
            : Number(item.utilization) < 30
            ? "UNDERUTILIZED"
            : "OPTIMAL"
        );
        if (band !== bandFilter) return false;
      }
      if (!config?.usesBackendEndpoint && debouncedSearch) {
        const needle = debouncedSearch.toLowerCase();
        return (
          String(item.dayOfWeek || "").toLowerCase().includes(needle) ||
          String(item.date || "").toLowerCase().includes(needle)
        );
      }
      return true;
    });
  }, [analytics, config, bandFilter, debouncedSearch]);

  const effectiveSummary = useMemo(() => {
    if (!config?.supportsBandFilter || bandFilter === "ALL") {
      return analytics?.summary || {};
    }
    const count = effectiveSeriesData.length;
    const avg = count
      ? Math.round((effectiveSeriesData.reduce((a, v) => a + (Number(v.utilization) || 0), 0) / count) * 10) / 10
      : 0;
    const max = count ? Math.max(...effectiveSeriesData.map((v) => Number(v.utilization) || 0)) : 0;
    const min = count ? Math.min(...effectiveSeriesData.map((v) => Number(v.utilization) || 0)) : 0;
    return {
      totalVehicles: count,
      avgUtilizationPct: avg,
      highestUtilizationPct: max,
      lowestUtilizationPct: min,
      underutilizedVehicles: effectiveSeriesData.filter((v) => (Number(v.utilization) || 0) < 30).length,
      overloadedVehicles: effectiveSeriesData.filter((v) => (Number(v.utilization) || 0) > 100).length
    };
  }, [analytics, config, bandFilter, effectiveSeriesData]);

  const allRecords = useMemo(() => {
    const raw = Array.isArray(analytics?.records) ? analytics.records : [];
    if (config?.supportsBandFilter && bandFilter !== "ALL") {
      return raw.filter((item) => {
        const band = item.capacityBand || (
          Number(item.utilization) > 100
            ? "OVERLOADED"
            : Number(item.utilization) >= 85
            ? "NEAR_CAPACITY"
            : Number(item.utilization) < 30
            ? "UNDERUTILIZED"
            : "OPTIMAL"
        );
        return band === bandFilter;
      });
    }
    if (!config?.usesBackendEndpoint && debouncedSearch) {
      const needle = debouncedSearch.toLowerCase();
      return raw.filter(
        (item) =>
          String(item.dayOfWeek || "").toLowerCase().includes(needle) ||
          String(item.date || "").toLowerCase().includes(needle)
      );
    }
    return raw;
  }, [analytics, config, bandFilter, debouncedSearch]);

  const filteredDrillRecords = useMemo(() => {
    if (!selectedPoint || !config?.matchRecordToPoint) return allRecords;
    return allRecords.filter((rec) => config.matchRecordToPoint(rec, selectedPoint));
  }, [allRecords, selectedPoint, config]);

  if (!config) {
    return (
      <div className="bg-white rounded-2xl border border-slate-200 p-8 text-center space-y-4">
        <p className="text-sm font-semibold text-slate-700">Selected chart configuration was not found.</p>
        <button
          type="button"
          onClick={onClose}
          className="px-4 py-2 bg-primary text-white rounded-xl text-xs font-semibold"
        >
          Back to Dashboard
        </button>
      </div>
    );
  }

  const summaryCards = config.buildSummaryCards(effectiveSummary, effectiveSeriesData, allRecords, overview);
  const visibleSeries = (config.series || []).filter((s) => !hiddenSeries[s.key]);
  const drillDownFields = selectedPoint && config.getDrillDownFields
    ? config.getDrillDownFields(selectedPoint, filteredDrillRecords)
    : [];

  const toggleSeries = (key) => {
    setHiddenSeries((prev) => {
      const next = { ...prev, [key]: !prev[key] };
      const remaining = (config.series || []).filter((s) => !next[s.key]);
      if (remaining.length === 0) {
        return prev; // keep at least 1 active series visible
      }
      return next;
    });
  };

  const handlePointClick = (dataPoint) => {
    const payload = dataPoint?.payload || dataPoint?.activePayload?.[0]?.payload || dataPoint;
    if (!payload || typeof payload !== "object") return;
    setSelectedPoint((prev) => (prev === payload ? null : payload));
  };

  const handleResetFilters = () => {
    setRange(resolveInitialRange());
    setSearchTerm("");
    setDebouncedSearch("");
    setStatusFilter("ALL");
    setCategoryFilter("ALL");
    setBandFilter("ALL");
    setSelectedPoint(null);
    setError("");
  };

  const hasActiveFilters =
    searchTerm.trim() !== "" ||
    statusFilter !== "ALL" ||
    categoryFilter !== "ALL" ||
    bandFilter !== "ALL" ||
    selectedPoint !== null ||
    (config.supportsDateRange && range === "custom");

  const handleExportCsv = () => {
    const rowsToExport = filteredDrillRecords.length > 0 ? filteredDrillRecords : effectiveSeriesData;
    const colsToExport = filteredDrillRecords.length > 0 ? config.recordColumns : config.seriesColumns;
    const dateStamp = formatDateInput(new Date());
    const ok = exportAnalyticsCsv({
      filename: `fleetops-${chartId}-${dateStamp}.csv`,
      columns: colsToExport,
      rows: rowsToExport
    });
    setExportStatus(ok ? "CSV exported" : "Nothing to export");
    if (exportTimerRef.current) clearTimeout(exportTimerRef.current);
    exportTimerRef.current = setTimeout(() => setExportStatus(""), 2500);
  };

  const handleExportPng = async () => {
    const dateStamp = formatDateInput(new Date());
    const ok = await exportChartAsPng({
      containerEl: chartContainerRef.current,
      title: config.title,
      subtitle: analytics?.resolvedRangeLabel || config.subtitle,
      filename: `fleetops-${chartId}-${dateStamp}.png`
    });
    setExportStatus(ok ? "PNG chart exported" : "Unable to capture chart image");
    if (exportTimerRef.current) clearTimeout(exportTimerRef.current);
    exportTimerRef.current = setTimeout(() => setExportStatus(""), 2500);
  };

  const handlePrint = () => {
    printAnalyticsView();
  };

  const statusOptions = analytics?.availableStatuses?.length
    ? analytics.availableStatuses
    : config.buildFallbackFromOverview({ overview, availableDriversList, demandForecast })?.availableStatuses || [];

  const categoryOptions = analytics?.availableCategories?.length
    ? analytics.availableCategories
    : config.buildFallbackFromOverview({ overview, availableDriversList, demandForecast })?.availableCategories || [];

  const resolveRecordNavPath = (row) => {
    if (!config.recordRoutePrefix) return null;
    const idCol = config.recordColumns?.find((c) => c.isId);
    const idVal = row?.[idCol?.idField || idCol?.key] || row?.id;
    return idVal ? `${config.recordRoutePrefix}/${idVal}` : null;
  };

  const renderChartBody = () => {
    if (error) {
      return (
        <div className="h-[360px] flex flex-col items-center justify-center text-center px-4">
          <div className="w-12 h-12 rounded-2xl bg-rose-50 text-rose-600 flex items-center justify-center mb-3">
            <AlertTriangle className="w-6 h-6" />
          </div>
          <h4 className="text-sm font-bold text-slate-900">Unable to load chart data</h4>
          <p className="text-xs text-slate-500 mt-1 max-w-md">{error}</p>
          <button
            type="button"
            onClick={fetchAnalytics}
            className="mt-4 px-4 py-2 bg-primary hover:bg-primary-dark text-white rounded-xl text-xs font-semibold inline-flex items-center gap-1.5"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            <span>Retry</span>
          </button>
        </div>
      );
    }

    if (!loading && effectiveSeriesData.length === 0) {
      return (
        <div className="h-[360px] flex items-center justify-center">
          <EmptyState
            title="No records match the selected filters"
            description="Adjust your date range, search query, or category filters to inspect FleetOps operational telemetry."
            action={hasActiveFilters ? { label: "Reset Filters", onClick: handleResetFilters } : undefined}
          />
        </div>
      );
    }

    const needsHorizontalScroll =
      config.chartType !== "pie" &&
      config.chartType !== "horizontalBar" &&
      effectiveSeriesData.length > 6;

    const chartHeightClass =
      config.chartType === "horizontalBar"
        ? ""
        : isWideMode
        ? "h-[320px] sm:h-[440px] xl:h-[540px]"
        : "h-[260px] sm:h-[340px] xl:h-[420px]";

    const horizontalBarHeight =
      config.chartType === "horizontalBar"
        ? Math.max(isWideMode ? 360 : 300, Math.min(820, effectiveSeriesData.length * 44))
        : undefined;

    const chartInner = (
      <div
        style={{
          ...(horizontalBarHeight ? { height: `${horizontalBarHeight}px` } : {}),
          minWidth: needsHorizontalScroll ? `${effectiveSeriesData.length * 72}px` : "100%"
        }}
        className={`w-full ${chartHeightClass}`}
      >
        <ResponsiveContainer width="100%" height="100%" minWidth={0}>
          {config.chartType === "line" ? (
            <LineChart
              data={effectiveSeriesData}
              onClick={(state) => {
                if (state?.activePayload?.[0]?.payload) {
                  handlePointClick(state.activePayload[0].payload);
                }
              }}
              margin={{ top: 16, right: 24, left: 4, bottom: 12 }}
            >
              <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
              <XAxis
                dataKey={config.xKey}
                stroke="#64748B"
                fontSize={12}
                tickMargin={8}
              />
              <YAxis
                stroke="#64748B"
                fontSize={12}
                domain={chartId === "route-performance" ? [0, 100] : ["auto", "auto"]}
              />
              <Tooltip
                contentStyle={{
                  backgroundColor: "#0F172A",
                  border: "1px solid #334155",
                  borderRadius: "10px",
                  color: "#fff",
                  fontSize: "12px"
                }}
              />
              {visibleSeries.map((s) => (
                <Line
                  key={s.key}
                  type="monotone"
                  dataKey={s.key}
                  name={s.name}
                  stroke={s.color}
                  strokeWidth={s.strokeWidth || 2.5}
                  dot={{ r: 5, cursor: "pointer" }}
                  activeDot={{
                    r: 8,
                    cursor: "pointer",
                    onClick: (_, payload) => handlePointClick(payload)
                  }}
                />
              ))}
            </LineChart>
          ) : config.chartType === "pie" ? (
            <PieChart>
              <Pie
                data={effectiveSeriesData}
                cx="50%"
                cy="50%"
                innerRadius="42%"
                outerRadius="68%"
                paddingAngle={4}
                dataKey={config.valueKey}
                nameKey={config.nameKey}
                onClick={(entry) => handlePointClick(entry)}
                cursor="pointer"
                label={({ percent }) => (percent >= 0.05 ? `${(percent * 100).toFixed(0)}%` : "")}
                labelLine={false}
              >
                {effectiveSeriesData.map((entry, index) => {
                  const isSelected = selectedPoint?.status === entry.status;
                  return (
                    <Cell
                      key={`expanded-cell-${entry.statusKey || index}`}
                      fill={PIE_COLORS[index % PIE_COLORS.length]}
                      stroke={isSelected ? "#0F172A" : "#FFFFFF"}
                      strokeWidth={isSelected ? 3 : 1.5}
                    />
                  );
                })}
              </Pie>
              <Tooltip
                contentStyle={{
                  backgroundColor: "#0F172A",
                  border: "1px solid #334155",
                  borderRadius: "10px",
                  color: "#fff",
                  fontSize: "12px"
                }}
              />
            </PieChart>
          ) : config.chartType === "horizontalBar" ? (
            <BarChart
              data={effectiveSeriesData}
              layout="vertical"
              onClick={(state) => {
                if (state?.activePayload?.[0]?.payload) {
                  handlePointClick(state.activePayload[0].payload);
                }
              }}
              margin={{ top: 12, right: 16, left: 4, bottom: 12 }}
            >
              <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
              <XAxis type="number" domain={[0, (dataMax) => Math.max(100, Math.ceil(dataMax || 100))]} stroke="#64748B" fontSize={12} unit="%" />
              <YAxis dataKey={config.yKey} type="category" stroke="#475569" fontSize={11} width={92} />
              <Tooltip
                contentStyle={{
                  backgroundColor: "#0F172A",
                  border: "1px solid #334155",
                  borderRadius: "10px",
                  color: "#fff",
                  fontSize: "12px"
                }}
              />
              {visibleSeries.map((s) => (
                <Bar
                  key={s.key}
                  dataKey={s.key}
                  name={s.name}
                  fill={s.color}
                  radius={[0, 6, 6, 0]}
                  cursor="pointer"
                  onClick={(entry) => handlePointClick(entry)}
                />
              ))}
            </BarChart>
          ) : (
            <BarChart
              data={effectiveSeriesData}
              onClick={(state) => {
                if (state?.activePayload?.[0]?.payload) {
                  handlePointClick(state.activePayload[0].payload);
                }
              }}
              margin={{ top: 16, right: 24, left: 4, bottom: 12 }}
            >
              <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" />
              <XAxis dataKey={config.xKey} stroke="#64748B" fontSize={12} tickMargin={8} />
              <YAxis stroke="#64748B" fontSize={12} allowDecimals={false} />
              <Tooltip
                contentStyle={{
                  backgroundColor: "#0F172A",
                  border: "1px solid #334155",
                  borderRadius: "10px",
                  color: "#fff",
                  fontSize: "12px"
                }}
              />
              {visibleSeries.map((s) => (
                <Bar
                  key={s.key}
                  dataKey={s.key}
                  name={s.name}
                  fill={s.color}
                  radius={[6, 6, 0, 0]}
                  cursor="pointer"
                  onClick={(entry) => handlePointClick(entry)}
                />
              ))}
            </BarChart>
          )}
        </ResponsiveContainer>
      </div>
    );

    return (
      <div className="relative">
        {loading && (
          <div className="absolute inset-0 z-10 bg-white/75 backdrop-blur-[1px] flex items-center justify-center rounded-xl">
            <div className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-slate-900 text-white text-xs font-semibold shadow-md">
              <RefreshCw className="w-3.5 h-3.5 animate-spin" />
              <span>Refreshing chart analytics...</span>
            </div>
          </div>
        )}
        <div
          ref={chartContainerRef}
          className={needsHorizontalScroll ? "overflow-x-auto pb-2" : "w-full"}
        >
          {chartInner}
        </div>
      </div>
    );
  };

  return (
    <section
      data-testid="expanded-chart-view"
      aria-label={`${config.title} Expanded Analytics`}
      className={`space-y-6 ${isWideMode ? "max-w-none" : ""}`}
    >
      {/* TOP BAR */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-4 sm:p-5 space-y-4">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div className="flex flex-col sm:flex-row sm:items-start gap-3 min-w-0">
            <button
              type="button"
              onClick={onClose}
              className="no-print inline-flex items-center self-start gap-1.5 px-3.5 py-2 min-h-[40px] rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-xs font-semibold shadow-sm transition-colors shrink-0"
            >
              <ArrowLeft className="w-4 h-4" />
              <span>Back to Dashboard</span>
            </button>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-lg sm:text-xl font-bold text-slate-900 tracking-tight break-words">
                  {config.title}
                </h2>
                {analytics?.resolvedRangeLabel && (
                  <span className="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-blue-50 text-blue-700 border border-blue-200">
                    {analytics.resolvedRangeLabel}
                  </span>
                )}
              </div>
              <p className="text-xs text-slate-500 mt-1">{config.subtitle}</p>
            </div>
          </div>

          <div className="no-print flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={fetchAnalytics}
              disabled={loading}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-semibold text-slate-700 disabled:opacity-50"
              title="Refresh chart analytics"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${loading ? "animate-spin" : ""}`} />
              <span>Refresh</span>
            </button>
            <button
              type="button"
              onClick={() => setIsWideMode((w) => !w)}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-semibold text-slate-700"
              title={isWideMode ? "Standard chart height" : "Expand chart height"}
            >
              {isWideMode ? <Minimize2 className="w-3.5 h-3.5" /> : <Maximize2 className="w-3.5 h-3.5" />}
              <span>{isWideMode ? "Compact" : "Focus"}</span>
            </button>
            <button
              type="button"
              onClick={handleExportPng}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 bg-white hover:bg-blue-50 hover:border-blue-200 hover:text-blue-700 text-xs font-semibold text-slate-700 transition-colors"
            >
              <ImageIcon className="w-3.5 h-3.5" />
              <span>Export PNG</span>
            </button>
            <button
              type="button"
              onClick={handleExportCsv}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 bg-white hover:bg-blue-50 hover:border-blue-200 hover:text-blue-700 text-xs font-semibold text-slate-700 transition-colors"
            >
              <FileSpreadsheet className="w-3.5 h-3.5" />
              <span>Export CSV</span>
            </button>
            <button
              type="button"
              onClick={handlePrint}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-primary hover:bg-primary-dark text-white text-xs font-semibold shadow-sm transition-colors"
            >
              <Printer className="w-3.5 h-3.5" />
              <span>Print Analytics</span>
            </button>
          </div>
        </div>

        {exportStatus && (
          <div className="no-print inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-emerald-50 border border-emerald-200 text-emerald-800 text-xs font-semibold">
            <Download className="w-3.5 h-3.5" />
            <span>{exportStatus}</span>
          </div>
        )}

        {/* CONTEXTUAL FILTERS */}
        <div className="no-print pt-3 border-t border-slate-100 space-y-3">
          {config.supportsDateRange ? (
            <div className="flex flex-wrap items-center gap-2">
              <div className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 mr-1">
                <Calendar className="w-3.5 h-3.5 text-blue-600" />
                <span>Date Range:</span>
              </div>
              <div className="flex flex-wrap gap-1.5">
                {config.defaultRangeIncludesAll && (
                  <button
                    type="button"
                    onClick={() => setRange("all")}
                    className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                      range === "all"
                        ? "bg-primary text-white shadow-sm"
                        : "bg-slate-100 text-slate-600 hover:bg-slate-200"
                    }`}
                  >
                    All Time
                  </button>
                )}
                {DATE_RANGE_OPTIONS.map((opt) => (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => setRange(opt.value)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                      range === opt.value
                        ? "bg-primary text-white shadow-sm"
                        : "bg-slate-100 text-slate-600 hover:bg-slate-200"
                    }`}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>
              {range === "custom" && (
                <div className="flex flex-wrap items-center gap-2 pl-1">
                  <label className="text-xs text-slate-600 flex items-center gap-1.5">
                    <span>From</span>
                    <input
                      type="date"
                      value={customFrom}
                      onChange={(e) => setCustomFrom(e.target.value)}
                      className="px-2.5 py-1.5 rounded-lg border border-slate-300 text-xs bg-white"
                    />
                  </label>
                  <label className="text-xs text-slate-600 flex items-center gap-1.5">
                    <span>To</span>
                    <input
                      type="date"
                      value={customTo}
                      onChange={(e) => setCustomTo(e.target.value)}
                      className="px-2.5 py-1.5 rounded-lg border border-slate-300 text-xs bg-white"
                    />
                  </label>
                </div>
              )}
            </div>
          ) : (
            config.snapshotNote && (
              <p className="text-xs text-slate-500 flex items-center gap-1.5">
                <Filter className="w-3.5 h-3.5 text-blue-600 shrink-0" />
                <span>{config.snapshotNote}</span>
              </p>
            )
          )}

          <div className="flex flex-wrap items-center gap-2.5">
            <div className="relative flex-1 min-w-[220px] max-w-sm">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                placeholder={config.searchPlaceholder || "Search analytics records..."}
                className="w-full pl-8 pr-3 py-2 rounded-xl border border-slate-200 text-xs text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-500/30 focus:border-blue-400"
              />
            </div>

            {config.statusLabel && statusOptions.length > 0 && (
              <select
                aria-label={config.statusLabel}
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
                className="px-3 py-2 rounded-xl border border-slate-200 bg-white text-xs font-medium text-slate-700 focus:outline-none focus:ring-2 focus:ring-blue-500/30"
              >
                <option value="ALL">{formatAllOptionLabel(config.statusLabel)}</option>
                {statusOptions.map((st) => (
                  <option key={st} value={st}>
                    {st.replaceAll("_", " ")}
                  </option>
                ))}
              </select>
            )}

            {config.categoryLabel && categoryOptions.length > 0 && (
              <select
                aria-label={config.categoryLabel}
                value={categoryFilter}
                onChange={(e) => setCategoryFilter(e.target.value)}
                className="px-3 py-2 rounded-xl border border-slate-200 bg-white text-xs font-medium text-slate-700 focus:outline-none focus:ring-2 focus:ring-blue-500/30"
              >
                <option value="ALL">{formatAllOptionLabel(config.categoryLabel)}</option>
                {categoryOptions.map((cat) => (
                  <option key={cat} value={cat}>
                    {cat.replaceAll("_", " ")}
                  </option>
                ))}
              </select>
            )}

            {config.supportsBandFilter && (
              <div className="flex flex-wrap gap-1.5">
                {config.bandOptions.map((b) => (
                  <button
                    key={b.value}
                    type="button"
                    onClick={() => setBandFilter(b.value)}
                    className={`px-2.5 py-1.5 rounded-lg text-xs font-semibold transition-colors ${
                      bandFilter === b.value
                        ? "bg-slate-900 text-white"
                        : "bg-slate-100 text-slate-600 hover:bg-slate-200"
                    }`}
                  >
                    {b.label}
                  </button>
                ))}
              </div>
            )}

            {hasActiveFilters && (
              <button
                type="button"
                onClick={handleResetFilters}
                className="inline-flex items-center gap-1 px-3 py-2 rounded-xl bg-rose-50 text-rose-700 hover:bg-rose-100 text-xs font-semibold transition-colors"
              >
                <X className="w-3.5 h-3.5" />
                <span>Reset Filters</span>
              </button>
            )}
          </div>
        </div>
      </div>

      {/* MAIN EXPANDED CHART */}
      <div className={`bg-white rounded-2xl border border-slate-200 shadow-sm p-4 sm:p-6 space-y-4 ${isWideMode ? "ring-2 ring-blue-500/20" : ""}`}>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="text-sm font-bold text-slate-900">Interactive Chart Visualization</h3>
            <p className="text-xs text-slate-500">
              Hover any data point for exact values or click a data point to inspect its underlying operational records.
            </p>
          </div>

          {config.chartType !== "pie" && config.series?.length > 1 && (
            <div className="no-print flex flex-wrap items-center gap-2">
              {config.series.map((s) => {
                const isHidden = Boolean(hiddenSeries[s.key]);
                return (
                  <button
                    key={s.key}
                    type="button"
                    onClick={() => toggleSeries(s.key)}
                    aria-pressed={!isHidden}
                    className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-xs font-semibold border transition-all ${
                      isHidden
                        ? "bg-slate-50 border-slate-200 text-slate-400 line-through"
                        : "bg-white border-slate-200 text-slate-700 hover:border-slate-300"
                    }`}
                  >
                    <span
                      className="w-2.5 h-2.5 rounded-full"
                      style={{ backgroundColor: isHidden ? "#CBD5E1" : s.color }}
                    />
                    <span>{s.name}</span>
                  </button>
                );
              })}
            </div>
          )}

          {config.chartType === "pie" && effectiveSeriesData.length > 0 && (
            <div className="no-print flex flex-wrap items-center gap-1.5">
              {effectiveSeriesData.map((entry, idx) => {
                const active = selectedPoint?.status === entry.status;
                return (
                  <button
                    key={entry.statusKey || entry.status || idx}
                    type="button"
                    onClick={() => handlePointClick(entry)}
                    className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-xs font-semibold border transition-all ${
                      active
                        ? "bg-slate-900 border-slate-900 text-white"
                        : "bg-white border-slate-200 text-slate-700 hover:border-blue-300"
                    }`}
                  >
                    <span
                      className="w-2.5 h-2.5 rounded-full"
                      style={{ backgroundColor: PIE_COLORS[idx % PIE_COLORS.length] }}
                    />
                    <span>{entry.status}: {entry.count}</span>
                  </button>
                );
              })}
            </div>
          )}
        </div>

        {renderChartBody()}
      </div>

      {/* ANALYTICS SUMMARY METRICS */}
      <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 xl:grid-cols-6 gap-4">
        {summaryCards.map((card) => (
          <div
            key={card.label}
            className={`rounded-2xl border p-4 shadow-sm ${TONE_CLASSES[card.tone] || TONE_CLASSES.slate}`}
          >
            <p className="text-[11px] font-bold uppercase tracking-wider opacity-75">{card.label}</p>
            <p className="text-2xl font-extrabold mt-1.5 tracking-tight break-words">{card.value}</p>
            {card.helper && <p className="text-[11px] opacity-75 mt-1">{card.helper}</p>}
          </div>
        ))}
      </div>

      {/* SELECTED DATA POINT DRILL-DOWN CARD */}
      {selectedPoint && drillDownFields.length > 0 && (
        <div
          data-testid="drilldown-inspector"
          className="bg-blue-50/70 rounded-2xl border border-blue-200 p-5 space-y-4"
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <span className="text-[11px] font-bold uppercase tracking-wider text-blue-700">
                Selected Data Point Drill-Down
              </span>
              <h4 className="text-base font-bold text-slate-900">
                {config.getPointSelectionLabel(selectedPoint)}
              </h4>
            </div>
            <div className="no-print flex items-center gap-2">
              {resolveRecordNavPath(selectedPoint) && (
                <button
                  type="button"
                  onClick={() => navigate(resolveRecordNavPath(selectedPoint))}
                  className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl bg-primary hover:bg-primary-dark text-white text-xs font-semibold"
                >
                  <span>Open Record</span>
                  <ExternalLink className="w-3.5 h-3.5" />
                </button>
              )}
              <button
                type="button"
                onClick={() => setSelectedPoint(null)}
                className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl bg-white border border-blue-200 text-slate-700 hover:bg-slate-50 text-xs font-semibold"
              >
                <X className="w-3.5 h-3.5" />
                <span>Clear Selection</span>
              </button>
            </div>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3">
            {drillDownFields.map((field) => (
              <div key={field.label} className="bg-white rounded-xl border border-blue-100 p-3">
                <span className="text-[10px] font-bold uppercase tracking-wider text-slate-400 block">
                  {field.label}
                </span>
                <span className="text-xs font-bold text-slate-900 mt-1 block break-words">
                  {field.value}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* DETAILED RECORDS TABLE */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="p-5 border-b border-slate-100 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-base font-bold text-slate-900">
              {selectedPoint
                ? `${config.drillDownTitle} — ${config.getPointSelectionLabel(selectedPoint)}`
                : config.drillDownTitle}
            </h3>
            <p className="text-xs text-slate-500">
              Showing {filteredDrillRecords.length} {filteredDrillRecords.length === 1 ? "record" : "records"} matching active analytics filters.
            </p>
          </div>
          {selectedPoint && (
            <button
              type="button"
              onClick={() => setSelectedPoint(null)}
              className="no-print text-xs font-semibold text-blue-600 hover:text-blue-800"
            >
              Show All Matching Records ({allRecords.length})
            </button>
          )}
        </div>

        {filteredDrillRecords.length === 0 ? (
          <div className="p-8 text-center text-xs text-slate-400">
            No underlying operational records matched this selection.
          </div>
        ) : (
          <div className="overflow-x-auto max-h-[420px]">
            <table className="w-full text-left border-collapse">
              <thead className="bg-slate-50 sticky top-0 z-10 border-b border-slate-200">
                <tr>
                  {config.recordColumns.map((col) => (
                    <th
                      key={col.key}
                      className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-slate-500 whitespace-nowrap"
                    >
                      {col.label}
                    </th>
                  ))}
                  {config.recordRoutePrefix && (
                    <th className="no-print px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-slate-500 text-right">
                      Action
                    </th>
                  )}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 text-xs">
                {filteredDrillRecords.map((row, idx) => {
                  const navPath = resolveRecordNavPath(row);
                  return (
                    <tr
                      key={row.id || row.vehicleId || row.driverId || row.routeId || row.date || idx}
                      className="hover:bg-blue-50/30 transition-colors"
                    >
                      {config.recordColumns.map((col) => {
                        const rawVal = row?.[col.key];
                        return (
                          <td key={col.key} className="px-4 py-3 text-slate-700 whitespace-nowrap">
                            {col.isStatus ? (
                              <StatusBadge status={rawVal || "N/A"} />
                            ) : col.isId ? (
                              <span className="font-bold text-slate-900">{rawVal ?? "N/A"}</span>
                            ) : rawVal === null || rawVal === undefined || rawVal === "" ? (
                              <span className="text-slate-400">—</span>
                            ) : (
                              String(rawVal)
                            )}
                          </td>
                        );
                      })}
                      {config.recordRoutePrefix && (
                        <td className="no-print px-4 py-3 text-right whitespace-nowrap">
                          {navPath ? (
                            <button
                              type="button"
                              onClick={() => navigate(navPath)}
                              className="inline-flex items-center gap-1 text-blue-600 hover:text-blue-800 font-semibold"
                            >
                              <span>Inspect</span>
                              <ExternalLink className="w-3 h-3" />
                            </button>
                          ) : null}
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </section>
  );
};
