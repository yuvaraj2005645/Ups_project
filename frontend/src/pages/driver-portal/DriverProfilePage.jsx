import { useState, useEffect, useCallback, useMemo } from "react";
import { useNavigate } from "react-router-dom";
import {
  User,
  Shield,
  Star,
  CheckCircle2,
  Truck,
  Phone,
  Mail,
  Calendar,
  AlertTriangle,
  Power,
  Edit3,
  Save,
  X,
  MapPin,
  FileCheck,
  Lock,
  Smartphone,
  History,
  Activity,
  Camera,
  LogOut,
  Wrench,
  ClipboardCheck,
  Navigation,
  RefreshCw,
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { vehicleService } from "../../services/vehicleService";
import { authService } from "../../services/authService";
import { useAuth } from "../../contexts/AuthContext";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { StatusBadge } from "../../components/StatusBadge";
import { useToast } from "../../components/Toast";
import { formatDate, formatDateTime, formatStatus } from "../../utils/formatters";
import { emitOpsSync, subscribeOpsSync } from "../../utils/opsSync";

const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
const ALLOWED_PHOTO_TYPES = ["image/png", "image/jpeg", "image/jpg", "image/webp"];

const TABS = [
  { key: "OVERVIEW", label: "Overview & Verification", icon: User },
  { key: "PERSONAL", label: "Personal & Employment", icon: FileCheck },
  { key: "PERFORMANCE", label: "Performance", icon: Star },
  { key: "SECURITY", label: "Security & 2FA", icon: Lock },
  { key: "ACTIVITY", label: "Activity & Ops Logs", icon: Activity },
];

export const DriverProfilePage = () => {
  const navigate = useNavigate();
  const { logout } = useAuth();
  const { success, error } = useToast();

  const [activeTab, setActiveTab] = useState("OVERVIEW");
  const [driver, setDriver] = useState(null);
  const [vehicle, setVehicle] = useState(null);
  const [deliveries, setDeliveries] = useState([]);
  const [inspections, setInspections] = useState([]);
  const [breakdowns, setBreakdowns] = useState([]);
  const [tripLogs, setTripLogs] = useState([]);
  const [activityLogs, setActivityLogs] = useState([]);

  const [loading, setLoading] = useState(true);
  const [isUpdatingShift, setIsUpdatingShift] = useState(false);

  // Edit mode (Personal & Contact)
  const [editing, setEditing] = useState(false);
  const [editForm, setEditForm] = useState({
    phone: "",
    address: "",
    city: "",
    emergencyContact: "",
    profilePhotoData: "",
  });
  const [saving, setSaving] = useState(false);

  // Security & 2FA state
  const [securityLoading, setSecurityLoading] = useState(false);
  const [twoFactorStatus, setTwoFactorStatus] = useState({ enabled: false });
  const [twoFactorSetup, setTwoFactorSetup] = useState(null);
  const [twoFactorOtp, setTwoFactorOtp] = useState("");
  const [disablePassword, setDisablePassword] = useState("");
  const [sessions, setSessions] = useState([]);
  const [loginHistory, setLoginHistory] = useState([]);
  const [passwordForm, setPasswordForm] = useState({
    currentPassword: "",
    newPassword: "",
    confirmPassword: "",
  });
  const [passwordSaving, setPasswordSaving] = useState(false);

  const loadProfileData = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    try {
      const d = await driverService.getMe();
      setDriver(d);
      setEditForm({
        phone: d?.phone || "",
        address: d?.address || "",
        city: d?.city || "",
        emergencyContact: d?.emergencyContact || "",
        profilePhotoData: d?.profilePhotoData || "",
      });

      const [v, delivList, inspList, brkList, tripList, actList] = await Promise.all([
        d?.vehicleId ? vehicleService.getById?.(d.vehicleId).catch(() => null) : Promise.resolve(null),
        driverService.getMyDeliveries?.().catch(() => []) ?? Promise.resolve([]),
        driverService.getMyInspections?.().catch(() => []) ?? Promise.resolve([]),
        driverService.getMyBreakdowns?.().catch(() => []) ?? Promise.resolve([]),
        driverService.getMyTripLogs?.().catch(() => []) ?? Promise.resolve([]),
        driverService.getMyProfileActivity?.().catch(() => []) ?? Promise.resolve([]),
      ]);

      setVehicle(v || null);
      setDeliveries(Array.isArray(delivList) ? delivList : []);
      setInspections(Array.isArray(inspList) ? inspList : []);
      setBreakdowns(Array.isArray(brkList) ? brkList : []);
      setTripLogs(Array.isArray(tripList) ? tripList : []);
      setActivityLogs(Array.isArray(actList) ? actList : []);
    } catch (err) {
      if (!silent) {
        error("Error", err.response?.data?.message || "Could not load driver profile.");
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, [error]);

  const loadSecurityData = useCallback(async () => {
    setSecurityLoading(true);
    try {
      const [tf, sess, hist] = await Promise.all([
        authService.getTwoFactorStatus?.().catch(() => ({ enabled: false })) ?? Promise.resolve({ enabled: false }),
        authService.getSessions?.().catch(() => []) ?? Promise.resolve([]),
        authService.getLoginHistory?.().catch(() => []) ?? Promise.resolve([]),
      ]);
      setTwoFactorStatus(tf || { enabled: false });
      setSessions(Array.isArray(sess) ? sess : sess?.activeSessions || []);
      setLoginHistory(Array.isArray(hist) ? hist : []);
    } finally {
      setSecurityLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProfileData();
    const unsub = subscribeOpsSync(() => loadProfileData({ silent: true }), null, "/driver/stream");
    return () => unsub();
  }, [loadProfileData]);

  useEffect(() => {
    if (activeTab === "SECURITY") {
      loadSecurityData();
    }
  }, [activeTab, loadSecurityData]);

  const toggleShiftDuty = async () => {
    if (!driver) return;
    setIsUpdatingShift(true);
    const nextStatus = driver.status === "AVAILABLE" ? "ON_LEAVE" : "AVAILABLE";
    try {
      const updated = await driverService.updateMe({ status: nextStatus });
      setDriver(updated);
      emitOpsSync("driver", { id: driver.id, status: nextStatus });
      success(
        "Shift Updated",
        nextStatus === "AVAILABLE" ? "You are now ON DUTY & AVAILABLE" : "You are now OFF DUTY"
      );
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not update duty status.");
    } finally {
      setIsUpdatingShift(false);
    }
  };

  const handlePhotoUpload = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    e.target.value = "";
    if (!ALLOWED_PHOTO_TYPES.includes(file.type)) {
      error("Unsupported Image", "Please upload a PNG, JPG, or WEBP image.");
      return;
    }
    if (file.size > MAX_PHOTO_BYTES) {
      error("File Too Large", "Profile photo must be smaller than 5 MB.");
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === "string") {
        setEditForm((prev) => ({ ...prev, profilePhotoData: reader.result }));
      }
    };
    reader.readAsDataURL(file);
  };

  const handleEditSave = async (e) => {
    if (e) e.preventDefault();
    if (
      !editForm.phone.trim() &&
      !editForm.address.trim() &&
      !editForm.city.trim() &&
      !editForm.emergencyContact.trim() &&
      editForm.profilePhotoData === (driver?.profilePhotoData || "")
    ) {
      error("Validation", "Please update at least one field.");
      return;
    }
    setSaving(true);
    try {
      const updated = await driverService.updateMe({
        phone: editForm.phone.trim() || undefined,
        address: editForm.address.trim() || undefined,
        city: editForm.city.trim() || undefined,
        emergencyContact: editForm.emergencyContact.trim() || undefined,
        profilePhotoData: editForm.profilePhotoData || undefined,
      });
      setDriver(updated);
      setEditing(false);
      emitOpsSync("driver", { id: driver?.id });
      success("Profile Updated", "Your contact and profile information has been saved.");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not save profile.");
    } finally {
      setSaving(false);
    }
  };

  const handleCancelEdit = () => {
    setEditForm({
      phone: driver?.phone || "",
      address: driver?.address || "",
      city: driver?.city || "",
      emergencyContact: driver?.emergencyContact || "",
      profilePhotoData: driver?.profilePhotoData || "",
    });
    setEditing(false);
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (passwordForm.newPassword.length < 8) {
      error("Weak Password", "New password must be at least 8 characters long.");
      return;
    }
    if (passwordForm.newPassword !== passwordForm.confirmPassword) {
      error("Password Mismatch", "New password and confirmation do not match.");
      return;
    }
    setPasswordSaving(true);
    try {
      await authService.changePassword({
        currentPassword: passwordForm.currentPassword,
        newPassword: passwordForm.newPassword,
      });
      setPasswordForm({ currentPassword: "", newPassword: "", confirmPassword: "" });
      success("Password Changed", "Your password has been updated. Please sign in again.");
      logout?.();
      navigate("/login");
    } catch (err) {
      error("Change Failed", err.response?.data?.message || "Could not update password.");
    } finally {
      setPasswordSaving(false);
    }
  };

  const handleSetup2FA = async () => {
    try {
      const res = await authService.setupTwoFactor();
      setTwoFactorSetup(res);
    } catch (err) {
      error("2FA Error", err.response?.data?.message || "Could not initiate 2FA setup.");
    }
  };

  const handleVerify2FA = async (e) => {
    e.preventDefault();
    if (!twoFactorOtp.trim()) return;
    try {
      await authService.verifyTwoFactor(twoFactorOtp.trim());
      setTwoFactorSetup(null);
      setTwoFactorOtp("");
      await loadSecurityData();
      success("2FA Enabled", "Two-factor authentication is now active.");
    } catch (err) {
      error("Verification Failed", err.response?.data?.message || "Invalid verification code.");
    }
  };

  const handleDisable2FA = async (e) => {
    e.preventDefault();
    if (!disablePassword) {
      error("Password Required", "Enter your current password to disable 2FA.");
      return;
    }
    try {
      await authService.disableTwoFactor(disablePassword);
      setDisablePassword("");
      await loadSecurityData();
      success("2FA Disabled", "Two-factor authentication has been disabled.");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not disable 2FA.");
    }
  };

  const handleLogoutOtherSessions = async () => {
    try {
      await authService.logoutOtherSessions();
      await loadSecurityData();
      success("Sessions Cleared", "All other active devices have been signed out.");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not sign out other sessions.");
    }
  };

  const performanceStats = useMemo(() => {
    const rated = deliveries.filter((d) => Number(d.customerRating) > 0);
    const avgRated = rated.length > 0
      ? (rated.reduce((sum, d) => sum + Number(d.customerRating), 0) / rated.length).toFixed(1)
      : null;
    const failedCount = deliveries.filter((d) => d.status === "FAILED" || d.status === "RETURNED").length;
    const deliveredCount = deliveries.filter((d) => d.status === "DELIVERED").length;
    return {
      ratedCount: rated.length,
      avgRated,
      failedCount,
      deliveredCount,
      totalRecords: deliveries.length,
    };
  }, [deliveries]);

  if (loading) return <LoadingSpinner fullPage message="Loading driver profile..." />;
  if (!driver) return <div className="p-8 text-center text-slate-500">Driver profile not found.</div>;

  const hasValidExpiry = Boolean(driver.licenseExpiry && !String(driver.licenseExpiry).startsWith("1970"));
  const expiryDate = hasValidExpiry ? new Date(driver.licenseExpiry) : null;
  const daysUntilExpiry = expiryDate ? Math.ceil((expiryDate.getTime() - Date.now()) / (1e3 * 60 * 60 * 24)) : null;
  const isExpiringSoon = daysUntilExpiry !== null && daysUntilExpiry <= 90 && daysUntilExpiry > 0;
  const isExpired = daysUntilExpiry !== null && daysUntilExpiry <= 0;
  const isAvailable = driver.status === "AVAILABLE";
  const verificationStatus = driver.verificationStatus || "PROFILE_INCOMPLETE";
  const slaRate = driver.totalDeliveries > 0
    ? `${Math.round(((driver.successfulDeliveries || 0) / driver.totalDeliveries) * 100)}%`
    : "No trips yet";
  const ratingDisplay = driver.performanceRating > 0 ? driver.performanceRating.toFixed(1) : "Not rated";

  return (
    <div className="space-y-6 max-w-5xl mx-auto">
      {/* Top Banner with Duty Toggle */}
      <div className="bg-white rounded-2xl border border-slate-200 p-4 sm:p-6 shadow-sm flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-center space-x-3 sm:space-x-4 min-w-0">
          {driver.profilePhotoData ? (
            <img src={driver.profilePhotoData} alt={driver.name} className="w-14 h-14 rounded-2xl object-cover border border-slate-200 shadow-sm shrink-0" />
          ) : (
            <div className="w-14 h-14 rounded-2xl bg-blue-50 text-blue-600 flex items-center justify-center font-bold text-xl shadow-sm shrink-0">
              {driver.name?.charAt(0) || "D"}
            </div>
          )}
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-lg sm:text-xl font-bold text-slate-900 tracking-tight break-words">{driver.name}</h2>
              <StatusBadge status={driver.status} type="driver" />
              <StatusBadge status={verificationStatus} />
            </div>
            <p className="text-xs text-slate-500 mt-0.5 break-words">
              {driver.city || "Location not set"} &bull; {driver.experienceYears || 0} Years Commercial Driving Experience
              {driver.id ? ` · ID: ${driver.id}` : ""}
            </p>
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2 self-start sm:self-auto">
          <button
            type="button"
            onClick={() => navigate("/driver/complete-profile")}
            className="px-3.5 py-2.5 min-h-[40px] rounded-xl text-xs font-semibold border border-slate-200 bg-slate-50 hover:bg-slate-100 text-slate-700 flex items-center gap-1.5"
          >
            <FileCheck className="w-3.5 h-3.5 text-emerald-600 shrink-0" />
            <span>{verificationStatus === "VERIFIED" ? "Credentials" : "Complete Verification"}</span>
          </button>
          <button
            onClick={toggleShiftDuty}
            disabled={isUpdatingShift || verificationStatus !== "VERIFIED"}
            title={verificationStatus !== "VERIFIED" ? "Account must be verified by Admin before toggling duty" : ""}
            className={`px-4 py-2.5 min-h-[40px] rounded-xl text-xs font-bold transition-all flex items-center space-x-2 disabled:opacity-50 ${
              isAvailable
                ? "bg-rose-50 border border-rose-200 text-rose-700 hover:bg-rose-100"
                : "bg-emerald-600 hover:bg-emerald-700 text-white shadow-sm"
            }`}
          >
            <Power className="w-4 h-4 shrink-0" />
            <span>{isAvailable ? "Clock Off Duty" : "Go On Duty (Available)"}</span>
          </button>
        </div>
      </div>

      {/* Onboarding / Verification Banner */}
      {verificationStatus !== "VERIFIED" && (
        <div className={`p-4 rounded-2xl border flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs ${
          verificationStatus === "REJECTED"
            ? "bg-rose-50 border-rose-200 text-rose-900"
            : "bg-amber-50 border-amber-200 text-amber-900"
        }`}>
          <div className="flex items-start gap-2.5">
            <AlertTriangle className="w-5 h-5 shrink-0 mt-0.5" />
            <div>
              <p className="font-bold">
                {verificationStatus === "PENDING_VERIFICATION"
                  ? "Verification Pending Admin Review"
                  : verificationStatus === "REJECTED"
                  ? "Verification Rejected"
                  : "Driver Onboarding Incomplete"}
              </p>
              <p className="mt-0.5 opacity-90">
                {verificationStatus === "REJECTED"
                  ? `Reason: ${driver.rejectionReason || "Please fix your license details and resubmit."}`
                  : verificationStatus === "PENDING_VERIFICATION"
                  ? "Your driving license and credentials have been submitted for approval."
                  : "Upload your driving license details and identity verification to unlock route assignments."}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate("/driver/complete-profile")}
            className="px-3.5 py-2 rounded-xl bg-slate-900 text-white font-semibold shrink-0 hover:bg-slate-800"
          >
            {verificationStatus === "PENDING_VERIFICATION" ? "View Submission" : "Complete Profile"}
          </button>
        </div>
      )}

      {/* License Warning */}
      {(isExpiringSoon || isExpired) && (
        <div
          className={`p-4 rounded-2xl border flex items-center space-x-3 text-xs ${
            isExpired ? "bg-rose-50 border-rose-200 text-rose-800" : "bg-amber-50 border-amber-200 text-amber-800"
          }`}
        >
          <AlertTriangle className="w-5 h-5 shrink-0" />
          <div>
            <span className="font-bold">{isExpired ? "COMMERCIAL LICENSE EXPIRED" : "LICENSE EXPIRING SOON"}</span>
            <p className="mt-0.5">
              License #{driver.licenseNumber || "Not provided"} expires {formatDate(driver.licenseExpiry)} (
              {isExpired ? "EXPIRED" : `${daysUntilExpiry} days remaining`}). Please notify dispatch.
            </p>
          </div>
        </div>
      )}

      {/* Section Tabs */}
      <div className="flex gap-2 overflow-x-auto pb-1 border-b border-slate-200">
        {TABS.map(({ key, label, icon: Icon }) => (
          <button
            key={key}
            type="button"
            onClick={() => setActiveTab(key)}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2.5 text-xs font-bold whitespace-nowrap border-b-2 transition-colors ${
              activeTab === key
                ? "border-emerald-600 text-emerald-700 bg-emerald-50/50 rounded-t-xl"
                : "border-transparent text-slate-500 hover:text-slate-800"
            }`}
          >
            <Icon className="w-3.5 h-3.5 shrink-0" />
            <span>{label}</span>
          </button>
        ))}
      </div>

      {/* TAB 1: Overview & Verification */}
      {activeTab === "OVERVIEW" && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            {[
              { icon: Star, bg: "bg-amber-50", color: "text-amber-500", value: ratingDisplay, label: "Customer Rating / 5.0", fill: driver.performanceRating > 0 },
              { icon: CheckCircle2, bg: "bg-emerald-50", color: "text-emerald-600", value: driver.totalDeliveries || 0, label: "Completed Trips" },
              { icon: Shield, bg: "bg-blue-50", color: "text-blue-600", value: slaRate, label: "Delivery Success Rate" },
            ].map(({ icon: Icon, bg, color, value, label, fill }) => (
              <div key={label} className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm flex items-center space-x-4">
                <div className={`p-3 rounded-xl ${bg} ${color}`}>
                  <Icon className={`w-6 h-6 ${fill ? "fill-current" : ""}`} />
                </div>
                <div>
                  <h3 className="text-2xl font-bold text-slate-900">{value}</h3>
                  <p className="text-xs text-slate-400 mt-0.5">{label}</p>
                </div>
              </div>
            ))}
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            {/* Credentials Card */}
            <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
              <div className="flex items-center justify-between pb-2 border-b border-slate-100">
                <h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2">
                  <User className="w-4 h-4 text-blue-600" /><span>Driver Credentials</span>
                </h3>
                <button
                  type="button"
                  onClick={() => setEditing((prev) => !prev)}
                  className={`flex items-center space-x-1.5 px-3 py-1.5 rounded-xl text-xs font-semibold transition-colors ${
                    editing
                      ? "bg-slate-100 text-slate-600 hover:bg-slate-200"
                      : "bg-blue-50 text-blue-700 hover:bg-blue-100"
                  }`}
                >
                  <Edit3 className="w-3 h-3" />
                  <span>{editing ? "Cancel" : "Edit"}</span>
                </button>
              </div>

              {editing ? (
                <div className="space-y-3 text-xs">
                  <div>
                    <label className="block font-bold text-slate-700 mb-1">Phone</label>
                    <input
                      type="tel"
                      value={editForm.phone}
                      onChange={(e) => setEditForm((f) => ({ ...f, phone: e.target.value }))}
                      placeholder="e.g. +91 9876543210"
                      className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:bg-white"
                    />
                  </div>
                  <div>
                    <label className="block font-bold text-slate-700 mb-1">Address</label>
                    <input
                      type="text"
                      value={editForm.address}
                      onChange={(e) => setEditForm((f) => ({ ...f, address: e.target.value }))}
                      placeholder="Street address"
                      className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:bg-white"
                    />
                  </div>
                  <div>
                    <label className="block font-bold text-slate-700 mb-1">City</label>
                    <input
                      type="text"
                      value={editForm.city}
                      onChange={(e) => setEditForm((f) => ({ ...f, city: e.target.value }))}
                      placeholder="City"
                      className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:bg-white"
                    />
                  </div>
                  <div className="flex items-center space-x-2 pt-1">
                    <button
                      type="button"
                      onClick={() => handleEditSave()}
                      disabled={saving}
                      className="flex items-center space-x-1.5 px-4 py-2 bg-blue-600 hover:bg-blue-700 text-white rounded-xl font-semibold disabled:opacity-50 transition-colors"
                    >
                      <Save className="w-3.5 h-3.5" />
                      <span>{saving ? "Saving…" : "Save Changes"}</span>
                    </button>
                    <button
                      type="button"
                      onClick={handleCancelEdit}
                      className="flex items-center space-x-1.5 px-3 py-2 border border-slate-200 hover:bg-slate-50 text-slate-600 rounded-xl font-semibold transition-colors"
                    >
                      <X className="w-3.5 h-3.5" /><span>Cancel</span>
                    </button>
                  </div>
                </div>
              ) : (
                <div className="space-y-3 text-xs">
                  <CredRow icon={Phone} label="Mobile Phone" value={driver.phone} />
                  <CredRow icon={Mail} label="Email" value={driver.email} />
                  <CredRow icon={MapPin} label="Address" value={driver.address || "Not provided"} />
                  <CredRow icon={MapPin} label="City" value={driver.city || "Not provided"} />
                  <CredRow icon={Phone} label="Emergency Contact" value={driver.emergencyContact || "Not provided"} />
                  <CredRow icon={Shield} label="Commercial License" value={driver.licenseNumber || "Not submitted"} mono={Boolean(driver.licenseNumber)} />
                  <CredRow icon={Shield} label="License Type" value={driver.licenseType || "Not specified"} />
                  <CredRow icon={Calendar} label="License Expiry" value={hasValidExpiry ? formatDate(driver.licenseExpiry) : "Not submitted"} />
                  <CredRow icon={FileCheck} label="License Document" value={driver.licenseDocumentName || (driver.licenseDocumentData ? "Uploaded" : "Not uploaded")} />
                </div>
              )}
            </div>

            {/* Assigned Vehicle */}
            <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
              <h3 className="text-sm font-bold text-slate-900 flex items-center space-x-2 pb-2 border-b border-slate-100">
                <Truck className="w-4 h-4 text-blue-600 shrink-0" /><span>Assigned Transport Vehicle</span>
              </h3>
              {vehicle ? (
                <div className="p-4 rounded-xl bg-slate-50 border border-slate-100 space-y-3 text-xs">
                  <div className="flex flex-wrap justify-between items-center gap-2">
                    <span className="font-mono font-bold text-slate-900 text-sm break-all">{vehicle.registrationNumber}</span>
                    <StatusBadge status={vehicle.status} type="vehicle" />
                  </div>
                  <p className="text-slate-500 break-words">
                    {vehicle.manufacturer} {vehicle.model} ({vehicle.type?.replace("_", " ")})
                  </p>
                  <div className="grid grid-cols-1 min-[360px]:grid-cols-2 gap-2 pt-2 border-t border-slate-200">
                    <div>
                      <span className="text-slate-400 block">Payload Max:</span>
                      <span className="font-bold text-slate-800">{vehicle.maxWeightKg} kg</span>
                    </div>
                    <div>
                      <span className="text-slate-400 block">Fuel Engine:</span>
                      <span className="font-bold text-slate-800">{vehicle.fuelType}</span>
                    </div>
                  </div>
                </div>
              ) : (
                <p className="text-xs text-slate-400 p-6 text-center italic">
                  No vehicle assigned to your profile today.
                </p>
              )}
            </div>
          </div>
        </div>
      )}

      {/* TAB 2: Personal & Employment */}
      {activeTab === "PERSONAL" && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <form onSubmit={handleEditSave} className="bg-white p-5 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4 text-xs">
            <h3 className="text-sm font-bold text-slate-900 border-b border-slate-100 pb-2">Contact &amp; Profile Photo</h3>
            <div className="flex items-center gap-4">
              {editForm.profilePhotoData ? (
                <img src={editForm.profilePhotoData} alt={driver.name} className="w-16 h-16 rounded-2xl object-cover border border-slate-200 shrink-0" />
              ) : (
                <div className="w-16 h-16 rounded-2xl bg-slate-100 text-slate-500 flex items-center justify-center font-bold text-lg shrink-0">
                  {driver.name?.charAt(0) || "D"}
                </div>
              )}
              <div>
                <label className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-700 font-semibold cursor-pointer">
                  <Camera className="w-3.5 h-3.5" />
                  <span>Upload Avatar</span>
                  <input type="file" accept="image/png,image/jpeg,image/webp" onChange={handlePhotoUpload} className="hidden" />
                </label>
                <p className="text-[11px] text-slate-400 mt-1">PNG, JPG or WEBP up to 5 MB.</p>
              </div>
            </div>
            <div>
              <label className="block font-bold text-slate-700 mb-1">Mobile Phone</label>
              <input
                type="tel"
                value={editForm.phone}
                onChange={(e) => setEditForm((f) => ({ ...f, phone: e.target.value }))}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-emerald-500/20 focus:bg-white"
              />
            </div>
            <div>
              <label className="block font-bold text-slate-700 mb-1">Residential Street Address</label>
              <input
                type="text"
                value={editForm.address}
                onChange={(e) => setEditForm((f) => ({ ...f, address: e.target.value }))}
                className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-emerald-500/20 focus:bg-white"
              />
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block font-bold text-slate-700 mb-1">City</label>
                <input
                  type="text"
                  value={editForm.city}
                  onChange={(e) => setEditForm((f) => ({ ...f, city: e.target.value }))}
                  className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-emerald-500/20 focus:bg-white"
                />
              </div>
              <div>
                <label className="block font-bold text-slate-700 mb-1">Emergency Contact</label>
                <input
                  type="tel"
                  value={editForm.emergencyContact}
                  onChange={(e) => setEditForm((f) => ({ ...f, emergencyContact: e.target.value }))}
                  className="w-full px-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:outline-none focus:ring-2 focus:ring-emerald-500/20 focus:bg-white"
                />
              </div>
            </div>
            <button
              type="submit"
              disabled={saving}
              className="inline-flex items-center gap-1.5 px-4 py-2.5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl font-bold disabled:opacity-50"
            >
              <Save className="w-3.5 h-3.5" />
              <span>{saving ? "Saving..." : "Save Contact Profile"}</span>
            </button>
          </form>

          <div className="bg-white p-5 sm:p-6 rounded-2xl border border-slate-200 shadow-sm space-y-3 text-xs">
            <h3 className="text-sm font-bold text-slate-900 border-b border-slate-100 pb-2">Employment &amp; Verification Record</h3>
            <CredRow icon={User} label="Driver Account ID" value={driver.id} mono />
            <CredRow icon={Mail} label="Login Email" value={driver.email} />
            <CredRow icon={Shield} label="Role" value="DRIVER" />
            <CredRow icon={CheckCircle2} label="Verification Status" value={formatStatus(verificationStatus)} />
            <CredRow icon={Calendar} label="Verified On" value={driver.verifiedAt ? formatDateTime(driver.verifiedAt) : "Not verified"} />
            <CredRow icon={Calendar} label="Account Joined" value={driver.createdAt ? formatDate(driver.createdAt) : "Not provided"} />
            <CredRow icon={Shield} label="Experience" value={`${driver.experienceYears || 0} Years`} />
            <div className="pt-2">
              <button
                type="button"
                onClick={() => navigate("/driver/complete-profile")}
                className="w-full px-4 py-2.5 rounded-xl bg-slate-900 hover:bg-slate-800 text-white font-semibold"
              >
                Manage Driving License &amp; Documents
              </button>
            </div>
          </div>
        </div>
      )}

      {/* TAB 3: Performance */}
      {activeTab === "PERFORMANCE" && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <MetricBox label="Driver Rating" value={ratingDisplay} sub={performanceStats.ratedCount > 0 ? `From ${performanceStats.ratedCount} rated deliveries` : "No ratings submitted yet"} />
            <MetricBox label="Delivery Success Rate" value={slaRate} sub={`${driver.successfulDeliveries || 0} successful / ${driver.totalDeliveries || 0} total`} />
            <MetricBox label="Recorded Exceptions" value={performanceStats.failedCount} sub={performanceStats.totalRecords > 0 ? `Out of ${performanceStats.totalRecords} records` : "Insufficient data"} />
            <MetricBox label="Safety & Ops Logs" value={inspections.length + tripLogs.length} sub={`${inspections.length} inspections · ${tripLogs.length} trip logs`} />
          </div>

          <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm">
            <h3 className="text-sm font-bold text-slate-900 mb-3">Recent Rated Deliveries</h3>
            {deliveries.filter((d) => Number(d.customerRating) > 0).length === 0 ? (
              <p className="text-xs text-slate-400 py-6 text-center">No customer ratings recorded yet.</p>
            ) : (
              <div className="divide-y divide-slate-100 text-xs">
                {deliveries.filter((d) => Number(d.customerRating) > 0).slice(0, 8).map((d) => (
                  <div key={d.id} className="py-3 flex flex-wrap items-center justify-between gap-2">
                    <div className="min-w-0">
                      <p className="font-semibold text-slate-800">{d.receiverName || d.customerName || d.shipmentId}</p>
                      <p className="text-slate-400 text-[11px]">{d.destinationCity || d.destinationAddress} · {formatDateTime(d.deliveryDate)}</p>
                    </div>
                    <div className="text-right">
                      <span className="px-2.5 py-1 rounded-lg bg-amber-50 text-amber-700 font-bold">{d.customerRating}★</span>
                      {d.customerFeedback && <p className="text-[11px] text-slate-500 mt-1">{formatStatus(d.customerFeedback)}</p>}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 4: Security & 2FA */}
      {activeTab === "SECURITY" && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <form onSubmit={handleChangePassword} className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm space-y-3 text-xs">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2 pb-2 border-b border-slate-100">
              <Lock className="w-4 h-4 text-blue-600" /> Change Password
            </h3>
            <div>
              <label className="block font-semibold text-slate-700 mb-1">Current Password</label>
              <input
                type="password"
                required
                value={passwordForm.currentPassword}
                onChange={(e) => setPasswordForm((f) => ({ ...f, currentPassword: e.target.value }))}
                className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1">New Password</label>
              <input
                type="password"
                required
                minLength={8}
                value={passwordForm.newPassword}
                onChange={(e) => setPasswordForm((f) => ({ ...f, newPassword: e.target.value }))}
                className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
            <div>
              <label className="block font-semibold text-slate-700 mb-1">Confirm New Password</label>
              <input
                type="password"
                required
                value={passwordForm.confirmPassword}
                onChange={(e) => setPasswordForm((f) => ({ ...f, confirmPassword: e.target.value }))}
                className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl"
              />
            </div>
            <button
              type="submit"
              disabled={passwordSaving}
              className="px-4 py-2.5 bg-blue-600 hover:bg-blue-700 text-white rounded-xl font-bold disabled:opacity-50"
            >
              {passwordSaving ? "Updating..." : "Update Password"}
            </button>
          </form>

          <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm space-y-4 text-xs">
            <div className="flex items-center justify-between pb-2 border-b border-slate-100">
              <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
                <Smartphone className="w-4 h-4 text-emerald-600" /> Two-Factor Authentication
              </h3>
              <button
                type="button"
                onClick={loadSecurityData}
                className="p-1.5 rounded-lg border border-slate-200 text-slate-500 hover:bg-slate-50"
                title="Refresh security settings"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${securityLoading ? "animate-spin" : ""}`} />
              </button>
            </div>
            {twoFactorStatus?.enabled ? (
              <form onSubmit={handleDisable2FA} className="space-y-3">
                <p className="text-emerald-700 font-semibold flex items-center gap-1.5">
                  <CheckCircle2 className="w-4 h-4" /> Two-factor authentication is enabled.
                </p>
                <input
                  type="password"
                  value={disablePassword}
                  onChange={(e) => setDisablePassword(e.target.value)}
                  placeholder="Enter password to disable 2FA"
                  className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl"
                />
                <button type="submit" className="px-4 py-2 rounded-xl bg-rose-50 text-rose-700 border border-rose-200 font-bold hover:bg-rose-100">
                  Disable 2FA
                </button>
              </form>
            ) : twoFactorSetup ? (
              <form onSubmit={handleVerify2FA} className="space-y-3">
                <p className="text-slate-600">
                  {twoFactorSetup.message || "Enter the 6-digit verification code sent to your registered email address."}
                </p>
                <input
                  type="text"
                  value={twoFactorOtp}
                  onChange={(e) => setTwoFactorOtp(e.target.value)}
                  placeholder="Enter 6-digit email verification code"
                  className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl"
                />
                <div className="flex gap-2">
                  <button type="submit" className="px-4 py-2 rounded-xl bg-emerald-600 text-white font-bold">Verify &amp; Enable</button>
                  <button type="button" onClick={() => setTwoFactorSetup(null)} className="px-3 py-2 rounded-xl border border-slate-200 text-slate-600 font-semibold">Cancel</button>
                </div>
              </form>
            ) : (
              <div className="space-y-2">
                <p className="text-slate-600">Protect your driver portal account with email OTP two-factor verification.</p>
                <button type="button" onClick={handleSetup2FA} className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold">
                  Set Up 2FA
                </button>
              </div>
            )}

            <div className="pt-3 border-t border-slate-100 space-y-2">
              <div className="flex items-center justify-between">
                <span className="font-bold text-slate-800">Active Sessions ({sessions.length})</span>
                {sessions.length > 1 && (
                  <button type="button" onClick={handleLogoutOtherSessions} className="inline-flex items-center gap-1 text-rose-600 font-semibold hover:underline">
                    <LogOut className="w-3.5 h-3.5" /> Sign Out Other Devices
                  </button>
                )}
              </div>
              {sessions.length === 0 ? (
                <p className="text-slate-400">Only your current session is active.</p>
              ) : (
                <div className="space-y-1.5 max-h-40 overflow-y-auto">
                  {sessions.map((s, idx) => (
                    <div key={s.id || idx} className="p-2 rounded-lg bg-slate-50 flex justify-between gap-2">
                      <span className="truncate text-slate-700">{s.device || s.deviceInfo || s.userAgent || "Browser Session"}</span>
                      <span className="text-slate-400 shrink-0">{s.current ? "Current" : formatDate(s.createdAt)}</span>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {loginHistory.length > 0 && (
              <div className="pt-3 border-t border-slate-100 space-y-1.5">
                <span className="font-bold text-slate-800 flex items-center gap-1.5"><History className="w-3.5 h-3.5" /> Recent Sign-Ins</span>
                <div className="space-y-1 max-h-36 overflow-y-auto">
                  {loginHistory.slice(0, 5).map((h, i) => (
                    <div key={h.id || i} className="flex justify-between text-[11px] text-slate-500">
                      <span>{h.ipAddress || "Web"} · {String(h.status || "").toUpperCase() === "FAILED" || h.success === false ? "Failed" : "Success"}</span>
                      <span>{formatDateTime(h.loginAt || h.timestamp || h.createdAt)}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 5: Activity & Ops Logs */}
      {activeTab === "ACTIVITY" && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6 text-xs">
          <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm space-y-3">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2 pb-2 border-b border-slate-100">
              <Activity className="w-4 h-4 text-blue-600" /> Account &amp; Verification Activity
            </h3>
            {activityLogs.length === 0 ? (
              <p className="text-slate-400 py-6 text-center">No profile activity recorded yet.</p>
            ) : (
              <div className="space-y-2.5 max-h-80 overflow-y-auto">
                {activityLogs.map((a, i) => (
                  <div key={a.id || i} className="p-3 rounded-xl bg-slate-50 border border-slate-100">
                    <div className="flex justify-between gap-2">
                      <span className="font-bold text-slate-800">{formatStatus(a.action || a.eventType)}</span>
                      <span className="text-[11px] text-slate-400">{formatDateTime(a.createdAt || a.timestamp)}</span>
                    </div>
                    {a.details && <p className="text-slate-600 mt-1">{a.details}</p>}
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="bg-white p-5 rounded-2xl border border-slate-200 shadow-sm space-y-4">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2 pb-2 border-b border-slate-100">
              <ClipboardCheck className="w-4 h-4 text-emerald-600" /> Field Operations Logs
            </h3>
            <div className="space-y-2">
              <p className="font-bold text-slate-700 flex items-center gap-1.5"><ClipboardCheck className="w-3.5 h-3.5 text-emerald-600" /> Pre-Trip Inspections ({inspections.length})</p>
              {inspections.slice(0, 4).map((ins) => (
                <div key={ins.id} className="p-2.5 rounded-xl bg-slate-50 flex justify-between gap-2">
                  <span>{ins.vehicleId}{ins.routeId ? ` · Route ${ins.routeId}` : ""}</span>
                  <StatusBadge status={ins.overallStatus || ins.status} />
                </div>
              ))}
              {inspections.length === 0 && <p className="text-slate-400">No inspections submitted.</p>}
            </div>
            <div className="space-y-2 pt-2 border-t border-slate-100">
              <p className="font-bold text-slate-700 flex items-center gap-1.5"><Wrench className="w-3.5 h-3.5 text-amber-600" /> Breakdown Reports ({breakdowns.length})</p>
              {breakdowns.slice(0, 4).map((b) => (
                <div key={b.id} className="p-2.5 rounded-xl bg-slate-50 flex justify-between gap-2">
                  <span className="truncate">{b.issueType || b.description}</span>
                  <StatusBadge status={b.status} />
                </div>
              ))}
              {breakdowns.length === 0 && <p className="text-slate-400">No breakdowns reported.</p>}
            </div>
            <div className="space-y-2 pt-2 border-t border-slate-100">
              <p className="font-bold text-slate-700 flex items-center gap-1.5"><Navigation className="w-3.5 h-3.5 text-blue-600" /> Trip Fuel &amp; Distance Logs ({tripLogs.length})</p>
              {tripLogs.slice(0, 4).map((t) => (
                <div key={t.id} className="p-2.5 rounded-xl bg-slate-50 flex justify-between gap-2">
                  <span>{t.distanceTravelledKm ?? t.distanceTraveledKm ?? 0} km · {t.fuelQuantityLiters ?? t.fuelUsedLiters ?? 0} L</span>
                  <span className="text-slate-400">{formatDateTime(t.loggedAt || t.createdAt)}</span>
                </div>
              ))}
              {tripLogs.length === 0 && <p className="text-slate-400">No trip logs recorded.</p>}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

function MetricBox({ label, value, sub }) {
  return (
    <div className="bg-white p-4 rounded-2xl border border-slate-200 shadow-sm">
      <p className="text-xs text-slate-500 font-semibold">{label}</p>
      <p className="text-2xl font-bold text-slate-900 mt-1">{value}</p>
      <p className="text-[11px] text-slate-400 mt-1">{sub}</p>
    </div>
  );
}

function CredRow({ icon: Icon, label, value, mono }) {
  return (
    <div className="flex flex-wrap justify-between items-center gap-x-3 gap-y-1 py-1.5 border-b border-slate-100 last:border-0">
      <span className="text-slate-400 flex items-center space-x-1.5 shrink-0">
        <Icon className="w-3.5 h-3.5 shrink-0" /><span>{label}</span>
      </span>
      <span className={`font-semibold text-slate-800 break-all text-right ${mono ? "font-mono" : ""}`}>{value || "—"}</span>
    </div>
  );
}
