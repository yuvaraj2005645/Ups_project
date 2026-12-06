import { useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  ArrowRight,
  CheckCircle2,
  Compass,
  Map,
  Package,
  ShieldCheck,
  Sparkles,
  Truck,
  Users,
  X
} from "lucide-react";
import { authService } from "../../services/authService";
import { useAuth } from "../../contexts/AuthContext";
import { OPERATIONAL_SEQUENCE_STAGES } from "../../data/userGuideData";
import { WorkflowStepper } from "./WorkflowStepper";

export const FirstTimeOnboarding = ({ isOpen, onClose, user }) => {
  const navigate = useNavigate();
  const { updateUser } = useAuth();
  const [step, setStep] = useState(1);
  const [submitting, setSubmitting] = useState(false);

  if (!isOpen || !user) return null;

  const normalizedRole =
    typeof user.role === "string"
      ? user.role.trim().toUpperCase().replace(/^ROLE_/, "")
      : "";
  const isAdmin = normalizedRole === "ADMIN" || normalizedRole === "SUPER_ADMIN";

  const completeOnboarding = async (destinationPath = null) => {
    setSubmitting(true);
    try {
      const updated = await authService.updateOnboardingStatus(true);
      updateUser?.(updated || { ...user, onboardingCompleted: true });
    } catch {
      updateUser?.({ ...user, onboardingCompleted: true });
    } finally {
      setSubmitting(false);
      onClose?.();
      if (destinationPath) {
        navigate(destinationPath);
      }
    }
  };

  const quickNavCards = [
    {
      title: "Shipments",
      desc: "Register consignments, weights, volumes, and delivery destinations.",
      icon: Package,
      path: "/shipments"
    },
    {
      title: "Routes & Capacity",
      desc: "Plan warehouse corridors and allocate freight without overloading vehicles.",
      icon: Map,
      path: "/routes"
    },
    {
      title: "Fleet & Drivers",
      desc: isAdmin
        ? "Verify driving licences and maintain truck readiness."
        : "Select available vehicles and verified drivers cleanly.",
      icon: isAdmin ? ShieldCheck : Users,
      path: "/drivers"
    },
    {
      title: "Assign Shipments Wizard",
      desc: "Complete shipments -> route -> vehicle -> driver -> confirm in 5 simple steps.",
      icon: Compass,
      path: "/assign-shipments"
    }
  ];

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/60 backdrop-blur-xs p-3 sm:p-6"
      role="dialog"
      aria-modal="true"
      aria-labelledby="fleetops-onboarding-title"
    >
      <div className="w-full max-w-2xl bg-white rounded-3xl shadow-2xl border border-slate-200 overflow-hidden flex flex-col max-h-[92vh]">
        {/* Header */}
        <div className="px-5 sm:px-6 py-4 bg-gradient-to-r from-slate-900 via-slate-800 to-blue-900 text-white flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-10 h-10 rounded-2xl bg-white/15 flex items-center justify-center shrink-0">
              <Sparkles className="w-5 h-5 text-blue-200" />
            </div>
            <div className="min-w-0">
              <p className="text-[11px] font-bold uppercase tracking-wider text-blue-200">
                First-Time Workspace Orientation • Step {step} of 3
              </p>
              <h2
                id="fleetops-onboarding-title"
                className="text-base sm:text-lg font-extrabold truncate"
              >
                Welcome to FleetOps, {user.name || (isAdmin ? "Administrator" : "Dispatcher")}
              </h2>
            </div>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={() => completeOnboarding(null)}
            aria-label="Skip onboarding tour"
            className="p-2 rounded-xl text-slate-300 hover:text-white hover:bg-white/10 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Content */}
        <div className="p-5 sm:p-6 overflow-y-auto space-y-5">
          {step === 1 && (
            <div className="space-y-4">
              <div className="rounded-2xl bg-blue-50/80 border border-blue-200 p-4">
                <p className="text-sm font-bold text-slate-900">
                  {isAdmin
                    ? "Your Role: Fleet Administrator"
                    : "Your Role: Operations Dispatcher"}
                </p>
                <p className="text-xs sm:text-sm text-slate-600 mt-1 leading-relaxed">
                  {isAdmin
                    ? "You oversee end-to-end fleet operations: verifying driver licences, onboarding customers and warehouses, configuring fleet capacity, dispatching routes, and managing users & audit logs."
                    : "You coordinate daily dispatches: preparing customer shipments, building efficient routes, matching vehicle capacity safely, assigning verified drivers, and monitoring live deliveries."}
                </p>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                <div className="rounded-xl border border-slate-200 p-3.5 bg-slate-50/70">
                  <p className="font-bold text-slate-900 flex items-center gap-1.5">
                    <Truck className="w-4 h-4 text-primary" />
                    Safe Capacity Rules
                  </p>
                  <p className="text-slate-600 mt-1">
                    FleetOps automatically prevents vehicle weight/volume overloads and blocks double-booked trucks.
                  </p>
                </div>
                <div className="rounded-xl border border-slate-200 p-3.5 bg-slate-50/70">
                  <p className="font-bold text-slate-900 flex items-center gap-1.5">
                    <ShieldCheck className="w-4 h-4 text-emerald-600" />
                    Verified Drivers Only
                  </p>
                  <p className="text-slate-600 mt-1">
                    Only licence-verified, available drivers appear selectable for dispatch assignments.
                  </p>
                </div>
              </div>
            </div>
          )}

          {step === 2 && (
            <div className="space-y-4">
              <div>
                <h3 className="text-sm font-bold text-slate-900">
                  How FleetOps Navigation Fits Together
                </h3>
                <p className="text-xs text-slate-500 mt-0.5">
                  Use the left sidebar anytime, or click Help & User Guide in the top-right header.
                </p>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                {quickNavCards.map((card) => {
                  const Icon = card.icon;
                  return (
                    <div
                      key={card.title}
                      className="rounded-2xl border border-slate-200 bg-slate-50/70 p-3.5 flex items-start gap-3"
                    >
                      <div className="w-9 h-9 rounded-xl bg-white border border-slate-200 text-primary flex items-center justify-center shrink-0">
                        <Icon className="w-4 h-4" />
                      </div>
                      <div className="min-w-0">
                        <p className="text-xs font-bold text-slate-900">{card.title}</p>
                        <p className="text-[11px] text-slate-600 mt-0.5 leading-relaxed">
                          {card.desc}
                        </p>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {step === 3 && (
            <div className="space-y-4">
              <div>
                <h3 className="text-sm font-bold text-slate-900">
                  Your 6-Stage Dispatch Lifecycle
                </h3>
                <p className="text-xs text-slate-500 mt-0.5">
                  Not sure where to start? Launch the 5-step Assignment Wizard to complete stages 1-4 in one guided screen.
                </p>
              </div>
              <WorkflowStepper steps={OPERATIONAL_SEQUENCE_STAGES} currentStep={4} />
              <div className="rounded-2xl border border-emerald-200 bg-emerald-50/80 p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div className="flex items-start gap-2.5">
                  <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0 mt-0.5" />
                  <div>
                    <p className="text-xs font-bold text-emerald-950">
                      Recommended First Action
                    </p>
                    <p className="text-[11px] text-emerald-800 mt-0.5">
                      Open the Simple Shipment Assignment Wizard to connect unassigned shipments to a vehicle & verified driver.
                    </p>
                  </div>
                </div>
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => completeOnboarding("/assign-shipments")}
                  className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold shrink-0 transition-colors"
                >
                  Open Wizard
                  <ArrowRight className="w-3.5 h-3.5" />
                </button>
              </div>
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="px-5 sm:px-6 py-3.5 border-t border-slate-200 bg-slate-50 flex flex-wrap items-center justify-between gap-3">
          <button
            type="button"
            disabled={submitting}
            onClick={() => completeOnboarding(null)}
            className="text-xs font-semibold text-slate-500 hover:text-slate-800 px-2 py-1.5"
          >
            Skip tour
          </button>

          <div className="flex items-center gap-2">
            {step > 1 && (
              <button
                type="button"
                disabled={submitting}
                onClick={() => setStep((s) => s - 1)}
                className="px-3.5 py-2 rounded-xl border border-slate-200 bg-white hover:bg-slate-100 text-xs font-semibold text-slate-700"
              >
                Back
              </button>
            )}
            {step < 3 ? (
              <button
                type="button"
                onClick={() => setStep((s) => s + 1)}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-primary hover:bg-blue-700 text-white text-xs font-bold shadow-xs"
              >
                Next
                <ArrowRight className="w-3.5 h-3.5" />
              </button>
            ) : (
              <button
                type="button"
                disabled={submitting}
                onClick={() => completeOnboarding(null)}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-xs font-bold shadow-xs"
              >
                {submitting ? "Saving..." : "Finish & Open Dashboard"}
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
