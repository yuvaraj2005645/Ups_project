import { useState, useEffect, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import { Plus, Eye, Trash2, Zap, Clock } from "lucide-react";
import { routeService } from "../../services/routeService";
import { DataTable } from "../../components/DataTable";
import { StatusBadge } from "../../components/StatusBadge";
import { SearchBar } from "../../components/SearchBar";
import { FilterDropdown } from "../../components/FilterDropdown";
import { ConfirmModal } from "../../components/ConfirmModal";
import { useToast } from "../../components/Toast";
import { useAuth } from "../../contexts/AuthContext";
import { ContextualHelpButton } from "../../components/help/ContextualHelpButton";

export const RouteListPage = () => {
  const navigate = useNavigate();
  const { success, error } = useToast();
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN" || user?.role === "SUPER_ADMIN";
  const [routes, setRoutes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [deleteTargetId, setDeleteTargetId] = useState(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const fetchRoutes = useCallback(async () => {
    setLoading(true);
    try {
      const data = await routeService.getAll({
        search: search || void 0,
        status: statusFilter || void 0
      });
      setRoutes(data || []);
    } catch (err) {
      console.error(err);
      error("Failed to load routes", "Could not retrieve logistics routes.");
    } finally {
      setLoading(false);
    }
  }, [search, statusFilter, error]);
  useEffect(() => {
    fetchRoutes();
  }, [fetchRoutes]);
  const handleDelete = async () => {
    if (!deleteTargetId) return;
    setIsDeleting(true);
    try {
      await routeService.delete(deleteTargetId);
      success("Route Removed", "Delivery route plan deleted.");
      setDeleteTargetId(null);
      fetchRoutes();
    } catch (err) {
      error("Delete failed", err.response?.data?.message || "Could not delete route");
    } finally {
      setIsDeleting(false);
    }
  };
  const columns = [
    {
      key: "name",
      header: "Route Name",
      sortable: true,
      render: (row) => <div><span className="font-semibold text-slate-800 text-xs">{row.name}</span><span className="block text-[11px] text-slate-400">{row.originName} &rarr; {row.stops?.[row.stops.length - 1]?.city || "Multiple stops"}</span></div>
    },
    {
      key: "stops",
      header: "Stops",
      render: (row) => <span className="text-xs font-semibold text-slate-700 bg-slate-100 px-2 py-0.5 rounded">{row.stops ? row.stops.length : 0} stops
        </span>
    },
    {
      key: "totalDistanceKm",
      header: "Distance",
      sortable: true,
      render: (row) => <div className="text-xs"><span className="font-bold text-slate-800">{row.totalDistanceKm} km</span></div>
    },
    {
      key: "estimatedDurationMin",
      header: "Est. Duration",
      sortable: true,
      render: (row) => {
        const hours = Math.floor(row.estimatedDurationMin / 60);
        const mins = row.estimatedDurationMin % 60;
        return <span className="text-xs text-slate-600 flex items-center space-x-1"><Clock className="w-3.5 h-3.5 text-slate-400" /><span>{hours > 0 ? `${hours}h ${mins}m` : `${mins} min`}</span></span>;
      }
    },
    {
      key: "driverName",
      header: "Driver & Vehicle",
      render: (row) => (
        <div className="text-xs">
          <span className="font-medium text-slate-800 block">{row.driverName || row.driverId || "Unassigned"}</span>
          <span className="font-mono text-[11px] text-slate-400">{row.vehicleRegistrationNumber || row.vehicleId || "No Vehicle"}</span>
        </div>
      )
    },
    {
      key: "status",
      header: "Status",
      sortable: true,
      render: (row) => <StatusBadge status={row.status} type="route" />
    },
    {
      key: "actions",
      header: "Actions",
      render: (row) => <div className="flex items-center space-x-1" onClick={(e) => e.stopPropagation()}><button
        onClick={() => navigate(`/routes/${row.id}`)}
        className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-primary hover:bg-blue-50 rounded-lg transition-colors"
        title="View Route & Map"
      ><Eye className="w-4 h-4" /></button>{isAdmin && <button
        onClick={() => setDeleteTargetId(row.id)}
        className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded-lg transition-colors"
        title="Delete Route"
      ><Trash2 className="w-4 h-4" /></button>}</div>
    }
  ];
  return <div className="space-y-6"><div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4"><div><div className="flex flex-wrap items-center gap-2"><h2 className="text-xl font-bold text-slate-900 tracking-tight">Delivery Routes Directory</h2><ContextualHelpButton topicId="dispatcher-routes-stops" label="Route Guide" /></div><p className="text-xs text-slate-500 mt-0.5">
            Plan corridors from origin warehouse to stops, or use the Assignment Wizard to assign shipments, trucks & drivers together.
          </p></div><div className="flex flex-wrap items-center gap-2.5 w-full sm:w-auto"><button
    type="button"
    onClick={() => navigate("/assign-shipments")}
    className="inline-flex items-center px-3.5 py-2.5 min-h-[40px] bg-blue-50 border border-blue-200 text-blue-700 hover:bg-blue-100 text-xs font-semibold rounded-xl transition-all"
  >Assign Shipments Wizard</button><button
    onClick={() => navigate("/routes/optimize")}
    className="inline-flex items-center px-3.5 py-2.5 min-h-[40px] bg-emerald-50 border border-emerald-200 text-emerald-700 hover:bg-emerald-100 text-xs font-semibold rounded-xl transition-all"
  ><Zap className="w-4 h-4 mr-1.5 text-emerald-600 shrink-0" />
            AI Route Optimizer
          </button><button
    onClick={() => navigate("/routes/new")}
    className="inline-flex items-center px-4 py-2.5 min-h-[40px] bg-primary hover:bg-primary-dark text-white text-xs font-semibold rounded-xl shadow-md shadow-blue-500/20 transition-all"
  ><Plus className="w-4 h-4 mr-1.5 shrink-0" />
            Create Route
          </button></div></div><div className="bg-white p-3.5 sm:p-4 rounded-xl border border-slate-200 shadow-sm flex flex-col lg:flex-row items-stretch lg:items-center justify-between gap-3"><SearchBar
    value={search}
    onChange={setSearch}
    placeholder="Search by route name, start point, destination..."
    className="w-full lg:w-80"
  /><FilterDropdown
    value={statusFilter}
    onChange={setStatusFilter}
    placeholder="All Route Statuses"
    options={[
      { label: "Draft", value: "DRAFT" },
      { label: "Planned", value: "PLANNED" },
      { label: "Active", value: "ACTIVE" },
      { label: "Completed", value: "COMPLETED" },
      { label: "Cancelled", value: "CANCELLED" }
    ]}
  /></div><DataTable
    columns={columns}
    data={routes}
    isLoading={loading}
    onRowClick={(row) => navigate(`/routes/${row.id}`)}
    emptyMessage="No routes match the current search filters."
  /><ConfirmModal
    isOpen={!!deleteTargetId}
    onClose={() => setDeleteTargetId(null)}
    onConfirm={handleDelete}
    title="Delete Delivery Route"
    message="Are you sure you want to remove this delivery route plan? Dispatched vehicles mapped to this route may be unassigned."
    confirmText="Delete"
    variant="danger"
    isLoading={isDeleting}
  /></div>;
};
