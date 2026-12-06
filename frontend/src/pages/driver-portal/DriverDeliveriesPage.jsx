import { useState, useEffect, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import {
  MapPin,
  Phone,
  Navigation,
  CheckCircle2,
  RefreshCw
} from "lucide-react";
import { useAuth } from "../../contexts/AuthContext";
import { driverService } from "../../services/driverService";
import { deliveryService } from "../../services/deliveryService";
import { StatusBadge } from "../../components/StatusBadge";
import { LoadingSpinner } from "../../components/LoadingSpinner";
import { useToast } from "../../components/Toast";
import { emitOpsSync, subscribeOpsSync } from "../../utils/opsSync";

const getLocalTodayStr = () => {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
};

export const DriverDeliveriesPage = () => {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { success, error } = useToast();
  const [deliveries, setDeliveries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [updatingId, setUpdatingId] = useState(null);
  const [activeTab, setActiveTab] = useState("TODAY");

  const fetchDeliveries = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    try {
      const list = await driverService.getMyDeliveries();
      setDeliveries(Array.isArray(list) ? list : []);
    } catch (err) {
      if (!silent) {
        error("Error", err.response?.data?.message || "Failed to load your deliveries.");
      }
      if (!silent) setDeliveries([]);
    } finally {
      if (!silent) setLoading(false);
    }
  }, [error]);

  useEffect(() => {
    fetchDeliveries();
    const unsub = subscribeOpsSync(() => fetchDeliveries({ silent: true }), null, "/driver/stream");
    return () => unsub();
  }, [fetchDeliveries, user]);

  const handleStartDelivery = async (id) => {
    setUpdatingId(id);
    try {
      const updated = await deliveryService.updateStatus(id, "OUT_FOR_DELIVERY");
      setDeliveries(
        (prev) => prev.map((d) => (d.id === id ? { ...d, ...updated, status: updated?.status || "OUT_FOR_DELIVERY" } : d))
      );
      emitOpsSync("delivery", { id, status: "OUT_FOR_DELIVERY" });
      success("Delivery Started", "Marked package as Out For Delivery.");
    } catch (err) {
      error("Error", err.response?.data?.message || "Could not update delivery state.");
    } finally {
      setUpdatingId(null);
    }
  };
  const openNavigation = (address) => {
    window.open(
      `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(address)}`,
      "_blank"
    );
  };
  if (loading) {
    return <LoadingSpinner fullPage message="Loading delivery packages..." />;
  }
  const todayStr = getLocalTodayStr();
  const filteredDeliveries = deliveries.filter((d) => {
    if (activeTab === "COMPLETED") {
      return d.status === "DELIVERED" || d.status === "RETURNED";
    }
    if (activeTab === "TODAY") {
      return !["DELIVERED", "RETURNED"].includes(d.status) && (d.scheduledDate === todayStr || !d.scheduledDate);
    }
    return !["DELIVERED", "RETURNED"].includes(d.status) && d.scheduledDate > todayStr;
  });
  return (
    <div className="space-y-6 max-w-4xl mx-auto">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-slate-900 tracking-tight">Delivery Manifest Queue</h2>
          <p className="text-xs text-slate-500 mt-0.5">
            View assigned delivery stops, initiate turn-by-turn navigation, and collect customer signatures.
          </p>
        </div>
        <button
          onClick={() => fetchDeliveries()}
          aria-label="Refresh delivery queue"
          className="min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl bg-white border border-slate-200 text-slate-600 hover:bg-slate-50 transition-colors"
          title="Refresh"
        >
          <RefreshCw className="w-4 h-4" />
        </button>
      </div>
      <div className="flex border-b border-slate-200 space-x-5 sm:space-x-6 text-xs font-bold overflow-x-auto">
        {[
          { key: "TODAY", label: "Today's Manifest" },
          { key: "UPCOMING", label: "Upcoming Stops" },
          { key: "COMPLETED", label: "Completed Deliveries" }
        ].map((tab) => (
          <button
            key={tab.key}
            onClick={() => setActiveTab(tab.key)}
            className={`pb-3 pt-1 relative whitespace-nowrap shrink-0 transition-colors ${activeTab === tab.key ? "text-primary" : "text-slate-500 hover:text-slate-800"}`}
          >
            <span>{tab.label}</span>
            {activeTab === tab.key && <span className="absolute bottom-0 left-0 right-0 h-0.5 bg-primary rounded-t-full" />}
          </button>
        ))}
      </div>
      <div className="space-y-4">
        {filteredDeliveries.length > 0 ? filteredDeliveries.map((d, index) => (
          <div
            key={d.id}
            className="bg-white rounded-2xl border border-slate-200 p-4 sm:p-5 shadow-sm space-y-4 hover:shadow-md transition-shadow"
          >
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div className="flex items-start space-x-3 min-w-0 flex-1">
                <div className="w-8 h-8 rounded-xl bg-blue-50 text-primary flex items-center justify-center font-bold text-xs shrink-0 mt-0.5">
                  {index + 1}
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-bold text-sm text-slate-900 break-words">{d.receiverName || d.customerName || "Recipient Drop"}</span>
                    <StatusBadge status={d.status} type="delivery" />
                  </div>
                  <span className="font-mono text-[11px] text-slate-400">
                    ID: #{d.id.slice(-6).toUpperCase()}{d.shipmentId ? ` · ${d.shipmentId}` : ""}
                  </span>
                </div>
              </div>
              <span className="text-xs font-semibold text-slate-600 bg-slate-50 px-2.5 py-1 rounded-lg shrink-0">{d.scheduledDate || "Today"}</span>
            </div>
            <div className="p-3 bg-slate-50 rounded-xl space-y-1 text-xs">
              <div className="flex items-start space-x-2">
                <MapPin className="w-4 h-4 text-slate-400 shrink-0 mt-0.5" />
                <div className="min-w-0">
                  <p className="font-medium text-slate-800 break-words">{d.destinationAddress}</p>
                  <p className="text-slate-500">{d.destinationCity}</p>
                </div>
              </div>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-100">
              <div className="flex flex-wrap items-center gap-2">
                <button
                  onClick={() => openNavigation(`${d.destinationAddress}, ${d.destinationCity}`)}
                  className="inline-flex items-center px-3 py-2 min-h-[38px] rounded-lg border border-slate-200 hover:bg-slate-50 text-slate-700 text-xs font-semibold transition-colors"
                >
                  <Navigation className="w-3.5 h-3.5 mr-1.5 text-primary shrink-0" />
                  Open GPS Maps
                </button>
                <button
                  onClick={() => navigate("/driver/route")}
                  className="inline-flex items-center px-3 py-2 min-h-[38px] rounded-lg border border-slate-200 hover:bg-slate-50 text-slate-700 text-xs font-semibold transition-colors"
                >
                  <MapPin className="w-3.5 h-3.5 mr-1.5 text-emerald-600 shrink-0" />
                  View Route
                </button>
                {d.receiverPhone && (
                  <a
                    href={`tel:${d.receiverPhone}`}
                    className="inline-flex items-center px-3 py-2 min-h-[38px] rounded-lg border border-slate-200 hover:bg-slate-50 text-slate-700 text-xs font-semibold transition-colors"
                  >
                    <Phone className="w-3.5 h-3.5 mr-1.5 text-slate-500 shrink-0" />
                    Call Contact
                  </a>
                )}
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {d.status === "SCHEDULED" && (
                  <button
                    onClick={() => handleStartDelivery(d.id)}
                    disabled={updatingId === d.id}
                    className="px-3.5 py-2 min-h-[38px] bg-blue-50 text-primary hover:bg-blue-100 rounded-lg text-xs font-bold transition-colors disabled:opacity-50"
                  >
                    {updatingId === d.id ? "Starting..." : "Start Delivery"}
                  </button>
                )}
                {d.status === "OUT_FOR_DELIVERY" && !d.signatureBase64 && (
                  <button
                    onClick={() => navigate(`/driver/pod/${d.id}`)}
                    className="px-4 py-2 min-h-[38px] bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg text-xs font-semibold shadow-sm transition-colors flex items-center space-x-1.5"
                  >
                    <CheckCircle2 className="w-3.5 h-3.5" />
                    <span>Capture POD & Finish</span>
                  </button>
                )}
              </div>
            </div>
          </div>
        )) : (
          <div className="p-12 text-center text-xs text-slate-400 bg-white rounded-2xl border border-slate-200">
            No delivery items in this view.
          </div>
        )}
      </div>
    </div>
  );
};
