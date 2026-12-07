import { useState, useEffect, useCallback, useMemo } from "react";
import { useNavigate } from "react-router-dom";
import {
  Package,
  Search,
  Eye,
  Play,
  RefreshCw,
  ChevronLeft,
  ChevronRight,
  X,
  Clock,
  CheckCircle2,
  Truck,
  MapPin,
  Calendar,
  Weight,
  User,
  FileText,
  ArrowUpDown,
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { shipmentService } from "../../services/shipmentService";
import { useToast } from "../../components/Toast";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { emitOpsSync, subscribeOpsSync } from "../../utils/opsSync";
import { formatDate, formatWeight, formatVolume, getStatusColor, formatStatus, getDriverAllowedTransitions } from "../../utils/formatters";

const ITEMS_PER_PAGE = 8;

const statuses = ["ALL", "PENDING", "SCHEDULED", "ASSIGNED", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED", "DELAYED", "CANCELLED", "FAILED_DELIVERY", "RETURNED"];
const PRIORITY_RANK = { URGENT: 0, HIGH: 1, NORMAL: 2, MEDIUM: 2, LOW: 3 };

export const MyShipments = () => {
  const navigate = useNavigate();
  const { success, error } = useToast();

  const [shipments, setShipments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [sortBy, setSortBy] = useState("DEFAULT");
  const [page, setPage] = useState(1);
  const [selectedShipment, setSelectedShipment] = useState(null);
  const [history, setHistory] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [updatingId, setUpdatingId] = useState(null);

  const fetchData = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    try {
      const list = await driverService.getMyShipments();
      setShipments(Array.isArray(list) ? list : []);
    } catch (err) {
      if (!silent) {
        error("Error", err.response?.data?.message || "Failed to load shipments.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [error]);

  useEffect(() => {
    fetchData();
    const unsub = subscribeOpsSync(() => fetchData({ silent: true }), null, "/driver/stream");
    return () => unsub();
  }, [fetchData]);

  const openDetails = async (s) => {
    setSelectedShipment(s);
    setHistoryLoading(true);
    try {
      const h = await shipmentService.getHistory(s.id);
      setHistory(h || []);
    } catch {
      setHistory([]);
    } finally {
      setHistoryLoading(false);
    }
  };

  const handleStartDelivery = async (shipment) => {
    const allowed = getDriverAllowedTransitions(shipment.status);
    if (!allowed.includes("IN_TRANSIT")) {
      error("Not Allowed", `Cannot start delivery from status "${formatStatus(shipment.status)}".`);
      return;
    }
    setUpdatingId(shipment.id);
    try {
      await shipmentService.updateStatus(shipment.id, "IN_TRANSIT", "Driver started delivery");
      emitOpsSync("shipment", { id: shipment.id, status: "IN_TRANSIT" });
      success("Started", `Shipment ${shipment.id} is now In Transit.`);
      fetchData({ silent: true });
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not update status.");
    } finally {
      setUpdatingId(null);
    }
  };

  const filtered = useMemo(() => {
    const matching = shipments.filter((s) => {
      const q = search.toLowerCase();
      const matchSearch =
        (s.id || "").toLowerCase().includes(q) ||
        (s.customerName || "").toLowerCase().includes(q) ||
        (s.deliveryAddress || "").toLowerCase().includes(q);
      const matchStatus = statusFilter === "ALL" || s.status === statusFilter;
      return matchSearch && matchStatus;
    });
    if (sortBy === "PRIORITY") {
      return [...matching].sort((a, b) => (PRIORITY_RANK[a.priority] ?? 9) - (PRIORITY_RANK[b.priority] ?? 9));
    }
    if (sortBy === "EXPECTED_DATE") {
      return [...matching].sort((a, b) => {
        const ta = a.expectedDeliveryDate ? new Date(a.expectedDeliveryDate).getTime() : Number.MAX_SAFE_INTEGER;
        const tb = b.expectedDeliveryDate ? new Date(b.expectedDeliveryDate).getTime() : Number.MAX_SAFE_INTEGER;
        return ta - tb;
      });
    }
    return matching;
  }, [shipments, search, statusFilter, sortBy]);

  if (loading) return <LoadingSpinner fullPage message="Loading your shipments..." />;

  // Stats
  const total = shipments.length;
  const pending = shipments.filter(s => ["PENDING", "SCHEDULED", "ASSIGNED"].includes(s.status)).length;
  const inTransit = shipments.filter(s => s.status === "IN_TRANSIT" || s.status === "OUT_FOR_DELIVERY").length;
  const completed = shipments.filter(s => s.status === "DELIVERED").length;

  const totalPages = Math.ceil(filtered.length / ITEMS_PER_PAGE);
  const paginated = filtered.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      {/* Header */}
      <div>
        <h2 className="text-xl font-bold text-slate-900 tracking-tight">My Shipments</h2>
        <p className="text-xs text-slate-500 mt-0.5">View and manage all shipments assigned to you.</p>
      </div>

      {/* Stats Cards */}
      <div className="grid grid-cols-1 min-[360px]:grid-cols-2 sm:grid-cols-4 gap-3 sm:gap-4">
        {[
          { label: "Total Assigned", value: total, icon: Package, bg: "bg-blue-50", color: "text-blue-600" },
          { label: "Pending", value: pending, icon: Clock, bg: "bg-amber-50", color: "text-amber-600" },
          { label: "In Transit", value: inTransit, icon: Truck, bg: "bg-indigo-50", color: "text-indigo-600" },
          { label: "Completed", value: completed, icon: CheckCircle2, bg: "bg-emerald-50", color: "text-emerald-600" },
        ].map(({ label, value, icon: Icon, bg, color }) => (
          <div key={label} className="bg-white p-4 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-3 min-w-0">
            <div className={`p-2.5 rounded-xl shrink-0 ${bg} ${color}`}><Icon className="w-5 h-5" /></div>
            <div className="min-w-0">
              <p className="text-xl sm:text-2xl font-bold text-slate-900">{value}</p>
              <p className="text-xs text-slate-400 truncate">{label}</p>
            </div>
          </div>
        ))}
      </div>

      {/* Filters */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-4 flex flex-col sm:flex-row gap-3">
        <div className="relative flex-1 min-w-0">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            placeholder="Search by Shipment ID, Customer or Address..."
            value={search}
            onChange={e => { setSearch(e.target.value); setPage(1); }}
            className="w-full pl-9 pr-3 py-2.5 sm:py-2 min-h-[40px] bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:bg-white"
          />
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <select
            value={statusFilter}
            onChange={e => { setStatusFilter(e.target.value); setPage(1); }}
            className="flex-1 sm:flex-none min-w-0 px-3 py-2.5 sm:py-2 min-h-[40px] bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20"
          >
            {statuses.map(s => (
              <option key={s} value={s}>{s === "ALL" ? "All Statuses" : formatStatus(s)}</option>
            ))}
          </select>
          <div className="relative flex-1 sm:flex-none min-w-0">
            <ArrowUpDown className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <select
              value={sortBy}
              aria-label="Sort shipments"
              onChange={e => { setSortBy(e.target.value); setPage(1); }}
              className="w-full sm:w-auto pl-8 pr-3 py-2.5 sm:py-2 min-h-[40px] bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20"
            >
              <option value="DEFAULT">Sort: Default</option>
              <option value="PRIORITY">Sort: Priority</option>
              <option value="EXPECTED_DATE">Sort: Expected Date</option>
            </select>
          </div>
          <button
            onClick={() => fetchData()}
            aria-label="Refresh shipments"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500 transition-colors shrink-0"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Table / Mobile Cards */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        {paginated.length === 0 ? (
          <div className="p-10 sm:p-16 text-center">
            <Package className="w-10 h-10 text-slate-300 mx-auto mb-3" />
            <p className="text-sm font-semibold text-slate-500">No shipments found</p>
            <p className="text-xs text-slate-400 mt-1">Try adjusting your search or filter.</p>
          </div>
        ) : (
          <>
            {/* Mobile Card List */}
            <div className="md:hidden divide-y divide-slate-100">
              {paginated.map(s => (
                <div key={s.id} className="p-4 space-y-2.5 text-xs">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="font-mono font-bold text-blue-700 break-all">{s.id}</p>
                      <p className="font-semibold text-slate-900 truncate mt-0.5">{s.customerName || "—"}</p>
                    </div>
                    <span className={`px-2 py-0.5 rounded-md text-[11px] font-semibold whitespace-nowrap shrink-0 ${getStatusColor(s.status)}`}>
                      {formatStatus(s.status)}
                    </span>
                  </div>
                  <div className="space-y-1 text-slate-600">
                    <p className="break-words"><span className="text-slate-400">From:</span> {s.pickupAddress || "—"}</p>
                    <p className="break-words"><span className="text-slate-400">To:</span> {s.deliveryAddress || "—"}</p>
                    <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-slate-500 pt-0.5">
                      <span>Weight: {formatWeight(s.weightKg)}</span>
                      <span>Exp: {formatDate(s.expectedDeliveryDate)}</span>
                      <span className={`px-1.5 py-0.5 rounded font-bold ${s.priority === "URGENT" ? "bg-red-50 text-red-700" : s.priority === "HIGH" ? "bg-orange-50 text-orange-700" : s.priority === "LOW" ? "bg-slate-100 text-slate-500" : "bg-blue-50 text-blue-600"}`}>
                        {s.priority}
                      </span>
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2 pt-1">
                    <button
                      onClick={() => openDetails(s)}
                      className="px-3 py-1.5 min-h-[34px] rounded-lg bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-600 font-semibold inline-flex items-center gap-1 transition-colors"
                    >
                      <Eye className="w-3.5 h-3.5" />
                      <span>Details</span>
                    </button>
                    {getDriverAllowedTransitions(s.status).includes("IN_TRANSIT") && (
                      <button
                        onClick={() => handleStartDelivery(s)}
                        disabled={updatingId === s.id}
                        className="px-3 py-1.5 min-h-[34px] rounded-lg bg-emerald-50 hover:bg-emerald-100 text-emerald-700 font-semibold inline-flex items-center gap-1 transition-colors disabled:opacity-50"
                      >
                        {updatingId === s.id ? <RefreshCw className="w-3.5 h-3.5 animate-spin" /> : <Play className="w-3.5 h-3.5" />}
                        <span>Start</span>
                      </button>
                    )}
                    <button
                      onClick={() => navigate(`/driver/update-status?shipmentId=${encodeURIComponent(s.id)}`)}
                      className="px-3 py-1.5 min-h-[34px] rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-700 font-semibold inline-flex items-center gap-1 transition-colors"
                    >
                      <RefreshCw className="w-3.5 h-3.5" />
                      <span>Status</span>
                    </button>
                    <button
                      onClick={() => navigate(s.routeId ? `/driver/route?routeId=${encodeURIComponent(s.routeId)}` : "/driver/route")}
                      className="px-3 py-1.5 min-h-[34px] rounded-lg bg-blue-50 hover:bg-blue-100 text-blue-700 font-semibold inline-flex items-center gap-1 transition-colors"
                    >
                      <MapPin className="w-3.5 h-3.5" />
                      <span>Route</span>
                    </button>
                    {s.status === "OUT_FOR_DELIVERY" && s.deliveryId && (
                      <button
                        onClick={() => navigate(`/driver/pod/${encodeURIComponent(s.deliveryId)}`)}
                        className="px-3 py-1.5 min-h-[34px] rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white font-semibold inline-flex items-center gap-1 transition-colors"
                      >
                        <CheckCircle2 className="w-3.5 h-3.5" />
                        <span>POD</span>
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>

            {/* Tablet / Desktop Table */}
            <div className="hidden md:block overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50">
                    {["Shipment ID", "Customer", "Pickup", "Delivery", "Weight", "Priority", "Exp. Date", "Status", "Actions"].map(h => (
                      <th key={h} className="px-3 lg:px-4 py-3 text-left font-semibold text-slate-500 uppercase tracking-wide text-[11px] whitespace-nowrap">{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {paginated.map(s => (
                    <tr key={s.id} className="hover:bg-slate-50 transition-colors">
                      <td className="px-3 lg:px-4 py-3 font-mono font-bold text-blue-700">{s.id}</td>
                      <td className="px-3 lg:px-4 py-3 font-medium text-slate-800 max-w-[120px] truncate">{s.customerName || "—"}</td>
                      <td className="px-3 lg:px-4 py-3 text-slate-600 max-w-[140px] truncate" title={s.pickupAddress}>{s.pickupAddress}</td>
                      <td className="px-3 lg:px-4 py-3 text-slate-600 max-w-[140px] truncate" title={s.deliveryAddress}>{s.deliveryAddress}</td>
                      <td className="px-3 lg:px-4 py-3 text-slate-600 whitespace-nowrap">{formatWeight(s.weightKg)}</td>
                      <td className="px-3 lg:px-4 py-3">
                        <span className={`px-2 py-0.5 rounded-md text-[11px] font-bold ${s.priority === "URGENT" ? "bg-red-50 text-red-700" : s.priority === "HIGH" ? "bg-orange-50 text-orange-700" : s.priority === "LOW" ? "bg-slate-100 text-slate-500" : "bg-blue-50 text-blue-600"}`}>
                          {s.priority}
                        </span>
                      </td>
                      <td className="px-3 lg:px-4 py-3 text-slate-600 whitespace-nowrap">{formatDate(s.expectedDeliveryDate)}</td>
                      <td className="px-3 lg:px-4 py-3">
                        <span className={`px-2 py-0.5 rounded-md text-[11px] font-semibold whitespace-nowrap ${getStatusColor(s.status)}`}>
                          {formatStatus(s.status)}
                        </span>
                      </td>
                      <td className="px-3 lg:px-4 py-3">
                        <div className="flex items-center space-x-1.5">
                          <button
                            onClick={() => openDetails(s)}
                            className="p-1.5 rounded-lg bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-500 transition-colors"
                            title="View Details"
                          >
                            <Eye className="w-3.5 h-3.5" />
                          </button>
                          {getDriverAllowedTransitions(s.status).includes("IN_TRANSIT") && (
                            <button
                              onClick={() => handleStartDelivery(s)}
                              disabled={updatingId === s.id}
                              className="p-1.5 rounded-lg bg-emerald-50 hover:bg-emerald-100 text-emerald-700 transition-colors disabled:opacity-50"
                              title="Start Delivery"
                            >
                              {updatingId === s.id ? <RefreshCw className="w-3.5 h-3.5 animate-spin" /> : <Play className="w-3.5 h-3.5" />}
                            </button>
                          )}
                          <button
                            onClick={() => navigate(`/driver/update-status?shipmentId=${encodeURIComponent(s.id)}`)}
                            className="p-1.5 rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-700 transition-colors"
                            title="Update Status"
                          >
                            <RefreshCw className="w-3.5 h-3.5" />
                          </button>
                          <button
                            onClick={() => navigate(s.routeId ? `/driver/route?routeId=${encodeURIComponent(s.routeId)}` : "/driver/route")}
                            className="p-1.5 rounded-lg bg-blue-50 hover:bg-blue-100 text-blue-700 transition-colors"
                            title="View Route"
                          >
                            <MapPin className="w-3.5 h-3.5" />
                          </button>
                          {s.status === "OUT_FOR_DELIVERY" && s.deliveryId && (
                            <button
                              onClick={() => navigate(`/driver/pod/${encodeURIComponent(s.deliveryId)}`)}
                              className="p-1.5 rounded-lg bg-emerald-50 hover:bg-emerald-100 text-emerald-700 transition-colors"
                              title="Capture Proof of Delivery"
                            >
                              <CheckCircle2 className="w-3.5 h-3.5" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}

        {/* Pagination */}
        {totalPages > 1 && (
          <div className="px-4 py-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-2">
            <span className="text-xs text-slate-400">{filtered.length} results • Page {page} of {totalPages}</span>
            <div className="flex items-center space-x-1.5">
              <button
                onClick={() => setPage(p => Math.max(1, p - 1))}
                disabled={page === 1}
                aria-label="Previous page"
                className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg border border-slate-200 hover:bg-slate-50 disabled:opacity-40 transition-colors"
              >
                <ChevronLeft className="w-4 h-4" />
              </button>
              <button
                onClick={() => setPage(p => Math.min(totalPages, p + 1))}
                disabled={page === totalPages}
                aria-label="Next page"
                className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg border border-slate-200 hover:bg-slate-50 disabled:opacity-40 transition-colors"
              >
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Details Modal */}
      {selectedShipment && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-950/60 backdrop-blur-sm">
          <div className="bg-white rounded-2xl shadow-2xl w-full max-w-2xl max-h-[90dvh] overflow-y-auto">
            <div className="p-4 sm:p-5 border-b border-slate-100 flex items-center justify-between gap-3 sticky top-0 bg-white z-10">
              <div className="min-w-0">
                <h3 className="font-bold text-slate-900">Shipment Details</h3>
                <p className="text-xs text-slate-400 font-mono break-all">{selectedShipment.id}</p>
              </div>
              <button onClick={() => setSelectedShipment(null)} aria-label="Close modal" className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-400 shrink-0">
                <X className="w-5 h-5" />
              </button>
            </div>
            <div className="p-4 sm:p-5 space-y-5">
              {/* Status */}
              <div className="flex flex-wrap items-center gap-2 sm:gap-3">
                <span className={`px-3 py-1 rounded-full text-xs font-bold ${getStatusColor(selectedShipment.status)}`}>
                  {formatStatus(selectedShipment.status)}
                </span>
                <span className={`px-2 py-0.5 rounded text-xs font-bold ${selectedShipment.priority === "URGENT" ? "bg-red-50 text-red-700" : "bg-blue-50 text-blue-700"}`}>
                  {selectedShipment.priority}
                </span>
              </div>

              {/* Two-col info grid */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
                <InfoRow icon={User} label="Customer" value={selectedShipment.customerName} />
                <InfoRow
                  icon={Truck}
                  label="Customer Phone"
                  value={selectedShipment.customerPhone ? (
                    <a href={`tel:${selectedShipment.customerPhone}`} className="text-blue-600 hover:underline">
                      {selectedShipment.customerPhone}
                    </a>
                  ) : "—"}
                />
                <InfoRow icon={Calendar} label="Expected Delivery" value={formatDate(selectedShipment.expectedDeliveryDate)} />
                <InfoRow icon={MapPin} label="Assigned Route" value={selectedShipment.routeName || selectedShipment.routeId || "Unassigned"} />
                <InfoRow icon={MapPin} label="Pickup Address" value={selectedShipment.pickupAddress} />
                <InfoRow icon={MapPin} label="Delivery Address" value={selectedShipment.deliveryAddress} />
                <InfoRow icon={FileText} label="Package" value={selectedShipment.packageDescription} />
                <InfoRow icon={Weight} label="Weight / Volume" value={`${formatWeight(selectedShipment.weightKg)} / ${formatVolume(selectedShipment.volumeM3)}`} />
              </div>
              {selectedShipment.notes && (
                <div className="p-3 bg-amber-50/70 border border-amber-200/70 rounded-xl text-xs text-amber-900 break-words">
                  <span className="font-semibold">Delivery Instructions: </span>{selectedShipment.notes}
                </div>
              )}

              {/* Status History */}
              <div>
                <h4 className="text-xs font-bold text-slate-700 mb-3 flex items-center space-x-1.5">
                  <Clock className="w-3.5 h-3.5" /><span>Status History</span>
                </h4>
                {historyLoading ? (
                  <div className="p-4 text-center text-xs text-slate-400">Loading history...</div>
                ) : history.length === 0 ? (
                  <div className="p-4 text-center text-xs text-slate-400">No history available.</div>
                ) : (
                  <div className="space-y-2">
                    {history.map((h, i) => (
                      <div key={i} className="flex items-start space-x-3 text-xs">
                        <div className="w-2 h-2 rounded-full bg-blue-500 mt-1 shrink-0" />
                        <div className="min-w-0">
                          <span className="font-semibold text-slate-700">{formatStatus(h.toStatus)}</span>
                          {h.remarks && <span className="text-slate-400 break-words"> — {h.remarks}</span>}
                          <p className="text-slate-400 text-[11px]">{formatDate(h.timestamp)} · by {h.updatedBy}</p>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Actions */}
              <div className="flex flex-wrap items-center gap-2.5 sm:gap-3 pt-2 border-t border-slate-100">
                {selectedShipment.status === "OUT_FOR_DELIVERY" && selectedShipment.deliveryId && (
                  <button
                    onClick={() => { setSelectedShipment(null); navigate(`/driver/pod/${selectedShipment.deliveryId}`); }}
                    className="px-4 py-2 min-h-[38px] bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-semibold transition-colors"
                  >
                    Submit Proof of Delivery
                  </button>
                )}
                {getDriverAllowedTransitions(selectedShipment.status).length > 0 && (
                  <button
                    onClick={() => { setSelectedShipment(null); navigate(`/driver/update-status?shipmentId=${encodeURIComponent(selectedShipment.id)}`); }}
                    className="px-4 py-2 min-h-[38px] bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-semibold transition-colors"
                  >
                    Update Status
                  </button>
                )}
                {selectedShipment.routeId && (
                  <button
                    onClick={() => { setSelectedShipment(null); navigate(`/driver/route?routeId=${encodeURIComponent(selectedShipment.routeId)}`); }}
                    className="px-4 py-2 min-h-[38px] bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-xl text-xs font-semibold transition-colors"
                  >
                    View Route
                  </button>
                )}
                <button
                  onClick={() => setSelectedShipment(null)}
                  className="px-4 py-2 min-h-[38px] border border-slate-200 hover:bg-slate-50 text-slate-600 rounded-xl text-xs font-semibold transition-colors"
                >
                  Close
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

function InfoRow({ icon: Icon, label, value }) {
  return (
    <div className="flex items-start space-x-2 min-w-0">
      <Icon className="w-3.5 h-3.5 text-slate-400 mt-0.5 shrink-0" />
      <div className="min-w-0">
        <p className="text-[11px] text-slate-400 uppercase tracking-wide">{label}</p>
        <p className="font-semibold text-slate-800 mt-0.5 break-words">{value || "—"}</p>
      </div>
    </div>
  );
}
