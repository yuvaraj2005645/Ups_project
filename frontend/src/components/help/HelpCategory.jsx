import { ChevronRight } from "lucide-react";

export const HelpCategory = ({
  category,
  selectedTopicId,
  onSelectTopic,
  isExpanded = true,
  onToggleCategory
}) => {
  const topics = category?.topics || [];

  return (
    <div className="border border-slate-200/90 rounded-2xl bg-white overflow-hidden">
      <button
        type="button"
        onClick={() => onToggleCategory?.(category.id)}
        className="w-full flex items-center justify-between gap-2 px-3.5 py-2.5 text-left bg-slate-50/80 hover:bg-slate-100/80 transition-colors"
        aria-expanded={isExpanded}
      >
        <div className="min-w-0">
          <p className="text-xs font-bold text-slate-900 truncate">{category.title}</p>
          <p className="text-[11px] text-slate-500 truncate">{topics.length} topic{topics.length === 1 ? "" : "s"}</p>
        </div>
        <ChevronRight
          className={`w-4 h-4 text-slate-400 shrink-0 transition-transform ${
            isExpanded ? "rotate-90" : ""
          }`}
        />
      </button>

      {isExpanded && (
        <div className="p-1.5 space-y-1">
          {topics.map((topic) => {
            const active = topic.id === selectedTopicId;
            return (
              <button
                key={topic.id}
                type="button"
                onClick={() => onSelectTopic(topic.id)}
                className={`w-full text-left px-3 py-2 rounded-xl text-xs transition-colors flex items-center justify-between gap-2 ${
                  active
                    ? "bg-primary text-white font-semibold shadow-sm"
                    : "text-slate-700 hover:bg-slate-100 font-medium"
                }`}
              >
                <span className="truncate">{topic.title}</span>
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
};
