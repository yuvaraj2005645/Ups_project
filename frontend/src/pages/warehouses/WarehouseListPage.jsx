import { useState, useEffect, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import {
  Plus,
  Eye,
  Edit,
  Warehouse as WarehouseIcon,
  MapPin,
  Truck,
  Trash2
} from "lucide-react";
import { warehouseService } from "../../services/warehouseService";
import { ProgressBar } from "../../components/ProgressBar";
import { SearchBar } from "../../components/SearchBar";
import { Modal } from "../../components/Modal";
import { ConfirmModal } from "../../components/ConfirmModal";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { useAuth } from "../../contexts/AuthContext";

export const WarehouseListPage = () => {
  const navigate = useNavigate();
  const { success, error } = useToast();
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN" || user?.role === "SUPER_ADMIN";
  const [warehouses, setWarehouses] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [isEditing, setIsEditing] = useState(false);
  const [editId, setEditId] = useState(null);
  const [formData, setFormData] = useState({
    name: "",
    address: "",
    city: "Chennai",
    state: "Tamil Nadu",
    lat: 13.0827,
    lng: 80.2707,
    managerName: "",
    phone: "",
    totalCapacityM3: 5e3,
    occupiedCapacityM3: 0,
    status: "ACTIVE"
  });
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [deleteTargetId, setDeleteTargetId] = useState(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const fetchWarehouses = useCallback(async () => {
    setLoading(true);
    try {
      const data = await warehouseService.getAll({ search: search || void 0 });
      setWarehouses(data || []);
    } catch (err) {
      console.error(err);
      error("Failed to load warehouses", "Could not load fulfillment centers.");
    } finally {
      setLoading(false);
    }
  }, [search, error]);
  useEffect(() => {
    fetchWarehouses();
  }, [fetchWarehouses]);
  const openCreateModal = () => {
    setIsEditing(false);
    setEditId(null);
    setFormData({
      name: "",
      address: "",
      city: "Chennai",
      state: "Tamil Nadu",
      lat: 13.0827,
      lng: 80.2707,
      managerName: "",
      phone: "",
      totalCapacityM3: 5e3,
      occupiedCapacityM3: 0,
      status: "ACTIVE"
    });
    setIsModalOpen(true);
  };
  const openEditModal = (w) => {
    setIsEditing(true);
    setEditId(w.id);
    setFormData({
      name: w.name || "",
      address: w.address || "",
      city: w.city || "",
      state: w.state || "",
      lat: Number(w.lat ?? 13.0827),
      lng: Number(w.lng ?? 80.2707),
      managerName: w.managerName || "",
      phone: w.phone || "",
      totalCapacityM3: Number(w.totalCapacityM3 ?? 5000),
      occupiedCapacityM3: Number(w.occupiedCapacityM3 ?? 0),
      status: w.status || "ACTIVE"
    });
    setIsModalOpen(true);
  };
  const handleFormSubmit = async (e) => {
    e.preventDefault();
    setIsSubmitting(true);
    try {
      if (isEditing && editId) {
        await warehouseService.update(editId, formData);
        success("Hub Updated", `Warehouse ${formData.name} updated.`);
      } else {
        await warehouseService.create(formData);
        success("Hub Registered", `Warehouse ${formData.name} created.`);
      }
      setIsModalOpen(false);
      fetchWarehouses();
    } catch (err) {
      error("Save failed", err.response?.data?.message || "Could not save warehouse");
    } finally {
      setIsSubmitting(false);
    }
  };
  const handleDelete = async () => {
    if (!deleteTargetId) return;
    setIsDeleting(true);
    try {
      await warehouseService.delete(deleteTargetId);
      success("Warehouse Removed", "Fulfillment center removed.");
      setDeleteTargetId(null);
      fetchWarehouses();
    } catch (err) {
      error("Delete failed", err.response?.data?.message || "Could not delete warehouse");
    } finally {
      setIsDeleting(false);
    }
  };
  return <div className="space-y-6"><div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4"><div><h2 className="text-xl font-bold text-slate-900 tracking-tight">
            Warehouses & Logistics Hubs
          </h2><p className="text-xs text-slate-500 mt-0.5">
            Regional cross-docking facilities, storage capacities, and fleet stationing bays.
          </p></div>{isAdmin && <button
    onClick={openCreateModal}
    className="inline-flex items-center px-4 py-2.5 bg-primary hover:bg-primary-dark text-white text-xs font-semibold rounded-xl shadow-md shadow-blue-500/20 transition-all self-start sm:self-auto"
  ><Plus className="w-4 h-4 mr-1.5" />
          Add Warehouse
        </button>}</div><div className="bg-white p-3.5 sm:p-4 rounded-xl border border-slate-200 shadow-sm flex flex-col lg:flex-row items-stretch lg:items-center justify-between gap-3"><SearchBar
    value={search}
    onChange={setSearch}
    placeholder="Search by facility name, code, city..."
    className="w-full lg:w-80"
  /></div>{loading ? <LoadingSpinner message="Loading logistics warehouses..." /> : warehouses.length === 0 ? <div className="p-12 text-center text-xs text-slate-400 bg-white rounded-2xl border border-slate-200">
          No warehouse facilities found.
        </div> : <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 sm:gap-6">{warehouses.map((w) => {
    const occupied = Number(w.occupiedCapacityM3 || 0);
    const total = Number(w.totalCapacityM3 || 0);
    const available = w.availableCapacityM3 !== undefined ? Number(w.availableCapacityM3) : Math.max(0, total - occupied);
    const usedPct = total > 0 ? Math.round((occupied / total) * 100) : 0;
    return <div
      key={w.id}
      onClick={() => navigate(`/warehouses/${w.id}`)}
      className="bg-white rounded-2xl border border-slate-200 shadow-sm hover:shadow-md transition-all cursor-pointer p-4 sm:p-6 flex flex-col justify-between min-w-0"
    ><div className="min-w-0"><div className="flex items-start justify-between gap-2"><div className="min-w-0"><span className="font-mono text-xs font-bold text-primary bg-blue-50 px-2 py-0.5 rounded inline-block truncate max-w-full">{w.id}</span><h3 className="text-base font-bold text-slate-900 mt-2 break-words">{w.name}</h3><p className="text-xs text-slate-500 flex items-center mt-1"><MapPin className="w-3.5 h-3.5 mr-1 text-slate-400 shrink-0" /><span className="truncate">{w.city}, {w.state}</span></p></div><div className="w-10 h-10 rounded-xl bg-slate-50 text-slate-600 flex items-center justify-center shrink-0"><WarehouseIcon className="w-5 h-5" /></div></div><p className="text-xs text-slate-600 mt-3 line-clamp-2 break-words">{w.address}</p>{
      /* Volumetric Capacity Bar */
    }<div className="mt-5 space-y-2 pt-4 border-t border-slate-100"><div className="flex flex-wrap justify-between gap-1 text-xs"><span className="text-slate-400 font-medium">Storage Utilization</span><span className="font-bold text-slate-800">{occupied.toLocaleString()} / {total.toLocaleString()} m&sup3; ({usedPct}%)
                      </span></div><ProgressBar
      value={occupied}
      max={total}
      showPercent={false}
      size="sm"
    /><div className="flex flex-wrap justify-between gap-1 text-[11px] text-slate-500 pt-0.5"><span>Available: <strong className="text-emerald-700">{available.toLocaleString()} m&sup3;</strong></span><span>Active shipments: <strong>{w.activeShipmentsCount || 0}</strong></span></div></div></div><div className="mt-6 pt-4 border-t border-slate-100 flex flex-wrap items-center justify-between gap-2"><div className="flex items-center space-x-1.5 text-xs text-slate-600 min-w-0"><Truck className="w-4 h-4 text-slate-400 shrink-0" /><span className="truncate">{w.managerName || "Manager"}</span></div><div className="flex items-center space-x-1 shrink-0" onClick={(e) => e.stopPropagation()}><button
      onClick={() => navigate(`/warehouses/${w.id}`)}
      className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-primary hover:bg-blue-50 rounded-lg transition-colors"
      title="View Warehouse"
    ><Eye className="w-4 h-4" /></button>{isAdmin && <button
      onClick={() => openEditModal(w)}
      className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-amber-600 hover:bg-amber-50 rounded-lg transition-colors"
      title="Edit Warehouse"
    ><Edit className="w-4 h-4" /></button>}{isAdmin && <button
      onClick={() => setDeleteTargetId(w.id)}
      className="p-2 min-w-[36px] min-h-[36px] flex items-center justify-center text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded-lg transition-colors"
      title="Delete Warehouse"
    ><Trash2 className="w-4 h-4" /></button>}</div></div></div>;
  })}</div>}{
    /* Add / Edit Warehouse Modal */
  }<Modal
    isOpen={isModalOpen}
    onClose={() => setIsModalOpen(false)}
    title={isEditing ? "Edit Warehouse Facility" : "Register New Warehouse Hub"}
  ><form onSubmit={handleFormSubmit} className="space-y-4"><div className="grid grid-cols-1 sm:grid-cols-2 gap-4"><div><label className="block text-xs font-semibold text-slate-700 mb-1">
                Facility Name
              </label><input
    type="text"
    required
    value={formData.name}
    onChange={(e) => setFormData({ ...formData, name: e.target.value })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Facility Manager</label><input
    type="text"
    required
    value={formData.managerName}
    onChange={(e) => setFormData({ ...formData, managerName: e.target.value })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Contact Phone</label><input
    type="text"
    required
    value={formData.phone}
    onChange={(e) => setFormData({ ...formData, phone: e.target.value })}
    placeholder="+91 ..."
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Status</label><select
    value={formData.status}
    onChange={(e) => setFormData({ ...formData, status: e.target.value })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  ><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive</option><option value="MAINTENANCE">Maintenance</option></select></div><div className="sm:col-span-2"><label className="block text-xs font-semibold text-slate-700 mb-1">
                Physical Address
              </label><textarea
    rows={2}
    required
    value={formData.address}
    onChange={(e) => setFormData({ ...formData, address: e.target.value })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">City</label><input
    type="text"
    required
    value={formData.city}
    onChange={(e) => setFormData({ ...formData, city: e.target.value })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">State</label><input
    type="text"
    required
    value={formData.state}
    onChange={(e) => setFormData({ ...formData, state: e.target.value })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Latitude</label><input
    type="number"
    step="0.0001"
    required
    value={formData.lat ?? ""}
    onChange={(e) => setFormData({ ...formData, lat: Number(e.target.value) })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Longitude</label><input
    type="number"
    step="0.0001"
    required
    value={formData.lng ?? ""}
    onChange={(e) => setFormData({ ...formData, lng: Number(e.target.value) })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">
                Total Capacity (m&sup3;)
              </label><input
    type="number"
    required
    value={formData.totalCapacityM3 ?? ""}
    onChange={(e) => setFormData({ ...formData, totalCapacityM3: Number(e.target.value) })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">
                Occupied Storage (m&sup3;)
              </label><input
    type="number"
    required
    value={formData.occupiedCapacityM3 ?? 0}
    onChange={(e) => setFormData({ ...formData, occupiedCapacityM3: Number(e.target.value) })}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs"
  /></div></div><div className="flex flex-wrap justify-end gap-2.5 pt-4 border-t border-slate-100"><button
    type="button"
    onClick={() => setIsModalOpen(false)}
    className="px-4 py-2 min-h-[38px] border border-slate-200 text-slate-600 rounded-lg text-xs font-semibold hover:bg-slate-50"
  >
              Cancel
            </button><button
    type="submit"
    disabled={isSubmitting}
    className="px-5 py-2 min-h-[38px] bg-primary hover:bg-primary-dark text-white rounded-lg text-xs font-semibold shadow-sm disabled:opacity-50"
  >{isSubmitting ? "Saving..." : isEditing ? "Update Hub" : "Register Hub"}</button></div></form></Modal><ConfirmModal
    isOpen={!!deleteTargetId}
    onClose={() => setDeleteTargetId(null)}
    onConfirm={handleDelete}
    title="Remove Warehouse"
    message="Are you sure you want to delete this warehouse hub record? Associated vehicle home-base records will be updated."
    confirmText="Remove"
    variant="danger"
    isLoading={isDeleting}
  /></div>;
};
