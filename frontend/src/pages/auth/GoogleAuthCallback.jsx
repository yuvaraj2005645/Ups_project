import { useEffect } from "react";
import { useSearchParams } from "react-router-dom";

export const GoogleAuthCallback = () => {
  const [params] = useSearchParams();
  useEffect(() => {
    const token = params.get("token");
    if (!token) {
      window.location.replace("/login?googleError=account");
      return;
    }
    localStorage.setItem("fleetops_token", token);
    window.location.replace("/");
  }, [params]);

  return <main className="flex min-h-screen items-center justify-center bg-slate-50 text-sm text-slate-600">Signing in with Google...</main>;
};
