const CHANNEL_NAME = "fleetops_ops_sync";
const WINDOW_EVENT = "fleetops:ops-updated";
const API_BASE = import.meta.env.VITE_API_URL || "http://localhost:8080/api";

const getToken = () =>
  typeof window !== "undefined"
    ? localStorage.getItem("fleetops_token") || sessionStorage.getItem("fleetops_token")
    : null;

export const emitOpsSync = (type, entityId = "") => {
  const payload = {
    type,
    entityId,
    timestamp: new Date().toISOString()
  };

  if (typeof window !== "undefined") {
    try {
      window.dispatchEvent(new CustomEvent(WINDOW_EVENT, { detail: payload }));
    } catch {
      // Ignore event dispatch failure in headless test environments
    }
  }

  if (typeof BroadcastChannel !== "undefined") {
    try {
      const channel = new BroadcastChannel(CHANNEL_NAME);
      channel.postMessage(payload);
      channel.close();
    } catch {
      // Ignore BroadcastChannel unavailability
    }
  }
};

export const subscribeOpsSync = (onEvent, onStreamStateChange, streamPath = "/dashboard/stream") => {
  let closed = false;
  let retryTimeoutId = null;
  let controller = null;
  let channel = null;

  const notify = (detail) => {
    if (!closed && typeof onEvent === "function") {
      onEvent(detail);
    }
  };

  const handleWindowEvent = (e) => notify(e.detail || { type: "LOCAL_MUTATION" });
  const handleFocus = () => notify({ type: "WINDOW_FOCUS" });

  if (typeof window !== "undefined") {
    window.addEventListener(WINDOW_EVENT, handleWindowEvent);
    window.addEventListener("focus", handleFocus);
  }

  if (typeof BroadcastChannel !== "undefined") {
    try {
      channel = new BroadcastChannel(CHANNEL_NAME);
      channel.onmessage = (event) => notify(event.data || { type: "TAB_SYNC" });
    } catch {
      channel = null;
    }
  }

  const connectStream = async (attempt = 0) => {
    const token = getToken();
    if (closed || !token || typeof fetch !== "function" || typeof AbortController === "undefined") {
      onStreamStateChange?.("standby");
      return;
    }

    controller = new AbortController();
    try {
      const response = await fetch(`${API_BASE}${streamPath}`, {
        method: "GET",
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: "text/event-stream"
        },
        signal: controller.signal
      });

      if (response.status === 401 || response.status === 403) {
        onStreamStateChange?.("standby");
        return;
      }

      if (!response.ok || !response.body) {
        throw new Error(`Stream unavailable (${response.status})`);
      }

      onStreamStateChange?.("live");
      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = "";

      while (!closed) {
        const { done, value } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        const frames = buffer.split(/\r?\n\r?\n/);
        buffer = frames.pop() || "";

        for (const frame of frames) {
          if (!frame.includes("event:ops-update") && !frame.includes("event: ops-update")) {
            continue;
          }
          const dataLine = frame
            .split(/\r?\n/)
            .find((line) => line.startsWith("data:"));
          if (dataLine) {
            try {
              const parsed = JSON.parse(dataLine.slice(5).trim());
              notify(parsed);
            } catch {
              notify({ type: "SERVER_UPDATE" });
            }
          } else {
            notify({ type: "SERVER_UPDATE" });
          }
        }
      }
    } catch {
      if (closed) return;
      onStreamStateChange?.("reconnecting");
      const delayMs = Math.min(30000, 3000 * Math.pow(2, attempt));
      retryTimeoutId = window.setTimeout(() => connectStream(attempt + 1), delayMs);
      return;
    }

    if (!closed) {
      onStreamStateChange?.("reconnecting");
      retryTimeoutId = window.setTimeout(() => connectStream(0), 2000);
    }
  };

  connectStream(0);

  return () => {
    closed = true;
    if (retryTimeoutId) clearTimeout(retryTimeoutId);
    controller?.abort();
    channel?.close();
    if (typeof window !== "undefined") {
      window.removeEventListener(WINDOW_EVENT, handleWindowEvent);
      window.removeEventListener("focus", handleFocus);
    }
  };
};
