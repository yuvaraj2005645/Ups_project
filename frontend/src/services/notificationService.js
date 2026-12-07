import api from "./api";
import { buildCacheKey, cachedGet, invalidateApiCache } from "./apiCache";

export const notificationService = {
  getAll: async (params) =>
    cachedGet(
      buildCacheKey("notifications:all", params),
      async () => {
        const res = await api.get("/notifications", { params });
        return res.data.data;
      },
      { ttlMs: 10000, namespaces: ["notifications"] }
    ),
  markAsRead: async (id) => {
    const res = await api.patch(`/notifications/${id}/read`);
    invalidateApiCache(["notifications"]);
    return res.data.data;
  },
  markAllAsRead: async () => {
    await api.patch("/notifications/read-all");
    invalidateApiCache(["notifications"]);
  },
  getUnreadCount: async () =>
    cachedGet(
      "notifications:unread-count",
      async () => {
        const res = await api.get("/notifications/unread-count");
        return res.data?.data?.count ?? 0;
      },
      { ttlMs: 5000, namespaces: ["notifications"] }
    )
};
