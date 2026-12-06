import { useState, useEffect, useCallback } from "react";
import { useParams, useNavigate, Link } from "react-router-dom";
import {
  ArrowLeft,
  CheckCircle2,
  Package,
  MapPin,
  FileCheck,
  Send,
  AlertTriangle,
  RotateCcw
} from "lucide-react";
import { deliveryService } from "../../services/deliveryService";
import { shipmentService } from "../../services/shipmentService";
import { driverService } from "../../services/driverService";
import { vehicleService } from "../../services/vehicleService";
import { StatusBadge } from "../../components/StatusBadge";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { Breadcrumb } from "../../components/Breadcrumb";
import { Modal } from "../../components/Modal";
import { useToast } from "../../components/Toast";
export const DeliveryDetailPage = () => {
  const { id } = useParams();
  const navigate = useNavigate();
  const { success, error } = useToast();
  const [delivery, setDelivery] = useState(null);
  const [shipment, setShipment] = useState(null);
  const [driver, setDriver] = useState(null);
  const [vehicle, setVehicle] = useState(null);
  const [loading, setLoading] = useState(true);
  const [newStatus, setNewStatus] = useState("SCHEDULED");
  const [notes, setNotes] = useState("");
  const [isUpdating, setIsUpdating] = useState(false);

  // Exception handling state
  const [isExceptionModalOpen, setIsExceptionModalOpen] = useState(false);
  const [exceptionReason, setExceptionReason] = useState("Recipient Not Available / Door Locked");
  const [exceptionNotes, setExceptionNotes] = useState("");
  const [isSubmittingException, setIsSubmittingException] = useState(false);
  const fetchDeliveryData = useCallback(async () => {
    if (!id) return;
    setLoading(true);
    try {
      const d = await deliveryService.getById(id);
      setDelivery(d);
      setNewStatus(d.status);
      setNotes(d.remarks || "");
      const [s, dr, v] = await Promise.all([
        d.shipmentId ? shipmentService.getById(d.shipmentId).catch(() => null) : null,
        d.driverId ? driverService.getById(d.driverId).catch(() => null) : null,
        d.vehicleId ? vehicleService.getById(d.vehicleId).catch(() => null) : null
      ]);
      setShipment(s);
      setDriver(dr);
      setVehicle(v);
    } catch (err) {
      console.error(err);
      error("Error", "Failed to load delivery record");
    } finally {
      setLoading(false);
    }
  }, [id, error]);
  useEffect(() => {
    fetchDeliveryData();
  }, [fetchDeliveryData]);
  const handleUpdateStatus = async (e) => {
    e.preventDefault();
    if (!id) return;
    setIsUpdating(true);
    try {
      const updated = await deliveryService.updateStatus(id, newStatus, notes);
      setDelivery(updated);
      success("Delivery Updated", `Status changed to ${newStatus}`);
    } catch (err) {
      error("Update failed", err.response?.data?.message || "Could not update delivery status");
    } finally {
      setIsUpdating(false);
    }
  };

  const handleReassignException = async (e) => {
    e.preventDefault();
    if (!id) return;
    setIsSubmittingException(true);
    try {
      const updated = await deliveryService.reassign(id, {
        reason: exceptionReason,
        notes: exceptionNotes
      });
      setDelivery(updated);
      setIsExceptionModalOpen(false);
      success("Exception Handled", "Delivery marked failed and shipment released to pending queue for reassignment.");
      fetchDeliveryData();
    } catch (err) {
      error("Exception logging failed", err.response?.data?.message || "Could not reassign delivery");
    } finally {
      setIsSubmittingException(false);
    }
  };
  if (loading && !delivery) {
    return <LoadingSpinner fullPage message="Loading delivery dispatch verification..." />;
  }
  if (!delivery) {
    return <div className="p-8 text-center space-y-4"><p className="text-slate-600">Delivery record not found.</p><button
      onClick={() => navigate("/deliveries")}
      className="px-4 py-2 bg-primary text-white text-xs font-semibold rounded-lg"
    >
          Back to Deliveries
        </button></div>;
  }
  return <div className="space-y-6 max-w-5xl mx-auto"><Breadcrumb
    items={[
      { label: "Deliveries", path: "/deliveries" },
      { label: `#${delivery.id.slice(-6).toUpperCase()}` }
    ]}
  />{
    /* Header bar */
  }<div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4"><div className="flex items-start sm:items-center space-x-3 min-w-0"><button
    onClick={() => navigate("/deliveries")}
    aria-label="Back to Deliveries"
    className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl text-slate-500 hover:text-slate-800 hover:bg-slate-100 transition-colors shrink-0"
  ><ArrowLeft className="w-5 h-5" /></button><div className="min-w-0"><div className="flex flex-wrap items-center gap-2"><h2 className="text-xl font-bold text-slate-900 tracking-tight break-words">
                Delivery #{delivery.id.slice(-6).toUpperCase()}</h2><StatusBadge status={delivery.status} type="delivery" /></div><p className="text-xs text-slate-500 mt-0.5 break-words">
              Scheduled Date: {delivery.scheduledDate} &bull; Destination: {delivery.destinationCity}</p></div></div><div className="flex flex-wrap items-center gap-2.5 shrink-0"><button
    onClick={() => setIsExceptionModalOpen(true)}
    className="inline-flex items-center px-3.5 py-2 min-h-[40px] rounded-xl bg-amber-50 text-amber-700 border border-amber-200 text-xs font-semibold hover:bg-amber-100 transition-colors"
  ><AlertTriangle className="w-4 h-4 mr-1.5 text-amber-600 shrink-0" />
            Report Exception & Reassign
          </button></div></div>{
    /* Exception Notice if Delivery has failure/exception */
  }{(delivery.failureReason || delivery.status === "FAILED" || delivery.status === "RETURNED") && <div className="p-4 bg-rose-50 border border-rose-200 rounded-2xl flex items-start space-x-3 text-xs text-rose-900"><AlertTriangle className="w-5 h-5 text-rose-600 shrink-0 mt-0.5" /><div className="min-w-0"><p className="font-bold text-sm">Delivery Exception Recorded</p><p className="mt-0.5 text-rose-800 break-words"><strong className="font-semibold">Reason:</strong> {delivery.failureReason || "Delivery attempt failed"}</p>{delivery.remarks && <p className="mt-0.5 text-rose-700 italic break-words">"{delivery.remarks}"</p>}<div className="mt-2.5"><button
    onClick={() => {
      if (shipment?.id) navigate(`/shipments/${shipment.id}`);
    }}
    className="inline-flex items-center px-3 py-1.5 min-h-[36px] bg-rose-600 hover:bg-rose-700 text-white rounded-lg font-semibold transition-colors"
  ><RotateCcw className="w-3.5 h-3.5 mr-1" />
                  Reassign Consignment Now &rarr;
                </button></div></div></div>}<div className="grid grid-cols-1 lg:grid-cols-3 gap-6">{
    /* Left Column: Proof of Delivery & Details */
  }<div className="lg:col-span-2 space-y-6">{
    /* Main Delivery Destination */
  }<div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><MapPin className="w-4 h-4 text-primary shrink-0" /><span>Destination Coordinates & Timing</span></h3><div className="p-3.5 sm:p-4 rounded-xl bg-slate-50 border border-slate-100 space-y-2"><p className="text-xs font-bold text-slate-800 break-words">{delivery.destinationAddress}</p><p className="text-xs text-slate-500">{delivery.destinationCity}</p><div className="flex flex-wrap items-center gap-x-4 gap-y-1 pt-2 text-xs text-slate-600"><span><strong className="text-slate-700">Scheduled:</strong> {delivery.scheduledDate}</span>{delivery.deliveryDate && <span><strong className="text-slate-700">Delivered:</strong>{" "}{new Date(delivery.deliveryDate).toLocaleString()}</span>}</div></div></div>{
    /* Proof of Delivery (POD) Panel */
  }<div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><FileCheck className="w-4 h-4 text-emerald-600 shrink-0" /><span>Electronic Proof of Delivery (e-POD)</span></h3>{delivery.signatureBase64 || delivery.proofPhotoBase64 || delivery.proofOfDelivery?.signatureUrl || delivery.receiverName ? <div className="p-4 sm:p-5 rounded-xl bg-emerald-50/50 border border-emerald-100 space-y-4"><div className="grid grid-cols-1 sm:grid-cols-3 gap-3 sm:gap-4 text-xs"><div className="min-w-0"><span className="text-slate-500">Receiver Name:</span><p className="text-sm font-bold text-slate-900 mt-0.5 break-words">{delivery.receiverName || "—"}</p></div><div className="min-w-0"><span className="text-slate-500">Receiver Phone:</span><p className="text-xs font-semibold text-slate-800 mt-0.5 break-all">{delivery.receiverPhone || "—"}</p></div><div className="min-w-0"><span className="text-slate-500">Delivered Timestamp:</span><p className="text-xs font-semibold text-slate-800 mt-0.5 break-words">{delivery.deliveryDate ? new Date(delivery.deliveryDate).toLocaleString() : "Recorded on device"}</p></div></div><div className="flex flex-wrap gap-6">{(delivery.signatureBase64 || delivery.proofOfDelivery?.signatureUrl) && <div><span className="text-xs text-slate-500 block mb-1.5 font-medium">
                        Customer Signature Verification
                      </span><div className="p-3 bg-white rounded-xl border border-slate-200 inline-block shadow-sm max-w-full"><img
    src={delivery.signatureBase64 || delivery.proofOfDelivery?.signatureUrl}
    alt="Customer Signature"
    className="max-h-24 max-w-full object-contain"
  /></div></div>}{delivery.proofPhotoBase64 && <div><span className="text-xs text-slate-500 block mb-1.5 font-medium">
                        Delivery Photograph
                      </span><div className="p-2 bg-white rounded-xl border border-slate-200 inline-block shadow-sm max-w-full"><img
    src={delivery.proofPhotoBase64}
    alt="Delivery Proof"
    className="max-h-28 max-w-full rounded-lg object-contain"
  /></div></div>}</div>{(delivery.gpsLat != null && delivery.gpsLng != null) && <div className="text-xs text-slate-600 break-all"><span className="font-semibold text-slate-700">GPS Verification:</span> {delivery.gpsLat}, {delivery.gpsLng}</div>}{delivery.customerRating != null && <div className="text-xs text-amber-800 bg-amber-50 border border-amber-200 rounded-xl p-3"><span className="font-bold">Customer Rating: {delivery.customerRating}/5 ★</span>{delivery.customerFeedback ? ` (${delivery.customerFeedback.replace(/_/g, " ")})` : ""}{delivery.customerFeedbackRemarks ? ` — "${delivery.customerFeedbackRemarks}"` : ""}</div>}{delivery.remarks && <div className="pt-2 border-t border-emerald-100 text-xs"><span className="text-slate-500 font-medium">Delivery Notes / Remarks:</span><p className="text-slate-800 mt-0.5 italic break-words">"{delivery.remarks}"</p></div>}</div> : <div className="p-8 text-center text-xs text-slate-400 bg-slate-50 rounded-xl border border-dashed border-slate-200">
                Proof of delivery not yet submitted. Awaiting driver app signature capture upon recipient arrival.
              </div>}</div>{
    /* Linked Shipment Details */
  }{shipment && <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><Package className="w-4 h-4 text-primary shrink-0" /><span>Linked Consignment Package</span></h3><Link
    to={`/shipments/${shipment.id}`}
    className="text-xs font-semibold text-primary hover:underline py-1"
  >
                  View Full Shipment &rarr;
                </Link></div><div className="grid grid-cols-2 sm:grid-cols-4 gap-4 text-xs"><div><span className="text-slate-400 block mb-0.5">Customer</span><span className="font-semibold text-slate-800 break-words">{shipment.customerName}</span></div><div><span className="text-slate-400 block mb-0.5">Weight</span><span className="font-semibold text-slate-800">{shipment.weightKg} kg</span></div><div><span className="text-slate-400 block mb-0.5">Volume</span><span className="font-semibold text-slate-800">{shipment.volumeM3} m&sup3;</span></div><div><span className="text-slate-400 block mb-0.5">Priority</span><span className="font-semibold text-slate-800">{shipment.priority}</span></div></div></div>}</div>{
    /* Right Column: Status Update & Personnel */
  }<div className="space-y-6">{
    /* Status Update Form */
  }<div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2"><CheckCircle2 className="w-4 h-4 text-primary" /><span>Update Dispatch State</span></h3><form onSubmit={handleUpdateStatus} className="space-y-3"><div><label className="block text-xs font-semibold text-slate-700 mb-1">Status</label><select
    value={newStatus}
    onChange={(e) => setNewStatus(e.target.value)}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs font-medium text-slate-800"
  ><option value="SCHEDULED">Scheduled</option><option value="IN_TRANSIT">In Transit</option><option value="OUT_FOR_DELIVERY">Out For Delivery</option><option value="DELIVERED">Delivered</option><option value="FAILED">Failed</option><option value="RETURNED">Returned</option></select></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">
                  Dispatch Notes
                </label><textarea
    rows={2}
    value={notes}
    onChange={(e) => setNotes(e.target.value)}
    placeholder="Gate code, recipient instructions, reason for delay..."
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs text-slate-800"
  /></div><button
    type="submit"
    disabled={isUpdating}
    className="w-full py-2 bg-primary hover:bg-primary-dark text-white rounded-xl text-xs font-semibold shadow-sm transition-all flex items-center justify-center space-x-1.5 disabled:opacity-50"
  >{isUpdating ? <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" /> : <><Send className="w-3.5 h-3.5" /><span>Apply Dispatch Status</span></>}</button></form></div>{
    /* Assigned Driver & Vehicle */
  }<div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4"><h3 className="text-sm font-bold text-slate-900">Personnel & Carrier Asset</h3><div><p className="text-xs font-semibold text-slate-400 uppercase tracking-wider mb-2">
                Carrier Driver
              </p>{driver ? <div className="p-3 bg-slate-50 rounded-xl border border-slate-100 flex items-center space-x-3"><div className="w-8 h-8 rounded-full bg-primary/10 text-primary flex items-center justify-center font-bold text-xs">{driver.name.charAt(0)}</div><div><p className="font-bold text-xs text-slate-900">{driver.name}</p><p className="text-[11px] text-slate-500">{driver.phone}</p></div></div> : <p className="text-xs text-slate-400 italic">No driver assigned.</p>}</div><div className="pt-2 border-t border-slate-100"><p className="text-xs font-semibold text-slate-400 uppercase tracking-wider mb-2">
                Transport Vehicle
              </p>{vehicle ? <div className="p-3 bg-slate-50 rounded-xl border border-slate-100"><p className="font-mono font-bold text-xs text-slate-900">{vehicle.registrationNumber}</p><p className="text-[11px] text-slate-500">{vehicle.manufacturer} {vehicle.model} ({vehicle.type?.replace("_", " ")})
                  </p></div> : <p className="text-xs text-slate-400 italic">No vehicle assigned.</p>}</div></div></div></div>{
    /* Exception & Reassign Modal */
  }<Modal
    isOpen={isExceptionModalOpen}
    onClose={() => setIsExceptionModalOpen(false)}
    title="Log Delivery Exception & Reassign"
  ><form onSubmit={handleReassignException} className="space-y-4"><div className="p-3 bg-amber-50 border border-amber-200 rounded-xl text-xs text-amber-900 flex items-start space-x-2"><AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" /><div><p className="font-bold">Operational Consignment Reassignment</p><p className="mt-0.5">Recording this exception will release the assigned vehicle payload and driver, returning shipment #{shipment?.id ? shipment.id.slice(-6).toUpperCase() : ""} back to the dispatch queue.</p></div></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Exception Category / Primary Reason</label><select
    value={exceptionReason}
    onChange={(e) => setExceptionReason(e.target.value)}
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
  ><option value="Recipient Not Available / Door Locked">Recipient Not Available / Door Locked</option><option value="Incorrect / Incomplete Destination Address">Incorrect / Incomplete Destination Address</option><option value="Vehicle Mechanical Breakdown">Vehicle Mechanical Breakdown</option><option value="Customer Refused Delivery / Cancelled">Customer Refused Delivery / Cancelled</option><option value="Severe Road Congestion / Weather Delay">Severe Road Congestion / Weather Delay</option><option value="Damaged Parcel / Packaging Compromised">Damaged Parcel / Packaging Compromised</option><option value="Other Operational Impediment">Other Operational Impediment</option></select></div><div><label className="block text-xs font-semibold text-slate-700 mb-1">Incident Details & Resolution Notes</label><textarea
    rows={3}
    required
    value={exceptionNotes}
    onChange={(e) => setExceptionNotes(e.target.value)}
    placeholder="Describe the roadblock encountered and recommended reassignment action..."
    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-lg text-xs text-slate-800"
  /></div><div className="flex flex-wrap justify-end gap-2.5 pt-4 border-t border-slate-100"><button
    type="button"
    onClick={() => setIsExceptionModalOpen(false)}
    className="px-4 py-2 min-h-[38px] border border-slate-200 text-slate-600 rounded-lg text-xs font-semibold hover:bg-slate-50"
  >
              Cancel
            </button><button
    type="submit"
    disabled={isSubmittingException}
    className="px-4 py-2 min-h-[38px] bg-rose-600 hover:bg-rose-700 text-white rounded-lg text-xs font-semibold shadow-sm transition-all flex items-center space-x-1.5 disabled:opacity-50"
  >{isSubmittingException ? "Processing Reassignment..." : "Confirm Exception & Reassign"}</button></div></form></Modal></div>;
};
