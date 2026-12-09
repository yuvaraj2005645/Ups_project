import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
  Eye,
  EyeOff,
  Lock,
  Mail,
  User,
  Phone,
  Navigation,
  Truck,
  AlertCircle,
  ArrowRight,
  Clock,
  Shield
} from "lucide-react";
import { authService } from "../../services/authService";
import { extractApiErrorMessage, warmUpBackend } from "../../services/api";
import { useToast } from "../../components/Toast";
import { AuthHeroCarousel } from "../../components/auth/AuthHeroCarousel";
import "./LoginPage.css";

const REGISTRATION_ROLES = [
  {
    id: "DISPATCHER",
    label: "Dispatcher",
    subtitle: "Route & Dispatch Ops",
    icon: Navigation,
    accent: "#2563EB",
    bg: "#EFF6FF",
  },
  {
    id: "DRIVER",
    label: "Driver",
    subtitle: "Field Delivery Portal",
    icon: Truck,
    accent: "#2563EB",
    bg: "#EFF6FF",
  },
];

export const RegisterPage = () => {
  const navigate = useNavigate();
  const { success } = useToast();

  const [selectedRole, setSelectedRole] = useState("DRIVER");
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState(null);
  const [registrationResult, setRegistrationResult] = useState(null);

  useEffect(() => {
    warmUpBackend();
  }, []);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrorMsg(null);

    if (!fullName.trim()) {
      setErrorMsg("Please enter your full name.");
      return;
    }
    if (!email.trim()) {
      setErrorMsg("Please enter your email address.");
      return;
    }
    if (selectedRole === "DRIVER" && !phone.trim()) {
      setErrorMsg("Please enter your mobile number.");
      return;
    }
    if (!password || password.length < 8) {
      setErrorMsg("Password must be at least 8 characters long.");
      return;
    }
    if (password !== confirmPassword) {
      setErrorMsg("Passwords do not match.");
      return;
    }
    if (selectedRole !== "DISPATCHER" && selectedRole !== "DRIVER") {
      setErrorMsg("Registration is only permitted for Dispatcher and Driver roles.");
      return;
    }

    setIsLoading(true);
    try {
      const res = await authService.register({
        name: fullName.trim(),
        email: email.trim(),
        phone: phone.trim() || undefined,
        password,
        confirmPassword,
        role: selectedRole,
      });

      const serverMsg =
        res?.message ||
        "Registration successful! Your account has been created and is waiting for Admin approval.";
      success("Account Created!", serverMsg);
      setRegistrationResult({
        name: res?.data?.name || fullName.trim(),
        email: res?.data?.email || email.trim(),
        role: res?.data?.role || selectedRole,
        emailStatus: res?.data?.confirmationEmailStatus || null,
        message: serverMsg,
      });
      setPhone("");
      setPassword("");
      setConfirmPassword("");
    } catch (err) {
      setErrorMsg(
        extractApiErrorMessage(err, "Registration failed. Please check your details.")
      );
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="login-page" style={{ fontFamily: "'Inter', sans-serif" }}>
      <AuthHeroCarousel />

      <div className="login-right-panel bg-[#F8FAFC] overflow-y-auto">
        <div className="login-right-content">
          <div className="login-content w-full max-w-[460px]">
            <div className="flex items-center justify-center lg:justify-start gap-3 mb-4">
              <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-[#1E40AF] to-[#2563EB] flex items-center justify-center font-black text-white text-base shadow-md shadow-blue-600/20">
                FO
              </div>
              <div>
                <div className="font-extrabold text-slate-900 text-lg leading-tight tracking-tight">FleetOps</div>
                <div className="text-[11px] font-semibold uppercase tracking-widest text-blue-600">
                  Account Registration
                </div>
              </div>
            </div>

            <div
              className="login-card bg-white rounded-3xl shadow-xl border border-slate-100/80 overflow-hidden"
              style={{ boxShadow: "0 20px 60px rgba(15,23,42,0.08), 0 4px 16px rgba(15,23,42,0.04)" }}
            >
              <div className="h-1 w-full bg-gradient-to-r from-[#1D4ED8] to-[#2563EB]" />

              <div className="login-card-body">
                {registrationResult ? (
                  <div className="space-y-5 py-2" data-testid="registration-pending-screen">
                    <div className="p-4 rounded-2xl bg-amber-50/90 border border-amber-200 space-y-2">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="inline-flex items-center gap-1.5 text-xs font-extrabold uppercase tracking-wider text-amber-800">
                          <Clock className="w-4 h-4 text-amber-600 shrink-0" />
                          Pending Admin Approval
                        </span>
                        <span className="px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-amber-100 text-amber-800 border border-amber-300 shrink-0">
                          PENDING
                        </span>
                      </div>
                      <h2 className="text-lg font-extrabold text-slate-900">Registration Successful!</h2>
                      <p className="text-xs leading-relaxed text-slate-700">
                        Your account has been created successfully and is now waiting for Admin approval.
                      </p>
                      <p className="text-xs leading-relaxed text-slate-600">
                        {registrationResult.emailStatus === "SENT"
                          ? "An email confirmation has been sent to your registered email address."
                          : registrationResult.emailStatus === "QUEUED"
                          ? "An email confirmation has been queued for delivery to your registered email address."
                          : registrationResult.emailStatus === "FAILED" || registrationResult.emailStatus === "UNAVAILABLE"
                          ? "Your account was created and is awaiting Admin approval, though the confirmation email could not be delivered right now."
                          : "Please wait for Admin review; you will be notified once approved."}
                      </p>
                    </div>

                    <div className="rounded-2xl border border-slate-200 bg-slate-50 p-4 space-y-2 text-xs">
                      <div className="flex flex-wrap justify-between gap-2 min-w-0">
                        <span className="text-slate-500 shrink-0">Registered Email</span>
                        <span className="font-semibold text-slate-900 break-all text-right">{registrationResult.email}</span>
                      </div>
                      <div className="flex justify-between gap-2">
                        <span className="text-slate-500">Requested Role</span>
                        <span className="font-bold text-slate-900">{registrationResult.role}</span>
                      </div>
                      <div className="flex justify-between gap-2">
                        <span className="text-slate-500">Approval Status</span>
                        <span className="font-bold text-amber-700">Pending Admin Approval</span>
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={() => navigate("/login")}
                      className="w-full py-3 rounded-xl text-white text-sm font-bold flex items-center justify-center gap-2 bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] shadow-lg shadow-blue-600/25 transition-all"
                    >
                      <span>Return to Login</span>
                      <ArrowRight className="w-4 h-4" />
                    </button>
                  </div>
                ) : (
                  <>
                    <div className="login-welcome mb-5">
                      <h2 className="text-xl font-extrabold text-slate-900 tracking-tight mb-1">
                        Create Account
                      </h2>
                      <p className="text-sm text-slate-500">
                        Register as a Dispatcher or Driver. Admin approval is required before signing in.
                      </p>
                    </div>

                    {errorMsg && (
                      <div
                        className="login-error flex items-start gap-3 mb-4 px-4 py-3 rounded-xl text-sm"
                        style={{
                          background: "#FFF1F2",
                          border: "1px solid #FECDD3",
                          color: "#BE123C",
                        }}
                        role="alert"
                      >
                        <AlertCircle className="w-4 h-4 mt-0.5 shrink-0 text-rose-500" />
                        <span>{errorMsg}</span>
                      </div>
                    )}

                    <form onSubmit={handleSubmit} className="login-form space-y-3.5" noValidate>
                      {/* Permitted Registration Roles ONLY: Dispatcher & Driver */}
                      <div>
                        <span className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider mb-2">
                          Account Type
                        </span>
                        <div className="grid grid-cols-1 min-[360px]:grid-cols-2 gap-2.5">
                          {REGISTRATION_ROLES.map((item) => {
                            const Icon = item.icon;
                            const isSelected = selectedRole === item.id;
                            return (
                              <button
                                key={item.id}
                                type="button"
                                onClick={() => setSelectedRole(item.id)}
                                aria-pressed={isSelected}
                                className={`flex items-center gap-2.5 px-3 py-2.5 rounded-xl border-2 text-left transition-all ${
                                  isSelected
                                    ? "border-blue-600 bg-blue-50 text-blue-800 shadow-sm"
                                    : "border-slate-200 bg-white text-slate-600 hover:bg-slate-50"
                                }`}
                              >
                                <div
                                  className={`w-8 h-8 rounded-lg flex items-center justify-center shrink-0 ${
                                    isSelected ? "bg-blue-600 text-white" : "bg-slate-100 text-slate-500"
                                  }`}
                                >
                                  <Icon className="w-4 h-4" />
                                </div>
                                <div className="min-w-0">
                                  <div className="text-xs font-bold leading-tight">{item.label}</div>
                                  <div className="text-[10px] opacity-75 truncate">{item.subtitle}</div>
                                </div>
                              </button>
                            );
                          })}
                        </div>
                      </div>

                      {/* Full Name */}
                      <div>
                        <label
                          htmlFor="register-name"
                          className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider mb-1.5"
                        >
                          Full Name
                        </label>
                        <div className="relative">
                          <User className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                          <input
                            id="register-name"
                            type="text"
                            required
                            value={fullName}
                            onChange={(e) => setFullName(e.target.value)}
                            placeholder="e.g. Priya Nair"
                            className="login-input w-full pl-10 pr-4 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-500/20 transition-all"
                          />
                        </div>
                      </div>

                      {/* Email */}
                      <div>
                        <label
                          htmlFor="register-email"
                          className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider mb-1.5"
                        >
                          Email Address
                        </label>
                        <div className="relative">
                          <Mail className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                          <input
                            id="register-email"
                            type="email"
                            required
                            value={email}
                            onChange={(e) => setEmail(e.target.value)}
                            placeholder="e.g. priya@fleetops.com"
                            className="login-input w-full pl-10 pr-4 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-500/20 transition-all"
                          />
                        </div>
                      </div>

                      {/* Mobile Number */}
                      <div>
                        <label
                          htmlFor="register-phone"
                          className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider mb-1.5"
                        >
                          Mobile Number {selectedRole === "DRIVER" ? "*" : "(Optional)"}
                        </label>
                        <div className="relative">
                          <Phone className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                          <input
                            id="register-phone"
                            type="tel"
                            required={selectedRole === "DRIVER"}
                            value={phone}
                            onChange={(e) => setPhone(e.target.value)}
                            placeholder="e.g. +91 98765 43210"
                            className="login-input w-full pl-10 pr-4 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-500/20 transition-all"
                          />
                        </div>
                      </div>

                      {/* Password */}
                      <div>
                        <label
                          htmlFor="register-password"
                          className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider mb-1.5"
                        >
                          Password
                        </label>
                        <div className="relative">
                          <Lock className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                          <input
                            id="register-password"
                            type={showPassword ? "text" : "password"}
                            required
                            value={password}
                            onChange={(e) => setPassword(e.target.value)}
                            placeholder="At least 8 characters"
                            className="login-input w-full pl-10 pr-11 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-500/20 transition-all"
                          />
                          <button
                            type="button"
                            onClick={() => setShowPassword((prev) => !prev)}
                            className="absolute right-3 top-1/2 -translate-y-1/2 p-1 rounded-lg text-slate-400 hover:text-slate-600 transition-colors"
                            aria-label={showPassword ? "Hide password" : "Show password"}
                          >
                            {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                          </button>
                        </div>
                      </div>

                      {/* Confirm Password */}
                      <div>
                        <label
                          htmlFor="register-confirm-password"
                          className="login-field-label block text-xs font-bold text-slate-600 uppercase tracking-wider mb-1.5"
                        >
                          Confirm Password
                        </label>
                        <div className="relative">
                          <Lock className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400 pointer-events-none" />
                          <input
                            id="register-confirm-password"
                            type={showPassword ? "text" : "password"}
                            required
                            value={confirmPassword}
                            onChange={(e) => setConfirmPassword(e.target.value)}
                            placeholder="Re-enter your password"
                            className="login-input w-full pl-10 pr-4 py-2.5 rounded-xl border border-slate-200 bg-slate-50 text-slate-900 text-sm placeholder:text-slate-400 outline-none focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-500/20 transition-all"
                          />
                        </div>
                      </div>

                      <button
                        type="submit"
                        disabled={isLoading}
                        className="login-submit w-full flex items-center justify-center gap-2.5 py-2.5 rounded-xl text-white text-sm font-bold tracking-wide bg-gradient-to-r from-[#1D4ED8] to-[#2563EB] hover:brightness-105 shadow-lg shadow-blue-600/25 transition-all duration-300 disabled:opacity-70 disabled:cursor-wait mt-1"
                      >
                        {isLoading
                          ? "Creating Account..."
                          : `Register as ${selectedRole === "DISPATCHER" ? "Dispatcher" : "Driver"}`}
                      </button>

                      <div className="mt-4 text-center text-xs text-slate-500 pt-3 border-t border-slate-100">
                        Already have an account?{" "}
                        <Link
                          to="/login"
                          className="font-bold text-blue-600 hover:text-blue-700 hover:underline transition-colors"
                        >
                          Sign In
                        </Link>
                      </div>
                    </form>
                  </>
                )}
              </div>
            </div>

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
