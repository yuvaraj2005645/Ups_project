import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  ShieldCheck, Upload, CheckCircle2, AlertTriangle, Clock, FileText,
  ArrowRight, User, Phone, MapPin, Award, Loader2, Camera
} from "lucide-react";
import { driverService } from "../../services/driverService";
import { useToast } from "../../components/Toast";
import { StatusBadge } from "../../components/StatusBadge";
import { formatDate } from "../../utils/formatters";

const MAX_FILE_BYTES = 5 * 1024 * 1024;
const LICENSE_TYPES = ["LMV", "HMV", "LMV / HMV", "COMMERCIAL", "TRANS"];

export const CompleteDriverProfilePage = () => {
  const navigate = useNavigate();
  const { success, error } = useToast();

  const [driver, setDriver] = useState(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);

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
    profilePhotoData: "",
  });

  useEffect(() => {
    fetchProfile();
  }, []);

  const fetchProfile = async () => {
    try {
      const me = await driverService.getMe();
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
        profilePhotoData: me.profilePhotoData || "",
      });
    } catch {
      error("Profile Load Failed", "Unable to load your driver onboarding profile.");
    } finally {
      setLoading(false);
    }
  };

  const handleFileChange = (e, field) => {
    const file = e.target.files?.[0];
    if (!file) return;

    if (file.size > MAX_FILE_BYTES) {
      error("File Too Large", "Please choose a file smaller than 5 MB.");
      return;
    }

    const allowedDocTypes = ["application/pdf", "image/png", "image/jpeg", "image/jpg", "image/webp"];
    const allowedImgTypes = ["image/png", "image/jpeg", "image/jpg", "image/webp"];
    if (field === "license" && !allowedDocTypes.includes(file.type)) {
      error("Unsupported File", "Driving license must be a PDF, PNG, JPG, or WEBP file.");
      return;
    }
    if (field === "photo" && !allowedImgTypes.includes(file.type)) {
      error("Unsupported Image", "Profile photo must be PNG, JPG, or WEBP.");
      return;
    }

    const reader = new FileReader();
    reader.onload = () => {
      if (field === "license") {
        setForm((prev) => ({
          ...prev,
          licenseDocumentData: reader.result,
          licenseDocumentName: file.name,
          licenseDocumentType: file.type,
        }));
      } else {
        setForm((prev) => ({ ...prev, profilePhotoData: reader.result }));
      }
    };
    reader.readAsDataURL(file);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!form.phone.trim()) return error("Required Field", "Mobile number is required.");
    if (!form.licenseNumber.trim()) return error("Required Field", "Driving license number is required.");
    if (!form.licenseType.trim()) return error("Required Field", "License type is required.");
    if (!form.licenseExpiry) return error("Required Field", "License expiry date is required.");
    if (new Date(form.licenseExpiry) <= new Date()) {
      return error("Expired License", "Driving license expiry date must be in the future.");
    }
    if (!form.licenseDocumentData) {
      return error("Document Required", "Please upload your driving license document (PDF or Image).");
    }

    setSubmitting(true);
    try {
      const updated = await driverService.submitCredentials({
        ...form,
        experienceYears: Number(form.experienceYears) || 0,
        submitForVerification: true,
      });
      setDriver(updated);
      success("Submitted for Verification", "Your credentials are now awaiting Administrator review.");
    } catch (err) {
      error("Submission Failed", err.response?.data?.message || "Could not submit your credentials.");
    } finally {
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
      <div className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-6">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <p className="text-xs font-bold text-emerald-600 uppercase tracking-widest">Driver Onboarding · Stage 2</p>
            <h1 className="text-xl font-bold text-slate-900 mt-1">Complete Driver Verification Profile</h1>
            <p className="text-sm text-slate-500 mt-1">
              Submit your verified license credentials and identity details before accepting dispatch routes.
            </p>
          </div>
          <StatusBadge status={vStatus} className="shrink-0" />
        </div>

        {/* Status Callout */}
        {vStatus === "VERIFIED" && (
          <div className="mt-5 p-4 rounded-xl bg-emerald-50 border border-emerald-200 flex items-center justify-between gap-3">
            <div className="flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0 mt-0.5" />
              <div className="text-sm text-emerald-900">
                <p className="font-semibold">Account Verified by Administrator</p>
                <p className="text-xs text-emerald-700 mt-0.5">
                  Verified on {formatDate(driver?.verifiedAt)}. You are eligible for route & shipment assignments.
                </p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => navigate("/driver/dashboard")}
              className="px-3.5 py-2 bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-xl flex items-center gap-1.5 shrink-0"
            >
              Go to Dashboard <ArrowRight className="w-3.5 h-3.5" />
            </button>
          </div>
        )}

        {vStatus === "PENDING_VERIFICATION" && (
          <div className="mt-5 p-4 rounded-xl bg-amber-50 border border-amber-200 flex items-start gap-3">
            <Clock className="w-5 h-5 text-amber-600 shrink-0 mt-0.5" />
            <div className="text-sm text-amber-900">
              <p className="font-semibold">Awaiting Administrator Verification</p>
              <p className="text-xs text-amber-800 mt-0.5">
                Your license details and uploaded document are under review. Dispatchers cannot assign routes until approved.
              </p>
            </div>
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

      <form onSubmit={handleSubmit} className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-6 space-y-6">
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
            <p className="text-xs text-slate-500 mt-0.5">PNG, JPG or WEBP up to 5 MB.</p>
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
              <label className="block text-xs font-semibold text-slate-700 mb-1">Full Name</label>
              <div className="relative">
                <User className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                  required
                />
              </div>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Mobile Number *</label>
              <div className="relative">
                <Phone className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="tel"
                  value={form.phone}
                  onChange={(e) => setForm({ ...form, phone: e.target.value })}
                  placeholder="+91 98765 43210"
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                  required
                />
              </div>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">City</label>
              <div className="relative">
                <MapPin className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={form.city}
                  onChange={(e) => setForm({ ...form, city: e.target.value })}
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
                  onChange={(e) => setForm({ ...form, emergencyContact: e.target.value })}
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
                onChange={(e) => setForm({ ...form, address: e.target.value })}
                placeholder="Residential street address"
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
              />
            </div>
          </div>
        </div>

        {/* Driving License & Verification Docs */}
        <div>
          <h2 className="text-xs font-bold text-slate-500 uppercase tracking-wider mb-3">Driving License Credentials</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">License Number *</label>
              <div className="relative">
                <ShieldCheck className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={form.licenseNumber}
                  onChange={(e) => setForm({ ...form, licenseNumber: e.target.value.toUpperCase() })}
                  placeholder="e.g. TN-01-2021004512"
                  className="w-full pl-9 pr-3 py-2 text-sm font-mono uppercase border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                  required
                />
              </div>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">License Class / Type *</label>
              <select
                value={form.licenseType}
                onChange={(e) => setForm({ ...form, licenseType: e.target.value })}
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                required
              >
                {LICENSE_TYPES.map((t) => (
                  <option key={t} value={t}>{t}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">License Expiry Date *</label>
              <input
                type="date"
                value={form.licenseExpiry}
                onChange={(e) => setForm({ ...form, licenseExpiry: e.target.value })}
                className="w-full px-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                required
              />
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
                  onChange={(e) => setForm({ ...form, experienceYears: e.target.value })}
                  className="w-full pl-9 pr-3 py-2 text-sm border border-slate-200 rounded-xl bg-slate-50 focus:bg-white focus:border-emerald-500 outline-none"
                />
              </div>
            </div>
          </div>

          <div className="mt-4">
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">
              Driving License Document Upload (PDF / PNG / JPG) *
            </label>
            <label className="flex flex-col items-center justify-center border-2 border-dashed border-slate-300 hover:border-emerald-500 rounded-xl p-5 bg-slate-50 hover:bg-emerald-50/30 transition-colors cursor-pointer">
              <Upload className="w-6 h-6 text-emerald-600 mb-2" />
              <span className="text-sm font-semibold text-slate-700">
                {form.licenseDocumentName || "Click to upload license front/scan"}
              </span>
              <span className="text-xs text-slate-400 mt-0.5">Maximum file size 5 MB</span>
              <input
                type="file"
                accept="application/pdf,image/png,image/jpeg,image/webp"
                className="hidden"
                onChange={(e) => handleFileChange(e, "license")}
              />
            </label>
            {form.licenseDocumentData && form.licenseDocumentData.startsWith("data:image/") && (
              <div className="mt-3 p-2 border border-slate-200 rounded-xl bg-slate-50 inline-block">
                <img src={form.licenseDocumentData} alt="Uploaded license preview" className="max-h-36 rounded-lg object-contain" />
              </div>
            )}
            {form.licenseDocumentData && form.licenseDocumentData.startsWith("data:application/pdf") && (
              <div className="mt-3 flex items-center gap-2 text-xs text-emerald-700 bg-emerald-50 px-3 py-2 rounded-lg border border-emerald-200">
                <FileText className="w-4 h-4" />
                <span>PDF uploaded: {form.licenseDocumentName || "license.pdf"}</span>
              </div>
            )}
          </div>
        </div>

        <div className="pt-4 border-t border-slate-100 flex items-center justify-between gap-3">
          <button
            type="button"
            onClick={() => navigate("/driver/profile")}
            className="px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-xl"
          >
            Back to Profile
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="px-5 py-2.5 bg-emerald-600 hover:bg-emerald-700 disabled:opacity-60 text-white text-sm font-semibold rounded-xl shadow-sm flex items-center gap-2"
          >
            {submitting ? (
              <>
                <Loader2 className="w-4 h-4 animate-spin" />
                Submitting...
              </>
            ) : vStatus === "REJECTED" ? (
              "Resubmit for Verification"
            ) : (
              "Submit for Admin Verification"
            )}
          </button>
        </div>
      </form>
    </div>
  );
};
