export const StatusBadge = ({
  status,
  className = ""
}) => {
  if (!status) return null;
  const normalized = status.toUpperCase().replace(/\s+/g, "_");
  let style = "bg-slate-100 text-slate-700 border-slate-200";
  switch (normalized) {
    case "DELIVERED":
    case "AVAILABLE":
    case "COMPLETED":
    case "ACTIVE":
    case "SUCCESS":
    case "VERIFIED":
    case "APPROVED":
    case "ACCEPTED":
    case "PASS":
    case "PASSED":
    case "RESOLVED":
      style = "bg-emerald-50 text-emerald-700 border-emerald-200";
      break;
    case "SCHEDULED":
    case "ASSIGNED":
    case "PLANNED":
    case "STANDARD":
      style = "bg-blue-50 text-blue-700 border-blue-200";
      break;
    case "IN_TRANSIT":
    case "ON_DELIVERY":
    case "HIGH":
    case "ARRIVED":
    case "PENDING_VERIFICATION":
    case "NEEDS_ATTENTION":
    case "ACKNOWLEDGED":
      style = "bg-amber-50 text-amber-700 border-amber-200";
      break;
    case "OUT_FOR_DELIVERY":
    case "UNDER_MAINTENANCE":
    case "ON_LEAVE":
      style = "bg-orange-50 text-orange-700 border-orange-200";
      break;
    case "DELAYED":
    case "FAILED":
    case "FAILED_DELIVERY":
    case "URGENT":
    case "DANGER":
    case "REJECTED":
    case "EXPIRED":
    case "REVOKED":
    case "OPEN":
      style = "bg-rose-50 text-rose-700 border-rose-200";
      break;
    case "RETURNED":
    case "ENTERPRISE":
      style = "bg-purple-50 text-purple-700 border-purple-200";
      break;
    case "SKIPPED":
    case "PENDING":
    case "PROFILE_INCOMPLETE":
    case "CANCELLED":
    case "INACTIVE":
    case "LOW":
    case "INDIVIDUAL":
    default:
      style = "bg-slate-100 text-slate-600 border-slate-200";
      break;
  }
  const formattedLabel = status.toLowerCase().split("_").map((word) => word.charAt(0).toUpperCase() + word.slice(1)).join(" ");
  return <span
    className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border whitespace-nowrap shrink-0 ${style} ${className}`}
  ><span className="w-1.5 h-1.5 rounded-full mr-1.5 bg-current opacity-70 shrink-0" />{formattedLabel}</span>;
};
