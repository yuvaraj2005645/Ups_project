import api from "./api";
export const userService = {
  getAll: async (params) => {
    const res = await api.get("/users", { params });
    return res.data.data;
  },
  getPending: async () => {
    const res = await api.get("/users/pending");
    return res.data.data;
  },
  getDetails: async (id) => {
    const res = await api.get(`/users/${id}/details`);
    return res.data.data;
  },
  approve: async (id) => {
    const res = await api.post(`/users/${id}/approve`);
    return res.data;
  },
  reject: async (id, reason) => {
    const res = await api.post(`/users/${id}/reject`, { reason });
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
    return res.data.data;
  },
  update: async (id, data) => {
    const res = await api.put(`/users/${id}`, data);
    return res.data.data;
  },
  updateRole: async (id, role) => {
    const res = await api.patch(`/users/${id}/role`, { role });
    return res.data.data;
  },
  toggleStatus: async (id, active) => {
    const endpoint = active ? `/users/${id}/activate` : `/users/${id}/deactivate`;
    const res = await api.patch(endpoint);
    return res.data.data;
  },
  activate: async (id) => {
    const res = await api.patch(`/users/${id}/activate`);
    return res.data.data;
  },
  deactivate: async (id) => {
    const res = await api.patch(`/users/${id}/deactivate`);
    return res.data.data;
  },
  resetPassword: async (id, newPassword) => {
    const res = await api.patch(`/users/${id}/reset-password`, { newPassword });
    return res.data.data;
  },
  delete: async (id) => {
    await api.delete(`/users/${id}`);
  },
  getInvitations: async (status) => {
    const res = await api.get("/admin/invitations", {
      params: status ? { status } : undefined
    });
    return res.data.data;
  },
  inviteAdmin: async (payload) => {
    const res = await api.post("/admin/invitations", payload);
    return res.data;
  },
  resendInvitation: async (id) => {
    const res = await api.post(`/admin/invitations/${id}/resend`);
    return res.data;
  },
  revokeInvitation: async (id) => {
    const res = await api.post(`/admin/invitations/${id}/revoke`);
    return res.data;
  }
};
