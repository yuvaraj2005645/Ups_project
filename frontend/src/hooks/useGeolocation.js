import { useState, useEffect, useRef, useCallback } from "react";

/**
 * useGeolocation – wraps browser Geolocation watchPosition.
 * Returns { position, error, loading, supported, permissionState, start, stop }
 * position: { lat, lng, accuracy, timestamp, speed, heading }
 */
export const useGeolocation = (options = {}) => {
  const [position, setPosition] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(false);
  const [permissionState, setPermissionState] = useState("prompt");
  const watchIdRef = useRef(null);
  const optionsRef = useRef(options);
  optionsRef.current = options;

  const supported = typeof navigator !== "undefined" && "geolocation" in navigator;

  useEffect(() => {
    if (!supported) {
      setPermissionState("unsupported");
      return undefined;
    }
    let mounted = true;
    let statusObj = null;
    const handlePermChange = () => {
      if (mounted && statusObj) setPermissionState(statusObj.state);
    };
    if (navigator.permissions?.query) {
      navigator.permissions.query({ name: "geolocation" }).then((status) => {
        if (!mounted) return;
        statusObj = status;
        setPermissionState(status.state);
        status.addEventListener?.("change", handlePermChange);
      }).catch(() => {});
    }
    return () => {
      mounted = false;
      statusObj?.removeEventListener?.("change", handlePermChange);
    };
  }, [supported]);

  const stop = useCallback(() => {
    if (watchIdRef.current !== null && supported) {
      navigator.geolocation.clearWatch(watchIdRef.current);
      watchIdRef.current = null;
    }
    setLoading(false);
  }, [supported]);

  const start = useCallback(() => {
    if (!supported) {
      setPermissionState("unsupported");
      setError("Geolocation is not supported by this browser.");
      return;
    }
    if (watchIdRef.current !== null) {
      navigator.geolocation.clearWatch(watchIdRef.current);
      watchIdRef.current = null;
    }
    setLoading(true);
    setError(null);
    watchIdRef.current = navigator.geolocation.watchPosition(
      (pos) => {
        setPermissionState("granted");
        setPosition({
          lat: pos.coords.latitude,
          lng: pos.coords.longitude,
          accuracy: pos.coords.accuracy,
          timestamp: pos.timestamp || Date.now(),
          speed: pos.coords.speed,
          heading: pos.coords.heading,
        });
        setLoading(false);
      },
      (err) => {
        if (err.code === err.PERMISSION_DENIED) {
          setPermissionState("denied");
          setError("Location permission denied. Please allow GPS access in your browser.");
        } else if (err.code === err.POSITION_UNAVAILABLE) {
          setError("Location information is unavailable.");
        } else if (err.code === err.TIMEOUT) {
          setError("Location request timed out.");
        } else {
          setError("An unknown error occurred while retrieving location.");
        }
        setLoading(false);
      },
      {
        enableHighAccuracy: true,
        timeout: 10000,
        maximumAge: 5000,
        ...optionsRef.current,
      }
    );
  }, [supported]);

  // Cleanup on unmount
  useEffect(() => stop, [stop]);

  return { position, error, loading, supported, permissionState, start, stop };
};
