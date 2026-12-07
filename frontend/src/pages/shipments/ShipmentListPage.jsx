import { useState, useEffect, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import { Plus, Eye, Navigation, Trash2, Filter, Sparkles, Truck } from "lucide-react";
import { shipmentService } from "../../services/shipmentService";
import { aiService } from "../../services/aiService";
import { DataTable } from "../../components/DataTable";
import { StatusBadge } from "../../components/StatusBadge";
import { SearchBar } from "../../components/SearchBar";
import { FilterDropdown } from "../../components/FilterDropdown";
import { Pagination } from "../../components/Pagination";
import { ConfirmModal } from "../../components/ConfirmModal";
import { useToast } from "../../components/Toast";
import { useAuth } from "../../contexts/AuthContext";
import { DelayRiskBadge } from "../../components/ai/DelayRiskBadge";
import { RecoveryCopilotModal } from "../../components/ai/RecoveryCopilotModal";
import { subscribeOpsSync } from "../../utils/opsSync";
import { ContextualHelpButton } from "../../components/help/ContextualHelpButton";

export const ShipmentListPage = () => {
  const navigate = useNavigate();
  const { success, error } = useToast();
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN" || user?.role === "SUPER_ADMIN";
  const [shipments, setShipments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [priorityFilter, setPriorityFilter] = useState("");
  const [currentPage, setCurrentPage] = useState(1);
  const pageSize = 10;
  const [deleteTargetId, setDeleteTargetId] = useState(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const [recoveryTargetId, setRecoveryTargetId] = useState(null);
  const [prioritizing, setPrioritizing] = useState(false);
  const [isPrioritizedView, setIsPrioritizedView] = useState(false);
  const fetchShipments = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    try {
      const data = await shipmentService.getAll({
        search: search || void 0,
        status: statusFilter || void 0,
        priority: priorityFilter || void 0
      });
      setShipments(data || []);
    } catch (err) {
      console.error(err);
      if (!silent) {
        error("Failed to load shipments", "Unable to retrieve shipment records.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [search, statusFilter, priorityFilter, error]);
  useEffect(() => {
    fetchShipments();
    const unsub = subscribeOpsSync(() => fetchShipments({ silent: true }));
    return () => unsub();
  }, [fetchShipments]);
  const handleDelete = async () => {
    if (!deleteTargetId) return;
    setIsDeleting(true);
    try {
      await shipmentService.delete(deleteTargetId);
      success("Shipment deleted", "The shipment record has been removed.");
      setDeleteTargetId(null);
      fetchShipments();
    } catch (err) {
      error("Delete failed", err.response?.data?.message || "Could not delete shipment.");
    } finally {
      setIsDeleting(false);
    }
  };
  const totalItems = shipments.length;
  const totalPages = Math.max(1, Math.ceil(totalItems / pageSize));
  const safePage = Math.min(currentPage, totalPages);
  const paginatedShipments = shipments.slice(
    (safePage - 1) * pageSize,
    safePage * pageSize
  );
  const columns = [
    {
      key: "id",
      header: "Shipment ID",
      sortable: true,
      render: (row) => <span className="font-mono text-xs font-semibold text-primary">
          #{row.id.slice(-6).toUpperCase()}</span>
    },
    {
      key: "customerName",
      header: "Customer",
      sortable: true,
      render: (row) => <div><p className="font-medium text-slate-800">{row.customerName}</p><p className="text-[11px] text-slate-400 truncate max-w-[150px]">{row.packageDescription}</p></div>
    },
    {
      key: "pickupAddress",
      header: "Pickup & Delivery",
      render: (row) => <div className="text-xs space-y-0.5"><p className="text-slate-700 truncate max-w-[200px]" title={row.pickupAddress}><span className="text-slate-400 font-semibold mr-1">From:</span>{row.pickupAddress}</p><p className="text-slate-700 truncate max-w-[200px]" title={row.deliveryAddress}><span className="text-slate-400 font-semibold mr-1">To:</span>{row.deliveryAddress}</p></div>
    },
    {
      key: "weightKg",
      header: "Specs",
      sortable: true,
      render: (row) => <div className="text-xs"><span className="font-semibold text-slate-700">{row.weightKg} kg</span><span className="block text-[11px] text-slate-400">{row.volumeM3} m&sup3;</span></div>
    },
    {
      key: "priority",
      header: "Priority",
      sortable: true,
      render: (row) => <StatusBadge status={row.priority} type="priority" />
    },
    {
      key: "status",
      header: "Status & Risk",
      sortable: true,
      render: (row) => {
        const isDelayed = row.status === "DELAYED";
        const isFailed = row.status === "FAILED_DELIVERY";
        const isUrgent = row.priority === "URGENT";
        const riskLevel = isDelayed || isFailed ? "HIGH" : (isUrgent ? "MEDIUM" : "LOW");
        return (
          <div className="space-y-1">
            <StatusBadge status={row.status} type="shipment" />
            {(row.status === "DELAYED" || row.status === "IN_TRANSIT" || row.status === "OUT_FOR_DELIVERY") && (
              <div>
                <DelayRiskBadge riskLevel={riskLevel} />
              </div>
            )}
          </div>
        );
      }
    },
    {
      key: "expectedDeliveryDate",
      header: "Expected Delivery",
      sortable: true,
      render: (row) => <span className="text-xs text-slate-600">{row.expectedDeliveryDate ? new Date(row.expectedDeliveryDate).toLocaleDateString() : "-"}</span>
    },
    {
      key: "actions",
      header: "Actions",
      render: (row) => <div className="flex items-center space-x-1" onClick={(e) => e.stopPropagation()}>
        {(row.status === "DELAYED" || row.status === "FAILED_DELIVERY") && (
          <button
            onClick={() => setRecoveryTargetId(row.id)}
            className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-blue-600 hover:text-blue-800 hover:bg-blue-50 rounded-lg transition-colors"
            title="AI Recovery Copilot"
          >
            <Sparkles className="w-4 h-4 text-blue-600 animate-pulse" />
          </button>
        )}
        <button
        onClick={() => navigate(`/shipments/${row.id}`)}
        className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-primary hover:bg-blue-50 rounded-lg transition-colors"
        title="View Details"
      ><Eye className="w-4 h-4" /></button><button
        onClick={() => navigate(`/shipments/${row.id}/track`)}
        className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-emerald-600 hover:bg-emerald-50 rounded-lg transition-colors"
        title="Track Route & History"
      ><Navigation className="w-4 h-4" /></button>{isAdmin && <button
        onClick={() => setDeleteTargetId(row.id)}
        className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded-lg transition-colors"
        title="Delete Shipment"
      ><Trash2 className="w-4 h-4" /></button>}</div>
    }
  ];
  return <div className="space-y-6">{
    /* Header bar */
  }<div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4"><div><div className="flex flex-wrap items-center gap-2"><h2 className="text-xl font-bold text-slate-900 tracking-tight">Shipments Directory</h2><ContextualHelpButton topicId="dispatcher-shipments" label="Shipments Guide" /></div><p className="text-xs text-slate-500 mt-0.5">
            Create consignments first, then assign pending shipments via the 5-step Shipment Assignment Wizard.
          </p></div><div className="flex flex-wrap items-center gap-2 self-start sm:self-auto w-full sm:w-auto"><button
            type="button"
            onClick={() => navigate("/assign-shipments")}
            className="inline-flex items-center px-3.5 py-2.5 rounded-xl text-xs font-semibold border border-blue-200 bg-blue-50 text-blue-700 hover:bg-blue-100 transition-all"
          ><Truck className="w-3.5 h-3.5 mr-1.5" />Assign Shipments Wizard</button><button
            onClick={async () => {
              if (isPrioritizedView) {
                setIsPrioritizedView(false);
                fetchShipments();
              } else {
                setPrioritizing(true);
                try {
                  const res = await aiService.getPrioritization();
                  if (res && res.prioritizedShipments) {
                    const idsInOrder = res.prioritizedShipments.map((p) => p.shipmentId);
                    const sorted = [...shipments].sort((a, b) => {
                      const idxA = idsInOrder.indexOf(a.id);
                      const idxB = idsInOrder.indexOf(b.id);
                      return (idxA !== -1 ? idxA : 999) - (idxB !== -1 ? idxB : 999);
                    });
                    setShipments(sorted);
                    setCurrentPage(1);
                    setIsPrioritizedView(true);
                    success("Smart Priority Applied", "Shipments ranked by AI urgency score.");
                  }
                } catch {
                  error("Prioritization failed", "Could not rank shipments");
                } finally {
                  setPrioritizing(false);
                }
              }
            }}
            disabled={prioritizing}
            className={`inline-flex items-center px-3.5 py-2.5 rounded-xl text-xs font-semibold border transition-all ${
              isPrioritizedView
                ? "bg-blue-50 border-blue-300 text-blue-700 shadow-sm"
                : "bg-white border-slate-200 text-slate-700 hover:bg-slate-50"
            }`}
          ><Sparkles className="w-3.5 h-3.5 mr-1.5 text-blue-600" />{isPrioritizedView ? "Smart Ranked" : "Smart Prioritize"}</button><button
    onClick={() => navigate("/shipments/new")}
    className="inline-flex items-center px-4 py-2.5 bg-primary hover:bg-primary-dark text-white text-xs font-semibold rounded-xl shadow-md shadow-blue-500/20 transition-all"
  ><Plus className="w-4 h-4 mr-1.5" />
          Create Shipment
        </button></div></div>{
    /* Filter and Search Bar */
  }<div className="bg-white p-3.5 sm:p-4 rounded-xl border border-slate-200 shadow-sm flex flex-col lg:flex-row items-stretch lg:items-center justify-between gap-3"><SearchBar
    value={search}
    onChange={(val) => {
      setSearch(val);
      setCurrentPage(1);
    }}
    placeholder="Search by customer, address, description..."
    className="w-full lg:w-80"
  /><div className="flex flex-wrap items-center gap-2.5"><Filter className="w-4 h-4 text-slate-400 hidden sm:block shrink-0" /><FilterDropdown
    value={statusFilter}
    onChange={(val) => {
      setStatusFilter(val);
      setCurrentPage(1);
    }}
    placeholder="All Statuses"
    options={[
      { label: "Pending", value: "PENDING" },
      { label: "Scheduled", value: "SCHEDULED" },
      { label: "Assigned", value: "ASSIGNED" },
      { label: "In Transit", value: "IN_TRANSIT" },
      { label: "Out for Delivery", value: "OUT_FOR_DELIVERY" },
      { label: "Delivered", value: "DELIVERED" },
      { label: "Delayed", value: "DELAYED" },
      { label: "Cancelled", value: "CANCELLED" }
    ]}
  /><FilterDropdown
    value={priorityFilter}
    onChange={(val) => {
      setPriorityFilter(val);
      setCurrentPage(1);
    }}
    placeholder="All Priorities"
    options={[
      { label: "Low", value: "LOW" },
      { label: "Standard", value: "STANDARD" },
      { label: "High", value: "HIGH" },
      { label: "Urgent", value: "URGENT" }
    ]}
  /></div></div>{
    /* Shipments Table */
  }<DataTable
    columns={columns}
    data={paginatedShipments}
    isLoading={loading}
    onRowClick={(row) => navigate(`/shipments/${row.id}`)}
    emptyMessage="No shipments match the selected filters."
  />{
    /* Pagination */
  }<Pagination
    currentPage={safePage}
    totalPages={totalPages}
    onPageChange={setCurrentPage}
    totalItems={totalItems}
    pageSize={pageSize}
  />{
    /* Delete Confirmation Modal */
  }<ConfirmModal
    isOpen={!!deleteTargetId}
    onClose={() => setDeleteTargetId(null)}
    onConfirm={handleDelete}
    title="Delete Shipment"
    message="Are you sure you want to permanently delete this shipment record? This action cannot be reversed."
    confirmText="Delete"
    variant="danger"
    isLoading={isDeleting}
  /><RecoveryCopilotModal
    isOpen={Boolean(recoveryTargetId)}
    onClose={() => setRecoveryTargetId(null)}
    shipmentId={recoveryTargetId}
    onActionApplied={fetchShipments}
  /></div>;
};
