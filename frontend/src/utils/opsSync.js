import { invalidateBySyncEvent } from "../services/apiCache";
import { API_BASE_URL } from "../config/apiBase";

const CHANNEL_NAME = "fleetops_ops_sync";
const WINDOW_EVENT = "fleetops:ops-updated";
const API_BASE = API_BASE_URL;
const FOCUS_THROTTLE_MS = 15000;

const getToken = () =>
  typeof window !== "undefined"
    ? localStorage.getItem("fleetops_token") || sessionStorage.getItem("fleetops_token")
    : null;

export const emitOpsSync = (type, entityId = "") => {
  invalidateBySyncEvent(type);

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

// Shared reference-counted stream managers keyed by streamPath so navigating
// across pages + layout never opens duplicate concurrent fetch/SSE streams.
const streamPools = new Map();

const getOrCreateStreamPool = (streamPath) => {
  let pool = streamPools.get(streamPath);
  if (pool) return pool;

  pool = {
    subscribers: new Set(),
    stateListeners: new Set(),
    currentState: "standby",
    controller: null,
    retryTimeoutId: null,
    running: false,
    channel: null,
    lastFocusNotifyAt: 0,
    handleWindowEvent: null,
    handleFocus: null
  };

  const broadcastEvent = (detail, fromServer = false) => {
    if (fromServer) {
      invalidateBySyncEvent(detail?.type || "SERVER_UPDATE");
    }
    pool.subscribers.forEach((cb) => {
      try {
        cb(detail);
      } catch {
        // Isolate subscriber callback errors
      }
    });
  };

  const setStreamState = (nextState) => {
    pool.currentState = nextState;
    pool.stateListeners.forEach((cb) => {
      try {
        cb(nextState);
      } catch {
        // Isolate subscriber state callback errors
      }
    });
  };

  pool.handleWindowEvent = (e) => broadcastEvent(e.detail || { type: "LOCAL_MUTATION" }, false);
  pool.handleFocus = () => {
    const now = Date.now();
    if (now - pool.lastFocusNotifyAt < FOCUS_THROTTLE_MS) {
      return;
    }
    pool.lastFocusNotifyAt = now;
    broadcastEvent({ type: "WINDOW_FOCUS" }, false);
  };

  if (typeof window !== "undefined") {
    window.addEventListener(WINDOW_EVENT, pool.handleWindowEvent);
    window.addEventListener("focus", pool.handleFocus);
  }

  if (typeof BroadcastChannel !== "undefined") {
    try {
      pool.channel = new BroadcastChannel(CHANNEL_NAME);
      pool.channel.onmessage = (event) => {
        invalidateBySyncEvent(event.data?.type || "TAB_SYNC");
        broadcastEvent(event.data || { type: "TAB_SYNC" }, false);
      };
    } catch {
      pool.channel = null;
    }
  }

  const connectStream = async (attempt = 0) => {
    const token = getToken();
    if (
      !pool.running ||
      pool.subscribers.size === 0 ||
      !token ||
      typeof fetch !== "function" ||
      typeof AbortController === "undefined"
    ) {
      setStreamState("standby");
      return;
    }

    pool.controller = new AbortController();
    try {
      const response = await fetch(`${API_BASE}${streamPath}`, {
        method: "GET",
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: "text/event-stream"
        },
        signal: pool.controller.signal
      });

      if (response.status === 401 || response.status === 403) {
        setStreamState("standby");
        return;
      }

      if (!response.ok || !response.body) {
        throw new Error(`Stream unavailable (${response.status})`);
      }

      setStreamState("live");
      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = "";

      while (pool.running && pool.subscribers.size > 0) {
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
              broadcastEvent(parsed, true);
            } catch {
              broadcastEvent({ type: "SERVER_UPDATE" }, true);
            }
          } else {
            broadcastEvent({ type: "SERVER_UPDATE" }, true);
          }
        }
      }
    } catch {
      if (!pool.running || pool.subscribers.size === 0) return;
      setStreamState("reconnecting");
      const delayMs = Math.min(30000, 3000 * Math.pow(2, attempt));
      pool.retryTimeoutId = window.setTimeout(() => connectStream(attempt + 1), delayMs);
      return;
    }

    if (pool.running && pool.subscribers.size > 0) {
      setStreamState("reconnecting");
      pool.retryTimeoutId = window.setTimeout(() => connectStream(0), 2000);
    }
  };

  pool.start = () => {
    if (pool.running) return;
    pool.running = true;
    connectStream(0);
  };

  pool.destroy = () => {
    pool.running = false;
    if (pool.retryTimeoutId) clearTimeout(pool.retryTimeoutId);
    pool.controller?.abort();
    pool.channel?.close();
    if (typeof window !== "undefined") {
      window.removeEventListener(WINDOW_EVENT, pool.handleWindowEvent);
      window.removeEventListener("focus", pool.handleFocus);
    }
    streamPools.delete(streamPath);
  };

  streamPools.set(streamPath, pool);
  return pool;
};

export const subscribeOpsSync = (onEvent, onStreamStateChange, streamPath = "/dashboard/stream") => {
  const pool = getOrCreateStreamPool(streamPath);
  if (typeof onEvent === "function") {
    pool.subscribers.add(onEvent);
  }
  if (typeof onStreamStateChange === "function") {
    pool.stateListeners.add(onStreamStateChange);
    onStreamStateChange(pool.currentState);
  }
  pool.start();

  return () => {
    if (typeof onEvent === "function") {
      pool.subscribers.delete(onEvent);
    }
    if (typeof onStreamStateChange === "function") {
      pool.stateListeners.delete(onStreamStateChange);
    }
    if (pool.subscribers.size === 0 && pool.stateListeners.size === 0) {
      pool.destroy();
    }
  };
};
