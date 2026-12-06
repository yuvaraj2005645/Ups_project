/**
 * Shared formatting utilities for the FleetOps Driver Portal
 */

export const formatDate = (dateStr) => {
  if (!dateStr) return "Not provided";
  try {
    const parsed = new Date(dateStr);
    if (Number.isNaN(parsed.getTime()) || parsed.getFullYear() <= 1971) {
      return "Not provided";
    }
    return parsed.toLocaleDateString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric",
    });
  } catch {
    return dateStr;
  }
};

export const formatDateTime = (dateStr) => {
  if (!dateStr) return "—";
  try {
    const parsed = new Date(dateStr);
    if (Number.isNaN(parsed.getTime()) || parsed.getFullYear() <= 1971) {
      return "—";
    }
    return parsed.toLocaleString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  } catch {
    return dateStr;
  }
};

export const formatWeight = (kg) => {
  if (kg == null || kg === 0) return "—";
  return `${kg} kg`;
};

export const formatVolume = (m3) => {
  if (m3 == null || m3 === 0) return "—";
  return `${m3} m³`;
};

export const formatDistance = (km) => {
  if (km == null || km === "") return "—";
  const num = Number(km);
  if (Number.isNaN(num)) return "—";
  return `${num.toFixed(1)} km`;
};

export const formatDuration = (minutes) => {
  if (minutes == null || Number.isNaN(Number(minutes))) return "—";
  const mins = Math.max(0, Math.round(Number(minutes)));
  const h = Math.floor(mins / 60);
  const m = mins % 60;
  if (h === 0) return `${m}m`;
  return m === 0 ? `${h}h` : `${h}h ${m}m`;
};

/** Human-readable label for a status enum value */
export const formatStatus = (status) => {
  if (!status) return "Unknown";
  return status
    .replace(/_/g, " ")
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
};

/** Returns Tailwind color classes for a given shipment/delivery status */
export const getStatusColor = (status) => {
  const map = {
    PENDING: "bg-slate-100 text-slate-600",
    SCHEDULED: "bg-blue-50 text-blue-700",
    ASSIGNED: "bg-indigo-50 text-indigo-700",
    IN_TRANSIT: "bg-amber-50 text-amber-700",
    OUT_FOR_DELIVERY: "bg-orange-50 text-orange-700",
    DELIVERED: "bg-emerald-50 text-emerald-700",
    DELAYED: "bg-yellow-50 text-yellow-700",
    CANCELLED: "bg-rose-50 text-rose-700",
    FAILED: "bg-red-50 text-red-700",
    FAILED_DELIVERY: "bg-red-50 text-red-700",
    RETURNED: "bg-purple-50 text-purple-700",
    COMPLETED: "bg-emerald-50 text-emerald-700",
    ARRIVED: "bg-amber-50 text-amber-700",
    SKIPPED: "bg-slate-100 text-slate-500",
    ACTIVE: "bg-blue-50 text-blue-700",
    PLANNED: "bg-slate-100 text-slate-600",
    AVAILABLE: "bg-emerald-50 text-emerald-700",
    ON_DELIVERY: "bg-amber-50 text-amber-700",
    ON_LEAVE: "bg-slate-100 text-slate-600",
    INACTIVE: "bg-rose-50 text-rose-700",
    VERIFIED: "bg-emerald-50 text-emerald-700",
    PENDING_VERIFICATION: "bg-amber-50 text-amber-700",
    PROFILE_INCOMPLETE: "bg-slate-100 text-slate-600",
    REJECTED: "bg-rose-50 text-rose-700",
    PASS: "bg-emerald-50 text-emerald-700",
    PASSED: "bg-emerald-50 text-emerald-700",
    NEEDS_ATTENTION: "bg-amber-50 text-amber-700",
    OPEN: "bg-rose-50 text-rose-700",
    ACKNOWLEDGED: "bg-amber-50 text-amber-700",
    RESOLVED: "bg-emerald-50 text-emerald-700",
  };
  return map[status] || "bg-slate-100 text-slate-500";
};

/** Valid next statuses a DRIVER can transition a shipment to */
export const getDriverAllowedTransitions = (currentStatus) => {
  const map = {
    ASSIGNED: ["IN_TRANSIT"],
    IN_TRANSIT: ["OUT_FOR_DELIVERY", "DELAYED"],
    OUT_FOR_DELIVERY: ["DELIVERED", "FAILED_DELIVERY"],
    DELAYED: ["IN_TRANSIT"],
    FAILED_DELIVERY: ["RETURNED", "IN_TRANSIT"],
  };
  return map[currentStatus] || [];
};
