import api from "./api";

export const authService = {
  login: async (credentials) => {
    const res = await api.post("/auth/login", credentials);
    return res.data.data;
  },

  logout: async () => {
    await api.post("/auth/logout");
  },

  register: async (userData) => {
    const res = await api.post("/auth/register", userData);
    return res.data;
  },

  getCurrentUser: async () => {
    const res = await api.get("/auth/me");
    return res.data.data;
  },

  getProfile: async () => {
    const res = await api.get("/auth/profile");
    return res.data.data;
  },

  sendOtp: async (email) => {
    const res = await api.post("/auth/forgot-password", { email });
    return res.data.message || "If an account exists with this email, an OTP has been sent.";
  },

  verifyOtp: async (email, otp) => {
    const res = await api.post("/auth/verify-otp", { email, otp });
    return res.data.data;
  },

  resetPassword: async (data) => {
    const res = await api.post("/auth/reset-password", data);
    return res.data.message || "Password updated successfully. Please sign in with your new password.";
  },

  forgotPassword: async (email) => {
    const res = await api.post("/auth/forgot-password", { email });
    return res.data.message || "If an account exists with this email, an OTP has been sent.";
  },

  changePassword: async (data) => {
    const res = await api.put("/auth/change-password", data);
    return res.data.message || "Password changed successfully";
  },

  updateProfile: async (data) => {
    const res = await api.put("/auth/profile", data);
    return res.data.data;
  },

  getLoginHistory: async () => {
    const res = await api.get("/auth/login-history");
    return res.data.data;
  },

  getSessions: async () => {
    const res = await api.get("/auth/sessions");
    return res.data.data;
  },

  logoutOtherSessions: async () => {
    const res = await api.post("/auth/logout-other-sessions");
    return res.data.data;
  },

  getNotificationPreferences: async () => {
    const res = await api.get("/auth/notification-preferences");
    return res.data.data;
  },

  updateNotificationPreferences: async (data) => {
    const res = await api.put("/auth/notification-preferences", data);
    return res.data.data;
  },

  getTwoFactorStatus: async () => {
    const res = await api.get("/auth/2fa/status");
    return res.data.data;
  },

  setupTwoFactor: async () => {
    const res = await api.post("/auth/2fa/setup");
    return res.data.data;
  },

  verifyTwoFactor: async (otp) => {
    const res = await api.post("/auth/2fa/verify", { otp });
    return res.data.data;
  },

  disableTwoFactor: async (currentPassword) => {
    const res = await api.post("/auth/2fa/disable", { currentPassword });
    return res.data.data;
  },

  verifyAdminInvitation: async (token) => {
    const res = await api.get("/auth/invitations/verify", { params: { token } });
    return res.data.data;
  },

  acceptAdminInvitation: async (payload) => {
    const res = await api.post("/auth/invitations/accept", payload);
    return res.data;
  },

  rejectAdminInvitation: async (token) => {
    const res = await api.post("/auth/invitations/reject", { token });
    return res.data;
  },

  updateOnboardingStatus: async (completed = true) => {
    const res = await api.put("/auth/onboarding", { completed });
    return res.data.data;
  }
};
