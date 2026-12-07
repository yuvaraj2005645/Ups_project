import { useState, useEffect, useCallback, useRef } from "react";
import { useParams, useNavigate } from "react-router-dom";
import {
  ArrowLeft,
  User,
  Star,
  Shield,
  Truck,
  CheckCircle2,
  AlertTriangle,
  Calendar,
  Phone,
  Mail,
  MapPin,
  Edit,
  Clock,
  XCircle
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { vehicleService } from "../../services/vehicleService";
import { shipmentService } from "../../services/shipmentService";
import { deliveryService } from "../../services/deliveryService";
import { StatusBadge } from "../../components/StatusBadge";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { Breadcrumb } from "../../components/Breadcrumb";
import { useToast } from "../../components/Toast";
import { useAuth } from "../../contexts/AuthContext";
import { formatDate, formatDateTime } from "../../utils/formatters";
import { subscribeOpsSync } from "../../utils/opsSync";

const openDocumentBlobPreview = (dataUrl) => {
  if (!dataUrl || typeof window === "undefined") return;
  try {
    const [meta, b64] = dataUrl.split(",");
    const mimeMatch = meta?.match(/data:([^;]+);base64/i);
    const mime = mimeMatch ? mimeMatch[1] : "application/pdf";
    const binary = window.atob(b64 || "");
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
    const url = URL.createObjectURL(new Blob([bytes], { type: mime }));
    window.open(url, "_blank", "noopener,noreferrer");
    setTimeout(() => URL.revokeObjectURL(url), 60000);
  } catch {
    window.open(dataUrl, "_blank", "noopener,noreferrer");
  }
};

export const DriverDetailPage = () => {
  const { id } = useParams();
  const navigate = useNavigate();
  const { success, error } = useToast();
  const { user, hasRole } = useAuth();
  const isAdmin = hasRole ? hasRole("ADMIN") : user?.role === "ADMIN" || user?.role === "SUPER_ADMIN";

  const [driver, setDriver] = useState(null);
  const [vehicle, setVehicle] = useState(null);
  const [shipments, setShipments] = useState([]);
  const [deliveries, setDeliveries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [rejectionReason, setRejectionReason] = useState("");
  const [verifying, setVerifying] = useState(false);
  const verifyInFlightRef = useRef(false);

  const fetchDriverData = useCallback(async ({ silent = false } = {}) => {
    if (!id) return;
    if (!silent) {
      setLoading(true);
    }
    try {
      const d = await driverService.getById(id);
      setDriver(d);
      if (d?.vehicleId) {
        const v = await vehicleService.getById(d.vehicleId).catch(() => null);
        setVehicle(v);
      } else {
        setVehicle(null);
      }
      const [driverShipments, driverDeliveries] = await Promise.all([
        shipmentService.getByDriverId(id).catch(() => []),
        deliveryService.getByDriverId(id).catch(() => [])
      ]);
      setShipments(driverShipments || []);
      setDeliveries(driverDeliveries || []);
    } catch (err) {
      console.error(err);
      if (!silent) {
        error("Error", "Failed to load driver profile");
      }
    } finally {
      if (!silent) {
        setLoading(false);
      }
    }
  }, [id, error]);

  useEffect(() => {
    fetchDriverData();
  }, [fetchDriverData]);

  useEffect(() => {
    return subscribeOpsSync((event) => {
      if (event?.entityId === id || event?.type === "DRIVER_VERIFIED" || event?.type === "DRIVER_CREDENTIALS_SUBMITTED") {
        fetchDriverData({ silent: true });
      }
    });
  }, [id, fetchDriverData]);

  if (loading && !driver) {
    return <LoadingSpinner fullPage message="Loading driver profile & operational history..." />;
  }

  if (!driver) {
    return (
      <div className="p-8 text-center space-y-4">
        <p className="text-slate-600">Driver not found.</p>
        <button
          onClick={() => navigate("/drivers")}
          className="px-4 py-2 bg-primary text-white text-xs font-semibold rounded-lg"
        >
          Back to Drivers
        </button>
      </div>
    );
  }

  const verificationStatus = driver.verificationStatus || "PROFILE_INCOMPLETE";
  const hasExpiry = Boolean(driver.licenseExpiry && !String(driver.licenseExpiry).startsWith("1970"));
  const expiryDate = hasExpiry ? new Date(driver.licenseExpiry) : null;
  const daysUntilExpiry = expiryDate ? Math.ceil((expiryDate.getTime() - Date.now()) / (1e3 * 60 * 60 * 24)) : null;
  const isExpiringSoon = daysUntilExpiry !== null && daysUntilExpiry <= 90 && daysUntilExpiry > 0;
  const isExpired = daysUntilExpiry !== null && daysUntilExpiry <= 0;
  const successRate =
    driver.totalDeliveries > 0
      ? `${Math.round(((driver.successfulDeliveries || 0) / driver.totalDeliveries) * 100)}%`
      : "No trips";
  const ratingValue = driver.performanceRating > 0 ? driver.performanceRating.toFixed(1) : "Not rated";

  const handleVerifyDecision = async (decision) => {
    if (verifyInFlightRef.current || verifying) return;
    if (verificationStatus !== "PENDING_VERIFICATION") {
      error("Review Unavailable", "This driver profile is not currently pending verification.");
      return;
    }
    if (decision === "REJECTED" && !rejectionReason.trim()) {
      error("Reason Required", "Please provide a clear rejection reason for the driver.");
      return;
    }

    verifyInFlightRef.current = true;
    setVerifying(true);
    try {
      const updated = await driverService.verifyDriver(driver.id, {
        status: decision,
        rejectionReason: decision === "REJECTED" ? rejectionReason.trim() : null
      });
      setDriver(updated);
      setRejectionReason("");
      await fetchDriverData({ silent: true });
      success(
        decision === "VERIFIED" ? "Driver Verified" : "Verification Rejected",
        decision === "VERIFIED"
          ? "This driver's profile has been successfully verified."
          : "Driver verification rejected and the driver has been notified."
      );
    } catch (err) {
      error("Verification Failed", err.response?.data?.message || "Could not update driver verification.");
      await fetchDriverData({ silent: true });
    } finally {
      verifyInFlightRef.current = false;
      setVerifying(false);
    }
  };

  return (
    <div className="space-y-6 max-w-5xl mx-auto">
      <Breadcrumb
        items={[
          { label: "Drivers", path: "/drivers" },
          { label: driver.name }
        ]}
      />

      {/* Header bar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-start sm:items-center space-x-3 min-w-0">
          <button
            onClick={() => navigate("/drivers")}
            aria-label="Back to Drivers"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl text-slate-500 hover:text-slate-800 hover:bg-slate-100 transition-colors shrink-0"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <div className="flex items-start sm:items-center space-x-3 min-w-0">
            <div className="w-12 h-12 rounded-2xl bg-primary/10 text-primary flex items-center justify-center font-bold text-lg shrink-0">
              {driver.name.charAt(0)}
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-xl font-bold text-slate-900 tracking-tight break-words">{driver.name}</h2>
                <StatusBadge status={driver.status} type="driver" />
                <StatusBadge status={verificationStatus} />
              </div>
              <p className="text-xs text-slate-500 mt-0.5">
                {driver.city || "Location unset"} &bull; {driver.experienceYears || 0} Years Commercial Driving
              </p>
            </div>
          </div>
        </div>
        {isAdmin && (
          <button
            onClick={() => navigate(`/drivers/${driver.id}/edit`)}
            className="inline-flex items-center px-4 py-2 min-h-[40px] rounded-xl bg-white text-slate-700 border border-slate-200 text-xs font-semibold hover:bg-slate-50 transition-colors self-start sm:self-auto shrink-0"
          >
            <Edit className="w-4 h-4 mr-1.5" />
            Edit Driver
          </button>
        )}
      </div>

      {/* Admin Verification Review Card */}
      {isAdmin && (
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm space-y-4" data-testid="verification-review-card">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="min-w-0">
              <h3 className="text-sm font-bold text-slate-900">Onboarding Verification Review</h3>
              <p className="text-xs text-slate-500 mt-0.5">
                Review driver license credentials and uploaded documentation before approving route dispatch eligibility.
              </p>
            </div>
            <StatusBadge status={verificationStatus} />
          </div>

          {driver.licenseDocumentData && (
            <div className="p-3 rounded-xl bg-slate-50 border border-slate-200 space-y-2">
              <p className="text-xs font-semibold text-slate-700 break-words">
                Uploaded License Document: {driver.licenseDocumentName || "document"}
              </p>
              {driver.licenseDocumentData.startsWith("data:image/") ? (
                <img
                  src={driver.licenseDocumentData}
                  alt="Driver license document"
                  className="max-h-48 max-w-full rounded-lg border border-slate-200 object-contain"
                />
              ) : (
                <div className="flex flex-wrap items-center gap-3">
                  <button
                    type="button"
                    onClick={() => openDocumentBlobPreview(driver.licenseDocumentData)}
                    className="px-3 py-1.5 rounded-lg bg-blue-50 hover:bg-blue-100 text-blue-700 text-xs font-semibold border border-blue-200"
                  >
                    Preview Uploaded Document
                  </button>
                  <a
                    href={driver.licenseDocumentData}
                    download={driver.licenseDocumentName || "driver-license.pdf"}
                    className="inline-block text-xs font-semibold text-blue-600 hover:underline py-1"
                  >
                    Download File
                  </a>
                </div>
              )}
            </div>
          )}

          {verificationStatus === "VERIFIED" && (
            <div
              className="p-4 rounded-xl bg-emerald-50 border border-emerald-200 flex items-start gap-3"
              data-testid="driver-verified-banner"
            >
              <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0 mt-0.5" />
              <div className="text-xs text-emerald-900 space-y-1">
                <p className="font-bold text-sm text-emerald-950">
                  This driver&apos;s profile has been successfully verified.
                </p>
                <div className="flex flex-wrap gap-x-4 gap-y-1 text-emerald-800">
                  {driver.verifiedAt && (
                    <span>Verified on: <strong>{formatDateTime(driver.verifiedAt)}</strong></span>
                  )}
                  {driver.verifiedBy && (
                    <span>Verified by: <strong>{driver.verifiedBy}</strong></span>
                  )}
                </div>
              </div>
            </div>
          )}

          {verificationStatus === "REJECTED" && (
            <div
              className="p-4 rounded-xl bg-rose-50 border border-rose-200 flex items-start gap-3"
              data-testid="driver-rejected-banner"
            >
              <XCircle className="w-5 h-5 text-rose-600 shrink-0 mt-0.5" />
              <div className="text-xs text-rose-900 space-y-1 min-w-0">
                <p className="font-bold text-sm text-rose-950">Verification Rejected</p>
                <p className="break-words">
                  Rejection Reason: <strong>{driver.rejectionReason || "No reason recorded."}</strong>
                </p>
                {(driver.verifiedBy || driver.verifiedAt) && (
                  <p className="text-rose-700">
                    Reviewed {driver.verifiedBy ? `by ${driver.verifiedBy}` : ""}{" "}
                    {driver.verifiedAt ? `on ${formatDateTime(driver.verifiedAt)}` : ""}. Awaiting driver correction and resubmission.
                  </p>
                )}
              </div>
            </div>
          )}

          {verificationStatus === "PROFILE_INCOMPLETE" && (
            <div
              className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 flex items-start gap-2.5 text-xs text-slate-600"
              data-testid="driver-incomplete-banner"
            >
              <Clock className="w-4 h-4 text-slate-500 shrink-0 mt-0.5" />
              <span>
                This driver has not yet completed profile details and driving licence submission for verification.
              </span>
            </div>
          )}

          {verificationStatus === "PENDING_VERIFICATION" && (
            <div
              className="flex flex-col sm:flex-row gap-2.5 items-stretch sm:items-center"
              data-testid="verification-action-panel"
            >
              <input
                type="text"
                value={rejectionReason}
                onChange={(e) => setRejectionReason(e.target.value)}
                placeholder="Rejection reason (required if rejecting)..."
                disabled={verifying}
                className="flex-1 min-w-0 min-h-[40px] px-3 py-2 text-xs border border-slate-200 rounded-xl bg-slate-50 focus:bg-white outline-none disabled:opacity-60"
              />
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  disabled={verifying}
                  onClick={() => handleVerifyDecision("VERIFIED")}
                  className="flex-1 sm:flex-none px-4 py-2 min-h-[40px] bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-xl disabled:opacity-50"
                >
                  {verifying ? "Processing..." : "Approve & Verify"}
                </button>
                <button
                  type="button"
                  disabled={verifying}
                  onClick={() => handleVerifyDecision("REJECTED")}
                  className="flex-1 sm:flex-none px-4 py-2 min-h-[40px] bg-rose-600 hover:bg-rose-700 text-white text-xs font-semibold rounded-xl disabled:opacity-50"
                >
                  Reject
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {/* License Warning Banner if Expiring Soon */}
      {(isExpiringSoon || isExpired) && (
        <div
          className={`p-4 rounded-2xl border flex items-start sm:items-center space-x-3 text-xs ${
            isExpired ? "bg-rose-50 border-rose-200 text-rose-800" : "bg-amber-50 border-amber-200 text-amber-800"
          }`}
        >
          <AlertTriangle className="w-5 h-5 shrink-0" />
          <div className="min-w-0">
            <span className="font-bold">{isExpired ? "COMMERCIAL LICENSE EXPIRED" : "LICENSE EXPIRING SOON"}</span>
            <p className="mt-0.5 break-words">
              License #{driver.licenseNumber || "—"} {isExpired ? "expired on" : "expires on"}{" "}
              {formatDate(driver.licenseExpiry)} ({daysUntilExpiry} days remaining). Please initiate renewal with transport authority.
            </p>
          </div>
        </div>
      )}

      {/* 3 Metric Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 rounded-xl bg-amber-50 text-amber-500 shrink-0">
            <Star className="w-6 h-6 fill-current" />
          </div>
          <div className="min-w-0">
            <h3 className="text-2xl font-bold text-slate-900">{ratingValue}</h3>
            <p className="text-xs text-slate-400 mt-0.5">Customer Rating / 5.0</p>
          </div>
        </div>
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 rounded-xl bg-emerald-50 text-emerald-600 shrink-0">
            <CheckCircle2 className="w-6 h-6" />
          </div>
          <div className="min-w-0">
            <h3 className="text-2xl font-bold text-slate-900">{driver.totalDeliveries || 0}</h3>
            <p className="text-xs text-slate-400 mt-0.5">Total Trips Completed</p>
          </div>
        </div>
        <div className="bg-white p-4 sm:p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
          <div className="p-3 rounded-xl bg-blue-50 text-primary shrink-0">
            <Shield className="w-6 h-6" />
          </div>
          <div className="min-w-0">
            <h3 className="text-2xl font-bold text-slate-900">{successRate}</h3>
            <p className="text-xs text-slate-400 mt-0.5">Successful Delivery SLA</p>
          </div>
        </div>
      </div>

      {/* Driver Contact & Vehicle Info */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4 min-w-0">
          <h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2">
            <User className="w-4 h-4 text-primary shrink-0" />
            <span>Driver Credentials & Contact</span>
          </h3>
          <div className="divide-y divide-slate-100 text-xs">
            <div className="py-2.5 flex flex-wrap items-center justify-between gap-2">
              <span className="text-slate-400 flex items-center shrink-0">
                <Phone className="w-3.5 h-3.5 mr-1.5" /> Mobile Phone
              </span>
              <span className="font-semibold text-slate-800 break-all text-right">{driver.phone}</span>
            </div>
            <div className="py-2.5 flex flex-wrap items-center justify-between gap-2">
              <span className="text-slate-400 flex items-center shrink-0">
                <Mail className="w-3.5 h-3.5 mr-1.5" /> Email
              </span>
              <span className="font-semibold text-slate-800 break-all text-right">{driver.email}</span>
            </div>
            <div className="py-2.5 flex flex-wrap items-center justify-between gap-2">
              <span className="text-slate-400 flex items-center shrink-0">
                <Shield className="w-3.5 h-3.5 mr-1.5" /> License Number
              </span>
              <span className="font-mono font-semibold text-slate-800 break-all text-right">
                {driver.licenseNumber || "Not submitted"}
              </span>
            </div>
            <div className="py-2.5 flex flex-wrap items-center justify-between gap-2">
              <span className="text-slate-400 flex items-center shrink-0">
                <Shield className="w-3.5 h-3.5 mr-1.5" /> License Type
              </span>
              <span className="font-semibold text-slate-800 text-right">{driver.licenseType || "Not specified"}</span>
            </div>
            <div className="py-2.5 flex flex-wrap items-center justify-between gap-2">
              <span className="text-slate-400 flex items-center shrink-0">
                <Calendar className="w-3.5 h-3.5 mr-1.5" /> License Expiry
              </span>
              <span className="font-semibold text-slate-800 text-right">{formatDate(driver.licenseExpiry)}</span>
            </div>
            <div className="py-2.5 flex flex-col sm:flex-row sm:items-start justify-between gap-1.5">
              <span className="text-slate-400 flex items-center shrink-0">
                <MapPin className="w-3.5 h-3.5 mr-1.5 shrink-0" /> Residence Address
              </span>
              <span className="font-semibold text-slate-800 sm:text-right break-words min-w-0">{driver.address}</span>
            </div>
          </div>
        </div>

        {/* Assigned Vehicle */}
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4 min-w-0">
          <h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2">
            <Truck className="w-4 h-4 text-primary shrink-0" />
            <span>Assigned Fleet Vehicle</span>
          </h3>
          {vehicle ? (
            <div className="p-4 rounded-xl bg-slate-50 border border-slate-100 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="min-w-0">
                  <span className="font-mono font-bold text-sm text-slate-900 break-all">
                    {vehicle.registrationNumber}
                  </span>
                  <p className="text-xs text-slate-500 break-words">
                    {vehicle.manufacturer} {vehicle.model} ({vehicle.type?.replace("_", " ")})
                  </p>
                </div>
                <StatusBadge status={vehicle.status} type="vehicle" />
              </div>
              <div className="grid grid-cols-2 gap-2 pt-2 border-t border-slate-200 text-xs">
                <div>
                  <span className="text-slate-400">Max Payload:</span>
                  <p className="font-semibold text-slate-800">{vehicle.maxWeightKg} kg</p>
                </div>
                <div>
                  <span className="text-slate-400">Fuel Type:</span>
                  <p className="font-semibold text-slate-800">{vehicle.fuelType}</p>
                </div>
              </div>
              <button
                onClick={() => navigate(`/fleet/${vehicle.id}`)}
                className="w-full mt-2 py-2 min-h-[38px] text-xs font-semibold text-primary bg-white border border-slate-200 rounded-lg hover:bg-slate-50 transition-colors"
              >
                Inspect Vehicle Telemetry &rarr;
              </button>
            </div>
          ) : (
            <div className="p-8 text-center text-xs text-slate-400 bg-slate-50 rounded-xl border border-dashed border-slate-200">
              No vehicle currently assigned to this driver.
            </div>
          )}
        </div>
      </div>

      {/* Active Consignments */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm overflow-hidden">
        <div className="p-4 sm:p-5 border-b border-slate-100">
          <h3 className="text-sm font-bold text-slate-900">Current Assigned Shipments ({shipments.length})</h3>
          <p className="text-xs text-slate-500">Shipments currently out on delivery with this driver</p>
        </div>
        <div className="divide-y divide-slate-100">
          {shipments.length > 0 ? (
            shipments.map((s) => (
              <div
                key={s.id}
                onClick={() => navigate(`/shipments/${s.id}`)}
                className="p-4 hover:bg-slate-50 cursor-pointer flex flex-col sm:flex-row sm:items-center justify-between gap-2 transition-colors"
              >
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-bold text-xs text-primary font-mono">
                      #{s.id.slice(-6).toUpperCase()}
                    </span>
                    <span className="text-xs font-semibold text-slate-800 break-words">{s.customerName}</span>
                    <StatusBadge status={s.status} />
                  </div>
                  <p className="text-xs text-slate-400 mt-0.5 break-words">{s.deliveryAddress}</p>
                </div>
                <div className="sm:text-right shrink-0 flex sm:block items-center gap-2">
                  <span className="text-xs font-bold text-slate-700">{s.weightKg} kg</span>
                  <span className="block text-[11px] text-slate-400">{s.priority}</span>
                </div>
              </div>
            ))
          ) : (
            <div className="p-8 text-center text-xs text-slate-400">
              No active shipments currently on this driver&apos;s manifest.
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
