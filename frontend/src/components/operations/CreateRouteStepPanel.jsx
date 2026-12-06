import React, { useState } from "react";
import {
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  ChevronDown,
  ChevronUp,
  Clock,
  Info,
  Loader2,
  MapPin,
  Navigation,
  Plus,
  Route as RouteIcon,
  SlidersHorizontal,
  Sparkles,
  Trash2
} from "lucide-react";
import { formatDistance, formatDuration } from "../../utils/formatters";
import { hasValidCoords } from "../../utils/routeRouting";

export function CreateRouteConfigFields({
  routeName,
  setRouteName,
  suggestedRouteName,
  routeNameEdited,
  setRouteNameEdited,
  warehouses,
  selectedWarehouseId,
  setSelectedWarehouseId,
  returnWarehouseId,
  setReturnWarehouseId,
  scheduledDate,
  setScheduledDate,
  departureTime,
  setDepartureTime,
  routePriority,
  setRoutePriority,
  routeDescription,
  setRouteDescription,
  todayIso,
  fieldErrors = {},
  persistedDraftRoute,
  orderedStopsCount = 0,
  onOptimizeClick,
  optimizing,
  onRequestSaveDraft,
  savingDraft,
  validationErrors = []
}) {
  const [showMoreOptions, setShowMoreOptions] = useState(false);

  return (
    <div className="space-y-3 rounded-2xl border border-slate-200 bg-slate-50/50 p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-xs font-bold text-slate-700 flex items-center gap-1.5">
          <RouteIcon className="w-3.5 h-3.5 text-primary" />
          New Route Details
        </p>
        {persistedDraftRoute?.id && (
          <span className="px-2.5 py-0.5 rounded-full bg-emerald-100 text-emerald-800 text-[11px] font-bold">
            Saved Draft: {persistedDraftRoute.id}
          </span>
        )}
      </div>

      {/* Essential Fields Only */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
        <div className="sm:col-span-2">
          <div className="flex items-center justify-between mb-1">
            <label htmlFor="create-route-name" className="text-xs font-bold text-slate-700">
              Route Name *
            </label>
            {routeNameEdited && suggestedRouteName && (
              <button
                type="button"
                onClick={() => {
                  setRouteName(suggestedRouteName);
                  setRouteNameEdited(false);
                }}
                className="text-[11px] font-bold text-primary hover:underline"
              >
                Use Suggested Name
              </button>
            )}
          </div>
          <input
            id="create-route-name"
            type="text"
            value={routeName}
            onChange={(e) => {
              setRouteName(e.target.value);
              setRouteNameEdited(true);
            }}
            placeholder={suggestedRouteName || "Auto-generated route name"}
            className={`w-full px-3.5 py-2 rounded-xl border bg-white text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-primary/20 ${
              fieldErrors.routeName ? "border-rose-400" : "border-slate-200 focus:border-primary"
            }`}
          />
          {fieldErrors.routeName && (
            <p className="text-[11px] text-rose-600 font-semibold mt-1">{fieldErrors.routeName}</p>
          )}
        </div>

        <div className="sm:col-span-2">
          <label
            htmlFor="create-origin-warehouse"
            className="text-xs font-bold text-slate-700 mb-1 flex items-center gap-1"
            title="The starting warehouse where parcels will be loaded"
          >
            Origin Warehouse *
            <Info className="w-3 h-3 text-slate-400" />
          </label>
          <select
            id="create-origin-warehouse"
            aria-label="Origin Warehouse"
            value={selectedWarehouseId}
            onChange={(e) => setSelectedWarehouseId(e.target.value)}
            className={`w-full px-3 py-2 rounded-xl border bg-white text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-primary/20 ${
              fieldErrors.originWarehouse ? "border-rose-400" : "border-slate-200 focus:border-primary"
            }`}
          >
            {warehouses.length === 0 ? (
              <option value="">Default Shipment Pickup Origin</option>
            ) : (
              warehouses.map((wh) => {
                const inactive = wh.status && wh.status !== "ACTIVE";
                return (
                  <option key={wh.id} value={wh.id} disabled={inactive}>
                    {wh.name} ({wh.city || wh.address})
                    {inactive ? ` — ${wh.status}` : ""}
                  </option>
                );
              })
            )}
          </select>
          {fieldErrors.originWarehouse && (
            <p className="text-[11px] text-rose-600 font-semibold mt-1">{fieldErrors.originWarehouse}</p>
          )}
        </div>

        <div>
          <label htmlFor="create-scheduled-date" className="block text-xs font-bold text-slate-700 mb-1">
            Scheduled Departure Date *
          </label>
          <input
            id="create-scheduled-date"
            aria-label="Scheduled Departure Date"
            type="date"
            min={todayIso}
            value={scheduledDate}
            onChange={(e) => setScheduledDate(e.target.value)}
            className={`w-full px-3 py-2 rounded-xl border bg-white text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-primary/20 ${
              fieldErrors.scheduledDate ? "border-rose-400" : "border-slate-200 focus:border-primary"
            }`}
          />
          {fieldErrors.scheduledDate && (
            <p className="text-[11px] text-rose-600 font-semibold mt-1">{fieldErrors.scheduledDate}</p>
          )}
        </div>

        <div>
          <label htmlFor="create-departure-time" className="block text-xs font-bold text-slate-700 mb-1">
            Departure Time *
          </label>
          <input
            id="create-departure-time"
            aria-label="Departure Time"
            type="time"
            value={departureTime}
            onChange={(e) => setDepartureTime(e.target.value)}
            className={`w-full px-3 py-2 rounded-xl border bg-white text-xs sm:text-sm focus:outline-none focus:ring-2 focus:ring-primary/20 ${
              fieldErrors.departureTime ? "border-rose-400" : "border-slate-200 focus:border-primary"
            }`}
          />
          {fieldErrors.departureTime && (
            <p className="text-[11px] text-rose-600 font-semibold mt-1">{fieldErrors.departureTime}</p>
          )}
        </div>
      </div>

      {/* Collapsible Progressive Disclosure: More Options */}
      <div className="pt-1 border-t border-slate-200/80">
        <button
          type="button"
          onClick={() => setShowMoreOptions((v) => !v)}
          className="inline-flex items-center gap-1.5 text-xs font-bold text-slate-600 hover:text-slate-900 py-1"
        >
          <SlidersHorizontal className="w-3.5 h-3.5" />
          More Options
          {showMoreOptions ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
        </button>

        {showMoreOptions && (
          <div className="mt-3 pt-3 border-t border-slate-200/70 space-y-3">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label
                  htmlFor="create-return-warehouse"
                  className="text-xs font-bold text-slate-700 mb-1 flex items-center gap-1"
                  title="Optional depot where the driver finishes after the last delivery"
                >
                  Return Warehouse (Optional)
                </label>
                <select
                  id="create-return-warehouse"
                  aria-label="Destination or Return Warehouse"
                  value={returnWarehouseId}
                  onChange={(e) => setReturnWarehouseId(e.target.value)}
                  className={`w-full px-3 py-2 rounded-xl border bg-white text-xs sm:text-sm focus:outline-none focus:border-primary ${
                    fieldErrors.returnWarehouse ? "border-rose-400" : "border-slate-200"
                  }`}
                >
                  <option value="">End at Final Delivery Stop</option>
                  {warehouses.map((wh) => {
                    const inactive = wh.status && wh.status !== "ACTIVE";
                    return (
                      <option key={wh.id} value={wh.id} disabled={inactive}>
                        Return to: {wh.name} ({wh.city || wh.address})
                        {inactive ? ` — ${wh.status}` : ""}
                      </option>
                    );
                  })}
                </select>
                {fieldErrors.returnWarehouse && (
                  <p className="text-[11px] text-rose-600 font-semibold mt-1">{fieldErrors.returnWarehouse}</p>
                )}
              </div>

              <div>
                <label htmlFor="create-route-priority" className="block text-xs font-bold text-slate-700 mb-1">
                  Route Priority
                </label>
                <select
                  id="create-route-priority"
                  aria-label="Route Priority"
                  value={routePriority}
                  onChange={(e) => setRoutePriority(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl border border-slate-200 bg-white text-xs sm:text-sm focus:outline-none focus:border-primary"
                >
                  <option value="LOW">Low</option>
                  <option value="STANDARD">Normal</option>
                  <option value="HIGH">High</option>
                  <option value="URGENT">Urgent</option>
                </select>
              </div>

              <div className="sm:col-span-2">
                <label htmlFor="create-route-description" className="block text-xs font-bold text-slate-700 mb-1">
                  Route Notes (Optional)
                </label>
                <input
                  id="create-route-description"
                  type="text"
                  value={routeDescription}
                  onChange={(e) => setRouteDescription(e.target.value)}
                  placeholder="Optional delivery notes or gate instructions"
                  className="w-full px-3 py-2 rounded-xl border border-slate-200 bg-white text-xs sm:text-sm focus:outline-none focus:border-primary"
                />
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2 pt-1">
              {orderedStopsCount >= 2 && onOptimizeClick && (
                <button
                  type="button"
                  disabled={optimizing}
                  onClick={onOptimizeClick}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 text-white text-xs font-bold"
                >
                  {optimizing ? (
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  ) : (
                    <Sparkles className="w-3.5 h-3.5" />
                  )}
                  {optimizing ? "Checking Best Order..." : "Optimize Stop Order"}
                </button>
              )}

              {onRequestSaveDraft && (
                <button
                  type="button"
                  disabled={validationErrors.length > 0 || savingDraft || Boolean(persistedDraftRoute?.id)}
                  onClick={onRequestSaveDraft}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-slate-300 bg-white hover:bg-slate-50 disabled:opacity-45 text-slate-800 text-xs font-bold"
                >
                  {persistedDraftRoute?.id
                    ? `Saved (${persistedDraftRoute.id})`
                    : savingDraft
                      ? "Saving..."
                      : "Save Planned Route First"}
                </button>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

export function RouteStopSequencePanel({
  originDetails,
  returnWarehouse,
  orderedStops,
  routeMode,
  routeSchedule,
  addableShipments = [],
  onAddShipmentStop,
  onRemoveShipmentStop,
  onMoveStop,
  onLocateStopCoords,
  locatingStopId,
  optimizationPreview,
  onApplyOptimization,
  onDiscardOptimization
}) {
  const [addShipmentId, setAddShipmentId] = useState("");
  const stopScheduleMap = new Map(
    (routeSchedule?.stopSchedules || []).map((st) => [st.shipmentId, st])
  );

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <p className="text-xs font-bold text-slate-800">
            Delivery Stops ({orderedStops.length})
          </p>
          <p className="text-[11px] text-slate-500">
            Stops will be visited in this numbered order starting from {originDetails.name}.
          </p>
        </div>
      </div>

      {/* Review-before-apply Optimization Banner */}
      {optimizationPreview && (
        <div className="rounded-2xl border border-indigo-200 bg-indigo-50/75 p-3.5 space-y-2.5">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div>
              <p className="text-xs font-extrabold text-indigo-950 flex items-center gap-1.5">
                <Sparkles className="w-3.5 h-3.5 text-indigo-600" />
                Suggested Stop Order Ready
              </p>
              <p className="text-[11px] text-indigo-800 mt-0.5">
                Distance changes from <strong>{optimizationPreview.originalDistanceKm} km</strong> to{" "}
                <strong>{optimizationPreview.optimizedDistanceKm} km</strong> (saves{" "}
                <strong>{optimizationPreview.distanceSavedKm} km</strong>).
              </p>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={onApplyOptimization}
                className="px-3 py-1.5 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-bold"
              >
                Apply Suggested Order
              </button>
              <button
                type="button"
                onClick={onDiscardOptimization}
                className="px-2.5 py-1.5 rounded-lg border border-indigo-200 bg-white hover:bg-indigo-100 text-indigo-900 text-xs font-bold"
              >
                Keep Mine
              </button>
            </div>
          </div>
          <ol className="flex flex-wrap items-center gap-1.5 text-[11px] text-indigo-900">
            {optimizationPreview.optimizedStops.map((st, idx) => (
              <li
                key={`${st.shipmentId}-${idx}`}
                className="px-2 py-0.5 rounded-md bg-white border border-indigo-200 font-semibold"
              >
                {idx + 1}. {st.shipmentId || st.city}
              </li>
            ))}
          </ol>
        </div>
      )}

      {/* Simple Numbered List */}
      <div className="space-y-2">
        {orderedStops.map((stop, idx) => {
          const validCoords = hasValidCoords(stop.lat, stop.lng);
          const sched = stopScheduleMap.get(stop.shipmentId);
          const isFinal = !returnWarehouse && idx === orderedStops.length - 1;

          return (
            <div
              key={stop.shipmentId}
              className={`rounded-xl border px-3.5 py-2.5 flex items-start justify-between gap-2 ${
                stop.isExisting
                  ? "border-blue-200 bg-blue-50/40"
                  : "border-slate-200 bg-white"
              }`}
            >
              <div className="flex items-start gap-2.5 min-w-0">
                <span
                  className={`w-6 h-6 rounded-full text-white text-xs font-bold flex items-center justify-center shrink-0 mt-0.5 ${
                    stop.isExisting ? "bg-blue-600" : isFinal ? "bg-rose-600" : "bg-primary"
                  }`}
                >
                  {idx + 1}
                </span>
                <div className="min-w-0 space-y-0.5">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <p className="text-xs font-bold text-slate-900">
                      {stop.shipmentId} • {stop.customerName}
                    </p>
                    {stop.isExisting && (
                      <span className="px-1.5 py-0.5 rounded bg-blue-100 text-blue-800 text-[10px] font-bold">
                        Already on Route
                      </span>
                    )}
                    {isFinal && !stop.isExisting && (
                      <span className="px-1.5 py-0.5 rounded bg-rose-50 text-rose-700 text-[10px] font-bold">
                        Final Stop
                      </span>
                    )}
                  </div>
                  <p className="text-[11px] text-slate-600 break-words">{stop.address}</p>
                  <div className="flex flex-wrap items-center gap-x-3 gap-y-0.5 text-[11px] text-slate-500">
                    {sched && routeSchedule?.source === "osrm" && (
                      <span className="inline-flex items-center gap-1 font-semibold text-slate-700">
                        <Clock className="w-3 h-3" /> Est. Arrival {sched.estimatedArrival}
                      </span>
                    )}
                    {!validCoords && (
                      <span className="inline-flex items-center gap-1 text-amber-800 font-semibold">
                        <AlertTriangle className="w-3 h-3 text-amber-600" />
                        {locatingStopId === stop.shipmentId
                          ? "Resolving address coordinates..."
                          : stop.geocodeFailed
                            ? "Location unavailable — could not verify address on map"
                            : "Missing map location"}
                        <button
                          type="button"
                          disabled={locatingStopId === stop.shipmentId}
                          onClick={() => onLocateStopCoords?.(stop)}
                          className="underline text-primary font-bold ml-1"
                        >
                          {locatingStopId === stop.shipmentId ? "Locating..." : "Locate"}
                        </button>
                      </span>
                    )}
                  </div>
                </div>
              </div>

              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  disabled={idx === 0}
                  onClick={() => onMoveStop(idx, -1)}
                  aria-label={`Move stop ${idx + 1} up`}
                  className="p-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 disabled:opacity-35"
                >
                  <ArrowUp className="w-3.5 h-3.5 text-slate-700" />
                </button>
                <button
                  type="button"
                  disabled={idx === orderedStops.length - 1}
                  onClick={() => onMoveStop(idx, 1)}
                  aria-label={`Move stop ${idx + 1} down`}
                  className="p-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-100 disabled:opacity-35"
                >
                  <ArrowDown className="w-3.5 h-3.5 text-slate-700" />
                </button>
                {routeMode === "create" && orderedStops.length > 1 && (
                  <button
                    type="button"
                    onClick={() => onRemoveShipmentStop?.(stop.shipmentId)}
                    aria-label={`Remove stop ${stop.shipmentId}`}
                    className="p-1.5 rounded-lg border border-rose-200 bg-white hover:bg-rose-50 text-rose-600"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>
            </div>
          );
        })}
      </div>

      {/* Add Eligible Shipment Stop */}
      {routeMode === "create" && addableShipments.length > 0 && (
        <div className="flex flex-wrap items-center gap-2 rounded-xl border border-dashed border-slate-300 bg-slate-50 px-3 py-2">
          <select
            aria-label="Add unassigned shipment stop"
            value={addShipmentId}
            onChange={(e) => setAddShipmentId(e.target.value)}
            className="flex-1 min-w-[200px] px-2.5 py-1.5 rounded-lg border border-slate-200 bg-white text-xs focus:outline-none focus:border-primary"
          >
            <option value="">+ Add another ready shipment...</option>
            {addableShipments.map((s) => (
              <option key={s.id} value={s.id}>
                {s.id} — {s.customerName} ({s.deliveryCity || s.deliveryAddress})
              </option>
            ))}
          </select>
          <button
            type="button"
            disabled={!addShipmentId}
            onClick={() => {
              if (!addShipmentId) return;
              onAddShipmentStop(addShipmentId);
              setAddShipmentId("");
            }}
            className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-primary text-white text-xs font-bold disabled:opacity-40"
          >
            <Plus className="w-3.5 h-3.5" />
            Add Stop
          </button>
        </div>
      )}
    </div>
  );
}

export function RouteThreeMetricStrip({ routeSchedule, osrmLoading = false, stopsCount = 0 }) {
  const isRoadData = routeSchedule?.source === "osrm";
  const hasRoutingWarning = routeSchedule?.source === "straight_line";

  return (
    <div className="space-y-2">
      <div className="grid grid-cols-3 gap-2">
        <div className="rounded-xl border border-slate-200 bg-slate-50 p-2.5">
          <p className="text-[10px] font-bold uppercase text-slate-500 flex items-center gap-1">
            <Navigation className="w-3 h-3 text-primary" />
            Total Distance
          </p>
          <p className="text-sm font-extrabold text-slate-900 mt-0.5">
            {osrmLoading
              ? "Calculating..."
              : isRoadData
                ? formatDistance(routeSchedule.totalDistanceKm)
                : hasRoutingWarning
                  ? "Unavailable"
                  : "—"}
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-slate-50 p-2.5">
          <p className="text-[10px] font-bold uppercase text-slate-500 flex items-center gap-1">
            <Clock className="w-3 h-3 text-primary" />
            Travel Time
          </p>
          <p className="text-sm font-extrabold text-slate-900 mt-0.5">
            {osrmLoading
              ? "Calculating..."
              : isRoadData
                ? formatDuration(routeSchedule.operationalDurationMin)
                : hasRoutingWarning
                  ? "Unavailable"
                  : "—"}
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-slate-50 p-2.5">
          <p className="text-[10px] font-bold uppercase text-slate-500 flex items-center gap-1">
            <MapPin className="w-3 h-3 text-primary" />
            Stops
          </p>
          <p className="text-sm font-extrabold text-slate-900 mt-0.5">{stopsCount}</p>
        </div>
      </div>

      {hasRoutingWarning && (
        <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-[11px] font-semibold text-amber-900 flex items-center gap-2">
          <AlertTriangle className="w-3.5 h-3.5 text-amber-600 shrink-0" />
          <span>
            Road distance and travel time could not be fetched from OSRM. Markers remain accurate and you can retry above or continue safely.
          </span>
        </div>
      )}
    </div>
  );
}
