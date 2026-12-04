import { useState, useEffect, useCallback } from "react";
import { notificationService } from "../services/notificationService";
import { useAuth } from "../contexts/AuthContext";
export const useNotifications = (pollIntervalMs = 3e4) => {
  const { isAuthenticated } = useAuth();
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const fetchNotifications = useCallback(async (showLoading = false) => {
    if (!isAuthenticated) return;
    if (showLoading) setLoading(true);
    try {
      const data = await notificationService.getAll();
      setNotifications(data);
      const count = data.filter((n) => !n.read).length;
      setUnreadCount(count);
      setError(null);
    } catch (err) {
      setError(err.response?.data?.message || err.message || "Failed to load notifications");
    } finally {
      if (showLoading) setLoading(false);
    }
  }, [isAuthenticated]);
  useEffect(() => {
    if (!isAuthenticated) return;
    fetchNotifications(true);
    const interval = setInterval(() => fetchNotifications(false), pollIntervalMs);
    return () => clearInterval(interval);
  }, [fetchNotifications, isAuthenticated, pollIntervalMs]);
  const markAsRead = async (id) => {
    try {
      await notificationService.markAsRead(id);
      setNotifications(
        (prev) => prev.map((n) => n.id === id ? { ...n, read: true } : n)
      );
      setUnreadCount((prev) => Math.max(0, prev - 1));
    } catch (err) {
      console.error("Failed to mark notification as read:", err);
    }
  };
  const markAllAsRead = async () => {
    try {
      await notificationService.markAllAsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })));
      setUnreadCount(0);
    } catch (err) {
      console.error("Failed to mark all as read:", err);
    }
  };
  return {
    notifications,
    unreadCount,
    loading,
    error,
    refresh: () => fetchNotifications(true),
    markAsRead,
    markAllAsRead
  };
};
