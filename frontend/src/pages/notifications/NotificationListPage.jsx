import { useState, useEffect, useCallback, useMemo } from "react";
import { useNavigate } from "react-router-dom";
import {
  CheckCheck,
  Package,
  Navigation,
  Truck,
  Users,
  Clock,
  Info,
  CheckCircle2,
  AlertTriangle,
  RefreshCw,
  ArrowRight,
  ShieldCheck,
  Wrench,
} from "lucide-react";
import { notificationService } from "../../services/notificationService";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { useAuth } from "../../contexts/AuthContext";
import { emitOpsSync, subscribeOpsSync } from "../../utils/opsSync";

const CATEGORY_TABS = [
  { key: "ALL", label: "All" },
  { key: "APPROVALS", label: "Approvals", roles: ["ADMIN", "DISPATCHER"], types: ["USER_APPROVAL_REQUIRED", "NEW_USER_REGISTERED", "USER_APPROVED", "USER_REJECTED"] },
  { key: "ROUTES", label: "Routes", types: ["ROUTE_ASSIGNED", "ROUTE_UPDATED"] },
  { key: "SHIPMENTS", label: "Shipments", types: ["NEW_SHIPMENT", "SHIPMENT_DELAYED", "SHIPMENT_STATUS_UPDATED", "DEADLINE_REMINDER"] },
  { key: "DELIVERIES", label: "Deliveries", types: ["DELIVERY_COMPLETED", "DELIVERY_EXCEPTION"] },
  { key: "FLEET", label: "Fleet & Drivers", types: ["DRIVER_ASSIGNED", "DRIVER_VERIFICATION", "DRIVER_ACCOUNT_STATUS", "VEHICLE_ASSIGNED", "VEHICLE_MAINTENANCE", "BREAKDOWN_REPORT", "INSPECTION_FAILED", "LICENSE_EXPIRY"] }
];

export const NotificationListPage = () => {
  const navigate = useNavigate();
  const { hasRole } = useAuth();
  const isAdmin = hasRole("ADMIN");
  const isDriver = hasRole("DRIVER");
  const { success, error } = useToast();
  const [notifications, setNotifications] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [activeCategory, setActiveCategory] = useState("ALL");

  const visibleTabs = useMemo(
    () => CATEGORY_TABS.filter((tab) => !tab.roles || tab.roles.some((r) => hasRole(r))),
    [hasRole]
  );

  const fetchNotifications = useCallback(async ({ silent = false } = {}) => {
    if (!silent) {
      setLoading(true);
      setLoadError(null);
    }
    try {
      const data = await notificationService.getAll();
      setNotifications(Array.isArray(data) ? data : []);
      if (!silent) setLoadError(null);
    } catch (err) {
      console.error(err);
      if (!silent) {
        const msg = err.response?.data?.message || "Could not load notifications from server.";
        setLoadError(msg);
        setNotifications([]);
      }
    } finally {
      if (!silent) setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchNotifications();
    const unsub = subscribeOpsSync(
      () => fetchNotifications({ silent: true }),
      null,
      isDriver ? "/driver/stream" : "/dashboard/stream"
    );
    return () => unsub();
  }, [fetchNotifications, isDriver]);

  const handleMarkAsRead = async (id) => {
    try {
      await notificationService.markAsRead(id);
      setNotifications((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
      emitOpsSync("notification", { id, read: true });
      success("Notification Updated", "Marked as read");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not mark notification as read");
    }
  };

  const handleMarkAllAsRead = async () => {
    try {
      await notificationService.markAllAsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })));
      emitOpsSync("notification", { allRead: true });
      success("Inbox Cleared", "All notifications marked as read.");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not mark all notifications as read");
    }
  };

  const getIcon = (type) => {
    switch (type) {
      case "NEW_SHIPMENT":
      case "SHIPMENT_DELAYED":
      case "SHIPMENT_STATUS_UPDATED":
      case "DEADLINE_REMINDER":
        return <Package className="w-5 h-5 text-blue-600" />;
      case "ROUTE_ASSIGNED":
      case "ROUTE_UPDATED":
        return <Navigation className="w-5 h-5 text-emerald-600" />;
      case "VEHICLE_ASSIGNED":
      case "VEHICLE_MAINTENANCE":
        return <Truck className="w-5 h-5 text-amber-600" />;
      case "BREAKDOWN_REPORT":
      case "INSPECTION_FAILED":
        return <Wrench className="w-5 h-5 text-rose-600" />;
      case "DRIVER_VERIFICATION":
      case "DRIVER_ACCOUNT_STATUS":
        return <ShieldCheck className="w-5 h-5 text-emerald-600" />;
      case "DRIVER_ASSIGNED":
      case "USER_APPROVAL_REQUIRED":
      case "NEW_USER_REGISTERED":
      case "LICENSE_EXPIRY":
        return <Users className="w-5 h-5 text-purple-600" />;
      case "DELIVERY_COMPLETED":
      case "USER_APPROVED":
        return <CheckCircle2 className="w-5 h-5 text-emerald-600" />;
      case "DELIVERY_EXCEPTION":
      case "USER_REJECTED":
        return <AlertTriangle className="w-5 h-5 text-rose-600" />;
      default:
        return <Info className="w-5 h-5 text-slate-600" />;
    }
  };

  const getNotificationAction = (n) => {
    if (isAdmin && n.type === "USER_APPROVAL_REQUIRED") {
      return { label: "Review Pending Approvals", to: "/users?tab=PENDING" };
    }
    if (isDriver) {
      switch (n.type) {
        case "ROUTE_ASSIGNED":
        case "ROUTE_UPDATED":
          return { label: "Open My Route", to: n.relatedId ? `/driver/route?routeId=${encodeURIComponent(n.relatedId)}` : "/driver/route" };
        case "NEW_SHIPMENT":
        case "SHIPMENT_STATUS_UPDATED":
        case "DEADLINE_REMINDER":
        case "SHIPMENT_DELAYED":
          return { label: "View My Shipments", to: "/driver/shipments" };
        case "DELIVERY_COMPLETED":
        case "DELIVERY_EXCEPTION":
          return { label: "View Delivery History", to: "/driver/history" };
        case "DRIVER_VERIFICATION":
        case "DRIVER_ACCOUNT_STATUS":
        case "LICENSE_EXPIRY":
          return { label: "View My Profile", to: "/driver/profile" };
        case "VEHICLE_ASSIGNED":
        case "VEHICLE_MAINTENANCE":
          return { label: "Inspect Assigned Vehicle", to: "/driver/route" };
        default:
          return null;
      }
    }
    switch (n.type) {
      case "BREAKDOWN_REPORT":
      case "INSPECTION_FAILED":
      case "VEHICLE_MAINTENANCE":
        return { label: "Open Fleet Management", to: "/fleet" };
      case "ROUTE_ASSIGNED":
      case "ROUTE_UPDATED":
        return { label: "Open Routes", to: "/routes" };
      case "NEW_SHIPMENT":
      case "SHIPMENT_DELAYED":
      case "SHIPMENT_STATUS_UPDATED":
      case "DEADLINE_REMINDER":
        return { label: "Open Shipments", to: "/shipments" };
      case "DELIVERY_COMPLETED":
      case "DELIVERY_EXCEPTION":
        return { label: "Open Deliveries", to: "/deliveries" };
      case "DRIVER_VERIFICATION":
        return {
          label: n.relatedId ? "Review Driver Profile" : "Open Drivers",
          to: n.relatedId ? `/drivers/${encodeURIComponent(n.relatedId)}` : "/drivers"
        };
      default:
        return null;
    }
  };

  const currentTab = CATEGORY_TABS.find((t) => t.key === activeCategory);
  const filteredNotifications =
    activeCategory === "ALL" || !currentTab?.types
      ? notifications
      : notifications.filter((n) => currentTab.types.includes(n.type));
  const unreadCount = notifications.filter((n) => !n.read).length;

  return (
    <div className="space-y-6 max-w-4xl mx-auto">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-xl font-bold text-slate-900 tracking-tight">Operational Notifications</h2>
            {unreadCount > 0 && (
              <span className="px-2 py-0.5 rounded-full bg-blue-100 text-primary text-xs font-bold shrink-0">
                {unreadCount} unread
              </span>
            )}
          </div>
          <p className="text-xs text-slate-500 mt-0.5">
            Real-time telemetry alerts, dispatch route assignments, and delivery updates.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 self-start sm:self-auto shrink-0">
          <button
            onClick={fetchNotifications}
            aria-label="Refresh notifications"
            className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl bg-white border border-slate-200 text-slate-600 hover:bg-slate-50 transition-colors"
            title="Refresh"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
          {unreadCount > 0 && (
            <button
              onClick={handleMarkAllAsRead}
              className="inline-flex items-center px-3.5 py-2 min-h-[40px] rounded-xl bg-white border border-slate-200 text-slate-700 hover:bg-slate-50 text-xs font-semibold shadow-sm transition-colors"
            >
              <CheckCheck className="w-4 h-4 mr-1.5 text-primary shrink-0" />
              Mark All as Read
            </button>
          )}
        </div>
      </div>

      {/* Category tabs */}
      <div className="flex space-x-2 overflow-x-auto pb-1 text-xs font-semibold">
        {visibleTabs.map((tab) => (
          <button
            key={tab.key}
            onClick={() => setActiveCategory(tab.key)}
            className={`px-3.5 py-2 rounded-xl transition-all whitespace-nowrap ${
              activeCategory === tab.key
                ? "bg-primary text-white shadow-sm shadow-blue-500/20"
                : "bg-white text-slate-600 hover:bg-slate-50 border border-slate-200"
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Notifications list */}
      <div className="bg-white rounded-2xl border border-slate-200 shadow-sm divide-y divide-slate-100 overflow-hidden">
        {loading ? (
          <div className="p-12">
            <LoadingSpinner message="Fetching notifications..." />
          </div>
        ) : loadError ? (
          <div className="p-12 text-center space-y-3">
            <AlertTriangle className="w-8 h-8 text-rose-500 mx-auto" />
            <p className="text-xs font-semibold text-rose-600">{loadError}</p>
            <button
              onClick={() => fetchNotifications()}
              className="px-4 py-1.5 bg-primary text-white text-xs font-semibold rounded-lg"
            >
              Retry
            </button>
          </div>
        ) : filteredNotifications.length === 0 ? (
          <div className="p-12 text-center text-xs text-slate-400">
            No notifications in this category.
          </div>
        ) : (
          filteredNotifications.map((n) => {
            const action = getNotificationAction(n);
            return (
              <div
                key={n.id}
                className={`p-4 flex items-start justify-between gap-4 transition-colors ${
                  !n.read ? "bg-blue-50/40" : "hover:bg-slate-50/50"
                }`}
              >
                <div className="flex items-start space-x-3 sm:space-x-3.5 min-w-0 flex-1">
                  <div className={`p-2.5 rounded-xl shrink-0 ${!n.read ? "bg-white shadow-sm" : "bg-slate-100"}`}>
                    {getIcon(n.type)}
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center space-x-2 min-w-0">
                      <h4 className="text-xs font-bold text-slate-900 break-words">{n.title}</h4>
                      {!n.read && <span className="w-2 h-2 rounded-full bg-primary inline-block shrink-0" />}
                    </div>
                    <p className="text-xs text-slate-600 mt-0.5 leading-relaxed whitespace-pre-line break-words">{n.message}</p>
                    <div className="flex flex-wrap items-center gap-3 mt-1.5">
                      <span className="flex items-center space-x-1 text-[11px] text-slate-400">
                        <Clock className="w-3 h-3 shrink-0" />
                        <span>{new Date(n.createdAt).toLocaleString()}</span>
                      </span>
                      {action && (
                        <button
                          type="button"
                          onClick={() => navigate(action.to)}
                          className="inline-flex items-center gap-1 py-1 text-[11px] font-bold text-primary hover:underline"
                        >
                          <span>{action.label}</span>
                          <ArrowRight className="w-3 h-3" />
                        </button>
                      )}
                    </div>
                  </div>
                </div>
                {!n.read && (
                  <button
                    onClick={() => handleMarkAsRead(n.id)}
                    aria-label="Mark notification as read"
                    className="min-w-[38px] min-h-[38px] flex items-center justify-center rounded-lg text-slate-400 hover:text-primary hover:bg-blue-50 transition-colors shrink-0"
                    title="Mark as read"
                  >
                    <CheckCircle2 className="w-4 h-4" />
                  </button>
                )}
              </div>
            );
          })
        )}
      </div>
    </div>
  );
};
