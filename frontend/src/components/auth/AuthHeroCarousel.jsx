import { useState, useEffect } from "react";
import {
  Package,
  MapPin,
  Activity,
  Users,
  BarChart3,
  Clock,
  Truck,
  CheckCircle2
} from "lucide-react";

export const HERO_SLIDE_INTERVAL_MS = 3000;

/* ─────────────────────────────────────────────────────────
   HERO CAROUSEL SLIDES (Left-Side 3s Autonomous Cycle)
   Operates independently from login authentication & form state.
───────────────────────────────────────────────────────── */
export const HERO_SLIDES = [
  {
    id: "ADMIN",
    title: "Admin",
    eyebrow: "ENTERPRISE CONTROL CENTER",
    headline: "Command Your Entire Logistics Network",
    description:
      "Manage fleet operations, shipments, drivers, routes and enterprise performance from one intelligent platform.",
    footnote: "Full System Authority • 360° Fleet Visibility",
    panelFrom: "#091128",
    panelVia: "#0F2454",
    panelTo: "#132E6B",
    accentFrom: "#1E40AF",
    accentTo: "#2563EB",
    accent: "#2563EB",
    accentLight: "#60A5FA",
    glow: "rgba(37,99,235,0.38)",
    glowSoft: "rgba(96,165,250,0.16)",
    stats: [
      { icon: Package, label: "Active Shipments", value: "Live Sync", badge: "End-to-end tracking" },
      { icon: Truck, label: "Fleet Vehicles", value: "Capacity AI", badge: "Load & readiness" },
      { icon: Users, label: "Total Drivers", value: "Verified", badge: "Crew roster" },
      { icon: BarChart3, label: "On-Time Rate", value: "SLA Alert", badge: "Route compliance" },
    ],
  },
  {
    id: "DISPATCHER",
    title: "Dispatcher",
    eyebrow: "OPERATIONS COMMAND CENTER",
    headline: "Coordinate Every Delivery. Control Every Route.",
    description:
      "Monitor shipments, assign drivers, optimise delivery routes and coordinate logistics operations in real time.",
    footnote: "Real-Time Dispatch • Route Optimisation",
    panelFrom: "#100B2B",
    panelVia: "#23195A",
    panelTo: "#312075",
    accentFrom: "#5B21B6",
    accentTo: "#7C3AED",
    accent: "#7C3AED",
    accentLight: "#C4B5FD",
    glow: "rgba(124,58,237,0.4)",
    glowSoft: "rgba(196,181,253,0.16)",
    stats: [
      { icon: Activity, label: "Active Routes", value: "Live Map", badge: "Real-time telemetry" },
      { icon: Package, label: "Pending Dispatch", value: "Smart Queue", badge: "Priority triage" },
      { icon: MapPin, label: "Delivery Zones", value: "Multi-Hub", badge: "City-wide grid" },
      { icon: Clock, label: "Average Dispatch Time", value: "Optimised", badge: "Rapid assignment" },
    ],
  },
  {
    id: "DRIVER",
    title: "Driver",
    eyebrow: "DRIVER OPERATIONS CENTER",
    headline: "Every Delivery Matters. Every Journey Counts.",
    description:
      "Access assigned shipments, navigate delivery routes, update delivery status and manage your daily operations.",
    footnote: "Smart Navigation • Reliable Deliveries",
    panelFrom: "#031D14",
    panelVia: "#073624",
    panelTo: "#095439",
    accentFrom: "#047857",
    accentTo: "#10B981",
    accent: "#10B981",
    accentLight: "#6EE7B7",
    glow: "rgba(16,185,129,0.38)",
    glowSoft: "rgba(110,231,183,0.16)",
    stats: [
      { icon: Package, label: "Assigned Shipments", value: "Daily List", badge: "Stop sequence" },
      { icon: MapPin, label: "Active Route", value: "GPS Guide", badge: "Turn-by-turn" },
      { icon: CheckCircle2, label: "Completed Deliveries", value: "Digital POD", badge: "Photo & sign-off" },
      { icon: Clock, label: "Delivery Progress", value: "Live Status", badge: "Instant updates" },
    ],
  },
];

const AdminIllustration = ({ accent, accentLight }) => (
  <svg viewBox="0 0 480 300" className="w-full h-auto max-h-56" aria-hidden="true">
    <defs>
      <linearGradient id="adm-truck" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.95" />
        <stop offset="100%" stopColor="#CBD5E1" stopOpacity="0.9" />
      </linearGradient>
      <filter id="adm-shadow">
        <feGaussianBlur in="SourceAlpha" stdDeviation="6" />
        <feOffset dy="4" /><feComponentTransfer><feFuncA type="linear" slope="0.25" /></feComponentTransfer>
        <feMerge><feMergeNode /><feMergeNode in="SourceGraphic" /></feMerge>
      </filter>
    </defs>
    <ellipse cx="240" cy="265" rx="220" ry="18" fill="#000" opacity="0.2" />
    <rect x="30" y="258" width="420" height="10" rx="5" fill={accent} opacity="0.15" />
    {[70, 130, 190, 250, 310, 370].map((x) => (
      <rect key={x} x={x} y="261" width="40" height="4" rx="2" fill="#fff" opacity="0.2" />
    ))}
    {[
      { x: 30, y: 200, w: 40, h: 60 }, { x: 80, y: 180, w: 30, h: 80 }, { x: 120, y: 195, w: 35, h: 65 },
      { x: 360, y: 185, w: 35, h: 75 }, { x: 405, y: 200, w: 30, h: 60 }, { x: 445, y: 175, w: 35, h: 85 }
    ].map((b, i) => (
      <rect key={i} x={b.x} y={b.y} width={b.w} height={b.h} rx="3" fill={accent} opacity="0.14" />
    ))}
    {[
      { x: 38, y: 208 }, { x: 50, y: 208 }, { x: 38, y: 222 }, { x: 50, y: 222 },
      { x: 88, y: 190 }, { x: 98, y: 190 }, { x: 88, y: 204 }, { x: 98, y: 204 }
    ].map((w, i) => (
      <rect key={i} x={w.x} y={w.y} width="8" height="8" rx="1" fill={accentLight} opacity="0.4" />
    ))}
    <path d="M60 250 Q180 210 240 230 Q300 250 420 220"
      fill="none" stroke={accentLight} strokeWidth="2" strokeDasharray="8 5" opacity="0.55" />
    <g filter="url(#adm-shadow)" transform="translate(148,165)">
      <rect x="0" y="10" width="140" height="68" rx="5" fill="url(#adm-truck)" />
      <rect x="4" y="18" width="132" height="48" rx="3" fill="#E0ECFB" opacity="0.7" />
      {[26, 36, 46, 56].map((y) => (
        <line key={y} x1="10" y1={y} x2="130" y2={y} stroke="#B0C8E4" strokeWidth="1.5" opacity="0.7" />
      ))}
      <path d="M140 28 L140 78 L184 78 L184 56 Q183 28 165 28 Z" fill={accent} opacity="0.95" />
      <path d="M143 32 L143 52 L180 52 L180 48 Q178 32 165 32 Z" fill="#C7E5FF" opacity="0.85" />
      <rect x="-2" y="78" width="188" height="6" rx="3" fill="#94A3B8" opacity="0.5" />
      <circle cx="30" cy="88" r="14" fill="#1E293B" /><circle cx="30" cy="88" r="7" fill="#94A3B8" />
      <circle cx="156" cy="88" r="14" fill="#1E293B" /><circle cx="156" cy="88" r="7" fill="#94A3B8" />
    </g>
    <g transform="translate(390,40)">
      <circle r="22" fill={accent} opacity="0.18" />
      <circle r="16" fill={accent} opacity="0.28" />
      <path d="M0-10 L8 0 L0 10 L-8 0 Z" fill={accentLight} opacity="0.9" />
    </g>
    <g transform="translate(410,210)">
      <path d="M0-14 Q10-14 10 0 Q10 10 0 20 Q-10 10 -10 0 Q-10-14 0-14 Z" fill={accentLight} opacity="0.85" />
      <circle cy="-2" r="5" fill="#fff" opacity="0.75" />
    </g>
    <g transform="translate(32,52)">
      <rect width="126" height="52" rx="10" fill="#fff" opacity="0.08" />
      <rect width="126" height="52" rx="10" fill="none" stroke={accentLight} strokeOpacity="0.25" strokeWidth="1" />
      <text x="10" y="20" fill={accentLight} fontSize="9" opacity="0.8" fontFamily="Inter,sans-serif">FLEET STATUS</text>
      <text x="10" y="38" fill="#fff" fontSize="13" fontWeight="700" fontFamily="Inter,sans-serif">Live Telemetry</text>
    </g>
    <g transform="translate(314,30)">
      <rect width="122" height="52" rx="10" fill="#fff" opacity="0.08" />
      <rect width="122" height="52" rx="10" fill="none" stroke={accentLight} strokeOpacity="0.25" strokeWidth="1" />
      <text x="10" y="20" fill={accentLight} fontSize="9" opacity="0.8" fontFamily="Inter,sans-serif">NETWORK VIEW</text>
      <text x="10" y="38" fill="#fff" fontSize="13" fontWeight="700" fontFamily="Inter,sans-serif">SLA Monitored</text>
    </g>
    {[[70, 230], [320, 240], [400, 235]].map(([cx, cy], i) => (
      <circle key={i} cx={cx} cy={cy} r="5" fill={accentLight} opacity="0.55" />
    ))}
  </svg>
);

const DispatcherIllustration = ({ accent, accentLight }) => (
  <svg viewBox="0 0 480 300" className="w-full h-auto max-h-56" aria-hidden="true">
    {[0, 1, 2, 3, 4, 5].map((i) => (
      <line key={`h${i}`} x1="30" y1={60 + i * 40} x2="450" y2={60 + i * 40}
        stroke={accentLight} strokeWidth="0.5" opacity="0.12" />
    ))}
    {[0, 1, 2, 3, 4, 5, 6, 7, 8, 9].map((i) => (
      <line key={`v${i}`} x1={30 + i * 47} y1="40" x2={30 + i * 47} y2="280"
        stroke={accentLight} strokeWidth="0.5" opacity="0.12" />
    ))}
    <path d="M80 240 Q140 200 200 210 Q260 220 320 180 Q370 155 420 165"
      fill="none" stroke={accentLight} strokeWidth="2.5" strokeDasharray="6 4" opacity="0.55" />
    <path d="M80 240 Q160 170 240 160 Q310 150 380 120"
      fill="none" stroke={accent} strokeWidth="2" strokeDasharray="4 6" opacity="0.45" />
    <rect x="140" y="60" width="200" height="130" rx="12" fill="#fff" opacity="0.06" />
    <rect x="140" y="60" width="200" height="130" rx="12" fill="none" stroke={accentLight} strokeWidth="1" strokeOpacity="0.28" />
    <rect x="140" y="60" width="200" height="22" rx="12" fill={accent} opacity="0.32" />
    <circle cx="155" cy="71" r="4" fill="#fff" opacity="0.4" />
    <circle cx="168" cy="71" r="4" fill="#fff" opacity="0.3" />
    <circle cx="181" cy="71" r="4" fill="#fff" opacity="0.2" />
    {[{ h: 40, x: 160 }, { h: 60, x: 185 }, { h: 35, x: 210 }, { h: 70, x: 235 }, { h: 50, x: 260 }, { h: 65, x: 285 }, { h: 45, x: 310 }].map((b, i) => (
      <rect key={i} x={b.x} y={170 - b.h} width="16" height={b.h} rx="3"
        fill={i % 2 === 0 ? accent : accentLight} opacity="0.55" />
    ))}
    {[[80, 240], [200, 210], [320, 180], [420, 165], [240, 160]].map(([cx, cy], i) => (
      <g key={i} transform={`translate(${cx},${cy})`}>
        <path d="M0-10 Q7-10 7 0 Q7 8 0 16 Q-7 8 -7 0 Q-7-10 0-10 Z"
          fill={i === 0 ? accentLight : accent} opacity={0.75 + i * 0.05} />
        <circle cy="-2" r="3.5" fill="#fff" opacity="0.85" />
      </g>
    ))}
    <g transform="translate(28,55)">
      <rect width="100" height="54" rx="10" fill="#fff" opacity="0.08" />
      <rect width="100" height="54" rx="10" fill="none" stroke={accentLight} strokeOpacity="0.24" strokeWidth="1" />
      <text x="10" y="20" fill={accentLight} fontSize="8" opacity="0.8" fontFamily="Inter,sans-serif">DISPATCH DESK</text>
      <text x="10" y="38" fill="#fff" fontSize="13" fontWeight="700" fontFamily="Inter,sans-serif">Route Sync</text>
    </g>
    <g transform="translate(352,220)">
      <rect width="108" height="54" rx="10" fill="#fff" opacity="0.08" />
      <rect width="108" height="54" rx="10" fill="none" stroke={accentLight} strokeOpacity="0.24" strokeWidth="1" />
      <text x="10" y="20" fill={accentLight} fontSize="8" opacity="0.8" fontFamily="Inter,sans-serif">ASSIGNMENTS</text>
      <text x="10" y="38" fill="#fff" fontSize="13" fontWeight="700" fontFamily="Inter,sans-serif">Queue Ready</text>
    </g>
    <circle cx="240" cy="160" r="18" fill={accent} opacity="0.14" />
    <circle cx="240" cy="160" r="10" fill={accent} opacity="0.32" />
    <circle cx="240" cy="160" r="5" fill={accentLight} opacity="0.95" />
  </svg>
);

const DriverIllustration = ({ accent, accentLight }) => (
  <svg viewBox="0 0 480 300" className="w-full h-auto max-h-56" aria-hidden="true">
    <defs>
      <linearGradient id="drv-road" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" stopColor="#1A2E1A" stopOpacity="0" />
        <stop offset="100%" stopColor="#071A10" stopOpacity="0.85" />
      </linearGradient>
      <linearGradient id="drv-truck" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.95" />
        <stop offset="100%" stopColor="#D1FAE5" stopOpacity="0.9" />
      </linearGradient>
    </defs>
    <rect x="0" y="210" width="480" height="90" fill="url(#drv-road)" />
    <rect x="0" y="210" width="480" height="6" rx="3" fill={accent} opacity="0.22" />
    {[40, 100, 160, 220, 280, 340, 400].map((x) => (
      <rect key={x} x={x} y="254" width="45" height="5" rx="2" fill="#fff" opacity="0.16" />
    ))}
    {[[50, 180], [90, 170], [130, 185], [340, 172], [380, 183], [420, 170]].map(([x, y], i) => (
      <g key={i} transform={`translate(${x},${y})`}>
        <rect x="-3" y="0" width="6" height="30" rx="2" fill="#166534" opacity="0.5" />
        <circle cy="-10" r="14" fill="#15803D" opacity="0.4" />
      </g>
    ))}
    <g transform="translate(130,130)">
      <rect x="0" y="8" width="150" height="72" rx="6" fill="url(#drv-truck)" />
      <rect x="5" y="16" width="140" height="52" rx="3" fill="#D1FAE5" opacity="0.5" />
      {[26, 36, 46, 56].map((y) => (
        <line key={y} x1="10" y1={y} x2="140" y2={y} stroke="#6EE7B7" strokeWidth="1.5" opacity="0.6" />
      ))}
      <rect x="30" y="28" width="80" height="20" rx="4" fill={accent} opacity="0.35" />
      <text x="70" y="42" fill="#fff" fontSize="9" fontWeight="700" textAnchor="middle" fontFamily="Inter,sans-serif">
        FLEETOPS
      </text>
      <path d="M150 22 L150 80 L200 80 L200 54 Q199 22 180 22 Z" fill={accent} opacity="0.92" />
      <path d="M154 26 L154 50 L196 50 L196 46 Q194 26 180 26 Z" fill="#A7F3D0" opacity="0.85" />
      <rect x="195" y="58" width="8" height="6" rx="2" fill="#FCD34D" opacity="0.9" />
      <rect x="-3" y="80" width="206" height="6" rx="3" fill="#6B7280" opacity="0.5" />
      <circle cx="35" cy="93" r="16" fill="#111827" /><circle cx="35" cy="93" r="8" fill="#6B7280" />
      <circle cx="35" cy="93" r="4" fill="#D1FAE5" opacity="0.5" />
      <circle cx="168" cy="93" r="16" fill="#111827" /><circle cx="168" cy="93" r="8" fill="#6B7280" />
      <circle cx="168" cy="93" r="4" fill="#D1FAE5" opacity="0.5" />
    </g>
    <path d="M50 215 Q180 200 240 215 Q320 230 440 210"
      fill="none" stroke={accentLight} strokeWidth="2" strokeDasharray="8 5" opacity="0.45" />
    <g transform="translate(400,145)">
      <path d="M0-16 Q12-16 12 0 Q12 12 0 24 Q-12 12 -12 0 Q-12-16 0-16Z" fill={accentLight} opacity="0.9" />
      <circle cy="-2" r="6" fill="#fff" opacity="0.85" />
    </g>
    <g transform="translate(32,45)">
      <rect width="122" height="58" rx="10" fill="#fff" opacity="0.08" />
      <rect width="122" height="58" rx="10" fill="none" stroke={accentLight} strokeOpacity="0.25" strokeWidth="1" />
      <text x="10" y="20" fill={accentLight} fontSize="9" opacity="0.8" fontFamily="Inter,sans-serif">STOP PROGRESS</text>
      <text x="10" y="38" fill="#fff" fontSize="13" fontWeight="700" fontFamily="Inter,sans-serif">In Progress</text>
      <rect x="10" y="46" width="102" height="5" rx="2.5" fill="#fff" opacity="0.12" />
      <rect x="10" y="46" width="68" height="5" rx="2.5" fill={accentLight} opacity="0.75" />
    </g>
    <g transform="translate(336,42)">
      <rect width="114" height="55" rx="10" fill="#fff" opacity="0.08" />
      <rect width="114" height="55" rx="10" fill="none" stroke={accentLight} strokeOpacity="0.25" strokeWidth="1" />
      <text x="10" y="20" fill={accentLight} fontSize="9" opacity="0.8" fontFamily="Inter,sans-serif">NAVIGATION</text>
      <text x="10" y="38" fill="#fff" fontSize="13" fontWeight="700" fontFamily="Inter,sans-serif">Route Active</text>
    </g>
  </svg>
);

const ILLUSTRATIONS = {
  ADMIN: AdminIllustration,
  DISPATCHER: DispatcherIllustration,
  DRIVER: DriverIllustration,
};

const RouteDots = ({ accent }) => (
  <svg className="hero-bg-drift absolute inset-0 w-full h-full pointer-events-none" aria-hidden="true">
    {Array.from({ length: 12 }, (_, row) =>
      Array.from({ length: 8 }, (_, col) => (
        <circle
          key={`${row}-${col}`}
          cx={`${8 + col * 12.5}%`}
          cy={`${6 + row * 9}%`}
          r="1"
          fill={accent}
          opacity="0.08"
        />
      ))
    )}
    <line x1="0%" y1="30%" x2="60%" y2="100%" stroke={accent} strokeWidth="1" opacity="0.09" />
    <line x1="40%" y1="0%" x2="100%" y2="70%" stroke={accent} strokeWidth="1" opacity="0.07" />
  </svg>
);

export const AuthHeroCarousel = () => {
  const [activeHeroSlide, setActiveHeroSlide] = useState(0);
  const [carouselResetTick, setCarouselResetTick] = useState(0);
  const [isPageVisible, setIsPageVisible] = useState(
    () => (typeof document === "undefined" ? true : !document.hidden)
  );

  const heroSlide = HERO_SLIDES[activeHeroSlide] || HERO_SLIDES[0];
  const HeroIllustration = ILLUSTRATIONS[heroSlide.id] || AdminIllustration;

  useEffect(() => {
    if (typeof document === "undefined") return undefined;
    const handleVisibilityChange = () => {
      setIsPageVisible(!document.hidden);
    };
    document.addEventListener("visibilitychange", handleVisibilityChange);
    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
    };
  }, []);

  useEffect(() => {
    if (!isPageVisible) return undefined;
    const timer = setInterval(() => {
      setActiveHeroSlide((prev) => (prev + 1) % HERO_SLIDES.length);
    }, HERO_SLIDE_INTERVAL_MS);
    return () => clearInterval(timer);
  }, [isPageVisible, carouselResetTick]);

  const handleSelectHeroSlide = (index) => {
    if (index === activeHeroSlide) return;
    setActiveHeroSlide(index);
    setCarouselResetTick((prev) => prev + 1);
  };

  return (
    <section
      aria-roledescription="carousel"
      aria-label="FleetOps role showcase"
      data-testid="hero-carousel-panel"
      data-active-slide={heroSlide.id}
      className="login-left-panel flex flex-col relative overflow-hidden"
      style={{ backgroundColor: heroSlide.panelFrom }}
    >
      {HERO_SLIDES.map((slide, idx) => {
        const isCurrent = idx === activeHeroSlide;
        return (
          <div
            key={slide.id}
            aria-hidden="true"
            className="hero-bg-layer absolute inset-0 pointer-events-none"
            style={{
              opacity: isCurrent ? 1 : 0,
              background: `linear-gradient(145deg, ${slide.panelFrom} 0%, ${slide.panelVia} 55%, ${slide.panelTo} 100%)`,
            }}
          >
            <div
              className="absolute inset-0"
              style={{
                background: `radial-gradient(ellipse at 30% 50%, ${slide.glow} 0%, transparent 65%)`,
              }}
            />
            <div
              className="absolute inset-0"
              style={{
                background: `radial-gradient(ellipse at 72% 22%, ${slide.glowSoft} 0%, transparent 60%)`,
              }}
            />
          </div>
        );
      })}

      <RouteDots accent={heroSlide.accentLight} />

      <div className="sr-only" aria-live="polite">
        Showing {heroSlide.title} slide: {heroSlide.headline}
      </div>

      <div className="login-left-content relative z-10 flex flex-col h-full">
        <div className="login-brand-lockup flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div
              className="login-brand-logo hero-accent-transition w-11 h-11 rounded-2xl flex items-center justify-center font-black text-white text-lg shadow-lg shrink-0"
              style={{
                background: `linear-gradient(135deg, ${heroSlide.accentFrom}, ${heroSlide.accentTo})`,
              }}
            >
              FO
            </div>
            <div className="min-w-0">
              <div className="text-white font-bold text-xl tracking-tight">FleetOps</div>
              <div
                className="hero-accent-transition text-xs font-semibold tracking-widest uppercase truncate"
                style={{ color: heroSlide.accentLight, opacity: 0.85 }}
              >
                Enterprise Logistics
              </div>
            </div>
          </div>

          <span
            className="hero-accent-transition px-2.5 py-1 rounded-full text-[10px] font-bold uppercase tracking-wider border shrink-0 whitespace-nowrap"
            style={{
              color: heroSlide.accentLight,
              background: `${heroSlide.accent}24`,
              borderColor: `${heroSlide.accentLight}35`,
            }}
          >
            {heroSlide.title} View
          </span>
        </div>

        <div
          key={heroSlide.id}
          data-testid="hero-slide-content"
          className="login-brand-main flex-1 flex flex-col justify-center"
        >
          <div>
            <p
              className="hero-anim-eyebrow login-eyebrow text-xs font-bold tracking-widest uppercase mb-3"
              style={{ color: heroSlide.accentLight }}
            >
              {heroSlide.eyebrow}
            </p>
            <h1
              className="hero-anim-heading text-white font-extrabold leading-tight mb-4"
              style={{ letterSpacing: "-0.03em" }}
            >
              {heroSlide.headline}
            </h1>
            <p
              className="hero-anim-description login-description text-sm leading-relaxed max-w-sm"
              style={{ color: heroSlide.accentLight }}
            >
              {heroSlide.description}
            </p>
          </div>

          <div className="hero-anim-illustration login-illustration w-full">
            <HeroIllustration accent={heroSlide.accent} accentLight={heroSlide.accentLight} />
          </div>

          <div className="login-stats grid grid-cols-1 min-[360px]:grid-cols-2 gap-2.5">
            {heroSlide.stats.map((stat, idx) => {
              const Icon = stat.icon;
              return (
                <div
                  key={`${heroSlide.id}-${stat.label}`}
                  className={`login-stat-card hero-anim-stat hero-stat-stagger-${idx} rounded-2xl flex items-start gap-3`}
                  style={{
                    background: "rgba(255,255,255,0.06)",
                    border: `1px solid ${heroSlide.accentLight}28`,
                    backdropFilter: "blur(8px)",
                  }}
                >
                  <div
                    className="mt-0.5 shrink-0 w-7 h-7 rounded-lg flex items-center justify-center"
                    style={{ background: `${heroSlide.accent}35` }}
                  >
                    <Icon className="w-3.5 h-3.5" style={{ color: heroSlide.accentLight }} />
                  </div>
                  <div className="min-w-0">
                    <div
                      className="text-xs font-medium truncate"
                      style={{ color: heroSlide.accentLight, opacity: 0.78 }}
                    >
                      {stat.label}
                    </div>
                    <div className="text-sm font-bold text-white leading-tight truncate">{stat.value}</div>
                    <div className="text-xs truncate" style={{ color: heroSlide.accentLight, opacity: 0.85 }}>
                      {stat.badge}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="login-brand-footer flex items-center justify-between gap-3 mt-auto">
          <div className="flex items-center gap-2 min-w-0">
            <span
              className="w-2 h-2 rounded-full animate-pulse shrink-0 hero-accent-transition"
              style={{ background: heroSlide.accentLight }}
            />
            <span
              className="hero-anim-description text-xs truncate"
              style={{ color: heroSlide.accentLight, opacity: 0.78 }}
            >
              {heroSlide.footnote}
            </span>
          </div>

          <div
            role="tablist"
            aria-label="Select showcase slide"
            className="hero-carousel-dots flex items-center gap-1 shrink-0"
          >
            {HERO_SLIDES.map((slide, idx) => {
              const isSelected = idx === activeHeroSlide;
              return (
                <button
                  key={slide.id}
                  type="button"
                  role="tab"
                  data-testid={`hero-indicator-${slide.id}`}
                  aria-selected={isSelected}
                  aria-label={`Show ${slide.title} slide`}
                  onClick={() => handleSelectHeroSlide(idx)}
                  className="p-1.5 rounded-full focus:outline-none focus-visible:ring-2 focus-visible:ring-white/70"
                >
                  <span
                    className={`hero-dot-btn block rounded-full transition-all duration-300 ${
                      isSelected ? "w-6 h-2" : "w-2 h-2 opacity-45 hover:opacity-80"
                    }`}
                    style={{
                      backgroundColor: isSelected ? heroSlide.accentLight : "#FFFFFF",
                    }}
                  />
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
};
