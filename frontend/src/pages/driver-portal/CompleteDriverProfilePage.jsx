import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  ShieldCheck, Upload, CheckCircle2, AlertTriangle, Clock, FileText,
  ArrowRight, User, Phone, MapPin, Award, Loader2, Camera, ExternalLink
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { useToast } from "../../components/Toast";
import { StatusBadge } from "../../components/StatusBadge";
import { formatDate } from "../../utils/formatters";

const MAX_FILE_BYTES = 5 * 1024 * 1024;
const LICENSE_TYPES = ["LMV", "HMV", "LMV / HMV", "COMMERCIAL", "TRANS"];
const ALLOWED_DOC_MIMES = new Set(["application/pdf", "image/png", "image/jpeg", "image/jpg", "image/webp"]);
const ALLOWED_IMG_MIMES = new Set(["image/png", "image/jpeg", "image/jpg", "image/webp"]);

const getLocalTodayIso = () => {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
};

const inferMimeType = (file) => {
  const direct = (file.type || "").toLowerCase().trim();
  if (direct) return direct === "image/jpg" ? "image/jpeg" : direct;
  const name = (file.name || "").toLowerCase();
  if (name.endsWith(".pdf")) return "application/pdf";
  if (name.endsWith(".png")) return "image/png";
  if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
  if (name.endsWith(".webp")) return "image/webp";
  return "";
};

const openDataUrlInNewTab = (dataUrl) => {
  if (!dataUrl || typeof window === "undefined") return;
  try {
    const [meta, b64] = dataUrl.split(",");
    const mimeMatch = meta?.match(/data:([^;]+);base64/i);
    const mime = mimeMatch ? mimeMatch[1] : "application/pdf";
    const binary = window.atob(b64 || "");
    const len = binary.length;
    const bytes = new Uint8Array(len);
    for (let i = 0; i < len; i += 1) {
      bytes[i] = binary.charCodeAt(i);
    }
    const blob = new Blob([bytes], { type: mime });
    const url = URL.createObjectURL(blob);
    window.open(url, "_blank", "noopener,noreferrer");
    setTimeout(() => URL.revokeObjectURL(url), 60000);
  } catch {
    window.open(dataUrl, "_blank", "noopener,noreferrer");
  }
};

const extractSubmissionErrorMessage = (err) => {
  const status = err?.response?.status;
  if (status === 401) {
    return "Session expired; please sign in again.";
  }
  const backendMsg = err?.response?.data?.message;
  if (backendMsg && typeof backendMsg === "string") {
    return backendMsg;
  }
  if (status >= 500) {
    return "Server error; please try again.";
  }
  return "Could not submit your credentials. Please review your details and try again.";
};

export const CompleteDriverProfilePage = () => {
  const navigate = useNavigate();
  const { success, error } = useToast();

  const [driver, setDriver] = useState(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const inFlightRef = useRef(false);

  const [submitError, setSubmitError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [justSubmitted, setJustSubmitted] = useState(false);

  const [form, setForm] = useState({
    name: "",
    phone: "",
    address: "",
    city: "",
    emergencyContact: "",
    licenseNumber: "",
    licenseType: "LMV / HMV",
    licenseExpiry: "",
    experienceYears: 0,
    licenseDocumentData: "",
    licenseDocumentName: "",
    licenseDocumentType: "",
    profilePhotoData: ""
  });

  useEffect(() => {
    fetchProfile();
  }, []);

  const syncDriverToState = (me) => {
    setDriver(me);
    setForm({
      name: me.name || "",
      phone: me.phone || "",
      address: me.address || "",
      city: me.city || "",
      emergencyContact: me.emergencyContact || "",
      licenseNumber: me.licenseNumber || "",
      licenseType: me.licenseType || "LMV / HMV",
      licenseExpiry: me.licenseExpiry && !String(me.licenseExpiry).startsWith("1970") ? me.licenseExpiry : "",
      experienceYears: me.experienceYears ?? 0,
      licenseDocumentData: me.licenseDocumentData || "",
      licenseDocumentName: me.licenseDocumentName || "",
      licenseDocumentType: me.licenseDocumentType || "",
      profilePhotoData: me.profilePhotoData || ""
    });
  };

  const fetchProfile = async () => {
    try {
      const me = await driverService.getMe();
      syncDriverToState(me);
    } catch (err) {
      error("Profile Load Failed", extractSubmissionErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  const updateField = (key, value) => {
    setForm((prev) => ({ ...prev, [key]: value }));
    setFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
    if (submitError) setSubmitError("");
  };

  const handleFileChange = (e, field) => {
    const file = e.target.files?.[0];
    if (!file) return;

    if (file.size > MAX_FILE_BYTES) {
      const msg = "Document exceeds the 5 MB maximum limit.";
      if (field === "license") {
        setFieldErrors((prev) => ({ ...prev, licenseDocument: msg }));
      }
      error("Document Exceeds 5 MB", msg);
      e.target.value = "";
      return;
    }

    const mime = inferMimeType(file);
    if (field === "license" && (!mime || !ALLOWED_DOC_MIMES.has(mime))) {
      const msg = "Invalid document format. Please upload PDF, PNG, JPG, JPEG, or WEBP.";
      setFieldErrors((prev) => ({ ...prev, licenseDocument: msg }));
      error("Invalid Document Format", msg);
      e.target.value = "";
      return;
    }
    if (field === "photo" && (!mime || !ALLOWED_IMG_MIMES.has(mime))) {
      error("Invalid Image Format", "Profile photo must be PNG, JPG, JPEG, or WEBP.");
      e.target.value = "";
      return;
    }

    const reader = new FileReader();
    reader.onerror = () => {
      error("File Read Failed", "Unable to read the selected file. Please choose it again.");
    };
    reader.onload = () => {
      if (field === "license") {
        setForm((prev) => ({
          ...prev,
          licenseDocumentData: reader.result,
          licenseDocumentName: file.name,
          licenseDocumentType: mime
        }));
        setFieldErrors((prev) => {
          const next = { ...prev };
          delete next.licenseDocument;
          return next;
        });
        setSubmitError("");
      } else {
        setForm((prev) => ({ ...prev, profilePhotoData: reader.result }));
      }
    };
    reader.readAsDataURL(file);
  };

  const validateForm = () => {
    const errs = {};
    if (!form.name.trim()) errs.name = "Full name is required.";
    if (!form.phone.trim()) errs.phone = "Mobile number is required.";
    if (!form.licenseNumber.trim()) errs.licenseNumber = "Driving license number is required.";
    if (!form.licenseType.trim()) errs.licenseType = "License class/type is required.";
    if (!form.licenseExpiry) {
      errs.licenseExpiry = "License expiry date is required.";
    } else if (form.licenseExpiry <= getLocalTodayIso()) {
      errs.licenseExpiry = "Driving license expiry date must be in the future.";
    }
    const exp = Number(form.experienceYears);
    if (Number.isNaN(exp) || exp < 0 || exp > 60) {
      errs.experienceYears = "Driving experience must be between 0 and 60 years.";
    }
    if (!form.licenseDocumentData) {
      errs.licenseDocument = "Driving license document is required (PDF, PNG, JPG, or JPEG).";
    }
    setFieldErrors(errs);
    return errs;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (inFlightRef.current || submitting) return;

    setSubmitError("");
    const errs = validateForm();
    const firstErr = Object.values(errs)[0];
    if (firstErr) {
      setSubmitError(firstErr);
      error("Validation Error", firstErr);
      return;
    }

    const licenseChanged = driver?.verificationStatus === "VERIFIED" && (
      form.licenseNumber.trim() !== (driver.licenseNumber || "").trim() ||
      form.licenseType !== (driver.licenseType || "") ||
      form.licenseExpiry !== (driver.licenseExpiry && !String(driver.licenseExpiry).startsWith("1970") ? driver.licenseExpiry : "") ||
      form.licenseDocumentData !== (driver.licenseDocumentData || "")
    );
    if (licenseChanged && typeof window !== "undefined") {
      const ok = window.confirm(
        "Changing verified license details or document will reset your account to Pending Verification until an Administrator approves the updated credentials. Continue?"
      );
      if (!ok) return;
    }

    inFlightRef.current = true;
    setSubmitting(true);
    try {
      const updated = await driverService.submitCredentials({
        ...form,
        experienceYears: Number(form.experienceYears) || 0,
        submitForVerification: true
      });
      syncDriverToState(updated);
      try {
        const refreshed = await driverService.getMe();
        syncDriverToState(refreshed);
      } catch {
        // Already updated from submitCredentials response
      }
      setJustSubmitted(true);
      success("Submitted for Verification", "Your credentials are now awaiting Administrator review.");
    } catch (err) {
      const msg = extractSubmissionErrorMessage(err);
      setSubmitError(msg);
      error("Submission Failed", msg);
    } finally {
      inFlightRef.current = false;
      setSubmitting(false);
    }
  };

  if (loading) {
    return (
      <div className="flex items-center justify-center py-20 text-slate-500">
        <Loader2 className="w-5 h-5 animate-spin mr-2 text-emerald-600" />
        Loading onboarding profile...
      </div>
    );
  }

  const vStatus = driver?.verificationStatus || "PROFILE_INCOMPLETE";

  return (
    <div className="max-w-3xl mx-auto space-y-6">
      <div className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-4 sm:p-6">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="min-w-0">
            <p className="text-xs font-bold text-emerald-600 uppercase tracking-widest">Driver Onboarding · Stage 2</p>
            <h1 className="text-xl font-bold text-slate-900 mt-1">Complete Driver Verification Profile</h1>
            <p className="text-sm text-slate-500 mt-1">
              Submit your verified license credentials and identity details before accepting dispatch routes.
            </p>
          </div>
          <StatusBadge status={vStatus} className="shrink-0 self-start sm:self-auto" />
        </div>

        {/* Status Callout */}
        {vStatus === "VERIFIED" && (
          <div className="mt-5 p-4 rounded-xl bg-emerald-50 border border-emerald-200 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div className="flex items-start gap-3 min-w-0">
              <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0 mt-0.5" />
              <div className="text-sm text-emerald-900 min-w-0">
                <p className="font-semibold">Account Verified by Administrator</p>
                <p className="text-xs text-emerald-700 mt-0.5 break-words">
                  Verified on {formatDate(driver?.verifiedAt)}. You are eligible for route & shipment assignments.
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => navigate("/driver/dashboard")}
              className="px-3.5 py-2 min-h-[40px] bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-xl flex items-center justify-center gap-1.5 shrink-0 self-start sm:self-auto"
            >
              Go to Dashboard <ArrowRight className="w-3.5 h-3.5" />
            </button>
          </div>
        )}

        {vStatus === "PENDING_VERIFICATION" && (
          <div className="mt-5 p-4 rounded-xl bg-amber-50 border border-amber-200 flex flex-col sm:flex-row sm:items-center justify-between gap-3" data-testid="pending-verification-banner">
            <div className="flex items-start gap-3 min-w-0">
              <Clock className="w-5 h-5 text-amber-600 shrink-0 mt-0.5" />
              <div className="text-sm text-amber-900 min-w-0">
                <p className="font-semibold">
                  {justSubmitted ? "Profile Submitted — Awaiting Administrator Verification" : "Awaiting Administrator Verification"}
                </p>
                <p className="text-xs text-amber-800 mt-0.5">
                  Your license details and uploaded document are under review. Dispatchers cannot assign routes until approved.
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => navigate("/driver/profile")}
              className="px-3.5 py-2 min-h-[38px] bg-white border border-amber-300 hover:bg-amber-100 text-amber-900 text-xs font-semibold rounded-xl shrink-0 self-start sm:self-auto"
            >
              View Profile
            </button>
          </div>
        )}

        {vStatus === "REJECTED" && (
          <div className="mt-5 p-4 rounded-xl bg-rose-50 border border-rose-200 flex items-start gap-3">
            <AlertTriangle className="w-5 h-5 text-rose-600 shrink-0 mt-0.5" />
            <div className="text-sm text-rose-900">
              <p className="font-semibold">Verification Rejected — Action Required</p>
              <p className="text-xs text-rose-800 mt-0.5">
                Reason: {driver?.rejectionReason || "Please review and resubmit valid license details."}
              </p>
            </div>
          </div>
        )}
      </div>

      <form onSubmit={handleSubmit} noValidate className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-6 space-y-6">
        {submitError && (
          <div role="alert" data-testid="submission-error-alert" className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 text-xs text-rose-800 flex items-start gap-2.5">
            <AlertTriangle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
            <span>{submitError}</span>
          </div>
        )}

        {/* Profile Photo & Basic Info */}
        <div className="flex flex-col sm:flex-row items-start sm:items-center gap-5 pb-5 border-b border-slate-100">
          <div className="relative w-20 h-20 rounded-2xl bg-slate-100 border border-slate-200 overflow-hidden flex items-center justify-center shrink-0">
            {form.profilePhotoData ? (
              <img src={form.profilePhotoData} alt="Driver avatar" className="w-full h-full object-cover" />
            ) : (
              <User className="w-8 h-8 text-slate-400" />
            )}
          </div>
          <div className="flex-1">
            <p className="text-sm font-semibold text-slate-900">Driver Profile Photo (Optional)</p>
            <p className="text-xs text-slate-500 mt-0.5">PNG, JPG, JPEG or WEBP up to 5 MB.</p>
            <label className="mt-2 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold cursor-pointer transition-colors">
              <Camera className="w-3.5 h-3.5" />
              {form.profilePhotoData ? "Change Photo" : "Upload Photo"}
              <input type="file" accept="image/png,image/jpeg,image/webp" className="hidden" onChange={(e) => handleFileChange(e, "photo")} />
            </label>
          </div>
        </div>

        {/* Contact & Personal Details */}
        <div>
          <h2 className="text-xs font-bold text-slate-500 uppercase tracking-wider mb-3">Contact & Address</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Full Name *</label>
              <div className="relative">
                <User className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={form.name}
                  onChange={(e) => updateField("name", e.target.value)}
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                  required
                />
              </div>
              {fieldErrors.name && <p className="text-[11px] text-rose-600 mt-1">{fieldErrors.name}</p>}
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Mobile Number *</label>
              <div className="relative">
                <Phone className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="tel"
                  value={form.phone}
                  onChange={(e) => updateField("phone", e.target.value)}
                  placeholder="+91 98765 43210"
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                  required
                />
              </div>
              {fieldErrors.phone && <p className="text-[11px] text-rose-600 mt-1">{fieldErrors.phone}</p>}
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">City</label>
              <div className="relative">
                <MapPin className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={form.city}
                  onChange={(e) => updateField("city", e.target.value)}
                  placeholder="e.g. Chennai"
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                />
              </div>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Emergency Contact</label>
              <div className="relative">
                <Phone className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="tel"
                  value={form.emergencyContact}
                  onChange={(e) => updateField("emergencyContact", e.target.value)}
                  placeholder="Emergency relative phone"
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                />
              </div>
            </div>
            <div className="sm:col-span-2">
              <label className="block text-xs font-semibold text-slate-700 mb-1">Street Address</label>
              <input
                type="text"
                value={form.address}
                onChange={(e) => updateField("address", e.target.value)}
                placeholder="Residential street address"
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
              />
            </div>
          </div>
        </div>

        {/* Driving License & Verification Docs */}
        <div>
          <h2 className="text-xs font-bold text-slate-500 uppercase tracking-wider mb-3">Driving License Credentials</h2>
          {vStatus === "VERIFIED" && (
            <div className="mb-4 p-3 rounded-xl bg-amber-50 border border-amber-200 flex items-start gap-2.5 text-xs text-amber-900">
              <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
              <p>
                Editing your verified license number, license type, expiry date, or document will reset your status to <strong>Pending Verification</strong> until an Administrator re-approves it. Contact updates alone do not require re-verification.
              </p>
            </div>
          )}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">License Number *</label>
              <div className="relative">
                <ShieldCheck className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={form.licenseNumber}
                  onChange={(e) => updateField("licenseNumber", e.target.value.toUpperCase())}
                  placeholder="e.g. TN-01-2021004512"
                  className="w-full pl-9 pr-3 py-2 text-sm font-mono uppercase border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                  required
                />
              </div>
              {fieldErrors.licenseNumber && <p className="text-[11px] text-rose-600 mt-1">{fieldErrors.licenseNumber}</p>}
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">License Class / Type *</label>
              <select
                value={form.licenseType}
                onChange={(e) => updateField("licenseType", e.target.value)}
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                required
              >
                {LICENSE_TYPES.map((t) => (
                  <option key={t} value={t}>{t}</option>
                ))}
              </select>
              {fieldErrors.licenseType && <p className="text-[11px] text-rose-600 mt-1">{fieldErrors.licenseType}</p>}
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">License Expiry Date *</label>
              <input
                type="date"
                value={form.licenseExpiry}
                onChange={(e) => updateField("licenseExpiry", e.target.value)}
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                required
              />
              {fieldErrors.licenseExpiry && <p className="text-[11px] text-rose-600 mt-1">{fieldErrors.licenseExpiry}</p>}
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Driving Experience (Years)</label>
              <div className="relative">
                <Award className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="number"
                  min={0}
                  max={60}
                  value={form.experienceYears}
                  onChange={(e) => updateField("experienceYears", e.target.value)}
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                />
              </div>
              {fieldErrors.experienceYears && <p className="text-[11px] text-rose-600 mt-1">{fieldErrors.experienceYears}</p>}
            </div>
          </div>

          <div className="mt-4">
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">
              Driving License Document Upload (PDF / PNG / JPG / JPEG) *
            </label>
            <label className="flex flex-col items-center justify-center text-center border-2 border-dashed border-slate-300 hover:border-emerald-500 rounded-xl p-4 sm:p-5 bg-slate-50 hover:bg-emerald-50/30 transition-colors cursor-pointer">
              <Upload className="w-6 h-6 text-emerald-600 mb-2 shrink-0" />
              <span className="text-sm font-semibold text-slate-700 break-all max-w-full">
                {form.licenseDocumentName || "Click to upload license front/scan"}
              </span>
              <span className="text-xs text-slate-400 mt-0.5">Maximum file size 5 MB</span>
              <input
                type="file"
                accept=".pdf,.png,.jpg,.jpeg,.webp,application/pdf,image/png,image/jpeg,image/webp"
                className="hidden"
                onChange={(e) => handleFileChange(e, "license")}
              />
            </label>
            {fieldErrors.licenseDocument && <p className="text-[11px] text-rose-600 mt-1">{fieldErrors.licenseDocument}</p>}
            {form.licenseDocumentData && form.licenseDocumentData.startsWith("data:image/") && (
              <div className="mt-3 p-2 border border-slate-200 rounded-xl bg-slate-50 inline-flex flex-col gap-2 max-w-full">
                <img src={form.licenseDocumentData} alt="Uploaded license preview" className="max-h-36 max-w-full rounded-lg object-contain" />
                <button
                  type="button"
                  onClick={() => openDataUrlInNewTab(form.licenseDocumentData)}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:underline self-start"
                >
                  <ExternalLink className="w-3.5 h-3.5" />
                  Preview Full Size
                </button>
              </div>
            )}
            {form.licenseDocumentData && form.licenseDocumentData.startsWith("data:application/pdf") && (
              <div className="mt-3 flex flex-wrap items-center justify-between gap-2 text-xs text-emerald-700 bg-emerald-50 px-3 py-2 rounded-lg border border-emerald-200 min-w-0">
                <div className="flex items-center gap-2 min-w-0">
                  <FileText className="w-4 h-4 shrink-0" />
                  <span className="min-w-0 break-all">PDF uploaded: {form.licenseDocumentName || "license.pdf"}</span>
                </div>
                <button
                  type="button"
                  onClick={() => openDataUrlInNewTab(form.licenseDocumentData)}
                  className="inline-flex items-center gap-1 font-semibold text-emerald-800 hover:underline shrink-0"
                >
                  <ExternalLink className="w-3.5 h-3.5" />
                  Preview PDF
                </button>
              </div>
            )}
          </div>
        </div>

        <div className="pt-4 border-t border-slate-100 flex flex-col-reverse sm:flex-row sm:items-center sm:justify-between gap-3">
          <button
            type="button"
            onClick={() => navigate("/driver/profile")}
            className="w-full sm:w-auto px-4 py-2.5 min-h-[42px] text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl text-center"
          >
            Back to Profile
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="w-full sm:w-auto px-5 py-2.5 min-h-[42px] bg-emerald-600 hover:bg-emerald-700 disabled:opacity-60 text-white text-sm font-semibold rounded-xl shadow-sm flex items-center justify-center gap-2"
          >
            {submitting ? (
              <>
                <Loader2 className="w-4 h-4 animate-spin" />
                Submitting...
              </>
            ) : vStatus === "REJECTED" ? (
              "Resubmit for Verification"
            ) : vStatus === "PENDING_VERIFICATION" ? (
              "Update & Resubmit for Verification"
            ) : (
              "Submit for Admin Verification"
            )}
          </button>
        </div>
      </form>
    </div>
  );
};
