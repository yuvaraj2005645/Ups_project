import { Suspense, useEffect, useMemo, useState } from "react";
import { NavLink, Outlet, useNavigate, useLocation } from "react-router-dom";
import {
  LayoutDashboard,
  Package,
  Map,
  Navigation,
  CheckCircle2,
  FileCheck,
  History,
  Bell,
  User,
  LogOut,
  Menu,
  X,
  Truck,
  PanelLeftOpen,
  PanelLeftClose
} from "lucide-react";
import { useAuth } from "../contexts/AuthContext";
import { useNotifications } from "../hooks/useNotifications";
import { LoadingSpinner } from "../components/LoadingSpinner";
import { prefetchRoute, prefetchPortalModules } from "../utils/routePrefetch";

export const DriverLayout = () => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);
  const [isTabletSidebarExpanded, setIsTabletSidebarExpanded] = useState(false);
  const { unreadCount } = useNotifications();

  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === "Escape") {
        setIsMobileMenuOpen(false);
        setIsTabletSidebarExpanded(false);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, []);

  useEffect(() => {
    setIsMobileMenuOpen(false);
    setIsTabletSidebarExpanded(false);
  }, [location.pathname]);

  useEffect(() => prefetchPortalModules("driver"), []);

  const navItems = useMemo(() => [
    { label: "Driver Dashboard", path: "/driver/dashboard", icon: LayoutDashboard },
    { label: "My Shipments", path: "/driver/shipments", icon: Package },
    { label: "My Route", path: "/driver/route", icon: Map },
    { label: "Route Navigation", path: "/driver/navigate", icon: Navigation },
    { label: "Update Status", path: "/driver/update-status", icon: CheckCircle2 },
    { label: "Proof of Delivery", path: "/driver/pod", icon: FileCheck },
    { label: "Delivery History", path: "/driver/history", icon: History },
    { label: "Notifications", path: "/driver/notifications", icon: Bell, badge: unreadCount },
    { label: "My Profile", path: "/driver/profile", icon: User }
  ], [unreadCount]);

  const handleLogout = () => {
    logout();
    navigate("/login");
  };

  const getPageTitle = () => {
    const path = location.pathname;
    if (path === "/driver/complete-profile") return "Complete Driver Profile";
    if (path === "/driver/deliveries") return "Assigned Deliveries";
    const item = navItems.find(
      (n) => n.path === path || (n.path !== "/driver/dashboard" && path.startsWith(`${n.path}/`))
    );
    return item ? item.label : "Driver Portal";
  };

  const showFullSidebarLabels = isMobileMenuOpen || isTabletSidebarExpanded;

  return (
    /* ── Root shell: dynamic viewport height, zero horizontal page scroll ── */
    <div className="h-[100dvh] w-full overflow-hidden bg-[#F8FAFC] flex">
      {/* ════════════════════════════════════════════
          RESPONSIVE SIDEBAR
          - Mobile (<768px): slide-out drawer
          - Tablet (768px-1279px): compact icon rail (expandable)
          - Desktop (>=1280px): full w-64 fixed navy sidebar
      ════════════════════════════════════════════ */}
      <aside
        aria-label="Driver navigation"
        className={`
          fixed inset-y-0 left-0 z-50
          bg-[#0F172A] flex flex-col
          transition-all duration-300 ease-in-out
          ${isMobileMenuOpen ? "translate-x-0 w-64" : "-translate-x-full w-64"}
          md:translate-x-0
          ${isTabletSidebarExpanded ? "md:w-64 md:shadow-2xl" : "md:w-20"}
          xl:w-64 xl:shadow-none
        `}
      >
        {/* Brand */}
        <div
          className={`flex items-center h-16 border-b border-slate-800/80 shrink-0 ${
            showFullSidebarLabels ? "justify-between px-5" : "justify-between md:justify-center xl:justify-between px-4 xl:px-6"
          }`}
        >
          <div className="flex items-center space-x-3 min-w-0">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-tr from-emerald-600 to-teal-400 flex items-center justify-center font-extrabold text-white text-lg shadow-md shadow-emerald-500/20 shrink-0">
              <Truck className="w-5 h-5" />
            </div>
            <div className={`${showFullSidebarLabels ? "block" : "md:hidden xl:block"} min-w-0`}>
              <span className="font-bold text-lg tracking-wide text-white block truncate">FleetOps</span>
              <span className="block text-[10px] text-emerald-400 uppercase tracking-widest font-semibold truncate">
                Driver Portal
              </span>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setIsMobileMenuOpen(false)}
            aria-label="Close navigation menu"
            className="md:hidden min-w-[44px] min-h-[44px] -mr-2 flex items-center justify-center rounded-lg text-slate-400 hover:text-white hover:bg-slate-800/60"
          >
            <X className="w-5 h-5" />
          </button>

          {isTabletSidebarExpanded && (
            <button
              type="button"
              onClick={() => setIsTabletSidebarExpanded(false)}
              aria-label="Collapse sidebar"
              title="Collapse sidebar"
              className="hidden md:flex xl:hidden min-w-[40px] min-h-[40px] items-center justify-center rounded-lg text-slate-400 hover:text-white hover:bg-slate-800/60"
            >
              <PanelLeftClose className="w-4 h-4" />
            </button>
          )}
        </div>

        {/* Navigation Items */}
        <nav className="flex-1 overflow-y-auto overflow-x-hidden px-3 py-4 space-y-1">
          {navItems.map((item) => {
            const Icon = item.icon;
            const isActive = location.pathname === item.path;
            return (
              <NavLink
                key={item.path}
                to={item.path}
                title={item.label}
                aria-label={item.label}
                onMouseEnter={() => prefetchRoute(item.path)}
                onFocus={() => prefetchRoute(item.path)}
                onClick={() => {
                  setIsMobileMenuOpen(false);
                  setIsTabletSidebarExpanded(false);
                }}
                className={`relative flex items-center min-h-[44px] rounded-xl text-sm font-medium transition-colors ${
                  showFullSidebarLabels
                    ? "justify-between px-3.5 py-2.5"
                    : "justify-between md:justify-center xl:justify-between px-3.5 md:px-0 xl:px-3.5 py-2.5"
                } ${
                  isActive
                    ? "bg-emerald-600 text-white shadow-sm shadow-emerald-600/30"
                    : "text-slate-400 hover:text-slate-100 hover:bg-slate-800/60"
                }`}
              >
                <span
                  className={`flex items-center min-w-0 ${
                    showFullSidebarLabels ? "space-x-3" : "space-x-3 md:space-x-0 xl:space-x-3"
                  }`}
                >
                  <Icon className={`w-4 h-4 shrink-0 ${isActive ? "text-white" : "text-slate-400"}`} />
                  <span
                    className={`truncate ${
                      showFullSidebarLabels ? "inline" : "inline md:hidden xl:inline"
                    }`}
                  >
                    {item.label}
                  </span>
                </span>
                {item.badge > 0 && (
                  <span
                    className={`px-2 py-0.5 text-[10px] font-bold rounded-full bg-rose-500 text-white shrink-0 ${
                      showFullSidebarLabels
                        ? ""
                        : "md:absolute md:top-1.5 md:right-2.5 md:px-1 xl:static xl:px-2"
                    }`}
                  >
                    {item.badge > 99 ? "99+" : item.badge}
                  </span>
                )}
              </NavLink>
            );
          })}
        </nav>

        {/* Tablet expand button */}
        {!isTabletSidebarExpanded && (
          <div className="hidden md:flex xl:hidden justify-center pb-2 px-2 shrink-0">
            <button
              type="button"
              onClick={() => setIsTabletSidebarExpanded(true)}
              aria-label="Expand sidebar"
              title="Expand sidebar"
              className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-xl text-slate-400 hover:text-white hover:bg-slate-800/80 transition-colors"
            >
              <PanelLeftOpen className="w-4 h-4" />
            </button>
          </div>
        )}

        {/* Bottom Driver Profile / Sign-Out */}
        <div className="shrink-0 p-3 border-t border-slate-800/80 bg-slate-900/40">
          <div
            className={`flex items-center ${
              showFullSidebarLabels
                ? "justify-between gap-2"
                : "justify-between md:flex-col md:gap-2 xl:flex-row xl:justify-between"
            }`}
          >
            <div className="flex items-center space-x-3 min-w-0">
              <div className="w-9 h-9 rounded-xl bg-emerald-500/10 text-emerald-400 border border-emerald-500/20 flex items-center justify-center text-sm font-semibold shrink-0">
                {user?.name ? user.name.charAt(0).toUpperCase() : "D"}
              </div>
              <div
                className={`min-w-0 flex-1 ${
                  showFullSidebarLabels ? "block" : "block md:hidden xl:block"
                }`}
              >
                <p className="text-sm font-medium text-white truncate">{user?.name || "Driver"}</p>
                <span className="inline-block px-1.5 py-0.5 text-[10px] bg-emerald-500/20 text-emerald-400 font-semibold rounded">
                  Driver Portal
                </span>
              </div>
            </div>
            <button
              type="button"
              onClick={handleLogout}
              title="Sign Out"
              aria-label="Sign Out"
              className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-lg text-slate-400 hover:text-rose-400 hover:bg-slate-800 transition-colors shrink-0"
            >
              <LogOut className="w-4 h-4" />
            </button>
          </div>
        </div>
      </aside>

      {/* Mobile & Tablet expanded backdrop */}
      {(isMobileMenuOpen || isTabletSidebarExpanded) && (
        <div
          onClick={() => {
            setIsMobileMenuOpen(false);
            setIsTabletSidebarExpanded(false);
          }}
          aria-hidden="true"
          className={`fixed inset-0 z-40 bg-slate-950/60 backdrop-blur-sm ${
            isMobileMenuOpen ? "md:hidden" : "hidden md:block xl:hidden"
          }`}
        />
      )}

      {/* ════════════════════════════════════════════
          RIGHT COLUMN — header + scrollable content
      ════════════════════════════════════════════ */}
      <div className="flex flex-col flex-1 min-w-0 md:pl-20 xl:pl-64 transition-[padding] duration-300">
        {/* Mobile top bar */}
        <div className="md:hidden flex items-center justify-between bg-[#0F172A] px-3 py-2 text-white border-b border-slate-800 shrink-0">
          <div className="flex items-center space-x-2 min-w-0">
            <div className="w-8 h-8 rounded-lg bg-emerald-600 flex items-center justify-center font-bold text-white text-base shrink-0">
              <Truck className="w-4 h-4" />
            </div>
            <div className="min-w-0">
              <span className="font-bold text-base tracking-wide text-white block leading-tight truncate">
                FleetOps
              </span>
              <span className="block text-[10px] text-emerald-400 font-medium leading-tight">
                Driver Portal
              </span>
            </div>
          </div>
          <div className="flex items-center space-x-1 shrink-0">
            <button
              type="button"
              onClick={() => navigate("/driver/notifications")}
              aria-label="Notifications"
              className="relative min-w-[44px] min-h-[44px] flex items-center justify-center rounded-lg text-slate-300 hover:text-white hover:bg-slate-800"
            >
              <Bell className="w-5 h-5" />
              {unreadCount > 0 && (
                <span className="absolute top-2.5 right-2.5 w-2 h-2 rounded-full bg-rose-500 animate-pulse" />
              )}
            </button>
            <button
              type="button"
              onClick={() => navigate("/driver/profile")}
              aria-label="My Profile"
              className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-lg hover:bg-slate-800"
            >
              <div className="w-7 h-7 rounded-full bg-emerald-500/20 border border-emerald-400/30 flex items-center justify-center text-xs font-bold text-emerald-300">
                {user?.name ? user.name.charAt(0).toUpperCase() : "D"}
              </div>
            </button>
            <button
              type="button"
              onClick={() => setIsMobileMenuOpen(!isMobileMenuOpen)}
              aria-label={isMobileMenuOpen ? "Close navigation menu" : "Open navigation menu"}
              aria-expanded={isMobileMenuOpen}
              className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-lg text-slate-300 hover:text-white hover:bg-slate-800"
            >
              {isMobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
            </button>
          </div>
        </div>

        {/* Fixed top header — tablet & desktop */}
        <header className="hidden md:flex h-16 bg-white border-b border-slate-200/80 items-center justify-between px-4 lg:px-8 shrink-0 shadow-sm/50 z-30">
          <div className="flex items-center space-x-3 min-w-0">
            <button
              type="button"
              onClick={() => setIsTabletSidebarExpanded((prev) => !prev)}
              aria-label={isTabletSidebarExpanded ? "Collapse sidebar" : "Expand sidebar"}
              className="xl:hidden min-w-[40px] min-h-[40px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 transition-colors shrink-0"
            >
              {isTabletSidebarExpanded ? <PanelLeftClose className="w-5 h-5" /> : <PanelLeftOpen className="w-5 h-5" />}
            </button>
            <span className="text-xs font-semibold px-2.5 py-1 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200 shrink-0">
              ● Driver Session Active
            </span>
            <span className="text-sm font-medium text-slate-500 truncate">
              Welcome, {user?.name || "Driver"}
            </span>
          </div>
          <div className="flex items-center space-x-2 shrink-0">
            <button
              type="button"
              onClick={() => navigate("/driver/notifications")}
              aria-label="Notifications"
              title="Notifications"
              className="relative min-w-[44px] min-h-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:text-slate-900 hover:bg-slate-100 transition-colors"
            >
              <Bell className="w-4 h-4" />
              {unreadCount > 0 && (
                <span className="absolute top-1.5 right-1.5 min-w-[16px] h-4 px-1 flex items-center justify-center rounded-full bg-rose-500 text-white text-[10px] font-bold">
                  {unreadCount > 99 ? "99+" : unreadCount}
                </span>
              )}
            </button>
            <button
              type="button"
              onClick={handleLogout}
              className="flex items-center space-x-2 min-h-[40px] text-xs font-semibold text-rose-600 hover:text-rose-700 bg-rose-50 hover:bg-rose-100 px-3 py-2 rounded-lg transition-colors"
            >
              <LogOut className="w-3.5 h-3.5" />
              <span>Sign Out</span>
            </button>
          </div>
        </header>

        {/* Mobile page title bar */}
        <div className="md:hidden px-4 py-2 bg-white border-b border-slate-200/80 shrink-0">
          <h1 className="text-base font-bold text-slate-900 truncate">{getPageTitle()}</h1>
        </div>

        {/* ── Scrollable main content (locks scroll when mobile drawer open) ── */}
        <main
          className={`flex-1 overflow-x-hidden p-3.5 sm:p-6 xl:p-8 ${
            isMobileMenuOpen ? "overflow-hidden" : "overflow-y-auto"
          }`}
        >
          <Suspense fallback={<div className="py-12"><LoadingSpinner message="Loading page..." /></div>}>
            <Outlet />
          </Suspense>
        </main>
      </div>
    </div>
  );
};
