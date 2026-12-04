import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { ArrowLeft, CheckCircle2, Eye, EyeOff, Lock, Mail, Shield } from "lucide-react";
import { authService } from "../../services/authService";

export const ForgotPasswordPage = () => {
  const navigate = useNavigate();
  const [step, setStep] = useState("email");
  const [email, setEmail] = useState("");
  const [code, setCode] = useState("");
  const [resetToken, setResetToken] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const submit = async (event) => {
    event.preventDefault();
    setError("");
    setLoading(true);
    try {
      if (step === "email") {
        await authService.forgotPassword(email.trim());
        setStep("verify");
      } else if (step === "verify") {
        setResetToken(await authService.verifyResetCode(email.trim(), code.trim()));
        setStep("password");
      } else {
        if (password.length < 8) throw new Error("Use at least 8 characters for your new password.");
        if (password !== confirmPassword) throw new Error("The passwords do not match.");
        await authService.resetPassword({ email: email.trim(), resetToken, newPassword: password });
        navigate("/login", { replace: true, state: { passwordReset: true } });
      }
    } catch (err) {
      setError(err.response?.data?.message || err.message || "We could not complete password recovery. Please try again.");
    } finally {
      setLoading(false);
    }
  };

  const steps = ["email", "verify", "password"];
  const title = { email: "Find your account", verify: "Check your email", password: "Create a new password" }[step];
  const subtitle = step === "email" ? "Enter the email address linked to your FleetOps account. We will send you a verification code." : step === "verify" ? `Enter the 6-digit code sent to ${email}. It expires in 10 minutes.` : "Your email is verified. Choose a new password for your account.";

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-50 px-5 py-10" style={{ fontFamily: "'Inter', sans-serif" }}>
      <section className="w-full max-w-md">
        <header className="mb-7 flex items-center justify-center gap-3"><div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-blue-600 text-lg font-black text-white shadow-lg shadow-blue-600/20">FO</div><div><div className="text-lg font-bold text-slate-900">FleetOps</div><div className="text-xs text-slate-500">Enterprise Logistics</div></div></header>
        <div className="overflow-hidden rounded-3xl border border-slate-100 bg-white shadow-xl shadow-slate-900/5"><div className="h-1 bg-gradient-to-r from-blue-700 to-blue-500" /><div className="p-8 sm:p-9">
          <Link to="/login" className="mb-6 inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-blue-600"><ArrowLeft className="h-3.5 w-3.5" />Back to sign in</Link>
          <div className="mb-6 flex items-center gap-2" aria-label={`Step ${steps.indexOf(step) + 1} of 3`}>{steps.map((name, i) => <span key={name} className={`h-1.5 flex-1 rounded-full ${steps.indexOf(step) >= i ? "bg-blue-600" : "bg-slate-100"}`} />)}</div>
          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">{title}</h1><p className="mt-2 text-sm leading-relaxed text-slate-500">{subtitle}</p>
          {error && <div role="alert" className="mt-5 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">{error}</div>}
          <form onSubmit={submit} className="mt-6 space-y-5">
            {step === "email" && <div><label htmlFor="recovery-email" className="mb-2 block text-xs font-bold uppercase tracking-wider text-slate-600">Email address</label><div className="relative"><Mail className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" /><input id="recovery-email" type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="name@example.com" className="w-full rounded-xl border border-slate-200 bg-slate-50 py-3 pl-10 pr-4 text-sm outline-none focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15" /></div></div>}
            {step === "verify" && <div><label htmlFor="recovery-code" className="mb-2 block text-xs font-bold uppercase tracking-wider text-slate-600">Verification code</label><input id="recovery-code" required inputMode="numeric" pattern="[0-9]{6}" maxLength={6} autoComplete="one-time-code" value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))} placeholder="6-digit code" className="w-full rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-center text-lg tracking-[0.4em] outline-none focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15" /><button type="button" onClick={() => { setStep("email"); setError(""); }} className="mt-3 text-xs font-semibold text-blue-600 hover:underline">Use a different email</button></div>}
            {step === "password" && <>
              <div><label htmlFor="new-password" className="mb-2 block text-xs font-bold uppercase tracking-wider text-slate-600">New password</label><div className="relative"><Lock className="absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" /><input id="new-password" type={showPassword ? "text" : "password"} required minLength={8} autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="At least 8 characters" className="w-full rounded-xl border border-slate-200 bg-slate-50 py-3 pl-10 pr-11 text-sm outline-none focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15" /><button type="button" onClick={() => setShowPassword((shown) => !shown)} aria-label={showPassword ? "Hide password" : "Show password"} className="absolute right-3 top-1/2 -translate-y-1/2 p-1 text-slate-400">{showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}</button></div></div>
              <div><label htmlFor="confirm-password" className="mb-2 block text-xs font-bold uppercase tracking-wider text-slate-600">Confirm new password</label><input id="confirm-password" type="password" required minLength={8} autoComplete="new-password" value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} placeholder="Enter the password again" className="w-full rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-sm outline-none focus:border-blue-500 focus:bg-white focus:ring-2 focus:ring-blue-500/15" /></div>
            </>}
            <button type="submit" disabled={loading} className="flex w-full items-center justify-center gap-2 rounded-xl bg-blue-700 py-3 text-sm font-bold text-white shadow-lg shadow-blue-700/20 transition hover:bg-blue-800 disabled:cursor-wait disabled:opacity-60">{loading ? "Please wait..." : step === "email" ? "Send verification code" : step === "verify" ? "Verify email" : "Update password"}</button>
          </form>
        </div></div>
        <div className="mt-5 flex items-center justify-center gap-2 text-xs text-slate-400"><CheckCircle2 className="h-3.5 w-3.5" /><Shield className="h-3.5 w-3.5" />Secure account recovery</div>
      </section>
    </main>
  );
};
