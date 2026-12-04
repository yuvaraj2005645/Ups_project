import api from "./api";

export const settingsService = {
  get: async () => {
    const res = await api.get("/settings");
    return res.data.data;
  },
  update: async (payload) => {
    const res = await api.put("/settings", payload);
    return res.data.data;
  }
};
