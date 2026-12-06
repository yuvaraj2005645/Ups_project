import { Sparkles, Info, ShieldAlert } from "lucide-react";

export const AiBadge = ({
  label = "AI Suggestion",
  mode = "AI_MODEL",
  prototype = false,
  metadata = null,
  className = ""
}) => {
  const displayLabel = metadata?.provider ? metadata.provider : label;
  const isProto = metadata?.prototypeEstimate ?? prototype;
  const executionMode = metadata?.executionMode || mode;

  return (
    <span
      className={`inline-flex flex-wrap items-center gap-1.5 px-2.5 py-1 rounded-full text-[11px] font-semibold tracking-wide border shadow-sm whitespace-nowrap shrink-0 max-w-full ${
        isProto
          ? "bg-amber-50 text-amber-800 border-amber-200"
          : "bg-blue-50 text-blue-800 border-blue-200"
      } ${className}`}
      title={metadata?.disclaimer || metadata?.dataBasis || ""}
    >
      <Sparkles className="w-3.5 h-3.5 text-blue-600 animate-pulse" />
      <span>{displayLabel}</span>
      {isProto && (
        <span className="text-[9px] uppercase tracking-wider bg-amber-200/70 text-amber-900 px-1 py-0.5 rounded font-bold">
          Rule-based
        </span>
      )}
      {executionMode === "EXTERNAL_LLM" && (
        <span className="text-[9px] uppercase tracking-wider bg-emerald-100 text-emerald-800 px-1 py-0.5 rounded font-bold">
          LLM
        </span>
      )}
    </span>
  );
};
