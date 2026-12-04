import { useState, useEffect, useCallback } from "react";
import { notificationService } from "../services/notificationService";
import { useAuth } from "../contexts/AuthContext";
export const useNotifications = (pollIntervalMs = 3e4) => {
  const { isAuthenticated } = useAuth();
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(false);
  const fetchNotifications = useCallback(async () => {
    if (!isAuthenticated) return;
    try {
      const data = await notificationService.getAll();
      setNotifications(data);
      const count = data.filter((n) => !n.read).length;
      setUnreadCount(count);
    } catch (err) {
    }
  }, [isAuthenticated]);
  useEffect(() => {
    if (!isAuthenticated) return;
    fetchNotifications();
    const interval = setInterval(fetchNotifications, pollIntervalMs);
    const refreshOnUpdate = (event) => {
      if (event.detail?.readAll) {
        setNotifications((current) => current.map((notification) => ({ ...notification, read: true })));
        setUnreadCount(0);
      } else if (event.detail?.id) {
        setNotifications((current) => current.map((notification) => notification.id === event.detail.id
          ? { ...notification, read: true }
          : notification));
        if (event.detail.unread) setUnreadCount((current) => Math.max(0, current - 1));
      }
      fetchNotifications();
    };
    window.addEventListener("notifications-updated", refreshOnUpdate);
    return () => {
      clearInterval(interval);
      window.removeEventListener("notifications-updated", refreshOnUpdate);
    };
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
    refresh: fetchNotifications,
    markAsRead,
    markAllAsRead
  };
};
