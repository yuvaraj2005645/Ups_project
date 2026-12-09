import { useEffect, useState } from "react";
import { useNavigate, Link } from "react-router-dom";
import {
  Eye,
  EyeOff,
  Lock,
  Mail,
  AlertCircle,
  ArrowRight,
  Clock,
  Shield
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext";
import { useToast } from "../../components/Toast";
import { AuthHeroCarousel } from "../../components/auth/AuthHeroCarousel";
import { extractApiErrorMessage, warmUpBackend } from "../../services/api";
import "./LoginPage.css";

const resolveDashboardPath = (role) => {
  const normalized = typeof role === "string" ? role.trim().toUpperCase().replace(/^ROLE_/, "") : "";
  if (normalized === "DRIVER") {
    return "/driver/dashboard";
  }
  return "/dashboard";
};

export const LoginPage = () => {
  const navigate = useNavigate();
  const { login } = useAuth();
  const { success } = useToast();

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [otp, setOtp] = useState("");
  const [twoFactorStep, setTwoFactorStep] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [rememberMe, setRememberMe] = useState(true);
  const [errorMsg, setErrorMsg] = useState(null);
  const [isLoading, setIsLoading] = useState(false);

  useEffect(() => {
    warmUpBackend();
  }, []);

  const isPendingApprovalError =
    typeof errorMsg === "string" && errorMsg.toLowerCase().includes("awaiting admin approval");

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrorMsg(null);
    if (!email.trim()) {
      setErrorMsg("Please enter your email address.");
      return;
    }
    if (!password) {
      setErrorMsg("Please enter your password.");
      return;
    }
    if (twoFactorStep && !otp.trim()) {
      setErrorMsg("Please enter the 6-digit two-factor verification code sent to your email.");
      return;
    }

    setIsLoading(true);
    try {
      const result = await login(email.trim(), password, rememberMe, twoFactorStep ? otp.trim() : undefined);
      if (result?.twoFactorRequired) {
        setTwoFactorStep(true);
        setOtp("");
        success("Verification Required", result.message || "Enter the 6-digit code sent to your registered email.");
        return;
      }
      success("Welcome back!", `Signed in as ${result.name}`);
      navigate(resolveDashboardPath(result.role), { replace: true });
    } catch (err) {
      setErrorMsg(
        extractApiErrorMessage(err, "Invalid credentials. Please verify your email and password.")
      );
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="login-page" style={{ fontFamily: "'Inter', sans-serif" }}>
      {/* Autonomous 3-second rotating showcase panel (independent of auth form) */}
      <AuthHeroCarousel />

      {/* Unified Sign-In Workspace */}
      <div className="login-right-panel flex-1 flex flex-col bg-[#F8FAFC] overflow-y-auto">
        <div className="login-right-content flex-1 flex items-center justify-center">
          <div className="login-content w-full max-w-[460px]">
            {/* Brand mark header above card */}
            <div className="flex items-center justify-center lg:justify-start gap-3 mb-6">
              <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-[#1E40AF] to-[#2563EB] flex items-center justify-center font-black text-white text-base shadow-md shadow-blue-600/20">
                FO
              </div>
              <div>
                <div className="font-extrabold text-slate-900 text-lg leading-tight tracking-tight">FleetOps</div>
                <div className="text-[11px] font-semibold uppercase tracking-widest text-blue-600">
                  Unified Operations Portal
                </div>
              </div>
            </div>

            {/* Unified Login Card */}
            <div
              className="login-card bg-white rounded-3xl shadow-xl border border-slate-100/80 overflow-hidden"
              style={{ boxShadow: "0 20px 60px rgba(15,23,42,0.08), 0 4px 16px rgba(15,23,42,0.04)" }}
            >
              {/* Top Enterprise Blue bar */}
              <div className="h-1 w-full bg-gradient-to-r from-[#1D4ED8] to-[#2563EB]" />

              <div className="login-card-body">
                <div className="login-welcome mb-6">
                  <h2
                    className="text-2xl font-extrabold text-slate-900 tracking-tight mb-1"
                    style={{ letterSpacing: "-0.025em" }}
                  >
                    Welcome Back
                  </h2>
                  <p className="text-sm text-slate-500">
                    Sign in with your FleetOps email and password to access your dashboard.
                  </p>
                </div>

                {errorMsg && (
                  <div
                    className="login-error flex items-start gap-3 mb-5 px-4 py-3 rounded-xl text-sm"
                    style={
                      isPendingApprovalError
                        ? {
                            background: "#FFFBEB",
                            border: "1px solid #FDE68A",
                            color: "#92400E",
                          }
                        : {
                            background: "#FFF1F2",
                            border: "1px solid #FECDD3",
                            color: "#BE123C",
                          }
                    }
                    role="alert"
                  >
                    {isPendingApprovalError ? (
                      <Clock className="w-4 h-4 mt-0.5 shrink-0 text-amber-600" />
                    ) : (
                      <AlertCircle className="w-4 h-4 mt-0.5 shrink-0 text-rose-500" />
                    )}
                    <span>{errorMsg}</span>
                  </div>
                )}

                <form onSubmit={handleSubmit} className="login-form" noValidate>
                  {/* Email Address */}
                  <div>
                    <label
                      htmlFor="login-email"
                      className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider mb-2"
                    >
                      Email Address
                    </label>
                    <div className="relative">
                      <Mail className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                      <input
                        id="login-email"
                        type="email"
                        required
                        value={email}
                        onChange={(e) => setEmail(e.target.value)}
                        placeholder="you@fleetops.com"
                        autoComplete="username"
                        className="login-input w-full pl-10 pr-4 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-500/20 transition-all"
                      />
                    </div>
                  </div>

                  {/* Password */}
                  <div>
                    <div className="flex items-center justify-between mb-2">
                      <label
                        htmlFor="login-password"
                        className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider"
                      >
                        Password
                      </label>
                      <Link
                        to="/forgot-password"
                        className="text-xs font-semibold text-blue-600 hover:text-blue-700 hover:underline transition-colors"
                      >
                        Forgot password?
                      </Link>
                    </div>
                    <div className="relative">
                      <Lock className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                      <input
                        id="login-password"
                        type={showPassword ? "text" : "password"}
                        required
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        placeholder="Enter your password"
                        autoComplete="current-password"
                        className="login-input w-full pl-10 pr-11 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-500/20 transition-all"
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword((prev) => !prev)}
                        className="absolute right-1.5 top-1/2 -translate-y-1/2 min-w-[36px] min-h-[36px] flex items-center justify-center rounded-lg text-slate-400 hover:text-slate-600 transition-colors"
                        aria-label={showPassword ? "Hide password" : "Show password"}
                      >
                        {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                      </button>
                    </div>
                  </div>

                  {/* Remember Me */}
                  {twoFactorStep && (
                    <div className="p-3.5 rounded-xl bg-blue-50 border border-blue-200 space-y-2.5">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="text-xs font-bold text-blue-900 flex items-center gap-1.5">
                          <Shield className="w-3.5 h-3.5 text-blue-600 shrink-0" />
                          Two-Factor Verification Code
                        </span>
                        <button
                          type="button"
                          onClick={() => {
                            setTwoFactorStep(false);
                            setOtp("");
                            setErrorMsg(null);
                          }}
                          className="text-[11px] font-semibold text-blue-700 hover:underline py-1"
                        >
                          Use different credentials
                        </button>
                      </div>
                      <input
                        id="login-otp"
                        type="text"
                        inputMode="numeric"
                        maxLength={6}
                        value={otp}
                        onChange={(e) => setOtp(e.target.value.replace(/[^0-9]/g, ""))}
                        placeholder="Enter 6-digit email OTP"
                        className="w-full px-3.5 py-2.5 rounded-xl border border-blue-200 bg-white text-slate-900 text-sm tracking-widest font-mono text-center outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-500/20"
                      />
                    </div>
                  )}

                  <label className="login-remember flex items-center gap-2.5 cursor-pointer select-none w-fit">
                    <div className="relative">
                      <input
                        id="remember-me"
                        type="checkbox"
                        checked={rememberMe}
                        onChange={(e) => setRememberMe(e.target.checked)}
                        className="sr-only"
                      />
                      <div
                        className="w-5 h-5 rounded-md border-2 flex items-center justify-center transition-all"
                        style={{
                          borderColor: rememberMe ? "#2563EB" : "#CBD5E1",
                          background: rememberMe ? "#2563EB" : "transparent",
                        }}
                      >
                        {rememberMe && (
                          <svg className="w-3 h-3" viewBox="0 0 12 12" fill="none">
                            <polyline
                              points="2,6 5,9 10,3"
                              stroke="#fff"
                              strokeWidth="2"
                              strokeLinecap="round"
                              strokeLinejoin="round"
                            />
                          </svg>
                        )}
                      </div>
                    </div>
                    <span className="text-sm text-slate-600">Remember me on this device</span>
                  </label>

                  {/* Submit */}
                  <button
                    type="submit"
                    disabled={isLoading}
                    className="login-submit w-full flex items-center justify-center gap-2.5 py-2.5 rounded-xl text-white text-sm font-bold tracking-wide bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] hover:brightness-105 shadow-lg shadow-blue-600/25 transition-all duration-300 disabled:opacity-70 disabled:cursor-wait"
                  >
                    {isLoading ? (
                      <>
                        <svg className="w-4 h-4 animate-spin" viewBox="0 0 24 24" fill="none">
                          <circle className="opacity-25" cx="12" cy="12" r="10" stroke="white" strokeWidth="3" />
                          <path className="opacity-80" fill="white" d="M4 12a8 8 0 018-8V0C5.4 0 0 5.4 0 12h4z" />
                        </svg>
                        Signing in...
                      </>
                    ) : (
                      <>
                        Sign In
                        <ArrowRight className="w-4 h-4" />
                      </>
                    )}
                  </button>

                  {/* Separate Registration Navigation */}
                  <div className="mt-5 text-center text-xs text-slate-500 pt-4 border-t border-slate-100">
                    New Dispatcher or Driver?{" "}
                    <Link
                      to="/register"
                      className="font-bold text-blue-600 hover:text-blue-700 hover:underline transition-colors"
                    >
                      Create Account
                    </Link>
                  </div>
                </form>
              </div>
            </div>

            {/* Security Footer */}
            <div className="login-security-note mt-5 flex items-center justify-center gap-2">
              <Shield className="w-3.5 h-3.5 text-slate-400" />
              <span className="text-xs text-slate-400">Secure authentication powered by FleetOps</span>
            </div>

            <p className="login-copyright text-center text-xs text-slate-400 mt-3">
              © {new Date().getFullYear()} FleetOps Logistics Systems. All rights reserved.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
};
