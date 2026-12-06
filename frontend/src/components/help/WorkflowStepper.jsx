import { CheckCircle2 } from "lucide-react";

export const WorkflowStepper = ({
  steps = [],
  currentStep = 1,
  onStepClick = null,
  completedSteps = []
}) => {
  return (
    <div className="w-full pb-1">
      <div className="flex flex-wrap lg:flex-nowrap items-center justify-between gap-2">
        {steps.map((step, index) => {
          const stepNum = step.step ?? index + 1;
          const isCompleted = completedSteps.includes(stepNum) || stepNum < currentStep;
          const isCurrent = stepNum === currentStep;
          const clickable = typeof onStepClick === "function" && (isCompleted || isCurrent);

          return (
            <div key={step.id || stepNum} className="flex items-center flex-1 last:flex-none">
              <button
                type="button"
                disabled={!clickable}
                onClick={() => clickable && onStepClick(stepNum)}
                className={`flex items-center gap-2 text-left rounded-xl px-2.5 py-2 transition-all ${
                  isCurrent
                    ? "bg-blue-50 border border-blue-200 text-blue-900 shadow-sm"
                    : isCompleted
                      ? "bg-emerald-50/70 border border-emerald-200 text-emerald-900 hover:bg-emerald-50 cursor-pointer"
                      : "bg-slate-50 border border-slate-200/80 text-slate-400 cursor-default"
                }`}
              >
                <span
                  className={`w-6 h-6 rounded-full text-xs font-bold flex items-center justify-center shrink-0 ${
                    isCurrent
                      ? "bg-primary text-white"
                      : isCompleted
                        ? "bg-emerald-600 text-white"
                        : "bg-slate-200 text-slate-500"
                  }`}
                >
                  {isCompleted && !isCurrent ? <CheckCircle2 className="w-3.5 h-3.5" /> : stepNum}
                </span>
                <div className="min-w-0">
                  <span className="block text-[11px] font-bold leading-tight whitespace-nowrap">
                    {step.title}
                  </span>
                  {step.subtitle && (
                    <span className="block text-[10px] opacity-75 truncate max-w-[110px]">
                      {step.subtitle}
                    </span>
                  )}
                </div>
              </button>
              {index < steps.length - 1 && (
                <div
                  className={`flex-1 h-0.5 mx-1.5 rounded-full ${
                    stepNum < currentStep ? "bg-emerald-400" : "bg-slate-200"
                  }`}
                />
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
};
