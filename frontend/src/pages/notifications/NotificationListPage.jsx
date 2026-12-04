import { useState, useEffect, useCallback } from "react";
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
  ArrowRight
} from "lucide-react";
import { notificationService } from "../../services/notificationService";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { useAuth } from "../../contexts/AuthContext";

const CATEGORY_TABS = [
  { key: "ALL", label: "All" },
  { key: "APPROVALS", label: "Approvals", types: ["USER_APPROVAL_REQUIRED", "NEW_USER_REGISTERED", "USER_APPROVED", "USER_REJECTED"] },
  { key: "ROUTES", label: "Routes", types: ["ROUTE_ASSIGNED", "ROUTE_UPDATED"] },
  { key: "SHIPMENTS", label: "Shipments", types: ["NEW_SHIPMENT", "SHIPMENT_DELAYED", "SHIPMENT_STATUS_UPDATED", "DEADLINE_REMINDER"] },
  { key: "DELIVERIES", label: "Deliveries", types: ["DELIVERY_COMPLETED", "DELIVERY_EXCEPTION"] },
  { key: "FLEET", label: "Fleet & Drivers", types: ["DRIVER_ASSIGNED", "DRIVER_VERIFICATION", "DRIVER_ACCOUNT_STATUS", "VEHICLE_ASSIGNED", "VEHICLE_MAINTENANCE", "BREAKDOWN_REPORT", "INSPECTION_FAILED", "LICENSE_EXPIRY"] }
];

export const NotificationListPage = () => {
  const navigate = useNavigate();
  const { hasRole } = useAuth();
  const isAdmin = hasRole("ADMIN");
  const { success, error } = useToast();
  const [notifications, setNotifications] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [activeCategory, setActiveCategory] = useState("ALL");

  const fetchNotifications = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await notificationService.getAll();
      setNotifications(Array.isArray(data) ? data : []);
    } catch (err) {
      console.error(err);
      const msg = err.response?.data?.message || "Could not load notifications from server.";
      setLoadError(msg);
      setNotifications([]);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchNotifications();
    const onFocus = () => fetchNotifications();
    window.addEventListener("focus", onFocus);
    return () => window.removeEventListener("focus", onFocus);
  }, [fetchNotifications]);

  const handleMarkAsRead = async (id) => {
    try {
      await notificationService.markAsRead(id);
      setNotifications((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)));
      success("Notification Updated", "Marked as read");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not mark notification as read");
    }
  };

  const handleMarkAllAsRead = async () => {
    try {
      await notificationService.markAllAsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })));
      success("Inbox Cleared", "All notifications marked as read.");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not mark all notifications as read");
    }
  };

  const getIcon = (type) => {
    switch (type) {
      case "NEW_SHIPMENT":
      case "SHIPMENT_DELAYED":
        return <Package className="w-5 h-5 text-blue-600" />;
      case "ROUTE_ASSIGNED":
      case "ROUTE_UPDATED":
        return <Navigation className="w-5 h-5 text-emerald-600" />;
      case "VEHICLE_ASSIGNED":
      case "VEHICLE_MAINTENANCE":
        return <Truck className="w-5 h-5 text-amber-600" />;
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

  const currentTab = CATEGORY_TABS.find((t) => t.key === activeCategory);
  const filteredNotifications =
    activeCategory === "ALL" || !currentTab?.types
      ? notifications
      : notifications.filter((n) => currentTab.types.includes(n.type));
  const unreadCount = notifications.filter((n) => !n.read).length;

  return (
    <div className="space-y-6 max-w-4xl mx-auto">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center space-x-2">
            <h2 className="text-xl font-bold text-slate-900 tracking-tight">Operational Notifications</h2>
            {unreadCount > 0 && (
              <span className="px-2 py-0.5 rounded-full bg-blue-100 text-primary text-xs font-bold">
                {unreadCount} unread
              </span>
            )}
          </div>
          <p className="text-xs text-slate-500 mt-0.5">
            Real-time telemetry alerts, dispatch route assignments, and delivery updates.
          </p>
        </div>
        <div className="flex items-center space-x-2 self-start sm:self-auto">
          <button
            onClick={fetchNotifications}
            className="p-2 rounded-xl bg-white border border-slate-200 text-slate-600 hover:bg-slate-50 transition-colors"
            title="Refresh"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
          {unreadCount > 0 && (
            <button
              onClick={handleMarkAllAsRead}
              className="inline-flex items-center px-3.5 py-2 rounded-xl bg-white border border-slate-200 text-slate-700 hover:bg-slate-50 text-xs font-semibold shadow-sm transition-colors"
            >
              <CheckCheck className="w-4 h-4 mr-1.5 text-primary" />
              Mark All as Read
            </button>
          )}
        </div>
      </div>

      {/* Category tabs */}
      <div className="flex space-x-2 overflow-x-auto pb-1 text-xs font-semibold">
        {CATEGORY_TABS.map((tab) => (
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
              onClick={fetchNotifications}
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
          filteredNotifications.map((n) => (
            <div
              key={n.id}
              className={`p-4 flex items-start justify-between gap-4 transition-colors ${
                !n.read ? "bg-blue-50/40" : "hover:bg-slate-50/50"
              }`}
            >
              <div className="flex items-start space-x-3.5">
                <div className={`p-2.5 rounded-xl shrink-0 ${!n.read ? "bg-white shadow-sm" : "bg-slate-100"}`}>
                  {getIcon(n.type)}
                </div>
                <div>
                  <div className="flex items-center space-x-2">
                    <h4 className="text-xs font-bold text-slate-900">{n.title}</h4>
                    {!n.read && <span className="w-2 h-2 rounded-full bg-primary inline-block" />}
                  </div>
                  <p className="text-xs text-slate-600 mt-0.5 leading-relaxed whitespace-pre-line">{n.message}</p>
                  <div className="flex flex-wrap items-center gap-3 mt-1.5">
                    <span className="flex items-center space-x-1 text-[11px] text-slate-400">
                      <Clock className="w-3 h-3" />
                      <span>{new Date(n.createdAt).toLocaleString()}</span>
                    </span>
                    {isAdmin && n.type === "USER_APPROVAL_REQUIRED" && (
                      <button
                        type="button"
                        onClick={() => navigate("/users?tab=PENDING")}
                        className="inline-flex items-center gap-1 text-[11px] font-bold text-primary hover:underline"
                      >
                        <span>Review Pending Approvals</span>
                        <ArrowRight className="w-3 h-3" />
                      </button>
                    )}
                  </div>
                </div>
              </div>
              {!n.read && (
                <button
                  onClick={() => handleMarkAsRead(n.id)}
                  className="p-1.5 rounded-lg text-slate-400 hover:text-primary hover:bg-blue-50 transition-colors shrink-0"
                  title="Mark as read"
                >
                  <CheckCircle2 className="w-4 h-4" />
                </button>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
};
