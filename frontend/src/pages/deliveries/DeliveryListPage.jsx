import { useState, useEffect, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import { Eye } from "lucide-react";
import { deliveryService } from "../../services/deliveryService";
import { DataTable } from "../../components/DataTable";
import { StatusBadge } from "../../components/StatusBadge";
import { SearchBar } from "../../components/SearchBar";
import { FilterDropdown } from "../../components/FilterDropdown";
import { useToast } from "../../components/Toast";
import { subscribeOpsSync } from "../../utils/opsSync";
export const DeliveryListPage = () => {
  const navigate = useNavigate();
  const { error } = useToast();
  const [deliveries, setDeliveries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const fetchDeliveries = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    try {
      const data = await deliveryService.getAll({
        search: search || void 0,
        status: statusFilter || void 0
      });
      setDeliveries(data || []);
    } catch (err) {
      console.error(err);
      if (!silent) {
        error("Failed to load deliveries", "Could not retrieve delivery dispatches.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [search, statusFilter, error]);
  useEffect(() => {
    fetchDeliveries();
    const unsub = subscribeOpsSync(() => fetchDeliveries({ silent: true }));
    return () => unsub();
  }, [fetchDeliveries]);
  const columns = [
    {
      key: "id",
      header: "Delivery ID",
      sortable: true,
      render: (row) => <span className="font-mono text-xs font-semibold text-primary">
          #{row.id.slice(-6).toUpperCase()}</span>
    },
    {
      key: "shipmentId",
      header: "Shipment & Customer",
      render: (row) => <div className="text-xs"><span className="font-mono font-semibold text-slate-700">#{row.shipmentId ? row.shipmentId.slice(-6).toUpperCase() : "N/A"}</span><span className="block text-[11px] text-slate-500">{row.customerName || "Registered Client"}</span></div>
    },
    {
      key: "destinationAddress",
      header: "Destination",
      render: (row) => <div className="text-xs"><p className="font-medium text-slate-800 truncate max-w-xs">{row.destinationAddress}</p><p className="text-[11px] text-slate-400">{row.destinationCity}</p></div>
    },
    {
      key: "scheduledDate",
      header: "Scheduled Date",
      sortable: true,
      render: (row) => <span className="text-xs text-slate-600">{row.scheduledDate}</span>
    },
    {
      key: "deliveryDate",
      header: "Delivered Time",
      sortable: true,
      render: (row) => <span className="text-xs text-slate-600">{row.deliveryDate ? new Date(row.deliveryDate).toLocaleString() : "-"}</span>
    },
    {
      key: "receiverName",
      header: "Recipient",
      render: (row) => <div className="text-xs"><span className="font-medium text-slate-800">{row.receiverName || "Pending"}</span>{(row.signatureBase64 || row.proofOfDelivery?.signatureUrl) && <span className="block text-[10px] text-emerald-600 font-semibold">Signed POD</span>}</div>
    },
    {
      key: "status",
      header: "Status",
      sortable: true,
      render: (row) => <StatusBadge status={row.status} type="delivery" />
    },
    {
      key: "actions",
      header: "Actions",
      render: (row) => <div className="flex items-center space-x-1" onClick={(e) => e.stopPropagation()}><button
        onClick={() => navigate(`/deliveries/${row.id}`)}
        className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-primary hover:bg-blue-50 rounded-lg transition-colors"
        title="View Delivery Record"
      ><Eye className="w-4 h-4" /></button></div>
    }
  ];
  return <div className="space-y-6"><div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4"><div><h2 className="text-xl font-bold text-slate-900 tracking-tight">Deliveries Registry</h2><p className="text-xs text-slate-500 mt-0.5">
            Monitor real-time proof of deliveries, receiver signatures, and dispatch completion rates.
          </p></div></div><div className="bg-white p-3.5 sm:p-4 rounded-xl border border-slate-200 shadow-sm flex flex-col lg:flex-row items-stretch lg:items-center justify-between gap-3"><SearchBar
    value={search}
    onChange={setSearch}
    placeholder="Search by receiver, address, delivery ID..."
    className="w-full lg:w-80"
  /><FilterDropdown
    value={statusFilter}
    onChange={setStatusFilter}
    placeholder="All Delivery Statuses"
    options={[
      { label: "Scheduled", value: "SCHEDULED" },
      { label: "In Transit", value: "IN_TRANSIT" },
      { label: "Out For Delivery", value: "OUT_FOR_DELIVERY" },
      { label: "Delivered", value: "DELIVERED" },
      { label: "Failed", value: "FAILED" },
      { label: "Returned", value: "RETURNED" }
    ]}
  /></div><DataTable
    columns={columns}
    data={deliveries}
    isLoading={loading}
    onRowClick={(row) => navigate(`/deliveries/${row.id}`)}
    emptyMessage="No delivery dispatches match the current filter criteria."
  /></div>;
};
