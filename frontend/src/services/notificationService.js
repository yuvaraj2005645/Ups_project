import api from "./api";
export const notificationService = {
  getAll: async (params) => {
    const res = await api.get("/notifications", { params });
    return res.data.data;
  },
  markAsRead: async (id) => {
    const res = await api.patch(`/notifications/${id}/read`);
    return res.data.data;
  },
  markAllAsRead: async () => {
    const res = await api.patch("/notifications/mark-all-read");
    return res.data.data;
  },
  getUnreadCount: async () => {
    const res = await api.get("/notifications/unread-count");
    return res.data.data.count;
  }
};
