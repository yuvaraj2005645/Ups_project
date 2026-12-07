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
  }
};
