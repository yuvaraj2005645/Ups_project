import { CircleHelp } from "lucide-react";

export const openFleetOpsHelp = (topicId = null) => {
  if (typeof window !== "undefined") {
    window.dispatchEvent(
      new CustomEvent("fleetops:open-help", { detail: { topicId } })
    );
  }
};

export const ContextualHelpButton = ({
  topicId,
  label = "How this works",
  className = ""
}) => {
  return (
    <button
      type="button"
      onClick={() => openFleetOpsHelp(topicId)}
      title={`Open User Guide${label ? `: ${label}` : ""}`}
      className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-slate-200 bg-white hover:bg-blue-50 hover:border-blue-200 text-xs font-semibold text-slate-700 hover:text-primary transition-colors ${className}`}
    >
      <CircleHelp className="w-3.5 h-3.5 text-primary shrink-0" />
      <span>{label}</span>
    </button>
  );
};
