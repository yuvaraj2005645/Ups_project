import { useState, useEffect, useCallback } from "react";
import {
  History,
  CheckCircle2,
  XCircle,
  Search,
  Eye,
  RefreshCw,
  ChevronLeft,
  ChevronRight,
  X,
  Package,
  MapPin,
  Calendar,
  Image,
  PenTool,
  Star,
  Phone,
  MessageSquare,
  RotateCcw,
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { subscribeOpsSync } from "../../utils/opsSync";
import { formatDate, formatDateTime, formatStatus, getStatusColor } from "../../utils/formatters";

const ITEMS_PER_PAGE = 10;

export const DeliveryHistory = () => {
  const { success, error } = useToast();

  const [deliveries, setDeliveries] = useState([]);
  const [loading, setLoading] = useState(true);

  // Filters
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [dateFrom, setDateFrom] = useState("");
  const [dateTo, setDateTo] = useState("");

  // Pagination
  const [page, setPage] = useState(1);

  // Modals
  const [viewDelivery, setViewDelivery] = useState(null);
  const [viewPod, setViewPod] = useState(null);
  const [feedbackTarget, setFeedbackTarget] = useState(null);
  const [feedbackRating, setFeedbackRating] = useState(5);
  const [feedbackTag, setFeedbackTag] = useState("");
  const [feedbackRemarks, setFeedbackRemarks] = useState("");
  const [savingFeedback, setSavingFeedback] = useState(false);

  const fetchHistory = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    try {
      const list = await driverService.getMyDeliveries();
      setDeliveries(Array.isArray(list) ? list : []);
    } catch (err) {
      if (!silent) {
        error("Error", err.response?.data?.message || "Failed to load delivery history.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [error]);

  useEffect(() => {
    fetchHistory();
    const unsub = subscribeOpsSync(() => fetchHistory({ silent: true }), null, "/driver/stream");
    return () => unsub();
  }, [fetchHistory]);

  const openFeedbackModal = (delivery) => {
    setFeedbackTarget(delivery);
    setFeedbackRating(delivery.customerRating || 5);
    setFeedbackTag(delivery.customerFeedback || "");
    setFeedbackRemarks(delivery.customerFeedbackRemarks || "");
  };

  const handleSaveFeedback = async (e) => {
    e.preventDefault();
    if (!feedbackTarget) return;
    setSavingFeedback(true);
    try {
      const updated = await driverService.submitCustomerFeedback(feedbackTarget.id, {
        customerRating: feedbackRating,
        customerFeedback: feedbackTag || undefined,
        customerFeedbackRemarks: feedbackRemarks.trim() || undefined,
      });
      setDeliveries((prev) => prev.map((d) => (d.id === feedbackTarget.id ? { ...d, ...updated } : d)));
      if (viewDelivery?.id === feedbackTarget.id) {
        setViewDelivery((prev) => ({ ...prev, ...updated }));
      }
      success("Feedback Saved", "Customer rating and feedback updated.");
      setFeedbackTarget(null);
    } catch (err) {
      error("Save Failed", err.response?.data?.message || "Could not save customer feedback.");
    } finally {
      setSavingFeedback(false);
    }
  };

  const hasActiveFilters = Boolean(search || statusFilter !== "ALL" || dateFrom || dateTo);
  const clearFilters = () => {
    setSearch("");
    setStatusFilter("ALL");
    setDateFrom("");
    setDateTo("");
    setPage(1);
  };

  // Stats
  const total = deliveries.length;
  const successful = deliveries.filter((d) => d.status === "DELIVERED").length;
  const failed = deliveries.filter((d) => d.status === "FAILED" || d.status === "RETURNED").length;
  const successRate = total > 0 ? Math.round((successful / total) * 100) : 0;

  // Filter
  const filtered = deliveries.filter((d) => {
    const q = search.toLowerCase();
    const matchSearch =
      (d.id || "").toLowerCase().includes(q) ||
      (d.shipmentId || "").toLowerCase().includes(q) ||
      (d.customerName || "").toLowerCase().includes(q) ||
      (d.receiverName || "").toLowerCase().includes(q) ||
      (d.destinationAddress || "").toLowerCase().includes(q);

    const matchStatus = statusFilter === "ALL" || d.status === statusFilter;

    const deliveryDate = d.deliveryDate || d.scheduledDate;
    const matchFrom = !dateFrom || (deliveryDate && deliveryDate >= dateFrom);
    const matchTo = !dateTo || (deliveryDate && deliveryDate <= dateTo + "T23:59:59");

    return matchSearch && matchStatus && matchFrom && matchTo;
  });

  const totalPages = Math.ceil(filtered.length / ITEMS_PER_PAGE);
  const paginated = filtered.slice((page - 1) * ITEMS_PER_PAGE, page * ITEMS_PER_PAGE);

  if (loading) return <LoadingSpinner fullPage message="Loading delivery history..." />;

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      {/* Header */}
      <div>
        <h2 className="text-xl font-bold text-slate-900 tracking-tight">Delivery History</h2>
        <p className="text-xs text-slate-500 mt-0.5">Complete record of all your delivery activity.</p>
      </div>

      {/* Stats Cards */}
      <div className="grid grid-cols-1 min-[360px]:grid-cols-2 sm:grid-cols-4 gap-3 sm:gap-4">
        {[
          { label: "Total Deliveries", value: total, icon: History, bg: "bg-blue-50", color: "text-blue-600" },
          { label: "Successful", value: successful, icon: CheckCircle2, bg: "bg-emerald-50", color: "text-emerald-600" },
          { label: "Failed / Returned", value: failed, icon: XCircle, bg: "bg-red-50", color: "text-red-500" },
          { label: "Success Rate", value: `${successRate}%`, icon: CheckCircle2, bg: "bg-indigo-50", color: "text-indigo-600" },
        ].map(({ label, value, icon: Icon, bg, color }) => (
          <div key={label} className="bg-white p-3.5 sm:p-4 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-3">
            <div className={`p-2.5 rounded-xl shrink-0 ${bg} ${color}`}><Icon className="w-5 h-5" /></div>
            <div className="min-w-0">
              <p className="text-xl sm:text-2xl font-bold text-slate-900">{value}</p>
              <p className="text-xs text-slate-400 truncate">{label}</p>
            </div>
          </div>
        ))}
      </div>

      {/* Filters */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm p-3.5 sm:p-4">
        <div className="flex flex-col lg:flex-row lg:items-center gap-3">
          {/* Search */}
          <div className="relative flex-1 min-w-0">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              placeholder="Search by ID, shipment, customer, recipient, address..."
              value={search}
              onChange={(e) => { setSearch(e.target.value); setPage(1); }}
              className="w-full min-h-[40px] pl-9 pr-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:bg-white"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            {/* Status filter */}
            <select
              value={statusFilter}
              onChange={(e) => { setStatusFilter(e.target.value); setPage(1); }}
              className="w-full sm:w-auto min-h-[40px] px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20"
            >
              <option value="ALL">All Statuses</option>
              <option value="SCHEDULED">Scheduled</option>
              <option value="IN_TRANSIT">In Transit</option>
              <option value="OUT_FOR_DELIVERY">Out for Delivery</option>
              <option value="DELIVERED">Delivered</option>
              <option value="FAILED">Failed</option>
              <option value="RETURNED">Returned</option>
            </select>

            {/* Date range */}
            <div className="flex flex-wrap items-center gap-2 flex-1 sm:flex-initial">
              <input
                type="date"
                value={dateFrom}
                onChange={(e) => { setDateFrom(e.target.value); setPage(1); }}
                className="flex-1 min-w-[125px] min-h-[40px] px-2.5 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20"
              />
              <span className="text-xs text-slate-400 shrink-0">to</span>
              <input
                type="date"
                value={dateTo}
                onChange={(e) => { setDateTo(e.target.value); setPage(1); }}
                className="flex-1 min-w-[125px] min-h-[40px] px-2.5 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs focus:outline-none focus:ring-2 focus:ring-blue-500/20"
              />
            </div>

            {hasActiveFilters && (
              <button
                type="button"
                onClick={clearFilters}
                className="min-h-[40px] px-3 py-2 rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-600 text-xs font-semibold inline-flex items-center gap-1.5 transition-colors shrink-0"
              >
                <RotateCcw className="w-3.5 h-3.5" />
                <span>Clear Filters</span>
              </button>
            )}

            <button
              onClick={() => fetchHistory()}
              aria-label="Refresh delivery history"
              className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl border border-slate-200 hover:bg-slate-50 text-slate-500 transition-colors shrink-0"
            >
              <RefreshCw className="w-4 h-4" />
            </button>
          </div>
        </div>
      </div>

      {/* Table / Mobile Cards */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        {paginated.length === 0 ? (
          <div className="p-10 sm:p-16 text-center">
            <History className="w-10 h-10 text-slate-300 mx-auto mb-3" />
            <p className="text-sm font-semibold text-slate-500">No delivery records found</p>
            <p className="text-xs text-slate-400 mt-1">Adjust your search or filter criteria.</p>
          </div>
        ) : (
          <>
            {/* Mobile Card List */}
            <div className="md:hidden divide-y divide-slate-100">
              {paginated.map((d) => (
                <div key={d.id} className="p-4 space-y-2.5 text-xs">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="font-mono font-bold text-blue-700 break-all">{d.id}</p>
                      <p className="font-semibold text-slate-900 truncate mt-0.5">{d.receiverName || "—"}</p>
                    </div>
                    <span className={`px-2 py-0.5 rounded text-[11px] font-bold shrink-0 ${getStatusColor(d.status)}`}>
                      {formatStatus(d.status)}
                    </span>
                  </div>
                  <div className="space-y-1 text-slate-600">
                    {d.shipmentId && (
                      <p className="font-mono text-[11px] text-slate-500 break-all">Shipment: {d.shipmentId}</p>
                    )}
                    <p className="break-words">{d.destinationAddress || "—"}</p>
                    <p className="text-[11px] text-slate-400">
                      Scheduled: {formatDate(d.scheduledDate)}
                      {d.deliveryDate ? ` • Delivered: ${formatDateTime(d.deliveryDate)}` : ""}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
                    <div className="text-[11px]">
                      {d.signatureBase64 || d.proofPhotoBase64 ? (
                        <span className="text-emerald-600 font-semibold inline-flex items-center space-x-1">
                          <CheckCircle2 className="w-3 h-3" /><span>POD Attached</span>
                        </span>
                      ) : (
                        <span className="text-slate-400">No POD</span>
                      )}
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        onClick={() => setViewDelivery(d)}
                        className="px-3 py-1.5 min-h-[34px] rounded-lg bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-600 font-semibold inline-flex items-center gap-1 transition-colors"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        <span>Details</span>
                      </button>
                      {(d.signatureBase64 || d.proofPhotoBase64) && (
                        <button
                          onClick={() => setViewPod(d)}
                          className="px-3 py-1.5 min-h-[34px] rounded-lg bg-emerald-50 hover:bg-emerald-100 text-emerald-700 font-semibold inline-flex items-center gap-1 transition-colors"
                        >
                          <PenTool className="w-3.5 h-3.5" />
                          <span>POD</span>
                        </button>
                      )}
                      {d.status === "DELIVERED" && (
                        <button
                          onClick={() => openFeedbackModal(d)}
                          className="px-3 py-1.5 min-h-[34px] rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-700 font-semibold inline-flex items-center gap-1 transition-colors"
                        >
                          <Star className="w-3.5 h-3.5" />
                          <span>{d.customerRating ? `${d.customerRating}★` : "Rate"}</span>
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              ))}
            </div>

            {/* Tablet / Desktop Table */}
            <div className="hidden md:block overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50">
                    {["Delivery ID", "Shipment ID", "Recipient", "Destination", "Scheduled", "Delivered", "Status", "POD", "Actions"].map((h) => (
                      <th key={h} className="px-3 lg:px-4 py-3 text-left font-semibold text-slate-500 uppercase tracking-wide text-[11px] whitespace-nowrap">{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {paginated.map((d) => (
                    <tr key={d.id} className="hover:bg-slate-50 transition-colors">
                      <td className="px-3 lg:px-4 py-3 font-mono font-bold text-blue-700">{d.id}</td>
                      <td className="px-3 lg:px-4 py-3 font-mono text-slate-600">{d.shipmentId || "—"}</td>
                      <td className="px-3 lg:px-4 py-3 font-medium text-slate-800">{d.receiverName || "—"}</td>
                      <td className="px-3 lg:px-4 py-3 text-slate-600 max-w-[160px] truncate" title={d.destinationAddress}>
                        {d.destinationAddress}
                      </td>
                      <td className="px-3 lg:px-4 py-3 text-slate-500 whitespace-nowrap">{formatDate(d.scheduledDate)}</td>
                      <td className="px-3 lg:px-4 py-3 text-slate-500 whitespace-nowrap">
                        {d.deliveryDate ? formatDateTime(d.deliveryDate) : "—"}
                      </td>
                      <td className="px-3 lg:px-4 py-3">
                        <span className={`px-2 py-0.5 rounded text-[11px] font-bold ${getStatusColor(d.status)}`}>
                          {formatStatus(d.status)}
                        </span>
                      </td>
                      <td className="px-3 lg:px-4 py-3">
                        {d.signatureBase64 || d.proofPhotoBase64 ? (
                          <span className="text-emerald-600 font-semibold text-[11px] flex items-center space-x-1">
                            <CheckCircle2 className="w-3 h-3" /><span>Yes</span>
                          </span>
                        ) : (
                          <span className="text-slate-400 text-[11px]">—</span>
                        )}
                      </td>
                      <td className="px-3 lg:px-4 py-3">
                        <div className="flex items-center space-x-1.5">
                          <button
                            onClick={() => setViewDelivery(d)}
                            className="p-1.5 rounded-lg bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-500 transition-colors"
                            title="View Details"
                          >
                            <Eye className="w-3.5 h-3.5" />
                          </button>
                          {(d.signatureBase64 || d.proofPhotoBase64) && (
                            <button
                              onClick={() => setViewPod(d)}
                              className="p-1.5 rounded-lg bg-emerald-50 hover:bg-emerald-100 text-emerald-700 transition-colors"
                              title="View POD"
                            >
                              <PenTool className="w-3.5 h-3.5" />
                            </button>
                          )}
                          {d.status === "DELIVERED" && (
                            <button
                              onClick={() => openFeedbackModal(d)}
                              className="p-1.5 rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-700 transition-colors"
                              title="Rate / Feedback"
                            >
                              <Star className="w-3.5 h-3.5" />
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
            <span className="text-xs text-slate-400">{filtered.length} records · Page {page} of {totalPages}</span>
            <div className="flex items-center space-x-1.5">
              <button onClick={() => setPage((p) => Math.max(1, p - 1))} disabled={page === 1}
                aria-label="Previous page"
                className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg border border-slate-200 hover:bg-slate-50 disabled:opacity-40 transition-colors">
                <ChevronLeft className="w-4 h-4" />
              </button>
              <button onClick={() => setPage((p) => Math.min(totalPages, p + 1))} disabled={page === totalPages}
                aria-label="Next page"
                className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg border border-slate-200 hover:bg-slate-50 disabled:opacity-40 transition-colors">
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Delivery Detail Modal */}
      {viewDelivery && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-950/60 backdrop-blur-sm">
          <div className="bg-white rounded-2xl shadow-2xl w-full max-w-lg max-h-[90dvh] overflow-y-auto">
            <div className="p-4 sm:p-5 border-b border-slate-100 flex items-center justify-between gap-3 sticky top-0 bg-white z-10">
              <div className="min-w-0">
                <h3 className="font-bold text-slate-900">Delivery Details</h3>
                <p className="text-xs text-slate-400 font-mono break-all">{viewDelivery.id}</p>
              </div>
              <button onClick={() => setViewDelivery(null)} aria-label="Close modal" className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-400 shrink-0">
                <X className="w-5 h-5" />
              </button>
            </div>
            <div className="p-4 sm:p-5 space-y-4 text-xs">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className={`px-3 py-1 rounded-full text-xs font-bold ${getStatusColor(viewDelivery.status)}`}>
                  {formatStatus(viewDelivery.status)}
                </span>
                {viewDelivery.status === "DELIVERED" && (
                  <button
                    type="button"
                    onClick={() => openFeedbackModal(viewDelivery)}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-50 hover:bg-amber-100 text-amber-800 text-xs font-semibold transition-colors"
                  >
                    <Star className="w-3.5 h-3.5" />
                    <span>{viewDelivery.customerRating ? "Edit Rating / Feedback" : "Record Customer Feedback"}</span>
                  </button>
                )}
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 sm:gap-4">
                <InfoItem icon={Package} label="Shipment ID" value={viewDelivery.shipmentId} />
                <InfoItem icon={Calendar} label="Scheduled" value={formatDate(viewDelivery.scheduledDate)} />
                <InfoItem icon={MapPin} label="Destination" value={viewDelivery.destinationAddress} />
                <InfoItem icon={Package} label="City" value={viewDelivery.destinationCity} />
                {viewDelivery.customerName && (
                  <InfoItem icon={CheckCircle2} label="Customer" value={viewDelivery.customerName} />
                )}
                {viewDelivery.receiverName && (
                  <InfoItem
                    icon={CheckCircle2}
                    label="Received By"
                    value={viewDelivery.receiverRelationship ? `${viewDelivery.receiverName} (${viewDelivery.receiverRelationship})` : viewDelivery.receiverName}
                  />
                )}
                {viewDelivery.receiverPhone && (
                  <InfoItem icon={Phone} label="Recipient Phone" value={viewDelivery.receiverPhone} />
                )}
                {viewDelivery.deliveryDate && (
                  <InfoItem icon={Calendar} label="Delivered At" value={formatDateTime(viewDelivery.deliveryDate)} />
                )}
                {viewDelivery.gpsLat != null && viewDelivery.gpsLng != null && (
                  <InfoItem icon={MapPin} label="POD GPS Coords" value={`${viewDelivery.gpsLat}, ${viewDelivery.gpsLng}`} />
                )}
                {viewDelivery.customerRating > 0 && (
                  <InfoItem
                    icon={Star}
                    label="Customer Rating"
                    value={`${viewDelivery.customerRating}/5${viewDelivery.customerFeedback ? ` · ${formatStatus(viewDelivery.customerFeedback)}` : ""}`}
                  />
                )}
              </div>
              {viewDelivery.customerFeedbackRemarks && (
                <div className="p-3 bg-amber-50/70 rounded-xl border border-amber-200/60">
                  <p className="text-amber-700 font-semibold mb-0.5 flex items-center gap-1">
                    <MessageSquare className="w-3.5 h-3.5" /> Customer Feedback Remarks
                  </p>
                  <p className="text-slate-700 break-words">{viewDelivery.customerFeedbackRemarks}</p>
                </div>
              )}
              {viewDelivery.remarks && (
                <div className="p-3 bg-slate-50 rounded-xl">
                  <p className="text-slate-400 mb-0.5">Remarks</p>
                  <p className="text-slate-700 break-words">{viewDelivery.remarks}</p>
                </div>
              )}
              {viewDelivery.failureReason && (
                <div className="p-3 bg-red-50 rounded-xl border border-red-200">
                  <p className="text-red-500 mb-0.5">Failure Reason</p>
                  <p className="text-red-700 break-words">{viewDelivery.failureReason}</p>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Customer Rating / Feedback Modal */}
      {feedbackTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-950/60 backdrop-blur-sm">
          <div className="bg-white rounded-2xl shadow-2xl w-full max-w-md overflow-hidden">
            <div className="p-4 sm:p-5 border-b border-slate-100 flex items-center justify-between">
              <div>
                <h3 className="font-bold text-slate-900">Customer Rating &amp; Feedback</h3>
                <p className="text-xs text-slate-400 font-mono">{feedbackTarget.id}</p>
              </div>
              <button
                type="button"
                onClick={() => setFeedbackTarget(null)}
                aria-label="Close feedback modal"
                className="min-w-[36px] min-h-[36px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-400"
              >
                <X className="w-5 h-5" />
              </button>
            </div>
            <form onSubmit={handleSaveFeedback} className="p-4 sm:p-5 space-y-4 text-xs">
              <div>
                <label className="block font-semibold text-slate-700 mb-2">Customer Rating</label>
                <div className="flex items-center gap-2">
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      key={star}
                      type="button"
                      onClick={() => setFeedbackRating(star)}
                      className={`px-3 py-2 rounded-xl border font-bold transition-colors ${
                        star <= feedbackRating
                          ? "border-amber-400 bg-amber-50 text-amber-700"
                          : "border-slate-200 bg-slate-50 text-slate-400 hover:bg-slate-100"
                      }`}
                    >
                      {star}★
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <label className="block font-semibold text-slate-700 mb-1.5">Feedback Category</label>
                <select
                  value={feedbackTag}
                  onChange={(e) => setFeedbackTag(e.target.value)}
                  className="w-full px-3 py-2.5 rounded-xl border border-slate-200 bg-slate-50 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/20"
                >
                  <option value="">Select (optional)</option>
                  <option value="ON_TIME_COURTEOUS">On Time &amp; Courteous</option>
                  <option value="GOOD_PACKAGING">Intact Packaging</option>
                  <option value="DELAY_NOTED">Delay Noted by Customer</option>
                  <option value="DAMAGE_REPORTED">Package Damage Reported</option>
                </select>
              </div>
              <div>
                <label className="block font-semibold text-slate-700 mb-1.5">Remarks</label>
                <textarea
                  rows={3}
                  maxLength={250}
                  value={feedbackRemarks}
                  onChange={(e) => setFeedbackRemarks(e.target.value)}
                  placeholder="Optional customer comments..."
                  className="w-full px-3 py-2 rounded-xl border border-slate-200 bg-slate-50 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/20"
                />
              </div>
              <div className="flex justify-end gap-2 pt-2 border-t border-slate-100">
                <button
                  type="button"
                  onClick={() => setFeedbackTarget(null)}
                  className="px-4 py-2 rounded-xl border border-slate-200 text-slate-600 font-semibold hover:bg-slate-50"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={savingFeedback}
                  className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-semibold disabled:opacity-50"
                >
                  {savingFeedback ? "Saving..." : "Save Feedback"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* POD Modal */}
      {viewPod && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-950/60 backdrop-blur-sm">
          <div className="bg-white rounded-2xl shadow-2xl w-full max-w-lg max-h-[90dvh] overflow-y-auto">
            <div className="p-4 sm:p-5 border-b border-slate-100 flex items-center justify-between gap-3 sticky top-0 bg-white z-10">
              <div className="min-w-0">
                <h3 className="font-bold text-slate-900">Proof of Delivery</h3>
                <p className="text-xs text-slate-400 font-mono break-all">{viewPod.id}</p>
              </div>
              <button onClick={() => setViewPod(null)} aria-label="Close modal" className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl hover:bg-slate-100 text-slate-400 shrink-0">
                <X className="w-5 h-5" />
              </button>
            </div>
            <div className="p-4 sm:p-5 space-y-4">
              {viewPod.receiverName && (
                <div className="text-xs">
                  <p className="text-slate-400">Received By</p>
                  <p className="font-semibold text-slate-800 mt-0.5">{viewPod.receiverName}</p>
                </div>
              )}
              {viewPod.signatureBase64 && (
                <div>
                  <p className="text-xs text-slate-400 mb-2 flex items-center space-x-1.5">
                    <PenTool className="w-3.5 h-3.5" /><span>Customer Signature</span>
                  </p>
                  <div className="border border-slate-200 rounded-xl overflow-hidden bg-slate-50">
                    <img src={viewPod.signatureBase64} alt="Signature" className="max-h-32 object-contain mx-auto" />
                  </div>
                </div>
              )}
              {viewPod.proofPhotoBase64 && (
                <div>
                  <p className="text-xs text-slate-400 mb-2 flex items-center space-x-1.5">
                    <Image className="w-3.5 h-3.5" /><span>Delivery Photo</span>
                  </p>
                  <div className="rounded-xl overflow-hidden border border-slate-200 max-h-56">
                    <img src={viewPod.proofPhotoBase64} alt="Proof" className="w-full object-contain max-h-56" />
                  </div>
                </div>
              )}
              {!viewPod.signatureBase64 && !viewPod.proofPhotoBase64 && (
                <p className="text-xs text-slate-400 text-center py-4">No POD assets available.</p>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

function InfoItem({ icon: Icon, label, value }) {
  return (
    <div className="flex items-start space-x-2">
      <Icon className="w-3.5 h-3.5 text-slate-400 mt-0.5 shrink-0" />
      <div>
        <p className="text-[11px] text-slate-400 uppercase tracking-wide">{label}</p>
        <p className="font-semibold text-slate-800 mt-0.5">{value || "—"}</p>
      </div>
    </div>
  );
}
