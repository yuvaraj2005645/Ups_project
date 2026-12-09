import { useEffect, useState } from "react";
import { useNavigate, useSearchParams, Link } from "react-router-dom";
import { Lock, Eye, EyeOff, AlertCircle, ArrowLeft, Shield, CheckCircle2 } from "lucide-react";
import { authService } from "../../services/authService";
import { extractApiErrorMessage, warmUpBackend } from "../../services/api";
import { useToast } from "../../components/Toast";

export const ResetPasswordPage = () => {
  const [searchParams] = useSearchParams();
  const token = searchParams.get("token") || "";
  const email = searchParams.get("email") || "";
  const navigate = useNavigate();
  const { success } = useToast();

  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState(null);
  const [isSuccess, setIsSuccess] = useState(false);

  useEffect(() => {
    warmUpBackend();
  }, []);

  const getStrength = (pass) => {
    let score = 0;
    if (pass.length >= 8) score++;
    if (/[A-Z]/.test(pass)) score++;
    if (/[0-9]/.test(pass)) score++;
    if (/[^A-Za-z0-9]/.test(pass)) score++;
    return score;
  };

  const strength = getStrength(password);
  const strengthLabels = ["Too Weak", "Weak", "Fair", "Strong", "Very Strong"];
  const strengthColors = [
    "bg-slate-200",
    "bg-rose-500",
    "bg-amber-500",
    "bg-blue-500",
    "bg-emerald-500",
  ];

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrorMsg(null);
    if (password.length < 8) {
      setErrorMsg("Password must be at least 8 characters long.");
      return;
    }
    if (password !== confirmPassword) {
      setErrorMsg("Passwords do not match.");
      return;
    }
    setIsLoading(true);
    try {
      await authService.resetPassword({
        token,
        resetToken: token,
        email,
        newPassword: password,
        confirmPassword,
      });
      setIsSuccess(true);
      success("Success!", "Password updated successfully. Please sign in with your new password.");
    } catch (err) {
      setErrorMsg(
        extractApiErrorMessage(err, "Failed to reset password. The link or token may have expired.")
      );
    } finally {
      setIsLoading(false);
    }
  };

  if (!token || !email) {
    return (
      <div
        className="min-h-screen w-full bg-[#F8FAFC] flex flex-col items-center justify-center px-3.5 sm:px-5 py-6 sm:py-12"
        style={{ fontFamily: "'Inter', sans-serif" }}
      >
        <div className="w-full max-w-[420px] bg-white rounded-3xl shadow-xl border border-slate-100 p-5 sm:p-8 text-center">
          <div className="w-12 h-12 mx-auto mb-4 rounded-full bg-blue-50 flex items-center justify-center text-blue-600 font-bold">
            FO
          </div>
          <h2 className="text-xl font-bold text-slate-900 mb-2">Password Reset</h2>
          <p className="text-sm text-slate-500 mb-6">
            To reset your password, please request a verification code via our OTP verification flow.
          </p>
          <Link
            to="/forgot-password"
            className="w-full inline-flex items-center justify-center py-3 rounded-xl text-white text-sm font-bold bg-blue-600 hover:bg-blue-700 transition-colors shadow-md shadow-blue-500/20"
          >
            Go to Forgot Password
          </Link>
        </div>
      </div>
    );
  }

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
        className="w-full max-w-[420px] bg-white rounded-3xl shadow-xl border border-slate-100"
        style={{ boxShadow: "0 20px 60px rgba(15,23,42,0.08), 0 4px 16px rgba(15,23,42,0.04)" }}
      >
        <div className="h-1 w-full rounded-t-3xl bg-gradient-to-r from-[#1D4ED8] to-[#2563EB]" />
        <div className="px-5 py-6 sm:px-8 sm:py-8">
          <Link
            to="/login"
            className="inline-flex items-center gap-1.5 py-1.5 text-xs font-semibold text-slate-500 hover:text-blue-600 transition-colors mb-5"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            Back to Sign In
          </Link>

          {isSuccess ? (
            <div className="text-center py-4">
              <div className="w-12 h-12 mx-auto mb-4 rounded-full bg-emerald-100 flex items-center justify-center">
                <CheckCircle2 className="w-7 h-7 text-emerald-600" />
              </div>
              <h2 className="text-xl font-bold text-slate-900 mb-2">Password Updated</h2>
              <p className="text-sm text-slate-600 mb-6">
                Password updated successfully. Please sign in with your new password.
              </p>
              <button
                type="button"
                onClick={() => navigate("/login")}
                className="w-full py-3 rounded-xl text-white text-sm font-bold bg-blue-600 hover:bg-blue-700 transition-colors"
              >
                Sign In Now
              </button>
            </div>
          ) : (
            <>
              <div className="mb-6">
                <h2 className="text-xl font-extrabold text-slate-900 tracking-tight">Set New Password</h2>
                <p className="text-sm text-slate-500 mt-1 break-words">
                  Create a new password for <span className="font-semibold text-slate-700 break-all">{email}</span>
                </p>
              </div>

              {errorMsg && (
                <div className="flex items-start gap-3 mb-5 px-4 py-3 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-sm">
                  <AlertCircle className="w-4 h-4 mt-0.5 shrink-0 text-rose-500" />
                  <span>{errorMsg}</span>
                </div>
              )}

              <form onSubmit={handleSubmit} className="space-y-4" noValidate>
                <div>
                  <label className="block text-xs font-bold text-slate-600 uppercase tracking-wider mb-2">
                    New Password
                  </label>
                  <div className="relative">
                    <Lock className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                    <input
                      type={showPassword ? "text" : "password"}
                      required
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="At least 8 characters"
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
                      placeholder="Re-enter your password"
                      className="w-full pl-10 pr-4 py-3 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none transition-all focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15"
                    />
                  </div>
                </div>

                {password && (
                  <div className="space-y-1.5 pt-1">
                    <div className="flex items-center justify-between text-xs">
                      <span className="text-slate-500">Strength</span>
                      <span className="font-semibold text-slate-700">{strengthLabels[strength]}</span>
                    </div>
                    <div className="h-1.5 w-full bg-slate-100 rounded-full overflow-hidden flex gap-1">
                      {[1, 2, 3, 4].map((level) => (
                        <div
                          key={level}
                          className={`h-full flex-1 rounded-full transition-all duration-300 ${
                            strength >= level ? strengthColors[strength] : "bg-slate-200"
                          }`}
                        />
                      ))}
                    </div>
                  </div>
                )}

                <button
                  type="submit"
                  disabled={isLoading}
                  className="w-full flex items-center justify-center gap-2 py-3.5 rounded-xl text-white text-sm font-bold bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] shadow-lg shadow-blue-500/25 transition-all hover:brightness-110 disabled:opacity-60 disabled:cursor-wait mt-2"
                >
                  {isLoading ? (
                    <>
                      <span className="w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
                      Updating...
                    </>
                  ) : (
                    "Update Password"
                  )}
                </button>
              </form>
            </>
          )}
        </div>
      </div>

      <div className="mt-5 flex items-center gap-2">
        <Shield className="w-3.5 h-3.5 text-slate-400" />
        <span className="text-xs text-slate-400">Secure authentication powered by FleetOps</span>
      </div>
    </div>
  );
};
