import { createContext, useContext, useState, useEffect, useCallback, useMemo } from "react";
import { authService } from "../services/authService";
import { clearApiCache } from "../services/apiCache";

export const AuthContext = createContext(void 0);

const readStoredToken = () =>
  localStorage.getItem("fleetops_token") || sessionStorage.getItem("fleetops_token");

const readStoredUser = () => {
  const savedUser = localStorage.getItem("fleetops_user") || sessionStorage.getItem("fleetops_user");
  if (!savedUser) return null;
  try {
    return JSON.parse(savedUser);
  } catch {
    return null;
  }
};

const getActiveStorage = () => {
  if (sessionStorage.getItem("fleetops_token")) {
    return sessionStorage;
  }
  return localStorage;
};

const clearAllSessionStorage = () => {
  localStorage.removeItem("fleetops_token");
  localStorage.removeItem("fleetops_user");
  sessionStorage.removeItem("fleetops_token");
  sessionStorage.removeItem("fleetops_user");
};

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(readStoredUser);
  const [token, setToken] = useState(readStoredToken);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    let active = true;
    const initAuth = async () => {
      const storedToken = readStoredToken();
      if (storedToken) {
        try {
          const freshUser = await authService.getCurrentUser();
          if (active && freshUser) {
            setUser(freshUser);
            getActiveStorage().setItem("fleetops_user", JSON.stringify(freshUser));
          }
        } catch (error) {
          const status = error?.response?.status;
          if (active && (status === 401 || status === 403)) {
            setToken(null);
            setUser(null);
            clearAllSessionStorage();
          } else {
            console.warn("Failed to refresh user profile:", error);
          }
        }
      }
      if (active) setIsLoading(false);
    };
    initAuth();
    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async (email, password, rememberMe = true, otp) => {
    setIsLoading(true);
    try {
      const payload = otp ? { email, password, otp } : { email, password };
      const res = await authService.login(payload);
      if (res?.twoFactorRequired && !res?.token) {
        return res;
      }
      clearApiCache();
      clearAllSessionStorage();
      const targetStorage = rememberMe ? localStorage : sessionStorage;
      targetStorage.setItem("fleetops_token", res.token);
      targetStorage.setItem("fleetops_user", JSON.stringify(res.user));
      setToken(res.token);
      setUser(res.user);
      return res.user;
    } finally {
      setIsLoading(false);
    }
  }, []);

  const logout = useCallback(() => {
    if (token) {
      authService.logout?.()?.catch(() => {});
    }
    clearApiCache();
    setToken(null);
    setUser(null);
    clearAllSessionStorage();
  }, [token]);

  const updateUser = useCallback((updatedUser) => {
    setUser(updatedUser);
    getActiveStorage().setItem("fleetops_user", JSON.stringify(updatedUser));
  }, []);

  const hasRole = useCallback((role) => {
    if (!user?.role) return false;
    const normalizeRole = (r) =>
      typeof r === "string" ? r.trim().toUpperCase().replace(/^ROLE_/, "") : "";
    const currentRole = normalizeRole(user.role);
    const matchesTarget = (target) => {
      const normalizedTarget = normalizeRole(target);
      if (!normalizedTarget) return false;
      if (currentRole === normalizedTarget) return true;
      return currentRole === "SUPER_ADMIN" && normalizedTarget === "ADMIN";
    };
    if (Array.isArray(role)) {
      return role.some(matchesTarget);
    }
    return matchesTarget(role);
  }, [user?.role]);

  const contextValue = useMemo(
    () => ({
      user,
      token,
      login,
      logout,
      isAuthenticated: !!token && !!user,
      hasRole,
      updateUser,
      isLoading
    }),
    [user, token, login, logout, hasRole, updateUser, isLoading]
  );

  return (
    <AuthContext.Provider value={contextValue}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within an AuthProvider");
  }
  return context;
};
