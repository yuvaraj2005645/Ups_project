import api from "./api";
import { cachedGet, invalidateApiCache } from "./apiCache";

export const settingsService = {
  get: async () =>
    cachedGet(
      "settings:global",
      async () => {
        const res = await api.get("/settings");
        return res.data.data;
      },
      { ttlMs: 30000, namespaces: ["settings"] }
    ),
  update: async (payload) => {
    const res = await api.put("/settings", payload);
    invalidateApiCache(["settings"]);
    return res.data.data;
  },
  getGmailOAuthStatus: async () => {
    const res = await api.get("/admin/email/oauth/status");
    return res.data.data;
  },
  authorizeGmailOAuth: async () => {
    const res = await api.get("/admin/email/oauth/authorize");
    return res.data.data;
  },
  sendGmailTestEmail: async (toEmail) => {
    const body = toEmail && toEmail.trim() ? { toEmail: toEmail.trim() } : {};
    const res = await api.post("/admin/email/oauth/test", body);
    return res.data;
  },
  revokeGmailOAuth: async () => {
    const res = await api.post("/admin/email/oauth/revoke");
    return res.data.data;
  }
};
