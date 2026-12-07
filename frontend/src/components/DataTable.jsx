import { useState, useMemo, useEffect } from "react";
import { ArrowUpDown, ChevronDown, ChevronUp } from "lucide-react";

const useIsMobileViewport = (query = "(max-width: 767px)") => {
  const [isMobile, setIsMobile] = useState(() => {
    if (typeof window === "undefined" || typeof window.matchMedia !== "function") {
      return false;
    }
    return window.matchMedia(query).matches;
  });

  useEffect(() => {
    if (typeof window === "undefined" || typeof window.matchMedia !== "function") {
      return undefined;
    }
    const mql = window.matchMedia(query);
    const onChange = (e) => setIsMobile(e.matches);
    setIsMobile(mql.matches);
    if (typeof mql.addEventListener === "function") {
      mql.addEventListener("change", onChange);
      return () => mql.removeEventListener("change", onChange);
    }
    mql.addListener(onChange);
    return () => mql.removeListener(onChange);
  }, [query]);

  return isMobile;
};

export function DataTable({
  columns,
  data,
  keyField = "id",
  onRowClick,
  isLoading = false,
  emptyMessage = "No records found",
  className = ""
}) {
  const [sortKey, setSortKey] = useState(null);
  const [sortDirection, setSortDirection] = useState("asc");
  const isMobile = useIsMobileViewport();

  const handleSort = (key) => {
    if (sortKey === key) {
      setSortDirection(sortDirection === "asc" ? "desc" : "asc");
    } else {
      setSortKey(key);
      setSortDirection("asc");
    }
  };

  const sortedData = useMemo(() => {
    if (!sortKey) return data;
    return [...data].sort((a, b) => {
      const valA = a[sortKey];
      const valB = b[sortKey];
      if (valA === void 0 || valA === null) return 1;
      if (valB === void 0 || valB === null) return -1;
      if (typeof valA === "number" && typeof valB === "number") {
        return sortDirection === "asc" ? valA - valB : valB - valA;
      }
      const strA = String(valA).toLowerCase();
      const strB = String(valB).toLowerCase();
      if (strA < strB) return sortDirection === "asc" ? -1 : 1;
      if (strA > strB) return sortDirection === "asc" ? 1 : -1;
      return 0;
    });
  }, [data, sortKey, sortDirection]);

  if (isLoading) {
    return (
      <div className="w-full bg-white rounded-xl shadow-sm border border-slate-200 overflow-hidden">
        <div className="p-4 space-y-4 animate-pulse">
          <div className="h-10 bg-slate-100 rounded-lg w-full" />
          {[...Array(5)].map((_, i) => (
            <div key={i} className="h-12 bg-slate-50 rounded-lg w-full" />
          ))}
        </div>
      </div>
    );
  }

  if (isMobile) {
    const actionCol = columns.find(
      (col) => String(col.key).toLowerCase() === "actions" || String(col.header).toLowerCase() === "actions"
    );
    const dataCols = columns.filter((col) => col !== actionCol);
    const primaryCol = dataCols[0];
    const secondaryCols = dataCols.slice(1);
    const sortableCols = dataCols.filter((c) => c.sortable);

    return (
      <div className={`w-full space-y-3 ${className}`}>
        {sortableCols.length > 0 && sortedData.length > 1 && (
          <div className="flex items-center gap-2 overflow-x-auto pb-1">
            <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider shrink-0">
              Sort:
            </span>
            {sortableCols.map((col) => (
              <button
                key={col.key}
                type="button"
                onClick={() => handleSort(col.key)}
                className={`inline-flex items-center gap-1 px-2.5 py-1.5 min-h-[36px] rounded-lg text-xs font-medium border shrink-0 transition-colors ${
                  sortKey === col.key
                    ? "bg-primary/10 border-primary/30 text-primary"
                    : "bg-white border-slate-200 text-slate-600"
                }`}
              >
                <span>{col.header}</span>
                {sortKey === col.key ? (
                  sortDirection === "asc" ? (
                    <ChevronUp className="w-3.5 h-3.5" />
                  ) : (
                    <ChevronDown className="w-3.5 h-3.5" />
                  )
                ) : (
                  <ArrowUpDown className="w-3 h-3 text-slate-400" />
                )}
              </button>
            ))}
          </div>
        )}

        {sortedData.length === 0 ? (
          <div className="w-full bg-white rounded-xl shadow-sm border border-slate-200 py-10 px-4 text-center text-slate-500">
            <p className="font-medium text-slate-600 text-sm">{emptyMessage}</p>
          </div>
        ) : (
          sortedData.map((row, index) => (
            <div
              key={row[keyField] || index}
              onClick={() => onRowClick && onRowClick(row)}
              className={`bg-white rounded-xl border border-slate-200 shadow-sm p-4 space-y-3 ${
                onRowClick ? "cursor-pointer active:bg-blue-50/40" : ""
              }`}
            >
              {primaryCol && (
                <div className="pb-2.5 border-b border-slate-100 flex items-start justify-between gap-2 min-w-0">
                  <div className="min-w-0 flex-1 text-sm font-medium text-slate-900">
                    {primaryCol.render ? primaryCol.render(row, index) : row[primaryCol.key] ?? "-"}
                  </div>
                </div>
              )}

              {secondaryCols.length > 0 && (
                <dl className="grid grid-cols-1 gap-2.5 text-xs">
                  {secondaryCols.map((col) => (
                    <div key={col.key} className="flex items-start justify-between gap-3 min-w-0">
                      <dt className="text-[11px] font-semibold uppercase tracking-wider text-slate-400 shrink-0 pt-0.5">
                        {col.header}
                      </dt>
                      <dd className="text-right text-slate-700 min-w-0 break-words flex justify-end">
                        {col.render ? col.render(row, index) : row[col.key] ?? "-"}
                      </dd>
                    </div>
                  ))}
                </dl>
              )}

              {actionCol && (
                <div
                  onClick={(e) => e.stopPropagation()}
                  className="pt-2.5 border-t border-slate-100 flex flex-wrap items-center justify-end gap-2"
                >
                  {actionCol.render ? actionCol.render(row, index) : null}
                </div>
              )}
            </div>
          ))
        )}
      </div>
    );
  }

  return (
    <div className={`w-full bg-white rounded-xl shadow-sm border border-slate-200 overflow-hidden ${className}`}>
      <div className="overflow-x-auto">
        <table className="w-full text-left border-collapse">
          <thead>
            <tr className="bg-slate-50/80 border-b border-slate-200 text-xs font-semibold text-slate-600 uppercase tracking-wider">
              {columns.map((col) => (
                <th
                  key={col.key}
                  className={`py-3.5 px-3 lg:px-4 select-none ${col.className || ""} ${
                    col.sortable ? "cursor-pointer hover:bg-slate-100 transition-colors" : ""
                  }`}
                  onClick={() => col.sortable && handleSort(col.key)}
                >
                  <div className="flex items-center space-x-1.5">
                    <span>{col.header}</span>
                    {col.sortable && (
                      <span className="text-slate-400">
                        {sortKey === col.key ? (
                          sortDirection === "asc" ? (
                            <ChevronUp className="w-4 h-4 text-primary" />
                          ) : (
                            <ChevronDown className="w-4 h-4 text-primary" />
                          )
                        ) : (
                          <ArrowUpDown className="w-3.5 h-3.5 hover:text-slate-600" />
                        )}
                      </span>
                    )}
                  </div>
                </th>
              ))}
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 text-sm">
            {sortedData.length === 0 ? (
              <tr>
                <td colSpan={columns.length} className="text-center py-12 text-slate-500">
                  <div className="flex flex-col items-center justify-center space-y-2">
                    <p className="font-medium text-slate-600">{emptyMessage}</p>
                  </div>
                </td>
              </tr>
            ) : (
              sortedData.map((row, index) => (
                <tr
                  key={row[keyField] || index}
                  onClick={() => onRowClick && onRowClick(row)}
                  className={`transition-colors ${
                    onRowClick ? "cursor-pointer hover:bg-blue-50/40" : "hover:bg-slate-50/60"
                  }`}
                >
                  {columns.map((col) => (
                    <td key={col.key} className={`py-3.5 px-3 lg:px-4 text-slate-700 ${col.className || ""}`}>
                      {col.render ? col.render(row, index) : row[col.key] ?? "-"}
                    </td>
                  ))}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
