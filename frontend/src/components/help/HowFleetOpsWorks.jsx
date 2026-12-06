import { Link } from "react-router-dom";
import {
  ArrowRight,
  BookOpen,
  Compass,
  Map,
  Package,
  PackageCheck,
  ShieldCheck,
  Truck,
  Users
} from "lucide-react";
import { openFleetOpsHelp } from "./ContextualHelpButton";

export const HowFleetOpsWorks = ({ overview, isAdmin = false }) => {
  const activeShipments = Number(overview?.allTimeActiveShipments ?? overview?.activeShipments ?? 0);
  const totalShipments = Number(overview?.allTimeTotalShipments ?? overview?.totalShipments ?? 0);
  const deliveredShipments = Number(overview?.allTimeDeliveredShipments ?? overview?.deliveredShipments ?? 0);
  const activeRoutes = Number(overview?.activeRoutes ?? 0);
  const plannedRoutes = Number(overview?.plannedRoutes ?? 0);
  const availableVehicles = Number(overview?.availableVehicles ?? 0);
  const totalVehicles = Number(overview?.totalVehicles ?? 0);
  const availableDrivers = Number(overview?.availableDrivers ?? 0);
  const pendingDriverVerifications = Number(overview?.pendingDriverVerifications ?? 0);

  const stages = [
    {
      step: 1,
      title: "Shipments",
      metric: `${activeShipments} active / ${totalShipments} total`,
      desc: "Create shipments or pick pending consignments needing dispatch.",
      to: "/shipments",
      icon: Package,
      accent: "text-blue-600 bg-blue-50 border-blue-200"
    },
    {
      step: 2,
      title: "Routes",
      metric: `${plannedRoutes} planned • ${activeRoutes} live`,
      desc: "Define origin warehouse, ordered delivery stops, and travel path.",
      to: "/routes",
      icon: Map,
      accent: "text-indigo-600 bg-indigo-50 border-indigo-200"
    },
    {
      step: 3,
      title: "Vehicle Allocation",
      metric: `${availableVehicles} of ${totalVehicles} vehicles free`,
      desc: "Match total weight & volume safely within available truck capacity.",
      to: "/fleet/allocation",
      icon: Truck,
      accent: "text-emerald-600 bg-emerald-50 border-emerald-200"
    },
    {
      step: 4,
      title: "Driver Assignment",
      metric:
        pendingDriverVerifications > 0 && isAdmin
          ? `${availableDrivers} ready • ${pendingDriverVerifications} pending review`
          : `${availableDrivers} verified ready`,
      desc: "Assign an approved, available driver without scheduling conflicts.",
      to: "/assign-shipments",
      icon: Users,
      accent: "text-violet-600 bg-violet-50 border-violet-200"
    },
    {
      step: 5,
      title: "Delivery Tracking",
      metric: `${activeShipments} in transit`,
      desc: "Follow driver check-ins, stop arrivals, and live transit alerts.",
      to: "/deliveries",
      icon: Compass,
      accent: "text-amber-600 bg-amber-50 border-amber-200"
    },
    {
      step: 6,
      title: "Proof of Delivery",
      metric: `${deliveredShipments} delivered`,
      desc: "Verify POD photos, digital signatures, and completed drop-offs.",
      to: "/deliveries",
      icon: PackageCheck,
      accent: "text-teal-600 bg-teal-50 border-teal-200"
    }
  ];

  return (
    <section className="rounded-2xl border border-slate-200/90 bg-white p-4 sm:p-5 shadow-2xs space-y-4">
      <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-3">
        <div>
          <div className="flex items-center gap-2">
            <h2 className="text-sm sm:text-base font-extrabold text-slate-900">
              How FleetOps Works
            </h2>
            <span className="px-2 py-0.5 rounded-full bg-blue-50 text-blue-700 text-[11px] font-bold">
              Guided Workflow
            </span>
          </div>
          <p className="text-xs text-slate-500 mt-0.5">
            Follow these six connected stages to move freight from intake to verified Proof of Delivery.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => openFleetOpsHelp(isAdmin ? "admin-dashboard" : "dispatcher-dashboard")}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 bg-slate-50 hover:bg-slate-100 text-xs font-semibold text-slate-700 transition-colors"
          >
            <BookOpen className="w-3.5 h-3.5 text-primary" />
            Read Workflow Guide
          </button>
          <Link
            to="/assign-shipments"
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-primary hover:bg-blue-700 text-white text-xs font-bold shadow-xs transition-colors"
          >
            <Compass className="w-3.5 h-3.5" />
            Simple Shipment Assignment Wizard
            <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6 gap-2.5">
        {stages.map((stage) => {
          const Icon = stage.icon;
          return (
            <Link
              key={stage.step}
              to={stage.to}
              className="group rounded-2xl border border-slate-200/90 bg-slate-50/50 hover:bg-white hover:border-blue-300 hover:shadow-sm p-3.5 flex flex-col justify-between transition-all"
            >
              <div>
                <div className="flex items-center justify-between gap-2 mb-2">
                  <span
                    className={`w-7 h-7 rounded-xl border flex items-center justify-center ${stage.accent}`}
                  >
                    <Icon className="w-3.5 h-3.5" />
                  </span>
                  <span className="text-[11px] font-bold text-slate-400">
                    Step {stage.step}
                  </span>
                </div>
                <h3 className="text-xs font-extrabold text-slate-900 group-hover:text-primary transition-colors">
                  {stage.title}
                </h3>
                <p className="text-[11px] text-slate-500 mt-1 leading-relaxed">
                  {stage.desc}
                </p>
              </div>
              <div className="mt-3 pt-2 border-t border-slate-200/70 flex items-center justify-between gap-1">
                <span className="text-[11px] font-bold text-slate-700 truncate">
                  {stage.metric}
                </span>
                <ArrowRight className="w-3 h-3 text-slate-400 group-hover:text-primary shrink-0" />
              </div>
            </Link>
          );
        })}
      </div>

      {isAdmin && pendingDriverVerifications > 0 && (
        <div className="rounded-xl border border-amber-200 bg-amber-50/70 px-3.5 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs">
          <span className="text-amber-900 font-medium flex items-center gap-1.5">
            <ShieldCheck className="w-4 h-4 text-amber-600 shrink-0" />
            <span>
              <strong>{pendingDriverVerifications} driver verification{pendingDriverVerifications === 1 ? "" : "s"}</strong> waiting for approval before those drivers can be assigned.
            </span>
          </span>
          <Link
            to="/drivers"
            className="text-amber-900 font-bold hover:underline inline-flex items-center gap-1"
          >
            Review Drivers <ArrowRight className="w-3.5 h-3.5" />
          </Link>
        </div>
      )}
    </section>
  );
};
