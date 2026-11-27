import api from "./api";

export const authService = {
  login: async (credentials) => {
    const res = await api.post("/auth/login", credentials);
    return res.data.data;
  },

  register: async (userData) => {
    const res = await api.post("/auth/register", userData);
    return res.data;
  },

  getCurrentUser: async () => {
    const res = await api.get("/auth/me");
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
    const res = await api.post("/auth/change-password", data);
    return res.data.message || "Password changed successfully";
  },

  updateProfile: async (data) => {
    const res = await api.put("/auth/profile", data);
    return res.data.data;
  }
};
