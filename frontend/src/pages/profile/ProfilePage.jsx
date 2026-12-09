import { useState, useEffect, useCallback, useMemo, useRef } from "react";
import { useNavigate } from "react-router-dom";
import {
  User,
  Lock,
  Shield,
  ShieldCheck,
  ShieldAlert,
  Save,
  Eye,
  EyeOff,
  CheckCircle2,
  XCircle,
  Camera,
  Trash2,
  Laptop,
  Globe,
  Clock,
  LogOut,
  Bell,
  Mail,
  KeyRound,
  RefreshCw,
  AlertTriangle
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext";
import { authService } from "../../services/authService";
import { useToast } from "../../components/Toast";
import { ConfirmModal } from "../../components/ConfirmModal";
import { Modal } from "../../components/Modal";

const MAX_PHOTO_BYTES = 2 * 1024 * 1024;
const ALLOWED_IMAGE_TYPES = ["image/png", "image/jpeg", "image/jpg", "image/webp", "image/gif"];

const formatDateTime = (value) => {
  if (!value) return "Not recorded";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return date.toLocaleString(undefined, {
    year: "numeric",
    month: "short",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit"
  });
};

const evaluatePasswordPolicy = (newPassword, confirmPassword, currentPassword) => {
  const rules = [
    { key: "length", label: "At least 8 characters", met: newPassword.length >= 8 },
    { key: "upper", label: "At least one uppercase letter (A-Z)", met: /[A-Z]/.test(newPassword) },
    { key: "lower", label: "At least one lowercase letter (a-z)", met: /[a-z]/.test(newPassword) },
    { key: "number", label: "At least one number (0-9)", met: /[0-9]/.test(newPassword) },
    { key: "special", label: "At least one special character (!@#$...)", met: /[^A-Za-z0-9]/.test(newPassword) },
    {
      key: "different",
      label: "Differs from current password",
      met: newPassword.length > 0 && currentPassword.length > 0 && newPassword !== currentPassword
    },
    {
      key: "match",
      label: "Matches confirmation password",
      met: newPassword.length > 0 && newPassword === confirmPassword
    }
  ];

  const complexityCount = rules.slice(0, 5).filter((r) => r.met).length;
  let strengthLabel = "Too Weak";
  let strengthColor = "bg-rose-500";
  let strengthText = "text-rose-600";
  let strengthPct = Math.round((complexityCount / 5) * 100);

  if (complexityCount === 5 && newPassword.length >= 12) {
    strengthLabel = "Strong";
    strengthColor = "bg-emerald-500";
    strengthText = "text-emerald-600";
    strengthPct = 100;
  } else if (complexityCount >= 4) {
    strengthLabel = "Good";
    strengthColor = "bg-blue-600";
    strengthText = "text-blue-600";
  } else if (complexityCount >= 2) {
    strengthLabel = "Fair";
    strengthColor = "bg-amber-500";
    strengthText = "text-amber-600";
  }

  return {
    rules,
    allMet: rules.every((r) => r.met),
    strengthLabel,
    strengthColor,
    strengthText,
    strengthPct: newPassword ? Math.max(15, strengthPct) : 0
  };
};

const PreferenceToggle = ({ title, description, checked, onChange, disabled }) => (
  <div className="flex items-start justify-between gap-4 py-3 border-b border-slate-100 last:border-b-0">
    <div className="min-w-0">
      <p className="text-xs font-semibold text-slate-800">{title}</p>
      <p className="text-[11px] text-slate-500 mt-0.5 leading-relaxed">{description}</p>
    </div>
    <button
      type="button"
      role="switch"
      aria-checked={Boolean(checked)}
      aria-label={title}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-6 w-11 shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 focus:outline-none focus:ring-2 focus:ring-blue-500/30 disabled:opacity-50 ${
        checked ? "bg-[#2563EB]" : "bg-slate-200"
      }`}
    >
      <span
        className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition duration-200 ${
          checked ? "translate-x-5" : "translate-x-0"
        }`}
      />
    </button>
  </div>
);

const ProfileSkeleton = () => (
  <div className="space-y-6 max-w-6xl mx-auto animate-pulse">
    <div className="h-16 bg-white rounded-2xl border border-slate-200" />
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
      <div className="h-[460px] bg-white rounded-2xl border border-slate-200" />
      <div className="h-[460px] bg-white rounded-2xl border border-slate-200" />
    </div>
    <div className="h-64 bg-white rounded-2xl border border-slate-200" />
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
      <div className="h-60 bg-white rounded-2xl border border-slate-200" />
      <div className="h-60 bg-white rounded-2xl border border-slate-200" />
    </div>
  </div>
);

export const ProfilePage = () => {
  const navigate = useNavigate();
  const { user, updateUser, logout } = useAuth();
  const { success, error } = useToast();
  const fileInputRef = useRef(null);
  const updateUserRef = useRef(updateUser);
  const errorRef = useRef(error);

  useEffect(() => {
    updateUserRef.current = updateUser;
  }, [updateUser]);

  useEffect(() => {
    errorRef.current = error;
  }, [error]);

  const [initialLoading, setInitialLoading] = useState(true);
  const [profile, setProfile] = useState(user || null);

  // Personal info state
  const [name, setName] = useState(user?.name || "");
  const [phone, setPhone] = useState(user?.phone || "");
  const [photoPreview, setPhotoPreview] = useState(user?.profilePicture || "");
  const [photoCleared, setPhotoCleared] = useState(false);
  const [profileErrors, setProfileErrors] = useState({});
  const [isUpdatingProfile, setIsUpdatingProfile] = useState(false);

  // Password state
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showCurrentPw, setShowCurrentPw] = useState(false);
  const [showNewPw, setShowNewPw] = useState(false);
  const [showConfirmPw, setShowConfirmPw] = useState(false);
  const [isChangingPassword, setIsChangingPassword] = useState(false);

  // Session & login history state
  const [sessionActivity, setSessionActivity] = useState(null);
  const [isLogoutOthersModalOpen, setIsLogoutOthersModalOpen] = useState(false);
  const [isRevokingSessions, setIsRevokingSessions] = useState(false);

  // 2FA state
  const [twoFactorStatus, setTwoFactorStatus] = useState({
    enabled: false,
    method: null,
    enabledAt: null,
    emailConfigured: false,
    otpPending: false,
    lastOtpSentAt: null
  });
  const [twoFactorOtp, setTwoFactorOtp] = useState("");
  const [isTwoFactorBusy, setIsTwoFactorBusy] = useState(false);
  const [resendCooldown, setResendCooldown] = useState(0);
  const [isDisable2faModalOpen, setIsDisable2faModalOpen] = useState(false);
  const [disable2faPassword, setDisable2faPassword] = useState("");

  // Notification preferences state
  const [preferences, setPreferences] = useState({
    emailSecurityAlerts: true,
    accountActivityNotifications: true,
    systemNotifications: true,
    operationalNotifications: true,
    emailDeliveryConfigured: true
  });
  const [isSavingPrefs, setIsSavingPrefs] = useState(false);

  const syncProfileState = useCallback((loaded) => {
    if (!loaded) return;
    setProfile(loaded);
    setName(loaded.name || "");
    setPhone(loaded.phone || "");
    setPhotoPreview(loaded.profilePicture || "");
    setPhotoCleared(false);
    updateUserRef.current?.(loaded);
  }, []);

  const loadRequestIdRef = useRef(0);
  const [partialFailures, setPartialFailures] = useState([]);

  const fetchWithRetry = useCallback(async (fetcher) => {
    try {
      return await fetcher();
    } catch (err) {
      const status = err?.response?.status;
      if (!status || status >= 500) {
        await new Promise((resolve) => setTimeout(resolve, 250));
        return await fetcher();
      }
      throw err;
    }
  }, []);

  const loadAccountData = useCallback(async () => {
    const requestId = ++loadRequestIdRef.current;
    setInitialLoading(true);
    try {
      const [profileRes, sessionsRes, twoFaRes, prefsRes] = await Promise.allSettled([
        fetchWithRetry(() => authService.getProfile()),
        fetchWithRetry(() => authService.getSessions()),
        fetchWithRetry(() => authService.getTwoFactorStatus()),
        fetchWithRetry(() => authService.getNotificationPreferences())
      ]);

      if (requestId !== loadRequestIdRef.current) {
        return;
      }

      const failures = [];
      const extractReason = (reason, fallback) =>
        reason?.response?.data?.message || reason?.message || fallback;

      if (profileRes.status === "fulfilled" && profileRes.value) {
        syncProfileState(profileRes.value);
      } else if (profileRes.status === "rejected") {
        failures.push({
          key: "profile",
          label: "Personal Information",
          reason: extractReason(profileRes.reason, "Failed to load profile")
        });
      }

      if (sessionsRes.status === "fulfilled") {
        setSessionActivity(sessionsRes.value || null);
      } else if (sessionsRes.status === "rejected") {
        failures.push({
          key: "sessions",
          label: "Login & Sessions",
          reason: extractReason(sessionsRes.reason, "Failed to load sessions")
        });
      }

      if (twoFaRes.status === "fulfilled" && twoFaRes.value) {
        setTwoFactorStatus(twoFaRes.value);
      } else if (twoFaRes.status === "rejected") {
        failures.push({
          key: "twoFactor",
          label: "Two-Factor Authentication",
          reason: extractReason(twoFaRes.reason, "Failed to load 2FA status")
        });
      }

      if (prefsRes.status === "fulfilled" && prefsRes.value) {
        setPreferences(prefsRes.value);
      } else if (prefsRes.status === "rejected") {
        failures.push({
          key: "preferences",
          label: "Notification Preferences",
          reason: extractReason(prefsRes.reason, "Failed to load notification preferences")
        });
      }

      setPartialFailures(failures);
      if (failures.length > 0) {
        errorRef.current?.(
          "Partial Profile Load",
          failures.map((f) => `${f.label}: ${f.reason}`).join(" | ")
        );
      }
    } finally {
      if (requestId === loadRequestIdRef.current) {
        setInitialLoading(false);
      }
    }
  }, [fetchWithRetry, syncProfileState]);

  useEffect(() => {
    loadAccountData();
  }, [loadAccountData]);

  useEffect(() => {
    if (resendCooldown <= 0) return undefined;
    const timer = setTimeout(() => setResendCooldown((prev) => Math.max(0, prev - 1)), 1000);
    return () => clearTimeout(timer);
  }, [resendCooldown]);

  const passwordEvaluation = useMemo(
    () => evaluatePasswordPolicy(newPassword, confirmPassword, currentPassword),
    [newPassword, confirmPassword, currentPassword]
  );

  const handlePhotoChange = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!ALLOWED_IMAGE_TYPES.includes(file.type)) {
      error("Unsupported file format", "Please select a PNG, JPG, WEBP, or GIF image.");
      return;
    }
    if (file.size > MAX_PHOTO_BYTES) {
      error("Image too large", "Profile photo size must not exceed 2 MB.");
      return;
    }
    const reader = new FileReader();
    reader.onloadend = () => {
      if (typeof reader.result === "string") {
        setPhotoPreview(reader.result);
        setPhotoCleared(false);
      }
    };
    reader.readAsDataURL(file);
    e.target.value = "";
  };

  const handleRemovePhoto = () => {
    setPhotoPreview("");
    setPhotoCleared(true);
  };

  const validateProfileForm = () => {
    const nextErrors = {};
    const cleanName = name.trim();
    const cleanPhone = phone.trim();
    if (cleanName.length < 2 || cleanName.length > 100) {
      nextErrors.name = "Full name must be between 2 and 100 characters.";
    }
    if (cleanPhone && !/^\+?[0-9()\s-]{7,20}$/.test(cleanPhone)) {
      nextErrors.phone = "Enter a valid phone number (7-20 digits, spaces, +, -, parentheses).";
    }
    setProfileErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const handleUpdateProfile = async (e) => {
    e.preventDefault();
    if (!validateProfileForm()) return;

    setIsUpdatingProfile(true);
    try {
      const payload = {
        name: name.trim(),
        phone: phone.trim(),
        ...(photoCleared
          ? { clearProfilePicture: true }
          : photoPreview && photoPreview !== (profile?.profilePicture || "")
          ? { profilePicture: photoPreview }
          : {})
      };
      const updated = await authService.updateProfile(payload);
      syncProfileState(updated);
      const refreshed = await authService.getProfile();
      syncProfileState(refreshed);
      success("Profile Updated", "Your personal information and avatar have been saved.");
    } catch (err) {
      error("Update Failed", err?.response?.data?.message || "Could not update your profile.");
    } finally {
      setIsUpdatingProfile(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (!currentPassword) {
      error("Current Password Required", "Please enter your current password.");
      return;
    }
    if (!passwordEvaluation.allMet) {
      error("Password Policy Not Met", "Please satisfy every password requirement before saving.");
      return;
    }

    setIsChangingPassword(true);
    try {
      await authService.changePassword({ currentPassword, newPassword });
      setCurrentPassword("");
      setNewPassword("");
      setConfirmPassword("");
      success(
        "Password Changed",
        "Your password was updated and existing sessions were invalidated. Please sign in again."
      );
      logout();
      navigate("/login", { replace: true });
    } catch (err) {
      error("Password Change Failed", err?.response?.data?.message || "Could not update password.");
    } finally {
      setIsChangingPassword(false);
    }
  };

  const handleLogoutOtherSessions = async () => {
    setIsRevokingSessions(true);
    try {
      const result = await authService.logoutOtherSessions();
      const updatedSessions = await authService.getSessions();
      setSessionActivity(updatedSessions);
      setIsLogoutOthersModalOpen(false);
      success("Sessions Updated", result?.message || "Other active sessions have been signed out.");
    } catch (err) {
      error("Session Revocation Failed", err?.response?.data?.message || "Could not sign out other devices.");
    } finally {
      setIsRevokingSessions(false);
    }
  };

  const handleInitiateTwoFactor = async () => {
    setIsTwoFactorBusy(true);
    try {
      const res = await authService.setupTwoFactor();
      setTwoFactorStatus((prev) => ({ ...prev, otpPending: true }));
      setResendCooldown(res?.resendCooldownSeconds || 60);
      success("Verification Code Sent", res?.message || "Check your registered email for the 6-digit code.");
    } catch (err) {
      error("2FA Setup Failed", err?.response?.data?.message || "Could not send verification code.");
    } finally {
      setIsTwoFactorBusy(false);
    }
  };

  const handleVerifyTwoFactor = async (e) => {
    e.preventDefault();
    if (!/^[0-9]{6}$/.test(twoFactorOtp.trim())) {
      error("Invalid Code", "Please enter the 6-digit numeric verification code.");
      return;
    }
    setIsTwoFactorBusy(true);
    try {
      const status = await authService.verifyTwoFactor(twoFactorOtp.trim());
      setTwoFactorStatus(status);
      setTwoFactorOtp("");
      setResendCooldown(0);
      const freshProfile = await authService.getProfile();
      syncProfileState(freshProfile);
      success("2FA Enabled", "Two-Factor Authentication is now active on your account.");
    } catch (err) {
      error("Verification Failed", err?.response?.data?.message || "Invalid or expired verification code.");
    } finally {
      setIsTwoFactorBusy(false);
    }
  };

  const handleDisableTwoFactor = async (e) => {
    e.preventDefault();
    if (!disable2faPassword) {
      error("Password Required", "Enter your current password to disable Two-Factor Authentication.");
      return;
    }
    setIsTwoFactorBusy(true);
    try {
      const status = await authService.disableTwoFactor(disable2faPassword);
      setTwoFactorStatus(status);
      setIsDisable2faModalOpen(false);
      setDisable2faPassword("");
      const freshProfile = await authService.getProfile();
      syncProfileState(freshProfile);
      success("2FA Disabled", "Two-Factor Authentication has been turned off.");
    } catch (err) {
      error("Action Failed", err?.response?.data?.message || "Could not disable Two-Factor Authentication.");
    } finally {
      setIsTwoFactorBusy(false);
    }
  };

  const handleSavePreferences = async (e) => {
    e.preventDefault();
    setIsSavingPrefs(true);
    try {
      const saved = await authService.updateNotificationPreferences(preferences);
      if (saved) setPreferences(saved);
      success("Preferences Saved", "Your notification preferences have been updated.");
    } catch (err) {
      error("Save Failed", err?.response?.data?.message || "Could not save notification preferences.");
    } finally {
      setIsSavingPrefs(false);
    }
  };

  if (initialLoading) {
    return <ProfileSkeleton />;
  }

  const displayUser = profile || user;
  const activeSessions = sessionActivity?.activeSessions || [];
  const loginHistory = sessionActivity?.recentLoginHistory || [];
  const otherSessionsCount = activeSessions.filter((s) => !s.current).length;

  return (
    <div className="space-y-6 max-w-6xl mx-auto pb-8">
      {/* Page Header */}
      <div className="bg-white p-5 sm:p-6 rounded-2xl border border-slate-200 shadow-sm flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h2 className="text-xl font-bold text-slate-900 tracking-tight">My Profile</h2>
          <p className="text-xs text-slate-500 mt-1">
            Manage your personal information, security and account activity.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2.5">
          <span
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold border ${
              displayUser?.active
                ? "bg-emerald-50 text-emerald-700 border-emerald-200"
                : "bg-rose-50 text-rose-700 border-rose-200"
            }`}
          >
            <span
              className={`w-2 h-2 rounded-full ${displayUser?.active ? "bg-emerald-500" : "bg-rose-500"}`}
            />
            {displayUser?.active ? "Account Active" : "Suspended"}
          </span>
          <span
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold border ${
              twoFactorStatus.enabled
                ? "bg-blue-50 text-[#2563EB] border-blue-200"
                : "bg-slate-50 text-slate-600 border-slate-200"
            }`}
          >
            <ShieldCheck className="w-3.5 h-3.5" />
            {twoFactorStatus.enabled ? "2FA Enabled" : "2FA Disabled"}
          </span>
        </div>
      </div>

      {partialFailures.length > 0 && (
        <div
          role="alert"
          className="bg-amber-50 border border-amber-200 rounded-2xl p-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 text-xs text-amber-900"
        >
          <div>
            <p className="font-bold">Some profile sections could not be loaded cleanly.</p>
            <p className="text-amber-800 mt-0.5">
              {partialFailures.map((f) => `${f.label}: ${f.reason}`).join(" | ")}
            </p>
          </div>
          <button
            type="button"
            onClick={loadAccountData}
            className="shrink-0 px-3.5 py-2 rounded-xl bg-amber-600 hover:bg-amber-700 text-white font-semibold transition-colors"
          >
            Retry Now
          </button>
        </div>
      )}

      {/* First Row: Personal Information + Security & Password */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 items-stretch">
        {/* Card 1: Personal Information */}
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm flex flex-col">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-3 mb-5 border-b border-slate-100">
            <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm">
              <User className="w-4 h-4 text-[#2563EB] shrink-0" />
              <span>Personal Information</span>
            </div>
            <span className="text-[11px] font-mono text-slate-400 break-all">{displayUser?.id || ""}</span>
          </div>

          <form onSubmit={handleUpdateProfile} className="space-y-4 text-xs flex-1 flex flex-col">
            {/* Avatar & Upload Controls */}
            <div className="flex flex-col sm:flex-row sm:items-center gap-4 p-4 rounded-xl bg-[#F8FAFC] border border-slate-200/80">
              <div className="w-16 h-16 rounded-2xl bg-blue-100 text-[#2563EB] border border-blue-200 flex items-center justify-center font-bold text-xl shrink-0 overflow-hidden shadow-sm">
                {photoPreview ? (
                  <img src={photoPreview} alt={name || "Admin avatar"} className="w-full h-full object-cover" />
                ) : (
                  (name || displayUser?.name || "A").charAt(0).toUpperCase()
                )}
              </div>
              <div className="flex-1 min-w-0 space-y-2">
                <div>
                  <p className="font-semibold text-slate-800 truncate">{displayUser?.name || "Administrator"}</p>
                  <p className="text-[11px] text-slate-500">PNG, JPG, WEBP or GIF up to 2 MB.</p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <input
                    ref={fileInputRef}
                    type="file"
                    accept="image/png,image/jpeg,image/webp,image/gif"
                    onChange={handlePhotoChange}
                    className="hidden"
                    aria-label="Upload profile photo"
                  />
                  <button
                    type="button"
                    onClick={() => fileInputRef.current?.click()}
                    className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-white border border-slate-200 hover:border-blue-300 hover:text-[#2563EB] text-slate-700 font-semibold transition-colors"
                  >
                    <Camera className="w-3.5 h-3.5" />
                    <span>{photoPreview ? "Replace Photo" : "Upload Photo"}</span>
                  </button>
                  {photoPreview && (
                    <button
                      type="button"
                      onClick={handleRemovePhoto}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-white border border-slate-200 hover:border-rose-300 text-rose-600 font-semibold transition-colors"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                      <span>Remove</span>
                    </button>
                  )}
                </div>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label htmlFor="profile-name" className="block font-semibold text-slate-700 mb-1.5">
                  Full Name
                </label>
                <input
                  id="profile-name"
                  type="text"
                  required
                  value={name}
                  onChange={(e) => {
                    setName(e.target.value);
                    if (profileErrors.name) setProfileErrors((p) => ({ ...p, name: undefined }));
                  }}
                  className={`w-full px-3.5 py-2.5 bg-slate-50 border rounded-xl focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/20 ${
                    profileErrors.name ? "border-rose-400" : "border-slate-200 focus:border-[#2563EB]"
                  }`}
                />
                {profileErrors.name && <p className="text-[11px] text-rose-600 mt-1">{profileErrors.name}</p>}
              </div>

              <div>
                <label htmlFor="profile-phone" className="block font-semibold text-slate-700 mb-1.5">
                  Phone Number
                </label>
                <input
                  id="profile-phone"
                  type="text"
                  value={phone}
                  onChange={(e) => {
                    setPhone(e.target.value);
                    if (profileErrors.phone) setProfileErrors((p) => ({ ...p, phone: undefined }));
                  }}
                  placeholder="+91 98765 43210"
                  className={`w-full px-3.5 py-2.5 bg-slate-50 border rounded-xl focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/20 ${
                    profileErrors.phone ? "border-rose-400" : "border-slate-200 focus:border-[#2563EB]"
                  }`}
                />
                {profileErrors.phone && <p className="text-[11px] text-rose-600 mt-1">{profileErrors.phone}</p>}
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label htmlFor="profile-email" className="block font-semibold text-slate-700 mb-1.5">
                  Email Address
                </label>
                <input
                  id="profile-email"
                  type="email"
                  disabled
                  readOnly
                  value={displayUser?.email || ""}
                  className="w-full px-3.5 py-2.5 bg-slate-100 border border-slate-200 rounded-xl text-slate-500 cursor-not-allowed"
                />
                <p className="text-[11px] text-slate-400 mt-1">Locked as primary login identifier.</p>
              </div>

              <div>
                <label className="block font-semibold text-slate-700 mb-1.5">System Role</label>
                <div className="px-3.5 py-2.5 bg-slate-100 border border-slate-200 rounded-xl font-mono font-bold text-slate-700 flex items-center justify-between">
                  <span>{displayUser?.role || "ADMIN"}</span>
                  <Shield className="w-4 h-4 text-slate-400" />
                </div>
                <p className="text-[11px] text-slate-400 mt-1">Read-only role enforced by system policy.</p>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 pt-1">
              <div className="p-3 rounded-xl bg-[#F8FAFC] border border-slate-200/70">
                <p className="text-[10px] uppercase tracking-wider font-bold text-slate-400">Account Status</p>
                <p className={`text-xs font-bold mt-1 ${displayUser?.active ? "text-emerald-700" : "text-rose-700"}`}>
                  {displayUser?.active ? "Active" : "Suspended"}
                </p>
              </div>
              <div className="p-3 rounded-xl bg-[#F8FAFC] border border-slate-200/70">
                <p className="text-[10px] uppercase tracking-wider font-bold text-slate-400">Account Created</p>
                <p className="text-xs font-semibold text-slate-700 mt-1">{formatDateTime(displayUser?.createdAt)}</p>
              </div>
              <div className="p-3 rounded-xl bg-[#F8FAFC] border border-slate-200/70">
                <p className="text-[10px] uppercase tracking-wider font-bold text-slate-400">Last Updated</p>
                <p className="text-xs font-semibold text-slate-700 mt-1">{formatDateTime(displayUser?.updatedAt)}</p>
              </div>
            </div>

            <div className="pt-2 mt-auto">
              <button
                type="submit"
                disabled={isUpdatingProfile}
                className="w-full py-2.5 bg-[#2563EB] hover:bg-blue-700 text-white rounded-xl text-xs font-semibold shadow-md shadow-blue-500/20 transition-all flex items-center justify-center space-x-2 disabled:opacity-50"
              >
                {isUpdatingProfile ? (
                  <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                ) : (
                  <>
                    <Save className="w-4 h-4" />
                    <span>Save Personal Information</span>
                  </>
                )}
              </button>
            </div>
          </form>
        </div>

        {/* Card 2: Security & Password */}
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm flex flex-col">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-3 mb-5 border-b border-slate-100">
            <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm">
              <Lock className="w-4 h-4 text-[#2563EB] shrink-0" />
              <span>Security &amp; Password</span>
            </div>
            <span className="text-[11px] text-slate-400">Invalidates all active tokens</span>
          </div>

          <form onSubmit={handleChangePassword} className="space-y-4 text-xs flex-1 flex flex-col">
            <div>
              <label htmlFor="current-password" className="block font-semibold text-slate-700 mb-1.5">
                Current Password
              </label>
              <div className="relative">
                <input
                  id="current-password"
                  type={showCurrentPw ? "text" : "password"}
                  required
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                  className="w-full pl-3.5 pr-11 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:bg-white focus:border-[#2563EB] focus:outline-none focus:ring-2 focus:ring-blue-500/20"
                />
                <button
                  type="button"
                  onClick={() => setShowCurrentPw((p) => !p)}
                  aria-label={showCurrentPw ? "Hide current password" : "Show current password"}
                  className="absolute right-1.5 top-1/2 -translate-y-1/2 min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-slate-600"
                >
                  {showCurrentPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>

            <div>
              <label htmlFor="new-password" className="block font-semibold text-slate-700 mb-1.5">
                New Password
              </label>
              <div className="relative">
                <input
                  id="new-password"
                  type={showNewPw ? "text" : "password"}
                  required
                  minLength={8}
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  placeholder="Minimum 8 characters with complexity"
                  className="w-full pl-3.5 pr-11 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:bg-white focus:border-[#2563EB] focus:outline-none focus:ring-2 focus:ring-blue-500/20"
                />
                <button
                  type="button"
                  onClick={() => setShowNewPw((p) => !p)}
                  aria-label={showNewPw ? "Hide new password" : "Show new password"}
                  className="absolute right-1.5 top-1/2 -translate-y-1/2 min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-slate-600"
                >
                  {showNewPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>

              {/* Password Strength Meter */}
              <div className="mt-2.5 space-y-1.5">
                <div className="flex items-center justify-between text-[11px]">
                  <span className="text-slate-500 font-medium">Password Strength</span>
                  <span className={`font-bold ${newPassword ? passwordEvaluation.strengthText : "text-slate-400"}`}>
                    {newPassword ? passwordEvaluation.strengthLabel : "Enter a new password"}
                  </span>
                </div>
                <div className="h-1.5 w-full rounded-full bg-slate-100 overflow-hidden">
                  <div
                    className={`h-full transition-all duration-300 ${
                      newPassword ? passwordEvaluation.strengthColor : "bg-slate-200"
                    }`}
                    style={{ width: `${passwordEvaluation.strengthPct}%` }}
                  />
                </div>
              </div>
            </div>

            <div>
              <label htmlFor="confirm-password" className="block font-semibold text-slate-700 mb-1.5">
                Confirm New Password
              </label>
              <div className="relative">
                <input
                  id="confirm-password"
                  type={showConfirmPw ? "text" : "password"}
                  required
                  minLength={8}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  className="w-full pl-3.5 pr-10 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:bg-white focus:border-[#2563EB] focus:outline-none focus:ring-2 focus:ring-blue-500/20"
                />
                <button
                  type="button"
                  onClick={() => setShowConfirmPw((p) => !p)}
                  aria-label={showConfirmPw ? "Hide confirm password" : "Show confirm password"}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  {showConfirmPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </div>

            {/* Password Requirements Checklist */}
            <div className="p-3.5 rounded-xl bg-[#F8FAFC] border border-slate-200/80 space-y-1.5">
              <p className="text-[11px] font-bold text-slate-700 mb-1">Password Requirements</p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-1.5">
                {passwordEvaluation.rules.map((rule) => (
                  <div key={rule.key} className="flex items-center gap-1.5 text-[11px]">
                    {rule.met ? (
                      <CheckCircle2 className="w-3.5 h-3.5 text-emerald-600 shrink-0" />
                    ) : (
                      <XCircle className="w-3.5 h-3.5 text-slate-300 shrink-0" />
                    )}
                    <span className={rule.met ? "text-emerald-700 font-medium" : "text-slate-500"}>
                      {rule.label}
                    </span>
                  </div>
                ))}
              </div>
            </div>

            <div className="pt-2 mt-auto">
              <button
                type="submit"
                disabled={isChangingPassword}
                className="w-full py-2.5 bg-slate-900 hover:bg-slate-800 text-white rounded-xl text-xs font-semibold shadow-md transition-all flex items-center justify-center space-x-2 disabled:opacity-50"
              >
                {isChangingPassword ? (
                  <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                ) : (
                  <>
                    <Lock className="w-4 h-4" />
                    <span>Change Password</span>
                  </>
                )}
              </button>
            </div>
          </form>
        </div>
      </div>

      {/* Second Row (Full-Width): Login & Session Activity */}
      <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-5">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 pb-4 border-b border-slate-100">
          <div>
            <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm">
              <Laptop className="w-4 h-4 text-[#2563EB]" />
              <span>Login &amp; Session Activity</span>
            </div>
            <p className="text-xs text-slate-500 mt-0.5">
              Verified authentication telemetry, active JWT sessions, and recent sign-in audit trail.
            </p>
          </div>

          <button
            type="button"
            disabled={isRevokingSessions || otherSessionsCount === 0}
            onClick={() => setIsLogoutOthersModalOpen(true)}
            className="inline-flex items-center justify-center gap-2 px-4 py-2 rounded-xl border border-rose-200 bg-rose-50 hover:bg-rose-100 text-rose-700 text-xs font-semibold transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          >
            <LogOut className="w-3.5 h-3.5" />
            <span>Logout from Other Devices</span>
          </button>
        </div>

        {/* Telemetry Summary Strip */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <div className="p-4 rounded-xl bg-[#F8FAFC] border border-slate-200/80">
            <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-slate-400">
              <Clock className="w-3.5 h-3.5 text-[#2563EB]" />
              <span>Last Successful Login</span>
            </div>
            <p className="text-xs font-bold text-slate-900 mt-1.5">
              {formatDateTime(sessionActivity?.lastSuccessfulLogin || displayUser?.lastLogin)}
            </p>
          </div>
          <div className="p-4 rounded-xl bg-[#F8FAFC] border border-slate-200/80">
            <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-slate-400">
              <Laptop className="w-3.5 h-3.5 text-[#2563EB]" />
              <span>Last Login Device</span>
            </div>
            <p className="text-xs font-bold text-slate-900 mt-1.5 truncate">
              {sessionActivity?.lastLoginDevice || displayUser?.lastLoginDevice || "Not recorded"}
            </p>
          </div>
          <div className="p-4 rounded-xl bg-[#F8FAFC] border border-slate-200/80">
            <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-slate-400">
              <Globe className="w-3.5 h-3.5 text-[#2563EB]" />
              <span>Last Login IP</span>
            </div>
            <p className="text-xs font-mono font-bold text-slate-900 mt-1.5">
              {sessionActivity?.lastLoginIp || displayUser?.lastLoginIp || "Not recorded"}
            </p>
          </div>
          <div className="p-4 rounded-xl bg-[#F8FAFC] border border-slate-200/80">
            <div className="flex items-center gap-1.5 text-[11px] font-bold uppercase tracking-wider text-slate-400">
              <ShieldCheck className="w-3.5 h-3.5 text-emerald-600" />
              <span>Active Session Count</span>
            </div>
            <p className="text-base font-extrabold text-slate-900 mt-1">
              {sessionActivity?.activeSessionCount ?? 0}
              <span className="text-[11px] font-medium text-slate-500 ml-1.5">active device(s)</span>
            </p>
          </div>
        </div>

        {/* Recent Login History Table */}
        <div>
          <h3 className="text-xs font-bold text-slate-800 uppercase tracking-wider mb-3">Recent Login History</h3>
          {loginHistory.length === 0 ? (
            <div className="p-8 rounded-xl border border-dashed border-slate-200 text-center bg-[#F8FAFC]">
              <Clock className="w-7 h-7 text-slate-300 mx-auto mb-2" />
              <p className="text-xs font-semibold text-slate-700">No recorded sign-in events yet</p>
              <p className="text-[11px] text-slate-500 mt-1">
                New sign-in attempts from your account will appear here automatically.
              </p>
            </div>
          ) : (
            <>
              <div className="md:hidden space-y-2.5">
                {loginHistory.map((item) => (
                  <div key={`mob-${item.id}`} className="p-3.5 rounded-xl border border-slate-200 bg-slate-50/50 space-y-1.5 text-xs">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="font-semibold text-slate-800">{formatDateTime(item.loginAt)}</span>
                      <span
                        className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-[11px] font-semibold border ${
                          item.status === "SUCCESS"
                            ? "bg-emerald-50 text-emerald-700 border-emerald-200"
                            : "bg-rose-50 text-rose-700 border-rose-200"
                        }`}
                      >
                        {item.status === "SUCCESS" ? "Successful" : "Failed"}
                      </span>
                    </div>
                    <p className="text-slate-700 break-words">{item.device || "Unknown Browser"}</p>
                    <div className="flex flex-wrap justify-between gap-2 text-[11px] text-slate-500">
                      <span className="font-mono">{item.ipAddress || "Not recorded"}</span>
                      <span>{item.location || "Not recorded"}</span>
                    </div>
                  </div>
                ))}
              </div>
              <div className="hidden md:block overflow-x-auto rounded-xl border border-slate-200">
                <table className="w-full text-left text-xs">
                  <thead className="bg-slate-50 border-b border-slate-200 text-[11px] uppercase tracking-wider text-slate-500">
                    <tr>
                      <th className="py-3 px-4 font-bold">Date &amp; Time</th>
                      <th className="py-3 px-4 font-bold">Device</th>
                      <th className="py-3 px-4 font-bold">IP Address</th>
                      <th className="py-3 px-4 font-bold">Status</th>
                      <th className="py-3 px-4 font-bold">Location</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {loginHistory.map((item) => (
                      <tr key={item.id} className="hover:bg-slate-50/70 transition-colors">
                        <td className="py-3 px-4 font-medium text-slate-800 whitespace-nowrap">
                          {formatDateTime(item.loginAt)}
                        </td>
                        <td className="py-3 px-4 text-slate-700">{item.device || "Unknown Browser"}</td>
                        <td className="py-3 px-4 font-mono text-slate-600">{item.ipAddress || "Not recorded"}</td>
                        <td className="py-3 px-4">
                          <span
                            className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-[11px] font-semibold border ${
                              item.status === "SUCCESS"
                                ? "bg-emerald-50 text-emerald-700 border-emerald-200"
                                : "bg-rose-50 text-rose-700 border-rose-200"
                            }`}
                          >
                            {item.status === "SUCCESS" ? "Successful" : "Failed"}
                          </span>
                        </td>
                        <td className="py-3 px-4 text-slate-500">{item.location || "Not recorded"}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </div>
      </div>

      {/* Third Row: Two-Factor Authentication + Notification Preferences */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 items-stretch">
        {/* Card 3: Two-Factor Authentication */}
        <div className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm flex flex-col justify-between space-y-4">
          <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100">
              <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm">
                <KeyRound className="w-4 h-4 text-[#2563EB] shrink-0" />
                <span>Two-Factor Authentication (2FA)</span>
              </div>
              <span
                className={`px-2.5 py-1 rounded-full text-[11px] font-bold border shrink-0 ${
                  twoFactorStatus.enabled
                    ? "bg-emerald-50 text-emerald-700 border-emerald-200"
                    : "bg-slate-100 text-slate-600 border-slate-200"
                }`}
              >
                {twoFactorStatus.enabled ? "Enabled" : "Disabled"}
              </span>
            </div>

            <div className="p-4 rounded-xl bg-[#F8FAFC] border border-slate-200/80 space-y-2 text-xs">
              <div className="flex items-center gap-2 font-semibold text-slate-800">
                <Mail className="w-4 h-4 text-[#2563EB] shrink-0" />
                <span>Email One-Time Passcode (OTP)</span>
              </div>
              <p className="text-[11px] text-slate-500 leading-relaxed break-words">
                Adds a second layer of account protection by requiring a time-limited 6-digit code sent to{" "}
                <strong className="text-slate-700 break-all">{displayUser?.email}</strong> when signing in.
              </p>
              {twoFactorStatus.enabled && twoFactorStatus.enabledAt && (
                <p className="text-[11px] text-emerald-700 font-medium pt-1">
                  Activated on {formatDateTime(twoFactorStatus.enabledAt)}
                </p>
              )}
            </div>

            {!twoFactorStatus.emailConfigured && !twoFactorStatus.enabled && (
              <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-amber-800 text-xs flex items-start gap-2.5">
                <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
                <span>
                  Email OTP delivery is currently unavailable because Gmail API credentials are not configured on the
                  backend. Configure Gmail OAuth2 to activate Email 2FA.
                </span>
              </div>
            )}

            {!twoFactorStatus.enabled && twoFactorStatus.otpPending && (
              <form onSubmit={handleVerifyTwoFactor} className="space-y-3 p-4 rounded-xl bg-blue-50/70 border border-blue-200">
                <label htmlFor="twofa-otp-input" className="block text-xs font-bold text-blue-950">
                  Enter 6-digit verification code
                </label>
                <div className="flex flex-col sm:flex-row gap-2">
                  <input
                    id="twofa-otp-input"
                    type="text"
                    inputMode="numeric"
                    maxLength={6}
                    value={twoFactorOtp}
                    onChange={(e) => setTwoFactorOtp(e.target.value.replace(/[^0-9]/g, ""))}
                    placeholder="000000"
                    className="flex-1 px-3.5 py-2 bg-white border border-blue-200 rounded-xl font-mono text-sm tracking-widest text-center focus:outline-none focus:border-[#2563EB]"
                  />
                  <button
                    type="submit"
                    disabled={isTwoFactorBusy}
                    className="px-4 py-2 bg-[#2563EB] hover:bg-blue-700 text-white rounded-xl text-xs font-semibold transition-colors disabled:opacity-50"
                  >
                    {isTwoFactorBusy ? "Verifying..." : "Verify & Enable"}
                  </button>
                </div>
                <div className="flex items-center justify-between text-[11px] text-blue-800">
                  <span>Code expires in 5 minutes.</span>
                  <button
                    type="button"
                    disabled={resendCooldown > 0 || isTwoFactorBusy}
                    onClick={handleInitiateTwoFactor}
                    className="font-semibold hover:underline disabled:opacity-50 inline-flex items-center gap-1"
                  >
                    <RefreshCw className="w-3 h-3" />
                    {resendCooldown > 0 ? `Resend in ${resendCooldown}s` : "Resend Code"}
                  </button>
                </div>
              </form>
            )}
          </div>

          <div className="pt-2">
            {twoFactorStatus.enabled ? (
              <button
                type="button"
                disabled={isTwoFactorBusy}
                onClick={() => setIsDisable2faModalOpen(true)}
                className="w-full py-2.5 bg-rose-50 hover:bg-rose-100 text-rose-700 border border-rose-200 rounded-xl text-xs font-semibold transition-colors flex items-center justify-center gap-2 disabled:opacity-50"
              >
                <ShieldAlert className="w-4 h-4" />
                <span>Disable 2FA</span>
              </button>
            ) : (
              <button
                type="button"
                disabled={isTwoFactorBusy || !twoFactorStatus.emailConfigured || twoFactorStatus.otpPending}
                onClick={handleInitiateTwoFactor}
                className="w-full py-2.5 bg-[#2563EB] hover:bg-blue-700 text-white rounded-xl text-xs font-semibold shadow-md shadow-blue-500/20 transition-all flex items-center justify-center gap-2 disabled:opacity-50 disabled:cursor-not-allowed"
              >
                <ShieldCheck className="w-4 h-4" />
                <span>{twoFactorStatus.otpPending ? "Verification Code Sent" : "Enable 2FA"}</span>
              </button>
            )}
          </div>
        </div>

        {/* Card 4: Notification Preferences */}
        <form
          onSubmit={handleSavePreferences}
          className="bg-white p-4 sm:p-6 rounded-2xl border border-slate-200 shadow-sm flex flex-col justify-between space-y-4"
        >
          <div>
            <div className="flex flex-wrap items-center justify-between gap-2 pb-3 mb-2 border-b border-slate-100">
              <div className="flex items-center space-x-2 text-slate-900 font-bold text-sm">
                <Bell className="w-4 h-4 text-[#2563EB] shrink-0" />
                <span>Notification Preferences</span>
              </div>
              <span className="text-[11px] text-slate-400">Saved per user account</span>
            </div>

            <div>
              <PreferenceToggle
                title="Email Security Alerts"
                description="Send security alert emails when passwords change, 2FA is updated, or other sessions are revoked."
                checked={preferences.emailSecurityAlerts}
                disabled={isSavingPrefs}
                onChange={(val) => setPreferences((p) => ({ ...p, emailSecurityAlerts: val }))}
              />
              <PreferenceToggle
                title="Account Activity Notifications"
                description="Receive in-app notifications for new user registrations, approvals, and status changes."
                checked={preferences.accountActivityNotifications}
                disabled={isSavingPrefs}
                onChange={(val) => setPreferences((p) => ({ ...p, accountActivityNotifications: val }))}
              />
              <PreferenceToggle
                title="System Notifications"
                description="Show maintenance warnings, driver license expirations, and vehicle inspection failures."
                checked={preferences.systemNotifications}
                disabled={isSavingPrefs}
                onChange={(val) => setPreferences((p) => ({ ...p, systemNotifications: val }))}
              />
              <PreferenceToggle
                title="Operational Notifications"
                description="Show live dispatch alerts for shipments, route assignments, deliveries, and breakdowns."
                checked={preferences.operationalNotifications}
                disabled={isSavingPrefs}
                onChange={(val) => setPreferences((p) => ({ ...p, operationalNotifications: val }))}
              />
            </div>
          </div>

          <button
            type="submit"
            disabled={isSavingPrefs}
            className="w-full py-2.5 min-h-[42px] bg-slate-900 hover:bg-slate-800 text-white rounded-xl text-xs font-semibold shadow-md transition-all flex items-center justify-center space-x-2 disabled:opacity-50"
          >
            {isSavingPrefs ? (
              <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
            ) : (
              <>
                <Save className="w-4 h-4" />
                <span>Save Notification Preferences</span>
              </>
            )}
          </button>
        </form>
      </div>

      {/* Confirmation Modal: Logout Other Devices */}
      <ConfirmModal
        isOpen={isLogoutOthersModalOpen}
        onClose={() => !isRevokingSessions && setIsLogoutOthersModalOpen(false)}
        onConfirm={handleLogoutOtherSessions}
        isLoading={isRevokingSessions}
        variant="danger"
        title="Sign Out Other Devices?"
        message={`This will revoke ${otherSessionsCount} other active session(s) immediately while keeping your current session signed in.`}
        confirmText="Sign Out Other Devices"
      />

      {/* Confirmation Modal: Disable 2FA */}
      <Modal
        isOpen={isDisable2faModalOpen}
        onClose={() => {
          if (!isTwoFactorBusy) {
            setIsDisable2faModalOpen(false);
            setDisable2faPassword("");
          }
        }}
        title="Disable Two-Factor Authentication"
        maxWidth="md"
      >
        <form onSubmit={handleDisableTwoFactor} className="space-y-4 text-xs">
          <div className="p-3.5 rounded-xl bg-amber-50 border border-amber-200 text-amber-900 flex items-start gap-2.5">
            <AlertTriangle className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
            <span>
              Disabling 2FA removes email OTP verification during sign-in. Confirm your current password to continue.
            </span>
          </div>
          <div>
            <label htmlFor="disable-2fa-password" className="block font-semibold text-slate-700 mb-1.5">
              Current Password
            </label>
            <input
              id="disable-2fa-password"
              type="password"
              required
              value={disable2faPassword}
              onChange={(e) => setDisable2faPassword(e.target.value)}
              placeholder="Enter current password"
              className="w-full px-3.5 py-2.5 bg-slate-50 border border-slate-200 rounded-xl focus:bg-white focus:border-[#2563EB] focus:outline-none"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              disabled={isTwoFactorBusy}
              onClick={() => {
                setIsDisable2faModalOpen(false);
                setDisable2faPassword("");
              }}
              className="px-4 py-2 rounded-xl border border-slate-200 text-slate-700 font-semibold hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={isTwoFactorBusy}
              className="px-4 py-2 rounded-xl bg-rose-600 hover:bg-rose-700 text-white font-semibold disabled:opacity-50"
            >
              {isTwoFactorBusy ? "Disabling..." : "Confirm Disable 2FA"}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
