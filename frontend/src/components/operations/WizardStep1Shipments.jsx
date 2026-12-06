import React from "react";
import { Link } from "react-router-dom";
import { ChevronDown, ChevronUp, Info, Package, Plus, Search } from "lucide-react";

const PRIORITY_BADGES = {
  URGENT: "bg-rose-100 text-rose-800",
  HIGH: "bg-amber-100 text-amber-800",
  STANDARD: "bg-blue-50 text-blue-700",
  LOW: "bg-slate-100 text-slate-700"
};

export function extractShipmentCity(s) {
  if (s?.deliveryCity) return s.deliveryCity;
  const addr = String(s?.deliveryAddress || "");
  const parts = addr
    .split(",")
    .map((p) => p.trim())
    .filter(Boolean);
  const last = parts.pop() || "";
  return last.replace(/\b\d{6}\b/, "").trim() || "—";
}

export function WizardStep1Shipments({
  eligible = [],
  unavailable = [],
  selectedShipmentIds = [],
  selectedTotals = { weightKg: 0, volumeM3: 0 },
  shipmentSearch,
  setShipmentSearch,
  cityFilter,
  setCityFilter,
  priorityFilter,
  setPriorityFilter,
  cityOptions = [],
  showUnavailableShipments,
  setShowUnavailableShipments,
  onToggleShipment,
  onSelectAllEligible,
  onClearSelection
}) {
  return (
    <div className="space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-start justify-between gap-3">
        <div>
          <h2 className="text-base sm:text-lg font-extrabold text-slate-900">
            Select Shipments
          </h2>
          <p className="text-xs text-slate-500 mt-0.5">
            Choose the shipments you want to send together.
          </p>
        </div>
        <Link
          to="/shipments/new"
          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-50 text-xs font-semibold text-slate-700 self-start sm:self-auto"
        >
          <Plus className="w-3.5 h-3.5" />
          Create Shipment
        </Link>
      </div>

      {/* Compact Selection Summary + Quick Actions */}
      <div className="rounded-2xl border border-blue-200 bg-blue-50/70 px-4 py-3 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-x-5 gap-y-1 text-xs">
          <span>
            Selected:{" "}
            <strong className="text-blue-950">
              {selectedShipmentIds.length} shipment{selectedShipmentIds.length === 1 ? "" : "s"}
            </strong>
          </span>
          <span>
            Total Weight: <strong className="text-blue-950">{selectedTotals.weightKg.toFixed(1)} kg</strong>
          </span>
          <span>
            Total Volume: <strong className="text-blue-950">{selectedTotals.volumeM3.toFixed(2)} m³</strong>
          </span>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onSelectAllEligible}
            disabled={eligible.length === 0}
            className="px-3 py-1.5 rounded-lg bg-white border border-blue-200 hover:bg-blue-100/60 disabled:opacity-45 text-xs font-bold text-blue-900"
          >
            Select All Eligible ({eligible.length})
          </button>
          <button
            type="button"
            onClick={onClearSelection}
            disabled={selectedShipmentIds.length === 0}
            className="px-3 py-1.5 rounded-lg bg-white border border-slate-200 hover:bg-slate-100 disabled:opacity-45 text-xs font-semibold text-slate-700"
          >
            Clear Selection
          </button>
        </div>
      </div>

      {/* Search & Filters */}
      <div className="grid grid-cols-1 sm:grid-cols-12 gap-2.5">
        <div className="sm:col-span-6 relative">
          <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            aria-label="Search shipments"
            value={shipmentSearch}
            onChange={(e) => setShipmentSearch(e.target.value)}
            placeholder="Search by Shipment ID, customer, or city..."
            className="w-full pl-9 pr-3 py-2 rounded-xl border border-slate-200 bg-slate-50 focus:bg-white text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary"
          />
        </div>
        <div className="sm:col-span-3">
          <select
            aria-label="Filter by delivery city"
            value={cityFilter}
            onChange={(e) => setCityFilter(e.target.value)}
            className="w-full px-3 py-2 rounded-xl border border-slate-200 bg-slate-50 focus:bg-white text-xs sm:text-sm focus:outline-none focus:border-primary"
          >
            <option value="">All Delivery Cities</option>
            {cityOptions.map((city) => (
              <option key={city} value={city}>
                {city}
              </option>
            ))}
          </select>
        </div>
        <div className="sm:col-span-3">
          <select
            aria-label="Filter by priority"
            value={priorityFilter}
            onChange={(e) => setPriorityFilter(e.target.value)}
            className="w-full px-3 py-2 rounded-xl border border-slate-200 bg-slate-50 focus:bg-white text-xs sm:text-sm focus:outline-none focus:border-primary"
          >
            <option value="">All Priorities</option>
            <option value="URGENT">Urgent</option>
            <option value="HIGH">High</option>
            <option value="STANDARD">Standard</option>
            <option value="LOW">Low</option>
          </select>
        </div>
      </div>

      {/* Eligible Shipments Table (Desktop/Tablet) + Compact Cards (Mobile) */}
      {eligible.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-slate-50/70 p-6 text-center space-y-2">
          <Package className="w-8 h-8 text-slate-400 mx-auto" />
          <p className="text-sm font-bold text-slate-800">
            No ready shipments match your filter
          </p>
          <p className="text-xs text-slate-500 max-w-md mx-auto">
            Try clearing the filters above, or create a new shipment first.
          </p>
        </div>
      ) : (
        <>
          <div className="hidden md:block rounded-2xl border border-slate-200 overflow-hidden bg-white">
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="bg-slate-50 border-b border-slate-200 text-[11px] font-bold uppercase tracking-wider text-slate-500">
                    <th className="py-2.5 px-3 w-10">
                      <span className="sr-only">Select</span>
                    </th>
                    <th className="py-2.5 px-3">Shipment ID</th>
                    <th className="py-2.5 px-3">Customer Name</th>
                    <th className="py-2.5 px-3">Delivery City</th>
                    <th className="py-2.5 px-3 text-right">Weight</th>
                    <th className="py-2.5 px-3">Priority</th>
                    <th className="py-2.5 px-3">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 text-xs">
                  {eligible.map((s) => {
                    const checked = selectedShipmentIds.includes(s.id);
                    const priority = s.priority || "STANDARD";
                    const city = extractShipmentCity(s);
                    return (
                      <tr
                        key={s.id}
                        onClick={() => onToggleShipment(s.id)}
                        className={`cursor-pointer transition-colors ${
                          checked ? "bg-blue-50/70" : "hover:bg-slate-50"
                        }`}
                      >
                        <td className="py-2.5 px-3" onClick={(e) => e.stopPropagation()}>
                          <input
                            type="checkbox"
                            aria-label={`Select shipment ${s.id}`}
                            checked={checked}
                            onChange={() => onToggleShipment(s.id)}
                            className="h-4 w-4 rounded border-slate-300 text-primary focus:ring-primary"
                          />
                        </td>
                        <td className="py-2.5 px-3 font-bold text-slate-900">
                          {s.trackingNumber || s.id}
                        </td>
                        <td className="py-2.5 px-3 font-medium text-slate-800">
                          {s.customerName || "Customer"}
                        </td>
                        <td className="py-2.5 px-3 text-slate-600">{city}</td>
                        <td className="py-2.5 px-3 text-right font-semibold text-slate-800">
                          {Number(s.weightKg || 0).toFixed(1)} kg
                        </td>
                        <td className="py-2.5 px-3">
                          <span
                            className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                              PRIORITY_BADGES[priority] || PRIORITY_BADGES.STANDARD
                            }`}
                          >
                            {priority}
                          </span>
                        </td>
                        <td className="py-2.5 px-3">
                          <span className="px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 text-[10px] font-bold">
                            Ready
                          </span>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-2.5 md:hidden">
            {eligible.map((s) => {
              const checked = selectedShipmentIds.includes(s.id);
              const priority = s.priority || "STANDARD";
              const city = extractShipmentCity(s);
              return (
                <label
                  key={s.id}
                  className={`cursor-pointer rounded-2xl border p-3.5 flex items-start gap-3 transition-all ${
                    checked
                      ? "border-primary bg-blue-50/70 ring-1 ring-primary/20"
                      : "border-slate-200 bg-white"
                  }`}
                >
                  <input
                    type="checkbox"
                    aria-label={`Select shipment ${s.id} mobile`}
                    checked={checked}
                    onChange={() => onToggleShipment(s.id)}
                    className="mt-1 h-4 w-4 rounded border-slate-300 text-primary"
                  />
                  <div className="min-w-0 flex-1 space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-extrabold text-slate-900">
                        {s.trackingNumber || s.id}
                      </span>
                      <span
                        className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                          PRIORITY_BADGES[priority] || PRIORITY_BADGES.STANDARD
                        }`}
                      >
                        {priority}
                      </span>
                    </div>
                    <p className="text-xs font-semibold text-slate-700 truncate">
                      {s.customerName || "Customer"}
                    </p>
                    <p className="text-[11px] text-slate-500">
                      {city} • {Number(s.weightKg || 0).toFixed(1)} kg • Ready
                    </p>
                  </div>
                </label>
              );
            })}
          </div>
        </>
      )}

      {/* Collapsible Unavailable Shipments */}
      {unavailable.length > 0 && (
        <div className="pt-1 border-t border-slate-100">
          <button
            type="button"
            onClick={() => setShowUnavailableShipments((v) => !v)}
            className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-600 hover:text-slate-900 py-1"
          >
            {showUnavailableShipments ? (
              <ChevronUp className="w-4 h-4" />
            ) : (
              <ChevronDown className="w-4 h-4" />
            )}
            View Unavailable Shipments ({unavailable.length})
          </button>

          {showUnavailableShipments && (
            <div className="mt-2 rounded-2xl border border-slate-200 bg-slate-50/70 divide-y divide-slate-200/70">
              {unavailable.map((s) => (
                <div
                  key={s.id}
                  className="px-3.5 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs"
                >
                  <div className="min-w-0">
                    <p className="font-bold text-slate-700 truncate">
                      {s.trackingNumber || s.id} • {s.customerName || "Customer"}
                    </p>
                    <p className="text-[11px] text-slate-500 flex items-center gap-1">
                      <Info className="w-3 h-3 shrink-0 text-slate-400" />
                      {s.exclusionReason}
                    </p>
                  </div>
                  <span className="px-2 py-0.5 rounded-full bg-slate-200 text-slate-700 text-[10px] font-bold shrink-0">
                    Unavailable
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
