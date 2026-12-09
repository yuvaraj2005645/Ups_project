import { useState, useEffect } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
  Mail, ArrowLeft, CheckCircle2, ShieldAlert, Shield, Lock, Eye, EyeOff,
  KeyRound, RefreshCw, ArrowRight
} from "lucide-react";
import { authService } from "../../services/authService";
import { extractApiErrorMessage, warmUpBackend } from "../../services/api";
import { useToast } from "../../components/Toast";

export const ForgotPasswordPage = () => {
  const navigate = useNavigate();
  const { success: toastSuccess } = useToast();

  // Wizard Step: 1 = Email, 2 = Verify OTP, 3 = New Password, 4 = Success
  const [step, setStep] = useState(1);

  const [email, setEmail] = useState("");
  const [otp, setOtp] = useState("");
  const [resetToken, setResetToken] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);

  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState(null);
  const [infoMsg, setInfoMsg] = useState(null);

  // Resend OTP countdown timer
  const [resendCooldown, setResendCooldown] = useState(0);
  // 5-minute OTP validity countdown (300 seconds)
  const [otpExpirySeconds, setOtpExpirySeconds] = useState(300);

  useEffect(() => {
    warmUpBackend();
  }, []);

  useEffect(() => {
    let timer;
    if (resendCooldown > 0) {
      timer = setTimeout(() => setResendCooldown(resendCooldown - 1), 1000);
    }
    return () => clearTimeout(timer);
  }, [resendCooldown]);

  useEffect(() => {
    let timer;
    if (step === 2 && otpExpirySeconds > 0) {
      timer = setTimeout(() => setOtpExpirySeconds(otpExpirySeconds - 1), 1000);
    }
    return () => clearTimeout(timer);
  }, [step, otpExpirySeconds]);

  const formatTime = (totalSeconds) => {
    const mins = Math.floor(totalSeconds / 60);
    const secs = totalSeconds % 60;
    return `${String(mins).padStart(2, "0")}:${String(secs).padStart(2, "0")}`;
  };

  // Step 1: Send OTP
  const handleSendOtp = async (e) => {
    if (e) e.preventDefault();
    setErrorMsg(null);
    setInfoMsg(null);

    if (!email.trim()) {
      setErrorMsg("Please enter your registered email address.");
      return;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setErrorMsg("Please provide a valid email address.");
      return;
    }

    setIsLoading(true);
    try {
      const msg = await authService.sendOtp(email.trim());
      setInfoMsg(msg || "If an account exists with this email address, a verification code will be sent.");
      setStep(2);
      setResendCooldown(60);
      setOtpExpirySeconds(300);
    } catch (err) {
      setErrorMsg(
        extractApiErrorMessage(err, "Unable to send the verification email right now. Please try again later.")
      );
    } finally {
      setIsLoading(false);
    }
  };

  // Step 2: Resend OTP
  const handleResendOtp = async () => {
    if (resendCooldown > 0 || isLoading) return;
    setErrorMsg(null);
    setInfoMsg(null);
    setIsLoading(true);
    try {
      const msg = await authService.sendOtp(email.trim());
      setInfoMsg(msg || "If an account exists with this email address, a verification code will be sent.");
      setResendCooldown(60);
      setOtpExpirySeconds(300);
      setOtp("");
    } catch (err) {
      setErrorMsg(
        extractApiErrorMessage(err, "Failed to resend OTP. Please wait before trying again.")
      );
    } finally {
      setIsLoading(false);
    }
  };

  // Step 2: Verify OTP
  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    setErrorMsg(null);

    if (!otp.trim()) {
      setErrorMsg("Please enter the 6-digit OTP sent to your email.");
      return;
    }

    if (otp.trim().length !== 6) {
      setErrorMsg("Invalid OTP. Please enter the complete 6-digit code.");
      return;
    }

    setIsLoading(true);
    try {
      const data = await authService.verifyOtp(email.trim(), otp.trim());
      setResetToken(data.resetToken);
      setStep(3);
    } catch (err) {
      setErrorMsg(extractApiErrorMessage(err, "Invalid OTP. Please try again."));
    } finally {
      setIsLoading(false);
    }
  };

  // Step 3: Update Password
  const handleResetPassword = async (e) => {
    e.preventDefault();
    setErrorMsg(null);

    if (newPassword.length < 8) {
      setErrorMsg("Password must be at least 8 characters long.");
      return;
    }

    if (newPassword !== confirmPassword) {
      setErrorMsg("Passwords do not match.");
      return;
    }

    setIsLoading(true);
    try {
      const msg = await authService.resetPassword({
        email: email.trim(),
        resetToken,
        token: resetToken,
        newPassword,
        confirmPassword,
      });
      toastSuccess("Password Updated", "Password updated successfully. Please sign in with your new password.");
      setStep(4);
    } catch (err) {
      setErrorMsg(
        extractApiErrorMessage(err, "Failed to update password. Please try again.")
      );
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div
      className="min-h-screen w-full bg-[#F8FAFC] flex flex-col items-center justify-center px-3.5 sm:px-5 py-6 sm:py-12"
      style={{ fontFamily: "'Inter', sans-serif" }}
    >
      {/* Brand */}
      <div className="flex items-center gap-3 mb-6 sm:mb-8">
        <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-[#1D4ED8] to-[#2563EB] flex items-center justify-center font-black text-white text-base shadow-lg shadow-blue-500/20 shrink-0">
          FO
        </div>
        <div>
          <div className="font-bold text-slate-900">FleetOps</div>
          <div className="text-xs text-slate-500">Enterprise Logistics</div>
        </div>
      </div>

      {/* Card */}
      <div
        className="w-full max-w-[440px] bg-white rounded-3xl shadow-xl border border-slate-100"
        style={{ boxShadow: "0 20px 60px rgba(15,23,42,0.08), 0 4px 16px rgba(15,23,42,0.04)" }}
      >
        <div className="h-1.5 w-full rounded-t-3xl bg-gradient-to-r from-[#1D4ED8] to-[#2563EB]" />

        <div className="px-5 py-6 sm:px-8 sm:py-8">
          {/* Back link */}
          <Link
            to="/login"
            className="inline-flex items-center gap-1.5 py-1.5 text-xs font-semibold text-slate-500 hover:text-blue-600 transition-colors mb-5"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            Back to Sign In
          </Link>

          {/* Stepper progress */}
          {step < 4 && (
            <div className="flex flex-wrap items-center justify-between gap-2 mb-6 px-0.5">
              {[
                { s: 1, label: "Email" },
                { s: 2, label: "Verify OTP" },
                { s: 3, label: "New Password" },
              ].map(({ s, label }) => {
                const isCurrent = step === s;
                const isDone = step > s;
                return (
                  <div key={s} className="flex items-center gap-1.5 min-w-0">
                    <div
                      className={`w-6 h-6 rounded-full flex items-center justify-center text-xs font-bold shrink-0 transition-all ${
                        isDone
                          ? "bg-emerald-500 text-white"
                          : isCurrent
                          ? "bg-blue-600 text-white shadow-md shadow-blue-500/30"
                          : "bg-slate-100 text-slate-400"
                      }`}
                    >
                      {isDone ? "✓" : s}
                    </div>
                    <span
                      className={`text-[11px] sm:text-xs font-semibold whitespace-nowrap ${
                        isCurrent
                          ? "text-blue-600"
                          : isDone
                          ? "text-slate-700"
                          : "text-slate-400"
                      }`}
                    >
                      {label}
                    </span>
                    {s < 3 && <div className="hidden min-[380px]:block w-3 sm:w-6 h-0.5 bg-slate-200 shrink-0" />}
                  </div>
                );
              })}
            </div>
          )}

          {/* Error Banner */}
          {errorMsg && (
            <div className="flex items-start gap-3 mb-5 px-4 py-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-sm">
              <ShieldAlert className="w-4 h-4 mt-0.5 shrink-0 text-rose-500" />
              <span>{errorMsg}</span>
            </div>
          )}

          {/* ══════════════════════════════════════════════════
              STEP 1: REQUEST OTP (Email)
          ══════════════════════════════════════════════════ */}
          {step === 1 && (
            <div>
              <div className="mb-6">
                <h2 className="text-xl font-extrabold text-slate-900 tracking-tight">
                  Forgot Password?
                </h2>
                <p className="text-sm text-slate-500 mt-1">
                  Enter your registered FleetOps email. We'll send you a 6-digit OTP valid for 5 minutes.
                </p>
              </div>

              <form onSubmit={handleSendOtp} className="space-y-5" noValidate>
                <div>
                  <label className="block text-xs font-bold text-slate-600 uppercase tracking-wider mb-2">
                    Registered Email Address
                  </label>
                  <div className="relative">
                    <Mail className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                    <input
                      type="email"
                      required
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      placeholder="e.g. priya@fleetops.com"
                      autoFocus
                      className="w-full pl-10 pr-4 py-3 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none transition-all focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15"
                    />
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={isLoading}
                  className="w-full flex items-center justify-center gap-2 py-3.5 rounded-xl text-white text-sm font-bold bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] shadow-lg shadow-blue-500/25 transition-all hover:brightness-110 disabled:opacity-60 disabled:cursor-wait"
                >
                  {isLoading ? (
                    <>
                      <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                      Sending OTP...
                    </>
                  ) : (
                    <>
                      Send OTP
                      <ArrowRight className="w-4 h-4" />
                    </>
                  )}
                </button>
              </form>
            </div>
          )}

          {/* ══════════════════════════════════════════════════
              STEP 2: VERIFY OTP
          ══════════════════════════════════════════════════ */}
          {step === 2 && (
            <div>
              <div className="mb-6">
                <h2 className="text-xl font-extrabold text-slate-900 tracking-tight">
                  Verify OTP Code
                </h2>
                <p className="text-sm text-slate-500 mt-1">
                  We've sent a 6-digit verification code to:
                </p>
                <div className="flex items-center justify-between mt-2 px-3 py-2 rounded-lg bg-blue-50 border border-blue-100 text-xs text-blue-900 font-medium">
                  <span className="truncate">{email}</span>
                  <button
                    type="button"
                    onClick={() => {
                      setStep(1);
                      setErrorMsg(null);
                    }}
                    className="text-blue-600 font-bold hover:underline ml-2 shrink-0"
                  >
                    Change
                  </button>
                </div>
              </div>

              {infoMsg && (
                <div className="mb-5 p-3 rounded-xl bg-blue-50 border border-blue-200 text-blue-800 text-xs">
                  {infoMsg}
                </div>
              )}

              <form onSubmit={handleVerifyOtp} className="space-y-5" noValidate>
                <div>
                  <label className="block text-xs font-bold text-slate-600 uppercase tracking-wider mb-2">
                    6-Digit Verification Code
                  </label>
                  <div className="relative">
                    <KeyRound className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                    <input
                      type="text"
                      maxLength={6}
                      required
                      value={otp}
                      onChange={(e) => setOtp(e.target.value.replace(/\D/g, ""))}
                      placeholder="123456"
                      autoFocus
                      className="w-full pl-10 pr-4 py-3 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-base sm:text-lg font-mono font-bold tracking-[0.25em] sm:tracking-[0.4em] placeholder:tracking-normal placeholder:font-sans placeholder:text-sm placeholder:text-slate-400 outline-none transition-all focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15 text-center"
                    />
                  </div>
                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs px-1 mt-2">
                    <span className="text-slate-500">Validity:</span>
                    {otpExpirySeconds > 0 ? (
                      <span className="font-mono font-bold text-blue-700 bg-blue-50 px-2.5 py-1 rounded-md border border-blue-100 flex items-center gap-1.5">
                        <span className="w-1.5 h-1.5 rounded-full bg-blue-500 animate-pulse" />
                        Expires in {formatTime(otpExpirySeconds)}
                      </span>
                    ) : (
                      <span className="font-bold text-rose-600 bg-rose-50 px-2.5 py-1 rounded-md border border-rose-200">
                        OTP Expired
                      </span>
                    )}
                  </div>
                  <p className="text-[11px] text-slate-400 mt-1 text-center">
                    Never share this code with anyone · FleetOps will never ask for it
                  </p>
                </div>

                <button
                  type="submit"
                  disabled={isLoading || otpExpirySeconds === 0}
                  className="w-full flex items-center justify-center gap-2 py-3.5 rounded-xl text-white text-sm font-bold bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] shadow-lg shadow-blue-500/25 transition-all hover:brightness-110 disabled:opacity-60 disabled:cursor-not-allowed"
                >
                  {isLoading ? (
                    <>
                      <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                      Verifying...
                    </>
                  ) : (
                    <>
                      Verify OTP
                      <ArrowRight className="w-4 h-4" />
                    </>
                  )}
                </button>

                {/* Resend Option */}
                <div className="text-center pt-2">
                  {resendCooldown > 0 ? (
                    <span className="text-xs text-slate-400">
                      Resend OTP in <strong className="text-slate-600">{resendCooldown}s</strong>
                    </span>
                  ) : (
                    <button
                      type="button"
                      onClick={handleResendOtp}
                      disabled={isLoading}
                      className="inline-flex items-center gap-1.5 text-xs font-bold text-blue-600 hover:text-blue-700 hover:underline"
                    >
                      <RefreshCw className="w-3 h-3" />
                      Resend OTP Code
                    </button>
                  )}
                </div>
              </form>
            </div>
          )}

          {/* ══════════════════════════════════════════════════
              STEP 3: SET NEW PASSWORD
          ══════════════════════════════════════════════════ */}
          {step === 3 && (
            <div>
              <div className="mb-6">
                <h2 className="text-xl font-extrabold text-slate-900 tracking-tight">
                  Set New Password
                </h2>
                <p className="text-sm text-slate-500 mt-1">
                  OTP verified! Please create a new secure password for your account.
                </p>
              </div>

              <form onSubmit={handleResetPassword} className="space-y-4" noValidate>
                {/* New Password */}
                <div>
                  <label className="block text-xs font-bold text-slate-600 uppercase tracking-wider mb-2">
                    New Password
                  </label>
                  <div className="relative">
                    <Lock className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                    <input
                      type={showPassword ? "text" : "password"}
                      required
                      value={newPassword}
                      onChange={(e) => setNewPassword(e.target.value)}
                      placeholder="At least 8 characters"
                      autoFocus
                      className="w-full pl-10 pr-10 py-3 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none transition-all focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15"
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword(!showPassword)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-600"
                    >
                      {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                    </button>
                  </div>
                </div>

                {/* Confirm Password */}
                <div>
                  <label className="block text-xs font-bold text-slate-600 uppercase tracking-wider mb-2">
                    Confirm Password
                  </label>
                  <div className="relative">
                    <Lock className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                    <input
                      type={showPassword ? "text" : "password"}
                      required
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      placeholder="Re-enter your new password"
                      className="w-full pl-10 pr-4 py-3 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none transition-all focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15"
                    />
                  </div>
                </div>

                {/* Password requirement hint */}
                <div className="text-[11px] text-slate-500 space-y-1 py-1">
                  <div className={newPassword.length >= 8 ? "text-emerald-600 font-semibold" : ""}>
                    ● At least 8 characters
                  </div>
                  <div className={newPassword && newPassword === confirmPassword ? "text-emerald-600 font-semibold" : ""}>
                    ● Passwords match
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={isLoading}
                  className="w-full flex items-center justify-center gap-2 py-3.5 rounded-xl text-white text-sm font-bold bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] shadow-lg shadow-blue-500/25 transition-all hover:brightness-110 disabled:opacity-60 disabled:cursor-wait"
                >
                  {isLoading ? (
                    <>
                      <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                      Updating Password...
                    </>
                  ) : (
                    "Update Password"
                  )}
                </button>
              </form>
            </div>
          )}

          {/* ══════════════════════════════════════════════════
              STEP 4: SUCCESS CONFIRMATION
          ══════════════════════════════════════════════════ */}
          {step === 4 && (
            <div className="text-center py-4">
              <div className="w-14 h-14 mx-auto mb-4 rounded-full bg-emerald-100 flex items-center justify-center">
                <CheckCircle2 className="w-8 h-8 text-emerald-600" />
              </div>
              <h2 className="text-xl font-extrabold text-slate-900 tracking-tight mb-2">
                Password Updated!
              </h2>
              <p className="text-sm text-slate-600 mb-6 leading-relaxed">
                Password updated successfully. Please sign in with your new password.
              </p>
              <Link
                to="/login"
                className="w-full inline-flex items-center justify-center gap-2 py-3.5 rounded-xl text-white text-sm font-bold bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] shadow-lg shadow-blue-500/25 transition-all hover:brightness-110"
              >
                Sign In Now
                <ArrowRight className="w-4 h-4" />
              </Link>
            </div>
          )}
        </div>
      </div>

      {/* Security note */}
      <div className="mt-5 flex items-center gap-2">
        <Shield className="w-3.5 h-3.5 text-slate-400" />
        <span className="text-xs text-slate-400">Secure OTP authentication powered by FleetOps</span>
      </div>
    </div>
  );
};
