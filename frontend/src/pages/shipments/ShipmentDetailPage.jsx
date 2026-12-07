import { useState, useEffect, useCallback } from "react";
import { useParams, useNavigate } from "react-router-dom";
import {
  ArrowLeft,
  Package,
  MapPin,
  Truck,
  Navigation,
  CheckCircle2,
  AlertTriangle,
  History,
  Send
} from "lucide-react";
import { shipmentService } from "../../services/shipmentService";
import { driverService } from "../../services/driverService";
import { vehicleService } from "../../services/vehicleService";
import { routeService } from "../../services/routeService";
import { StatusBadge } from "../../components/StatusBadge";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { Breadcrumb } from "../../components/Breadcrumb";
import { useToast } from "../../components/Toast";
import { subscribeOpsSync } from "../../utils/opsSync";
export const ShipmentDetailPage = () => {
  const { id } = useParams();
  const navigate = useNavigate();
  const { success, error } = useToast();
  const [shipment, setShipment] = useState(null);
  const [history, setHistory] = useState([]);
  const [drivers, setDrivers] = useState([]);
  const [vehicles, setVehicles] = useState([]);
  const [routes, setRoutes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [newStatus, setNewStatus] = useState("PENDING");
  const [statusRemarks, setStatusRemarks] = useState("");
  const [isUpdatingStatus, setIsUpdatingStatus] = useState(false);
  const [selectedDriverId, setSelectedDriverId] = useState("");
  const [selectedVehicleId, setSelectedVehicleId] = useState("");
  const [selectedRouteId, setSelectedRouteId] = useState("");
  const [isAssigning, setIsAssigning] = useState(false);
  const fetchShipmentData = useCallback(async ({ silent = false } = {}) => {
    if (!id) return;
    if (!silent) setLoading(true);
    try {
      const [shipmentData, historyData, driverList, vehicleList, routeList] = await Promise.all([
        shipmentService.getById(id),
        shipmentService.getHistory(id).catch(() => []),
        driverService.getAll().catch(() => []),
        vehicleService.getAll().catch(() => []),
        routeService.getAll().catch(() => [])
      ]);
      setShipment(shipmentData);
      setHistory(historyData || []);
      setDrivers(driverList || []);
      setVehicles(vehicleList || []);
      setRoutes(routeList || []);
      if (shipmentData) {
        setNewStatus(shipmentData.status);
        setSelectedDriverId(shipmentData.driverId || "");
        setSelectedVehicleId(shipmentData.vehicleId || "");
        setSelectedRouteId(shipmentData.routeId || "");
      }
    } catch (err) {
      console.error(err);
      if (!silent) {
        error("Failed to load shipment details", "The requested record could not be loaded.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [id, error]);
  useEffect(() => {
    fetchShipmentData();
    const unsub = subscribeOpsSync(() => fetchShipmentData({ silent: true }));
    return () => unsub();
  }, [fetchShipmentData]);
  const handleStatusUpdate = async (e) => {
    e.preventDefault();
    if (!id || !newStatus) return;
    setIsUpdatingStatus(true);
    try {
      const updated = await shipmentService.updateStatus(id, newStatus, statusRemarks);
      setShipment(updated);
      success("Status Updated", `Shipment status changed to ${newStatus}`);
      setStatusRemarks("");
      const hData = await shipmentService.getHistory(id).catch(() => []);
      setHistory(hData);
    } catch (err) {
      error("Status update failed", err.response?.data?.message || "Could not update status");
    } finally {
      setIsUpdatingStatus(false);
    }
  };
  const handleAssignment = async (e) => {
    e.preventDefault();
    if (!id) return;
    if (!selectedDriverId || !selectedVehicleId) {
      error("Selection Required", "Select both an eligible driver and an available vehicle before assigning.");
      return;
    }
    setIsAssigning(true);
    try {
      const updated = await shipmentService.assign(id, {
        driverId: selectedDriverId,
        vehicleId: selectedVehicleId,
        routeId: selectedRouteId || void 0
      });
      setShipment(updated);
      success("Assignment Saved", "Driver, vehicle, and route assignment applied.");
      const hData = await shipmentService.getHistory(id).catch(() => []);
      setHistory(hData);
    } catch (err) {
      error("Assignment failed", err.response?.data?.message || "Could not assign resources");
    } finally {
      setIsAssigning(false);
    }
  };
  if (loading && !shipment) {
    return <LoadingSpinner fullPage message="Loading shipment details..." />;
  }
  if (!shipment) {
    return <div className="p-8 text-center space-y-4"><p className="text-slate-600">Shipment not found.</p><button
      onClick={() => navigate("/shipments")}
      className="px-4 py-2 bg-primary text-white text-xs font-semibold rounded-lg"
    >
          Back to Shipments
        </button></div>;
  }
  const assignedDriver = drivers.find((d) => d.id === shipment.driverId);
  const assignedVehicle = vehicles.find((v) => v.id === shipment.vehicleId);
  const assignedRoute = routes.find((r) => r.id === shipment.routeId);

  const selectedVehicleObj = vehicles.find((v) => v.id === selectedVehicleId);
  const selVehicleRemainingWeight = selectedVehicleObj
    ? Math.max(0, (selectedVehicleObj.maxWeightKg || 0) - (selectedVehicleObj.currentWeightKg || 0))
    : 0;
  const selVehicleRemainingVolume = selectedVehicleObj
    ? Math.max(0, (selectedVehicleObj.maxVolumeM3 || 0) - (selectedVehicleObj.currentVolumeM3 || 0))
    : 0;
  const isWeightOverCapacity = selectedVehicleObj
    ? (shipment?.weightKg || 0) > selVehicleRemainingWeight
    : false;
  const isVolumeOverCapacity = selectedVehicleObj
    ? (shipment?.volumeM3 || 0) > selVehicleRemainingVolume
    : false;
  const isCapacityExceeded = isWeightOverCapacity || isVolumeOverCapacity;
  return <div className="space-y-6 max-w-6xl mx-auto"><Breadcrumb
    items={[
      { label: "Shipments", path: "/shipments" },
      { label: `#${shipment.id.slice(-6).toUpperCase()}` }
    ]}
  />{
    /* Header bar */
  }<div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4"><div className="flex items-start sm:items-center space-x-3 min-w-0"><button
    onClick={() => navigate("/shipments")}
    aria-label="Back to Shipments"
    className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl text-slate-500 hover:text-slate-800 hover:bg-slate-100 transition-colors shrink-0"
  ><ArrowLeft className="w-5 h-5" /></button><div className="min-w-0"><div className="flex flex-wrap items-center gap-2"><h2 className="text-xl font-bold text-slate-900 tracking-tight break-words">
                Shipment #{shipment.id.slice(-6).toUpperCase()}</h2><StatusBadge status={shipment.status} /><StatusBadge status={shipment.priority} type="priority" /></div><p className="text-xs text-slate-500 mt-1 break-words">
              Customer: <span className="font-semibold text-slate-700">{shipment.customerName}</span> &bull;
              Created: {new Date(shipment.createdAt).toLocaleString()}</p></div></div><div className="flex flex-wrap items-center gap-2.5 shrink-0"><button
    onClick={() => navigate(`/shipments/${shipment.id}/track`)}
    className="inline-flex items-center px-3.5 py-2 min-h-[40px] rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-200 text-xs font-semibold hover:bg-emerald-100 transition-colors"
  ><Navigation className="w-4 h-4 mr-1.5" />
            Track Journey
          </button></div></div><div className="grid grid-cols-1 lg:grid-cols-3 gap-6">{
    /* Left Column: Shipment Specs & Locations */
  }<div className="lg:col-span-2 space-y-6">{
    /* Main Info Card */
  }<div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-6"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><Package className="w-4 h-4 text-primary shrink-0" /><span>Consignment Specifications</span></h3><div className="grid grid-cols-1 min-[360px]:grid-cols-2 sm:grid-cols-4 gap-3 sm:gap-4 p-3.5 sm:p-4 rounded-xl bg-slate-50 border border-slate-100"><div><p className="text-[11px] font-medium text-slate-400 uppercase tracking-wider">Weight</p><p className="text-base font-bold text-slate-800 mt-0.5">{shipment.weightKg} kg</p></div><div><p className="text-[11px] font-medium text-slate-400 uppercase tracking-wider">Volume</p><p className="text-base font-bold text-slate-800 mt-0.5">{shipment.volumeM3} m&sup3;</p></div><div><p className="text-[11px] font-medium text-slate-400 uppercase tracking-wider">Quantity</p><p className="text-base font-bold text-slate-800 mt-0.5">{shipment.quantity || 1} units</p></div><div><p className="text-[11px] font-medium text-slate-400 uppercase tracking-wider">Expected By</p><p className="text-base font-bold text-slate-800 mt-0.5">{shipment.expectedDeliveryDate ? new Date(shipment.expectedDeliveryDate).toLocaleDateString() : "N/A"}</p></div></div><div><p className="text-xs font-semibold text-slate-500 uppercase tracking-wider">Item Description</p><p className="text-sm text-slate-800 mt-1 break-words">{shipment.packageDescription}</p></div>{shipment.notes && <div className="p-3 bg-amber-50/70 border border-amber-200 rounded-xl text-xs text-amber-900 break-words"><span className="font-bold">Handling Notes:</span> {shipment.notes}</div>}</div>{
    /* Route & Address Points */
  }<div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-6"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><MapPin className="w-4 h-4 text-primary shrink-0" /><span>Route & Waypoints</span></h3><div className="relative pl-6 border-l-2 border-primary/30 space-y-6 ml-2">{
    /* Pickup Point */
  }<div className="relative"><div className="absolute -left-[31px] top-0.5 w-4 h-4 rounded-full bg-primary ring-4 ring-blue-50" /><div><span className="text-[11px] font-bold text-primary uppercase tracking-wider">Origin (Pickup)</span><p className="text-sm font-semibold text-slate-800 mt-0.5 break-words">{shipment.pickupAddress}</p><p className="text-xs text-slate-400 font-mono mt-0.5 break-all">
                    Lat: {shipment.pickupLat}, Lng: {shipment.pickupLng}</p></div></div>{
    /* Delivery Point */
  }<div className="relative"><div className="absolute -left-[31px] top-0.5 w-4 h-4 rounded-full bg-emerald-600 ring-4 ring-emerald-50" /><div><span className="text-[11px] font-bold text-emerald-600 uppercase tracking-wider">
                    Destination (Delivery)
                  </span><p className="text-sm font-semibold text-slate-800 mt-0.5 break-words">{shipment.deliveryAddress}</p><p className="text-xs text-slate-400 font-mono mt-0.5 break-all">
                    Lat: {shipment.deliveryLat}, Lng: {shipment.deliveryLng}</p></div></div></div></div>{
    /* Shipment Timeline & Audit Log */
  }<div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><History className="w-4 h-4 text-primary shrink-0" /><span>Status Audit History</span></h3>{history.length > 0 ? <div className="space-y-3">{history.map((h, i) => <div
    key={h.id || i}
    className="p-3 rounded-xl bg-slate-50 border border-slate-100 flex flex-col sm:flex-row sm:items-start justify-between gap-1.5 text-xs"
  ><div className="min-w-0"><div className="flex flex-wrap items-center gap-2"><span className="font-semibold text-slate-700 break-words">{h.fromStatus ? `${h.fromStatus} \u2192 ${h.toStatus}` : h.toStatus}</span><span className="text-[10px] text-slate-400">by {h.updatedBy || "System"}</span></div>{h.remarks && <p className="text-slate-500 mt-1 italic break-words">"{h.remarks}"</p>}</div><span className="text-[11px] text-slate-400 shrink-0 font-mono">{h.timestamp ? new Date(h.timestamp).toLocaleString() : ""}</span></div>)}</div> : <p className="text-xs text-slate-400 italic">No transition events recorded yet.</p>}</div></div>{
    /* Right Column: Assignments & Status Controls */
  }<div className="space-y-6">{
    /* Status Update Panel */
  }<div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><CheckCircle2 className="w-4 h-4 text-primary" /><span>Update Fulfillment Status</span></h3><form onSubmit={handleStatusUpdate} className="space-y-3"><div><label className="block text-xs font-semibold text-slate-700 mb-1">New Status</label><select
    value={newStatus}
    onChange={(e) => setNewStatus(e.target.value)}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs font-medium text-slate-800"
  ><option value="PENDING">Pending</option><option value="SCHEDULED">Scheduled</option><option value="ASSIGNED">Assigned</option><option value="IN_TRANSIT">In Transit</option><option value="OUT_FOR_DELIVERY">Out For Delivery</option><option value="DELIVERED">Delivered</option><option value="DELAYED">Delayed</option><option value="CANCELLED">Cancelled</option><option value="FAILED_DELIVERY">Failed Delivery</option><option value="RETURNED">Returned</option></select></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Status Notes / Remarks</label><textarea
    rows={2}
    value={statusRemarks}
    onChange={(e) => setStatusRemarks(e.target.value)}
    placeholder="Reason for change, transit checkpoint, etc."
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs text-slate-800"
  /></div><button
    type="submit"
    disabled={isUpdatingStatus}
    className="w-full py-2 bg-primary hover:bg-primary-dark text-white rounded-xl text-xs font-semibold shadow-sm transition-all flex items-center justify-center space-x-1.5 disabled:opacity-50"
  >{isUpdatingStatus ? <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" /> : <><Send className="w-3.5 h-3.5" /><span>Apply Status Change</span></>}</button></form></div>{
    /* Operational Assignment Panel */
  }<div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><Truck className="w-4 h-4 text-primary" /><span>Resource Assignment</span></h3><form onSubmit={handleAssignment} className="space-y-4"><div><label className="block text-xs font-semibold text-slate-700 mb-1">Assigned Driver</label><select
    value={selectedDriverId}
    onChange={(e) => setSelectedDriverId(e.target.value)}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs text-slate-800"
  ><option value="">-- No Driver Assigned --</option>{drivers.map((d) => {
    const unverified = d.verificationStatus && d.verificationStatus !== "VERIFIED";
    const inactive = d.status === "ON_LEAVE" || d.status === "INACTIVE";
    return <option key={d.id} value={d.id} disabled={(unverified || inactive) && d.id !== shipment.driverId}>{d.name} ({unverified ? `Unverified: ${d.verificationStatus}` : d.status})</option>;
  })}</select>{assignedDriver && <p className="text-[11px] text-emerald-600 mt-1">
                    Current: {assignedDriver.name} &bull; {assignedDriver.phone}</p>}</div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Assigned Vehicle</label><select
    value={selectedVehicleId}
    onChange={(e) => setSelectedVehicleId(e.target.value)}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs text-slate-800"
  ><option value="">-- No Vehicle Assigned --</option>{vehicles.map((v) => {
    const remW = Math.max(0, (v.maxWeightKg || 0) - (v.currentWeightKg || 0));
    const remV = Math.max(0, (v.maxVolumeM3 || 0) - (v.currentVolumeM3 || 0));
    const isFit = (shipment?.weightKg || 0) <= remW && (shipment?.volumeM3 || 0) <= remV;
    return <option key={v.id} value={v.id} className={!isFit ? "text-rose-600 font-semibold" : ""}>
      {v.registrationNumber} ({v.type?.replace("_", " ")}) — Avail: {remW}kg / {remV.toFixed(1)}m³ {isFit ? "✓" : "⚠️ [OVERLOAD]"}
    </option>;
  })}</select>{selectedVehicleObj && <div className={`mt-2 p-2.5 rounded-xl border text-xs ${isCapacityExceeded ? "bg-rose-50 border-rose-200 text-rose-800" : "bg-blue-50 border-blue-200 text-blue-900"}`}><div className="flex items-start space-x-2">{isCapacityExceeded ? <AlertTriangle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" /> : <CheckCircle2 className="w-4 h-4 text-blue-600 shrink-0 mt-0.5" />}<div className="flex-1"><p className="font-bold">{isCapacityExceeded ? "Vehicle Capacity Exceeded" : "Vehicle Capacity Validated"}</p><p className="text-[11px] mt-0.5">Current Load: {selectedVehicleObj.currentWeightKg}/{selectedVehicleObj.maxWeightKg} kg &bull; Consignment: +{shipment?.weightKg} kg</p><p className="text-[11px] mt-0.5">Available Space: <strong className={isWeightOverCapacity ? "text-rose-700 underline" : ""}>{selVehicleRemainingWeight} kg</strong> &bull; <strong className={isVolumeOverCapacity ? "text-rose-700 underline" : ""}>{selVehicleRemainingVolume.toFixed(1)} m³</strong></p>{isCapacityExceeded && <p className="text-[11px] text-rose-700 font-bold mt-1">⛔ Cannot allocate: consignment exceeds vehicle limits. Select a vehicle with sufficient capacity.</p>}</div></div></div>}</div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Assigned Route</label><select
    value={selectedRouteId}
    onChange={(e) => setSelectedRouteId(e.target.value)}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs text-slate-800"
  ><option value="">-- No Route Assigned --</option>{routes.map((r) => <option key={r.id} value={r.id}>{r.name} ({r.totalDistanceKm} km)
                    </option>)}</select>{assignedRoute && <p className="text-[11px] text-emerald-600 mt-1">
                    Current: {assignedRoute.name}</p>}</div><button
    type="submit"
    disabled={isAssigning || isCapacityExceeded}
    className="w-full py-2 bg-slate-900 hover:bg-slate-800 text-white rounded-xl text-xs font-semibold transition-colors flex items-center justify-center space-x-1.5 disabled:opacity-40 disabled:cursor-not-allowed"
  >{isAssigning ? <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" /> : <><Truck className="w-3.5 h-3.5" /><span>Confirm Resource Assignment</span></>}</button></form></div></div></div></div>;
};
