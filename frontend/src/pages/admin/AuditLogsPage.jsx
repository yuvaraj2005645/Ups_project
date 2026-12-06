import { useState, useEffect, useCallback } from "react";
import {
  ClipboardList,
  Shield,
  Search,
  Filter,
  Clock,
  User,
  Package,
  Truck,
  MapPin,
  AlertTriangle,
  RefreshCw
} from "lucide-react";
import { auditLogService } from "../../services/auditLogService";
import { DataTable } from "../../components/DataTable";
import { SearchBar } from "../../components/SearchBar";
import { FilterDropdown } from "../../components/FilterDropdown";
import { Breadcrumb } from "../../components/Breadcrumb";
import { useToast } from "../../components/Toast";

export const AuditLogsPage = () => {
  const { error } = useToast();
  const [logs, setLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [entityFilter, setEntityFilter] = useState("");
  const [actionFilter, setActionFilter] = useState("");

  const fetchLogs = useCallback(async () => {
    setLoading(true);
    try {
      const data = await auditLogService.getAll({
        search: search || undefined,
        entityType: entityFilter || undefined,
        action: actionFilter || undefined
      });
      setLogs(data || []);
    } catch (err) {
      console.error(err);
      error("Failed to load audit logs", "Could not retrieve activity trail.");
    } finally {
      setLoading(false);
    }
  }, [search, entityFilter, actionFilter, error]);

  useEffect(() => {
    fetchLogs();
  }, [fetchLogs]);

  const getEntityIcon = (type) => {
    switch (type) {
      case "SHIPMENT":
        return <Package className="w-3.5 h-3.5 text-blue-600" />;
      case "VEHICLE":
        return <Truck className="w-3.5 h-3.5 text-emerald-600" />;
      case "ROUTE":
        return <MapPin className="w-3.5 h-3.5 text-amber-600" />;
      case "USER":
        return <User className="w-3.5 h-3.5 text-purple-600" />;
      case "DELIVERY":
        return <AlertTriangle className="w-3.5 h-3.5 text-rose-600" />;
      default:
        return <ClipboardList className="w-3.5 h-3.5 text-slate-500" />;
    }
  };

  const getActionBadge = (action) => {
    const normalized = String(action || "");
    if (normalized.includes("DELETE") || normalized.includes("FAILED") || normalized.includes("DEACTIVATE")) {
      return "bg-rose-50 text-rose-700 border-rose-200";
    }
    if (normalized.includes("CREATE") || normalized.includes("ACTIVATE")) {
      return "bg-emerald-50 text-emerald-700 border-emerald-200";
    }
    if (normalized.includes("ALLOCATE") || normalized.includes("ASSIGN") || normalized.includes("DISPATCH")) {
      return "bg-blue-50 text-blue-700 border-blue-200";
    }
    return "bg-slate-50 text-slate-700 border-slate-200";
  };

  const columns = [
    {
      key: "createdAt",
      header: "Timestamp",
      sortable: true,
      render: (row) => (
        <div className="flex items-center space-x-2 text-xs text-slate-500 font-mono">
          <Clock className="w-3.5 h-3.5 text-slate-400" />
          <span>{row.createdAt ? new Date(row.createdAt).toLocaleString() : "N/A"}</span>
        </div>
      )
    },
    {
      key: "userName",
      header: "Operator / Actor",
      sortable: true,
      render: (row) => (
        <div className="flex items-center space-x-2.5">
          <div className="w-7 h-7 rounded-full bg-slate-100 border border-slate-200 flex items-center justify-center font-bold text-xs text-slate-700">
            {row.userName ? row.userName.charAt(0).toUpperCase() : "S"}
          </div>
          <div>
            <p className="font-semibold text-slate-900 text-xs">{row.userName || "System"}</p>
            <span className="text-[10px] text-slate-400 font-mono uppercase">{row.userRole || "SYSTEM"}</span>
          </div>
        </div>
      )
    },
    {
      key: "action",
      header: "Action Performed",
      sortable: true,
      render: (row) => (
        <span className={`text-[11px] font-bold px-2 py-0.5 rounded-full border ${getActionBadge(row.action)}`}>
          {row.action}
        </span>
      )
    },
    {
      key: "entityType",
      header: "Target Entity",
      sortable: true,
      render: (row) => (
        <div className="flex items-center space-x-1.5 text-xs">
          {getEntityIcon(row.entityType)}
          <span className="font-semibold text-slate-800">{row.entityType}</span>
          {row.entityId && (
            <span className="text-[11px] text-primary font-mono bg-blue-50 px-1.5 py-0.5 rounded">
              #{row.entityId.slice(-6).toUpperCase()}
            </span>
          )}
        </div>
      )
    },
    {
      key: "details",
      header: "Activity Details",
      render: (row) => (
        <p className="text-xs text-slate-600 line-clamp-2 max-w-md">{row.details || "-"}</p>
      )
    }
  ];

  return (
    <div className="space-y-6 max-w-7xl mx-auto">
      <Breadcrumb items={[{ label: "System Admin" }, { label: "Activity & Audit Logs" }]} />

      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="min-w-0">
          <div className="flex items-start sm:items-center space-x-3">
            <div className="w-10 h-10 rounded-xl bg-purple-50 text-purple-600 flex items-center justify-center shadow-sm shrink-0">
              <ClipboardList className="w-6 h-6" />
            </div>
            <div className="min-w-0">
              <h2 className="text-xl font-bold text-slate-900 tracking-tight">System Activity & Audit Logs</h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Complete forensic audit trail tracking all shipments, vehicle allocations, route dispatches, and user account modifications.
              </p>
            </div>
          </div>
        </div>
        <button
          onClick={fetchLogs}
          className="inline-flex items-center px-3.5 py-2 min-h-[40px] bg-white hover:bg-slate-50 text-slate-700 text-xs font-semibold rounded-xl border border-slate-200 shadow-sm transition-all self-start sm:self-auto space-x-1.5 shrink-0"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${loading ? "animate-spin" : ""}`} />
          <span>Refresh Trail</span>
        </button>
      </div>

      <div className="bg-white p-3.5 sm:p-4 rounded-xl border border-slate-200 shadow-sm flex flex-col lg:flex-row items-stretch lg:items-center justify-between gap-3">
        <SearchBar
          value={search}
          onChange={setSearch}
          placeholder="Search by details, actor, ID..."
          className="w-full lg:w-80"
        />
        <div className="flex flex-wrap items-center gap-2">
          <FilterDropdown
            value={entityFilter}
            onChange={setEntityFilter}
            placeholder="All Entities"
            options={[
              { label: "Shipments", value: "SHIPMENT" },
              { label: "Vehicles", value: "VEHICLE" },
              { label: "Routes", value: "ROUTE" },
              { label: "Deliveries", value: "DELIVERY" },
              { label: "Drivers", value: "DRIVER" },
              { label: "Users", value: "USER" },
              { label: "Breakdowns", value: "BREAKDOWN" },
              { label: "Inspections", value: "INSPECTION" },
              { label: "Settings", value: "SETTINGS" }
            ]}
          />
          <FilterDropdown
            value={actionFilter}
            onChange={setActionFilter}
            placeholder="All Actions"
            options={[
              { label: "Shipment Created", value: "SHIPMENT_CREATED" },
              { label: "Shipment Assigned", value: "SHIPMENT_RESOURCES_ASSIGNED" },
              { label: "Shipment Status", value: "SHIPMENT_STATUS_UPDATED" },
              { label: "Route Created", value: "ROUTE_CREATED" },
              { label: "Route Dispatched", value: "ROUTE_DISPATCHED" },
              { label: "POD Submitted", value: "POD_SUBMITTED" },
              { label: "Capacity Allocated", value: "VEHICLE_CAPACITY_ALLOCATED" },
              { label: "User Approved", value: "USER_APPROVED" },
              { label: "User Role Updated", value: "USER_ROLE_UPDATED" },
              { label: "Breakdown Reported", value: "BREAKDOWN_REPORTED" },
              { label: "Settings Updated", value: "SETTINGS_UPDATED" }
            ]}
          />
        </div>
      </div>

      <DataTable
        columns={columns}
        data={logs}
        isLoading={loading}
        emptyMessage="No activity audit records found matching the filter."
      />
    </div>
  );
};
