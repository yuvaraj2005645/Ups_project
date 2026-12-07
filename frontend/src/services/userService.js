import api from "./api";
import { buildCacheKey, cachedGet, invalidateApiCache } from "./apiCache";

export const userService = {
  getAll: async (params) =>
    cachedGet(
      buildCacheKey("users:all", params),
      async () => {
        const res = await api.get("/users", { params });
        return res.data.data;
      },
      { ttlMs: 15000, namespaces: ["users"] }
    ),
  getPending: async () =>
    cachedGet(
      "users:pending",
      async () => {
        const res = await api.get("/users/pending");
        return res.data.data;
      },
      { ttlMs: 15000, namespaces: ["users"] }
    ),
  getDetails: async (id) =>
    cachedGet(
      `users:details:${id}`,
      async () => {
        const res = await api.get(`/users/${id}/details`);
        return res.data.data;
      },
      { ttlMs: 10000, namespaces: ["users"] }
    ),
  approve: async (id) => {
    const res = await api.post(`/users/${id}/approve`);
    invalidateApiCache(["users", "drivers", "dashboard", "notifications"]);
    return res.data;
  },
  reject: async (id, reason) => {
    const res = await api.post(`/users/${id}/reject`, { reason });
    invalidateApiCache(["users", "drivers", "dashboard", "notifications"]);
    return res.data;
  },
  resendEmail: async (id) => {
    const res = await api.post(`/users/${id}/resend-email`);
    return res.data;
  },
  getById: async (id) => {
    const res = await api.get(`/users/${id}`);
    return res.data.data;
  },
  create: async (data) => {
    const res = await api.post("/users", data);
    invalidateApiCache(["users", "drivers", "dashboard"]);
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/users/${id}`, data);
    invalidateApiCache(["users", "drivers"]);
    return res.data.data;
  },
  updateRole: async (id, role) => {
    const res = await api.patch(`/users/${id}/role`, { role });
    invalidateApiCache(["users", "drivers"]);
    return res.data.data;
  },
  toggleStatus: async (id, active) => {
    const endpoint = active ? `/users/${id}/activate` : `/users/${id}/deactivate`;
    const res = await api.patch(endpoint);
    invalidateApiCache(["users", "drivers"]);
    return res.data.data;
  },
  activate: async (id) => {
    const res = await api.patch(`/users/${id}/activate`);
    invalidateApiCache(["users", "drivers"]);
    return res.data.data;
  },
  deactivate: async (id) => {
    const res = await api.patch(`/users/${id}/deactivate`);
    invalidateApiCache(["users", "drivers"]);
    return res.data.data;
  },
  resetPassword: async (id, newPassword) => {
    const res = await api.patch(`/users/${id}/reset-password`, { newPassword });
    invalidateApiCache(["users"]);
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/users/${id}`);
    invalidateApiCache(["users", "drivers", "dashboard"]);
  },
  getInvitations: async (status) =>
    cachedGet(
      buildCacheKey("users:invitations", { status }),
      async () => {
        const res = await api.get("/admin/invitations", {
          params: status ? { status } : undefined
        });
        return res.data.data;
      },
      { ttlMs: 15000, namespaces: ["users"] }
    ),
  inviteAdmin: async (payload) => {
    const res = await api.post("/admin/invitations", payload);
    invalidateApiCache(["users"]);
    return res.data;
  },
  resendInvitation: async (id) => {
    const res = await api.post(`/admin/invitations/${id}/resend`);
    invalidateApiCache(["users"]);
    return res.data;
  },
  revokeInvitation: async (id) => {
    const res = await api.post(`/admin/invitations/${id}/revoke`);
    invalidateApiCache(["users"]);
    return res.data;
  }
};
