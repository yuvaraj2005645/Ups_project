import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import {
  ShieldCheck,
  Mail,
  Lock,
  Eye,
  EyeOff,
  CheckCircle2,
  XCircle,
  AlertCircle,
  Clock,
  ArrowRight,
  UserCheck
} from "lucide-react";
import { authService } from "../../services/authService";
import { extractApiErrorMessage, warmUpBackend } from "../../services/api";
import { useToast } from "../../components/Toast";
import { AuthHeroCarousel } from "../../components/auth/AuthHeroCarousel";
import { formatDateTime } from "../../utils/formatters";
import "./LoginPage.css";

const ROLE_LABELS = {
  SUPER_ADMIN: "Super Administrator",
  ADMIN: "Administrator"
};

export const AcceptInvitationPage = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { success, error } = useToast();
  const token = (searchParams.get("token") || "").trim();

  const [verifying, setVerifying] = useState(true);
  const [verification, setVerification] = useState(null);
  const [verifyError, setVerifyError] = useState("");

  const [emailInput, setEmailInput] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [rejecting, setRejecting] = useState(false);
  const [confirmDecline, setConfirmDecline] = useState(false);
  const [formError, setFormError] = useState("");

  const [activatedUser, setActivatedUser] = useState(null);
  const [declined, setDeclined] = useState(false);

  useEffect(() => {
    warmUpBackend();
    let active = true;
    const verify = async () => {
      if (!token) {
        if (active) {
          setVerification({ valid: false, status: "INVALID", message: "Invitation token is missing from the link." });
          setVerifying(false);
        }
        return;
      }
      setVerifying(true);
      setVerifyError("");
      try {
        const res = await authService.verifyAdminInvitation(token);
        if (active) {
          setVerification(res);
          if (res?.email) {
            setEmailInput(res.email);
          }
        }
      } catch (err) {
        if (active) {
          setVerifyError(extractApiErrorMessage(err, "Unable to verify administrator invitation."));
        }
      } finally {
        if (active) {
          setVerifying(false);
        }
      }
    };
    verify();
    return () => {
      active = false;
    };
  }, [token]);

  const passwordChecks = useMemo(
    () => [
      { label: "At least 8 characters", met: password.length >= 8 },
      { label: "One uppercase letter (A-Z)", met: /[A-Z]/.test(password) },
      { label: "One lowercase letter (a-z)", met: /[a-z]/.test(password) },
      { label: "One numeric digit (0-9)", met: /[0-9]/.test(password) },
      { label: "One special character (!@#$...)", met: /[^A-Za-z0-9]/.test(password) }
    ],
    [password]
  );

  const allChecksMet = passwordChecks.every((c) => c.met);

  const handleAcceptSubmit = async (e) => {
    e.preventDefault();
    setFormError("");

    if (!allChecksMet) {
      setFormError("Please satisfy all password security requirements.");
      return;
    }
    if (password !== confirmPassword) {
      setFormError("Password confirmation does not match.");
      return;
    }

    setSubmitting(true);
    try {
      const res = await authService.acceptAdminInvitation({
        token,
        email: emailInput.trim(),
        password
      });
      setActivatedUser(res?.data || { email: verification?.email, role: verification?.role });
      success("Account Activated", res?.message || "Your administrator account is now active.");
    } catch (err) {
      const msg = extractApiErrorMessage(err, "Could not accept administrator invitation.");
      setFormError(msg);
      error("Activation Failed", msg);
    } finally {
      setSubmitting(false);
    }
  };

  const handleDeclineInvitation = async () => {
    setRejecting(true);
    setFormError("");
    try {
      await authService.rejectAdminInvitation(token);
      setDeclined(true);
      success("Invitation Declined", "The administrator invitation has been declined.");
    } catch (err) {
      const msg = extractApiErrorMessage(err, "Could not decline invitation.");
      setFormError(msg);
      error("Decline Failed", msg);
    } finally {
      setRejecting(false);
      setConfirmDecline(false);
    }
  };

  return (
    <div className="login-page-shell">
      <div className="login-main-card">
        <div className="login-left-column">
          <AuthHeroCarousel activeRole="ADMIN" />
        </div>

        <div className="login-right-column">
          <div className="login-form-container">
            <div className="login-header mb-5">
              <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-blue-50 border border-blue-200 text-blue-700 text-[11px] font-bold uppercase tracking-wider mb-3">
                <ShieldCheck className="w-3.5 h-3.5" />
                Administrator Onboarding
              </div>
              <h1 className="login-title">FleetOps Access Invitation</h1>
              <p className="login-subtitle">
                Verify your invitation details and configure your administrator credentials.
              </p>
            </div>

            {verifying ? (
              <div className="py-10 text-center space-y-3" data-testid="invitation-verifying">
                <div className="w-10 h-10 border-4 border-blue-200 border-t-blue-600 rounded-full animate-spin mx-auto" />
                <p className="text-sm font-semibold text-slate-600">Verifying single-use invitation link...</p>
              </div>
            ) : activatedUser ? (
              <div className="rounded-2xl bg-emerald-50 border border-emerald-200 p-6 space-y-4" data-testid="invitation-activated">
                <div className="flex items-start gap-3">
                  <CheckCircle2 className="w-6 h-6 text-emerald-600 flex-shrink-0 mt-0.5" />
                  <div>
                    <h2 className="text-base font-bold text-emerald-950">Administrator Account Activated</h2>
                    <p className="text-xs text-emerald-800 mt-1">
                      Welcome to FleetOps. Your <strong>{ROLE_LABELS[activatedUser.role] || activatedUser.role}</strong> account (<strong>{activatedUser.email}</strong>) is now active.
                    </p>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => navigate("/login")}
                  className="w-full py-2.5 px-4 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-sm font-semibold flex items-center justify-center gap-2 transition-colors"
                >
                  <span>Sign In to FleetOps</span>
                  <ArrowRight className="w-4 h-4" />
                </button>
              </div>
            ) : declined ? (
              <div className="rounded-2xl bg-slate-50 border border-slate-200 p-6 space-y-4" data-testid="invitation-declined">
                <div className="flex items-start gap-3">
                  <XCircle className="w-6 h-6 text-slate-600 flex-shrink-0 mt-0.5" />
                  <div>
                    <h2 className="text-base font-bold text-slate-900">Invitation Declined</h2>
                    <p className="text-xs text-slate-600 mt-1">
                      You have declined this FleetOps administrator invitation. No account has been created.
                    </p>
                  </div>
                </div>
                <Link
                  to="/login"
                  className="w-full py-2.5 px-4 bg-slate-800 hover:bg-slate-900 text-white rounded-xl text-sm font-semibold flex items-center justify-center gap-2 transition-colors"
                >
                  Return to Sign In
                </Link>
              </div>
            ) : !verification?.valid || verifyError ? (
              <div className="rounded-2xl bg-rose-50 border border-rose-200 p-6 space-y-4" data-testid="invitation-invalid">
                <div className="flex items-start gap-3">
                  <AlertCircle className="w-6 h-6 text-rose-600 flex-shrink-0 mt-0.5" />
                  <div>
                    <h2 className="text-base font-bold text-rose-950">
                      Invitation {verification?.status ? verification.status.charAt(0) + verification.status.slice(1).toLowerCase() : "Unavailable"}
                    </h2>
                    <p className="text-xs text-rose-800 mt-1">
                      {verifyError || verification?.message || "This invitation link is invalid or no longer active."}
                    </p>
                  </div>
                </div>
                <Link
                  to="/login"
                  className="w-full py-2.5 px-4 bg-white border border-slate-200 hover:bg-slate-50 text-slate-800 rounded-xl text-sm font-semibold flex items-center justify-center gap-2 transition-colors"
                >
                  Back to Login
                </Link>
              </div>
            ) : (
              <form onSubmit={handleAcceptSubmit} className="space-y-4">
                <div className="rounded-xl bg-slate-50 border border-slate-200 p-4 space-y-2 text-xs">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-bold text-slate-900 flex items-center gap-1.5">
                      <UserCheck className="w-4 h-4 text-blue-600" />
                      {verification.fullName}
                    </span>
                    <span
                      className={`px-2.5 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider border ${
                        verification.role === "SUPER_ADMIN"
                          ? "bg-indigo-50 text-indigo-700 border-indigo-200"
                          : "bg-purple-50 text-purple-700 border-purple-200"
                      }`}
                    >
                      {ROLE_LABELS[verification.role] || verification.role}
                    </span>
                  </div>
                  <div className="text-slate-600">
                    Invited by <strong>{verification.invitedByName}</strong> ({verification.invitedByEmail})
                  </div>
                  {verification.expiresAt && (
                    <div className="text-[11px] text-slate-500 flex items-center gap-1">
                      <Clock className="w-3.5 h-3.5" />
                      Expires {formatDateTime(verification.expiresAt)}
                    </div>
                  )}
                </div>

                {formError && (
                  <div role="alert" className="p-3 rounded-xl bg-rose-50 border border-rose-200 text-xs text-rose-700 flex items-start gap-2">
                    <AlertCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
                    <span>{formError}</span>
                  </div>
                )}

                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">Confirm Invited Email Address</label>
                  <div className="relative">
                    <Mail className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type="email"
                      required
                      value={emailInput}
                      onChange={(e) => setEmailInput(e.target.value)}
                      placeholder={verification.email}
                      className="w-full pl-9 pr-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">Create Strong Password</label>
                  <div className="relative">
                    <Lock className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type={showPassword ? "text" : "password"}
                      required
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="Enter a strong password"
                      className="w-full pl-9 pr-10 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword((prev) => !prev)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                      aria-label={showPassword ? "Hide password" : "Show password"}
                    >
                      {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                    </button>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-1 mt-2 p-2.5 rounded-lg bg-slate-50 border border-slate-200">
                    {passwordChecks.map((check) => (
                      <div
                        key={check.label}
                        className={`text-[11px] flex items-center gap-1.5 ${
                          check.met ? "text-emerald-700 font-semibold" : "text-slate-500"
                        }`}
                      >
                        <CheckCircle2 className={`w-3.5 h-3.5 ${check.met ? "text-emerald-600" : "text-slate-300"}`} />
                        <span>{check.label}</span>
                      </div>
                    ))}
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-semibold text-slate-700 mb-1">Confirm Password</label>
                  <div className="relative">
                    <Lock className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type={showPassword ? "text" : "password"}
                      required
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      placeholder="Re-enter your password"
                      className="w-full pl-9 pr-3 py-2.5 bg-slate-50 border border-slate-200 rounded-xl text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-blue-500/20 focus:border-blue-500"
                    />
                  </div>
                </div>

                <div className="pt-2 space-y-2.5">
                  <button
                    type="submit"
                    disabled={submitting || rejecting}
                    className="w-full py-2.5 px-4 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-sm font-semibold flex items-center justify-center gap-2 shadow-md shadow-blue-600/20 transition-colors disabled:opacity-50"
                  >
                    <span>{submitting ? "Activating Account..." : "Accept & Activate Account"}</span>
                    <ArrowRight className="w-4 h-4" />
                  </button>

                  {!confirmDecline ? (
                    <button
                      type="button"
                      disabled={submitting || rejecting}
                      onClick={() => setConfirmDecline(true)}
                      className="w-full py-2 px-4 border border-slate-200 hover:bg-slate-50 text-slate-600 rounded-xl text-xs font-semibold transition-colors"
                    >
                      Decline Invitation
                    </button>
                  ) : (
                    <div className="p-3 rounded-xl bg-amber-50 border border-amber-200 space-y-2">
                      <p className="text-[11px] font-medium text-amber-900">
                        Are you sure you want to decline this administrator invitation? This link cannot be used afterward.
                      </p>
                      <div className="flex gap-2">
                        <button
                          type="button"
                          onClick={handleDeclineInvitation}
                          disabled={rejecting}
                          className="flex-1 py-1.5 px-3 bg-rose-600 hover:bg-rose-700 text-white rounded-lg text-xs font-semibold disabled:opacity-50"
                        >
                          {rejecting ? "Declining..." : "Confirm Decline"}
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmDecline(false)}
                          className="flex-1 py-1.5 px-3 bg-white border border-slate-200 text-slate-700 rounded-lg text-xs font-semibold"
                        >
                          Cancel
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              </form>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
