import { Suspense, useEffect, useMemo, useState } from "react";
import { NavLink, Outlet, useNavigate, useLocation } from "react-router-dom";
import {
  LayoutDashboard,
  Package,
  Truck,
  Users,
  Map,
  UserCheck,
  Warehouse,
  PackageCheck,
  Shield,
  ClipboardList,
  Bell,
  Settings,
  User,
  LogOut,
  Menu,
  X,
  ChevronDown,
  PanelLeftOpen,
  PanelLeftClose,
  CircleHelp,
  Compass
} from "lucide-react";
import { useAuth } from "../contexts/AuthContext";
import { useNotifications } from "../hooks/useNotifications";
import { HelpModal } from "../components/help/HelpModal";
import { FirstTimeOnboarding } from "../components/help/FirstTimeOnboarding";
import { LoadingSpinner } from "../components/LoadingSpinner";
import { prefetchRoute, prefetchPortalModules } from "../utils/routePrefetch";

export const AdminLayout = () => {
  const { user, logout, hasRole } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const { unreadCount } = useNotifications();
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);
  const [isTabletSidebarExpanded, setIsTabletSidebarExpanded] = useState(false);
  const [isUserDropdownOpen, setIsUserDropdownOpen] = useState(false);
  const [isHelpOpen, setIsHelpOpen] = useState(false);
  const [helpTopicId, setHelpTopicId] = useState(null);
  const [isOnboardingOpen, setIsOnboardingOpen] = useState(false);

  const isAdmin = hasRole ? hasRole("ADMIN") : user?.role === "ADMIN" || user?.role === "SUPER_ADMIN";

  useEffect(() => {
    const normalizedRole =
      typeof user?.role === "string"
        ? user.role.trim().toUpperCase().replace(/^ROLE_/, "")
        : "";
    if (
      user &&
      user.onboardingCompleted === false &&
      (normalizedRole === "ADMIN" || normalizedRole === "SUPER_ADMIN" || normalizedRole === "DISPATCHER")
    ) {
      setIsOnboardingOpen(true);
    }
  }, [user]);

  useEffect(() => {
    const handleOpenHelp = (event) => {
      setHelpTopicId(event?.detail?.topicId || null);
      setIsHelpOpen(true);
    };
    window.addEventListener("fleetops:open-help", handleOpenHelp);
    return () => window.removeEventListener("fleetops:open-help", handleOpenHelp);
  }, []);

  useEffect(() => {
    const handleKeyDown = (e) => {
      if (e.key === "Escape") {
        setIsMobileMenuOpen(false);
        setIsTabletSidebarExpanded(false);
        setIsUserDropdownOpen(false);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, []);

  useEffect(() => {
    setIsMobileMenuOpen(false);
    setIsTabletSidebarExpanded(false);
    setIsUserDropdownOpen(false);
  }, [location.pathname]);

  useEffect(() => prefetchPortalModules("admin"), []);

  const navItems = useMemo(() => [
    { label: "Dashboard", path: "/dashboard", icon: LayoutDashboard },
    { label: "Assign Shipments", path: "/assign-shipments", icon: Compass },
    { label: "Shipments", path: "/shipments", icon: Package },
    { label: "Fleet Management", path: "/fleet", icon: Truck },
    { label: "Drivers", path: "/drivers", icon: Users },
    { label: "Route Management", path: "/routes", icon: Map },
    { label: "Customers", path: "/customers", icon: UserCheck },
    { label: "Warehouses", path: "/warehouses", icon: Warehouse },
    { label: "Deliveries", path: "/deliveries", icon: PackageCheck },
    ...(isAdmin
      ? [
          { label: "User Management", path: "/users", icon: Shield },
          { label: "Activity & Audit", path: "/audit-logs", icon: ClipboardList }
        ]
      : []),
    { label: "Notifications", path: "/notifications", icon: Bell, badge: unreadCount },
    ...(isAdmin ? [{ label: "Settings", path: "/settings", icon: Settings }] : []),
    { label: "My Profile", path: "/profile", icon: User }
  ], [isAdmin, unreadCount]);

  const handleLogout = () => {
    logout();
    navigate("/login");
  };

  const getPageTitle = () => {
    const path = location.pathname;
    const item = navItems.find(
      (n) => n.path === path || (n.path !== "/dashboard" && path.startsWith(n.path))
    );
    return item ? item.label : "FleetOps";
  };

  const showFullSidebarLabels = isMobileMenuOpen || isTabletSidebarExpanded;

  return (
    /* ── Root shell: dynamic viewport height, zero page-level horizontal scroll ── */
    <div className="h-[100dvh] w-full overflow-hidden bg-[#F8FAFC] flex">
      {/* ════════════════════════════════════════════
          RESPONSIVE SIDEBAR
          - Mobile (<768px): slide-in drawer
          - Tablet (768px-1279px): compact icon rail (expandable)
          - Desktop (>=1280px): full w-64 fixed navy sidebar
      ════════════════════════════════════════════ */}
      <aside
        aria-label="Primary navigation"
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
            <div className="w-9 h-9 rounded-xl bg-gradient-to-tr from-primary to-blue-400 flex items-center justify-center font-extrabold text-white text-lg shadow-md shadow-blue-500/20 shrink-0">
              FO
            </div>
            <div className={`${showFullSidebarLabels ? "block" : "md:hidden xl:block"} min-w-0`}>
              <span className="font-bold text-lg tracking-wide text-white block truncate">FleetOps</span>
              <span className="block text-[10px] text-blue-400 uppercase tracking-widest font-semibold truncate">
                Enterprise Logistics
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
            const isActive =
              location.pathname === item.path ||
              (item.path !== "/dashboard" && location.pathname.startsWith(item.path));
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
                    ? "bg-primary text-white shadow-sm shadow-blue-500/30"
                    : "text-slate-400 hover:text-slate-100 hover:bg-slate-800/60"
                }`}
              >
                <div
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
                </div>
                {item.badge !== undefined && item.badge > 0 && (
                  <span
                    className={`px-1.5 py-0.5 text-[10px] font-bold rounded-full shrink-0 ${
                      showFullSidebarLabels
                        ? ""
                        : "md:absolute md:top-1.5 md:right-2.5 md:px-1 xl:static xl:px-1.5"
                    } ${isActive ? "bg-white text-primary" : "bg-rose-500 text-white"}`}
                  >
                    {item.badge > 99 ? "99+" : item.badge}
                  </span>
                )}
              </NavLink>
            );
          })}
        </nav>

        {/* Tablet quick expand control when collapsed */}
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

        {/* Bottom User / Sign-Out Section */}
        <div className="shrink-0 p-3 border-t border-slate-800/80 bg-slate-900/40">
          <div
            className={`flex items-center ${
              showFullSidebarLabels
                ? "justify-between gap-2"
                : "justify-between md:flex-col md:gap-2 xl:flex-row xl:justify-between"
            }`}
          >
            <div className="flex items-center space-x-3 min-w-0">
              <div className="w-9 h-9 rounded-xl bg-slate-800 border border-slate-700 flex items-center justify-center text-sm font-semibold text-white shrink-0 overflow-hidden">
                {user?.profilePicture ? (
                  <img src={user.profilePicture} alt={user.name || "User"} className="w-full h-full object-cover" />
                ) : user?.name ? (
                  user.name.charAt(0).toUpperCase()
                ) : (
                  "U"
                )}
              </div>
              <div
                className={`min-w-0 flex-1 ${
                  showFullSidebarLabels ? "block" : "block md:hidden xl:block"
                }`}
              >
                <p className="text-sm font-medium text-white truncate">{user?.name || "Administrator"}</p>
                <p className="text-xs text-slate-400 truncate capitalize">
                  {user?.role?.toLowerCase() || "Admin"}
                </p>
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
          <div className="flex items-center space-x-2.5 min-w-0">
            <div className="w-8 h-8 rounded-lg bg-primary flex items-center justify-center font-bold text-white text-sm shrink-0">
              FO
            </div>
            <span className="font-bold text-base tracking-wide text-white truncate">FleetOps</span>
          </div>
          <div className="flex items-center space-x-1 shrink-0">
            <button
              type="button"
              onClick={() => {
                setHelpTopicId(null);
                setIsHelpOpen(true);
              }}
              aria-label="Help & User Guide"
              title="Help & User Guide"
              className="min-w-[44px] min-h-[44px] px-2 flex items-center justify-center gap-1 rounded-lg text-blue-300 hover:text-white hover:bg-slate-800 text-xs font-semibold"
            >
              <CircleHelp className="w-5 h-5 shrink-0" />
              <span className="hidden xs:inline">Guide</span>
            </button>
            <button
              type="button"
              onClick={() => navigate("/notifications")}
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
              onClick={() => navigate("/profile")}
              aria-label="My Profile"
              className="min-w-[44px] min-h-[44px] flex items-center justify-center rounded-lg hover:bg-slate-800"
            >
              <div className="w-7 h-7 rounded-full bg-primary/20 border border-blue-400/30 flex items-center justify-center text-xs font-bold text-white overflow-hidden">
                {user?.profilePicture ? (
                  <img src={user.profilePicture} alt={user.name || "User"} className="w-full h-full object-cover" />
                ) : user?.name ? (
                  user.name.charAt(0).toUpperCase()
                ) : (
                  "U"
                )}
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
            <h1 className="text-lg font-bold text-slate-900 truncate">{getPageTitle()}</h1>
          </div>
          <div className="flex items-center space-x-2 sm:space-x-3 shrink-0">
            {/* Permanent Global Help & User Guide */}
            <button
              type="button"
              onClick={() => {
                setHelpTopicId(null);
                setIsHelpOpen(true);
              }}
              aria-label="Help & User Guide"
              className="inline-flex items-center gap-1.5 px-3 py-2 min-h-[40px] rounded-xl border border-slate-200 bg-slate-50 hover:bg-blue-50 hover:border-blue-200 text-slate-700 hover:text-primary text-xs font-bold transition-colors"
            >
              <CircleHelp className="w-4 h-4 text-primary shrink-0" />
              <span>Help & User Guide</span>
            </button>

            {/* Notifications Bell */}
            <button
              type="button"
              onClick={() => navigate("/notifications")}
              aria-label="Notifications"
              title="Notifications"
              className="relative min-w-[44px] min-h-[44px] flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 transition-colors"
            >
              <Bell className="w-5 h-5" />
              {unreadCount > 0 && (
                <span className="absolute top-2 right-2 w-4 h-4 rounded-full bg-rose-500 text-[10px] font-bold text-white flex items-center justify-center">
                  {unreadCount > 9 ? "9+" : unreadCount}
                </span>
              )}
            </button>

            {/* Profile Dropdown */}
            <div className="relative">
              <button
                type="button"
                onClick={() => setIsUserDropdownOpen(!isUserDropdownOpen)}
                aria-expanded={isUserDropdownOpen}
                aria-haspopup="menu"
                className="flex items-center space-x-2 px-2 py-1.5 min-h-[44px] rounded-xl hover:bg-slate-100 transition-colors"
              >
                <div className="w-8 h-8 rounded-full bg-primary/10 text-primary border border-primary/20 flex items-center justify-center font-bold text-xs overflow-hidden shrink-0">
                  {user?.profilePicture ? (
                    <img src={user.profilePicture} alt={user.name || "User"} className="w-full h-full object-cover" />
                  ) : user?.name ? (
                    user.name.charAt(0).toUpperCase()
                  ) : (
                    "U"
                  )}
                </div>
                <div className="text-left hidden lg:block min-w-0">
                  <p className="text-xs font-semibold text-slate-800 leading-none truncate max-w-[140px]">
                    {user?.name || "Admin User"}
                  </p>
                  <p className="text-[10px] text-slate-500 leading-tight mt-0.5">{user?.role || "ADMIN"}</p>
                </div>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400 shrink-0" />
              </button>

              {isUserDropdownOpen && (
                <>
                  <div
                    className="fixed inset-0 z-30"
                    onClick={() => setIsUserDropdownOpen(false)}
                  />
                  <div
                    role="menu"
                    className="absolute right-0 mt-2 w-52 max-w-[calc(100vw-2rem)] bg-white rounded-xl shadow-xl border border-slate-100 py-1.5 z-40"
                  >
                    <div className="px-4 py-2 border-b border-slate-100">
                      <p className="text-xs font-semibold text-slate-800 truncate">{user?.name}</p>
                      <p className="text-[11px] text-slate-500 truncate">{user?.email}</p>
                    </div>
                    <button
                      type="button"
                      role="menuitem"
                      onClick={() => {
                        setIsUserDropdownOpen(false);
                        navigate("/profile");
                      }}
                      className="w-full px-4 py-2.5 text-left text-xs text-slate-700 hover:bg-slate-50 flex items-center space-x-2"
                    >
                      <User className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                      <span>My Profile</span>
                    </button>
                    {isAdmin && (
                      <button
                        type="button"
                        role="menuitem"
                        onClick={() => {
                          setIsUserDropdownOpen(false);
                          navigate("/settings");
                        }}
                        className="w-full px-4 py-2.5 text-left text-xs text-slate-700 hover:bg-slate-50 flex items-center space-x-2"
                      >
                        <Settings className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                        <span>Settings</span>
                      </button>
                    )}
                    <div className="border-t border-slate-100 my-1" />
                    <button
                      type="button"
                      role="menuitem"
                      onClick={() => {
                        setIsUserDropdownOpen(false);
                        handleLogout();
                      }}
                      className="w-full px-4 py-2.5 text-left text-xs text-rose-600 hover:bg-rose-50 flex items-center space-x-2"
                    >
                      <LogOut className="w-3.5 h-3.5 text-rose-500 shrink-0" />
                      <span>Sign Out</span>
                    </button>
                  </div>
                </>
              )}
            </div>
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

      <HelpModal
        isOpen={isHelpOpen}
        onClose={() => setIsHelpOpen(false)}
        userRole={user?.role}
        initialTopicId={helpTopicId}
        onRestartOnboarding={() => setIsOnboardingOpen(true)}
      />

      <FirstTimeOnboarding
        isOpen={isOnboardingOpen}
        onClose={() => setIsOnboardingOpen(false)}
        user={user}
      />
    </div>
  );
};
