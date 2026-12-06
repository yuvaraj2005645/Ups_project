import { Outlet } from "react-router-dom";

/**
 * AuthLayout — scrollable full-viewport shell for auth screens.
 * Ensures split-screen and standalone auth flows (Forgot / Reset Password)
 * scroll cleanly on short mobile viewports and when keyboards open.
 */
export const AuthLayout = () => (
  <div className="h-[100dvh] w-full overflow-y-auto overflow-x-hidden bg-[#f8fafc]">
    <Outlet />
  </div>
);
