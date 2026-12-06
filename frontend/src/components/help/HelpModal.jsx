import { useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  ArrowRight,
  BookOpen,
  Compass,
  Lightbulb,
  RotateCcw,
  Search,
  ShieldCheck,
  Truck,
  X
} from "lucide-react";
import { getGuideCategoriesForRole, OPERATIONAL_SEQUENCE_STAGES } from "../../data/userGuideData";
import { HelpCategory } from "./HelpCategory";
import { GuideStep } from "./GuideStep";

const HELP_TOPIC_ALIASES = {
  "admin-drivers": "admin-driver-verification",
  "dispatcher-workflow": "dispatcher-dashboard",
  "dispatcher-routes": "dispatcher-routes-stops",
  "dispatcher-verified-drivers": "admin-driver-verification",
  "dispatcher-shipments": "admin-shipments",
  "dispatcher-capacity-vehicles": "admin-vehicles-capacity",
  "dispatcher-routes-stops": "admin-routes-create",
  "admin-driver-verification": "dispatcher-verified-drivers",
  "admin-shipments": "dispatcher-shipments",
  "admin-vehicles-capacity": "dispatcher-capacity-vehicles",
  "admin-routes-create": "dispatcher-routes-stops",
  "admin-dashboard": "dispatcher-dashboard",
};

const GuideIllustration = ({ type }) => {
  if (type === "capacity") {
    return (
      <div className="rounded-2xl border border-blue-200 bg-gradient-to-r from-blue-50 via-white to-emerald-50 p-4">
        <div className="flex items-center justify-between gap-2 mb-3">
          <span className="text-xs font-bold text-slate-800 flex items-center gap-1.5">
            <Truck className="w-4 h-4 text-primary" />
            Payload Capacity Guard Formula
          </span>
          <span className="text-[11px] font-semibold px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-700">
            Zero-Overload Check
          </span>
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 text-xs">
          <div className="rounded-xl bg-white border border-slate-200 p-2.5">
            <p className="text-[11px] text-slate-500 font-medium">Selected Freight</p>
            <p className="font-bold text-slate-900 mt-0.5">Sum Weight (kg) & Volume (m³)</p>
          </div>
          <div className="rounded-xl bg-white border border-slate-200 p-2.5">
            <p className="text-[11px] text-slate-500 font-medium">Vehicle Headroom</p>
            <p className="font-bold text-slate-900 mt-0.5">Max Capacity − Current Load</p>
          </div>
          <div className="rounded-xl bg-white border border-emerald-200 p-2.5">
            <p className="text-[11px] text-emerald-700 font-medium">Safe Dispatch Rule</p>
            <p className="font-bold text-emerald-800 mt-0.5">100% Within Weight & Volume</p>
          </div>
        </div>
      </div>
    );
  }

  if (type === "verification") {
    return (
      <div className="rounded-2xl border border-indigo-200 bg-gradient-to-r from-indigo-50 via-white to-emerald-50 p-4">
        <div className="flex items-center justify-between gap-2 mb-3">
          <span className="text-xs font-bold text-slate-800 flex items-center gap-1.5">
            <ShieldCheck className="w-4 h-4 text-indigo-600" />
            Driver Dispatch Eligibility Pipeline
          </span>
        </div>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-2 text-[11px]">
          <div className="rounded-xl bg-white border border-slate-200 p-2.5">
            <p className="font-bold text-slate-800">1. Profile Submitted</p>
            <p className="text-slate-500 mt-0.5">Driver uploads licence & details</p>
          </div>
          <div className="rounded-xl bg-white border border-amber-200 p-2.5">
            <p className="font-bold text-amber-800">2. PENDING Review</p>
            <p className="text-slate-500 mt-0.5">Blocked from route dispatch</p>
          </div>
          <div className="rounded-xl bg-white border border-emerald-200 p-2.5">
            <p className="font-bold text-emerald-800">3. Admin VERIFIED</p>
            <p className="text-slate-500 mt-0.5">Approved & valid licence expiry</p>
          </div>
          <div className="rounded-xl bg-white border border-blue-200 p-2.5">
            <p className="font-bold text-blue-800">4. Ready to Dispatch</p>
            <p className="text-slate-500 mt-0.5">Selectable in Wizard & Routes</p>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="rounded-2xl border border-slate-200 bg-slate-50/90 p-3.5">
      <p className="text-[11px] font-bold uppercase tracking-wider text-slate-500 mb-2.5">
        FleetOps End-to-End Dispatch Lifecycle
      </p>
      <div className="flex flex-wrap items-center gap-1.5">
        {OPERATIONAL_SEQUENCE_STAGES.map((stage, idx) => (
          <div key={stage.id} className="flex items-center gap-1.5">
            <span className="px-2.5 py-1 rounded-lg bg-white border border-slate-200 text-[11px] font-semibold text-slate-800 shadow-2xs">
              {stage.step}. {stage.title}
            </span>
            {idx < OPERATIONAL_SEQUENCE_STAGES.length - 1 && (
              <ArrowRight className="w-3.5 h-3.5 text-slate-400 shrink-0" />
            )}
          </div>
        ))}
      </div>
    </div>
  );
};

export const HelpModal = ({
  isOpen,
  onClose,
  userRole,
  initialTopicId = null,
  onRestartOnboarding
}) => {
  const navigate = useNavigate();
  const categories = useMemo(() => getGuideCategoriesForRole(userRole), [userRole]);
  const normalizedRole =
    typeof userRole === "string" ? userRole.trim().toUpperCase().replace(/^ROLE_/, "") : "";
  const isAdminView = normalizedRole === "ADMIN" || normalizedRole === "SUPER_ADMIN";

  const [searchQuery, setSearchQuery] = useState("");
  const [selectedTopicId, setSelectedTopicId] = useState(
    initialTopicId || categories[0]?.topics[0]?.id || null
  );
  const [expandedCategories, setExpandedCategories] = useState(() =>
    categories.map((c) => c.id)
  );

  useEffect(() => {
    if (!isOpen) return undefined;
    const handleKeyDown = (event) => {
      if (event.key === "Escape") {
        onClose?.();
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [isOpen, onClose]);

  useEffect(() => {
    if (!isOpen) return;
    if (initialTopicId) {
      const hasTopic = (id) => categories.some((cat) => cat.topics.some((topic) => topic.id === id));
      const resolvedId = hasTopic(initialTopicId)
        ? initialTopicId
        : (HELP_TOPIC_ALIASES[initialTopicId] && hasTopic(HELP_TOPIC_ALIASES[initialTopicId])
            ? HELP_TOPIC_ALIASES[initialTopicId]
            : null);
      if (resolvedId) {
        setSelectedTopicId(resolvedId);
        return;
      }
    }
    setSelectedTopicId((prev) => {
      const stillValid = categories.some((cat) =>
        cat.topics.some((topic) => topic.id === prev)
      );
      return stillValid ? prev : (categories[0]?.topics[0]?.id || null);
    });
  }, [isOpen, initialTopicId, categories]);

  const filteredCategories = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return categories;
    return categories
      .map((cat) => {
        const matchedTopics = cat.topics.filter((topic) => {
          const haystack = [
            cat.title,
            topic.title,
            topic.summary,
            ...(topic.keywords || []),
            ...(topic.steps || []).map((s) => `${s.title} ${s.description}`)
          ]
            .join(" ")
            .toLowerCase();
          return haystack.includes(q);
        });
        return { ...cat, topics: matchedTopics };
      })
      .filter((cat) => cat.topics.length > 0);
  }, [categories, searchQuery]);

  const activeTopic = useMemo(() => {
    for (const cat of filteredCategories) {
      const match = cat.topics.find((t) => t.id === selectedTopicId);
      if (match) return { category: cat, topic: match };
    }
    const fallbackCat = filteredCategories[0];
    if (fallbackCat && fallbackCat.topics[0]) {
      return { category: fallbackCat, topic: fallbackCat.topics[0] };
    }
    return null;
  }, [filteredCategories, selectedTopicId]);

  if (!isOpen) return null;

  const handleNavigate = (to) => {
    onClose?.();
    navigate(to);
  };

  const toggleCategory = (catId) => {
    setExpandedCategories((prev) =>
      prev.includes(catId) ? prev.filter((id) => id !== catId) : [...prev, catId]
    );
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/55 backdrop-blur-xs p-0 sm:p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="fleetops-user-guide-title"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose?.();
      }}
    >
      <div className="w-full h-full sm:h-[88vh] sm:max-w-5xl bg-white sm:rounded-3xl shadow-2xl border border-slate-200 flex flex-col overflow-hidden">
        {/* Header */}
        <div className="px-4 sm:px-6 py-4 border-b border-slate-200 bg-slate-50/90 flex items-center justify-between gap-3 shrink-0">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-10 h-10 rounded-2xl bg-primary/10 text-primary flex items-center justify-center shrink-0">
              <BookOpen className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h2
                  id="fleetops-user-guide-title"
                  className="text-base sm:text-lg font-extrabold text-slate-900 truncate"
                >
                  FleetOps User Guide
                </h2>
                <span
                  className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold ${
                    isAdminView
                      ? "bg-indigo-100 text-indigo-700"
                      : "bg-blue-100 text-blue-700"
                  }`}
                >
                  {isAdminView ? "Admin Edition" : "Dispatcher Edition"}
                </span>
              </div>
              <p className="text-xs text-slate-500 truncate">
                Step-by-step workflow instructions tailored for your operational role
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {onRestartOnboarding && (
              <button
                type="button"
                onClick={() => {
                  onClose?.();
                  onRestartOnboarding();
                }}
                className="hidden sm:inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-slate-200 bg-white hover:bg-slate-100 text-xs font-semibold text-slate-700 transition-colors"
              >
                <RotateCcw className="w-3.5 h-3.5" />
                Restart Tour
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              aria-label="Close User Guide"
              className="p-2 rounded-xl text-slate-500 hover:text-slate-900 hover:bg-slate-200/70 transition-colors"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Search & Quick Action Bar */}
        <div className="px-4 sm:px-6 py-3 border-b border-slate-200 bg-white flex flex-col sm:flex-row sm:items-center gap-2.5 shrink-0">
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search help topics (e.g., assign shipment, vehicle capacity, verify driver)..."
              aria-label="Search FleetOps help guide"
              className="w-full pl-10 pr-8 py-2 rounded-xl border border-slate-200 bg-slate-50 focus:bg-white text-xs sm:text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => setSearchQuery("")}
                aria-label="Clear help search"
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
              >
                <X className="w-4 h-4" />
              </button>
            )}
          </div>
          <button
            type="button"
            onClick={() => handleNavigate("/assign-shipments")}
            className="inline-flex items-center justify-center gap-1.5 px-3.5 py-2 rounded-xl bg-primary hover:bg-blue-700 text-white text-xs font-bold shadow-xs transition-colors shrink-0"
          >
            <Compass className="w-4 h-4" />
            Open Assignment Wizard
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 min-h-0 grid grid-cols-1 md:grid-cols-12 overflow-hidden">
          {/* Categories & Topic Navigation */}
          <aside className="md:col-span-4 border-b md:border-b-0 md:border-r border-slate-200 bg-slate-50/60 overflow-y-auto p-3.5 space-y-2.5 max-h-56 md:max-h-none">
            {filteredCategories.length === 0 ? (
              <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-4 text-center">
                <p className="text-xs font-semibold text-slate-700">No matching guide topics</p>
                <p className="text-[11px] text-slate-500 mt-1">
                  Try searching for shipment, route, vehicle, driver, or delivery.
                </p>
              </div>
            ) : (
              filteredCategories.map((category) => (
                <HelpCategory
                  key={category.id}
                  category={category}
                  selectedTopicId={activeTopic?.topic?.id}
                  onSelectTopic={setSelectedTopicId}
                  isExpanded={searchQuery.trim() ? true : expandedCategories.includes(category.id)}
                  onToggleCategory={toggleCategory}
                />
              ))
            )}
          </aside>

          {/* Selected Topic Content */}
          <main className="md:col-span-8 overflow-y-auto p-4 sm:p-6 space-y-5 bg-white">
            {activeTopic ? (
              <>
                <div className="space-y-2">
                  <span className="inline-flex items-center px-2.5 py-0.5 rounded-full bg-slate-100 text-slate-700 text-[11px] font-semibold">
                    {activeTopic.category.title}
                  </span>
                  <h3 className="text-lg sm:text-xl font-extrabold text-slate-900">
                    {activeTopic.topic.title}
                  </h3>
                  <p className="text-sm text-slate-600 leading-relaxed">
                    {activeTopic.topic.summary}
                  </p>
                </div>

                {activeTopic.topic.illustration && (
                  <GuideIllustration type={activeTopic.topic.illustration} />
                )}

                <div className="space-y-2.5">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500">
                    Step-by-Step Instructions
                  </h4>
                  <ol className="space-y-2.5">
                    {(activeTopic.topic.steps || []).map((step, idx) => (
                      <GuideStep
                        key={step.title}
                        number={idx + 1}
                        title={step.title}
                        description={step.description}
                      />
                    ))}
                  </ol>
                </div>

                {activeTopic.topic.tip && (
                  <div className="rounded-2xl border border-amber-200 bg-amber-50/80 p-3.5 flex items-start gap-2.5">
                    <Lightbulb className="w-4 h-4 text-amber-600 shrink-0 mt-0.5" />
                    <p className="text-xs text-amber-900 leading-relaxed">
                      <span className="font-bold">Operational Tip: </span>
                      {activeTopic.topic.tip}
                    </p>
                  </div>
                )}

                <div className="pt-2 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100">
                  {activeTopic.topic.actionLink && (
                    <button
                      type="button"
                      onClick={() => handleNavigate(activeTopic.topic.actionLink.to)}
                      className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-slate-900 hover:bg-slate-800 text-white text-xs font-bold transition-colors"
                    >
                      {activeTopic.topic.actionLink.label}
                      <ArrowRight className="w-3.5 h-3.5" />
                    </button>
                  )}
                  {onRestartOnboarding && (
                    <button
                      type="button"
                      onClick={() => {
                        onClose?.();
                        onRestartOnboarding();
                      }}
                      className="sm:hidden inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-200 text-xs font-semibold text-slate-700"
                    >
                      <RotateCcw className="w-3.5 h-3.5" />
                      Restart Tour
                    </button>
                  )}
                </div>
              </>
            ) : (
              <div className="py-12 text-center text-slate-500 text-sm">
                Select a guide topic to view instructions.
              </div>
            )}
          </main>
        </div>
      </div>
    </div>
  );
};
