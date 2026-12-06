import React from "react";
import { CheckCircle2, ClipboardCheck, HelpCircle, Package, Route as RouteIcon, Truck, UserCheck, X } from "lucide-react";

const GUIDE_STEPS = [
  {
    step: 1,
    title: "Select the shipments",
    description: "Tick one or more pending shipments heading in a similar direction.",
    icon: Package
  },
  {
    step: 2,
    title: "Choose or create a delivery route",
    description: "Attach shipments to a compatible open route, or create a new route from a warehouse.",
    icon: RouteIcon
  },
  {
    step: 3,
    title: "Select a suitable vehicle",
    description: "Pick a vehicle marked Recommended or Available that safely fits the total weight and volume.",
    icon: Truck
  },
  {
    step: 4,
    title: "Select an available driver",
    description: "Choose a verified, available driver who has no scheduling conflicts.",
    icon: UserCheck
  },
  {
    step: 5,
    title: "Review and confirm the assignment",
    description: "Check all four summary sections, edit any step if needed, and confirm dispatch.",
    icon: ClipboardCheck
  }
];

export function WizardGuideModal({ isOpen, onClose, dontShowAgain, onToggleDontShow }) {
  if (!isOpen) return null;

  return (
    <div
      className="fixed inset-0 z-50 bg-slate-900/50 backdrop-blur-xs flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="wizard-guide-title"
    >
      <div className="bg-white rounded-2xl border border-slate-200 shadow-xl w-full max-w-lg overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-100 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <HelpCircle className="w-5 h-5 text-primary" />
            <h3 id="wizard-guide-title" className="text-base font-bold text-slate-900">
              How to Assign Shipments
            </h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close guide"
            className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 space-y-3 max-h-[70vh] overflow-y-auto">
          <p className="text-xs text-slate-600">
            Follow these five quick steps to dispatch shipments safely without technical setup:
          </p>
          <div className="space-y-2.5">
            {GUIDE_STEPS.map((item) => {
              const Icon = item.icon;
              return (
                <div
                  key={item.step}
                  className="flex items-start gap-3 rounded-xl border border-slate-200 bg-slate-50/60 p-3"
                >
                  <div className="w-8 h-8 rounded-lg bg-blue-50 text-primary flex items-center justify-center shrink-0">
                    <Icon className="w-4 h-4" />
                  </div>
                  <div className="min-w-0">
                    <p className="text-xs font-bold text-slate-900">
                      {item.step}. {item.title}
                    </p>
                    <p className="text-[11px] text-slate-600 mt-0.5">{item.description}</p>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="px-5 py-3.5 border-t border-slate-100 bg-slate-50 flex flex-wrap items-center justify-between gap-3">
          <label className="inline-flex items-center gap-2 text-xs text-slate-600 cursor-pointer">
            <input
              type="checkbox"
              checked={dontShowAgain}
              onChange={(e) => onToggleDontShow?.(e.target.checked)}
              className="h-4 w-4 rounded border-slate-300 text-primary"
            />
            Don&apos;t show this reminder automatically
          </label>
          <button
            type="button"
            onClick={onClose}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-primary hover:bg-blue-700 text-white text-xs font-bold"
          >
            <CheckCircle2 className="w-3.5 h-3.5" />
            Got It
          </button>
        </div>
      </div>
    </div>
  );
}
