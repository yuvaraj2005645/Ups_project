import { useState } from "react";
import { MessageSquare, Send, Sparkles, Database, CheckCircle2, X, RefreshCw } from "lucide-react";
import { aiService } from "../../services/aiService";
import { useToast } from "../Toast";
import { AiBadge } from "./AiBadge";

const SUGGESTED_QUERIES = [
  "Which vehicles are currently unavailable?",
  "Which shipments need attention today?",
  "Which areas had the most failed deliveries?",
  "How many drivers are available for assignment?"
];

export const OperationsAssistantModal = ({ isOpen, onClose }) => {
  const { error: toastError } = useToast();
  const [query, setQuery] = useState("");
  const [loading, setLoading] = useState(false);
  const [response, setResponse] = useState(null);

  if (!isOpen) return null;

  const handleAsk = async (questionText) => {
    const q = questionText || query;
    if (!q.trim()) return;

    setLoading(true);
    setResponse(null);
    try {
      const res = await aiService.askOperationsQuery({ query: q });
      setResponse(res);
    } catch (err) {
      toastError(err.response?.data?.message || err.message || "Failed to execute operations query");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-sm animate-fadeIn">
      <div className="bg-white rounded-3xl shadow-2xl border border-slate-100 w-full max-w-2xl max-h-[90vh] flex flex-col overflow-hidden">
        {/* Header */}
        <div className="p-6 bg-slate-900 text-white flex items-center justify-between border-b border-slate-800">
          <div className="flex items-center gap-3">
            <div className="p-2.5 bg-blue-600 rounded-xl text-white">
              <MessageSquare className="w-5 h-5" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h3 className="text-base font-bold text-white">Natural-Language Operations Assistant</h3>
                <AiBadge label="Admin Query Engine" />
              </div>
              <p className="text-xs text-slate-300 mt-0.5">
                Role-authorized queries answered strictly from actual FleetOps registry data.
              </p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="p-2 text-slate-400 hover:text-white rounded-xl hover:bg-slate-800"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Body */}
        <div className="p-6 overflow-y-auto space-y-4 flex-1">
          {/* Quick suggestions pills */}
          <div className="space-y-1.5">
            <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider block">
              Suggested Operational Questions
            </span>
            <div className="flex flex-wrap gap-1.5">
              {SUGGESTED_QUERIES.map((sq, i) => (
                <button
                  key={i}
                  onClick={() => {
                    setQuery(sq);
                    handleAsk(sq);
                  }}
                  className="px-3 py-1.5 bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-700 rounded-full text-xs font-medium transition-colors"
                >
                  {sq}
                </button>
              ))}
            </div>
          </div>

          {/* Query Input */}
          <div className="flex gap-2">
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              onKeyDown={(e) => e.key === "Enter" && handleAsk()}
              placeholder="Ask anything about fleet status, shipments, drivers, or routes..."
              className="flex-1 px-4 py-2.5 rounded-xl border border-slate-200 text-xs focus:ring-2 focus:ring-blue-500 focus:outline-none"
            />
            <button
              onClick={() => handleAsk()}
              disabled={loading || !query.trim()}
              className="px-5 py-2.5 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-bold disabled:opacity-50 transition-all flex items-center gap-1.5"
            >
              {loading ? <RefreshCw className="w-3.5 h-3.5 animate-spin" /> : <Send className="w-3.5 h-3.5" />}
              Ask
            </button>
          </div>

          {/* Response Box */}
          {response && (
            <div className="p-5 bg-slate-50 border border-slate-200 rounded-2xl space-y-3">
              <div className="flex items-center justify-between text-xs pb-2 border-b border-slate-200/60">
                <span className="font-semibold text-slate-500 flex items-center gap-1.5">
                  <Database className="w-3.5 h-3.5 text-blue-600" />
                  Context: {response.dataContext}
                </span>
                <span className="text-[10px] bg-blue-100 text-blue-800 px-2 py-0.5 rounded font-bold">
                  {response.supportingRecordsCount} matching record(s)
                </span>
              </div>

              <div className="text-xs text-slate-800 leading-relaxed font-medium">
                {response.answer}
              </div>

              {response.supportingData && Array.isArray(response.supportingData) && response.supportingData.length > 0 && (
                <div className="mt-2 pt-2 border-t border-slate-200 text-[11px] text-slate-600">
                  <span className="font-semibold block mb-1">Matching Records:</span>
                  <div className="space-y-1">
                    {response.supportingData.slice(0, 5).map((rec, i) => (
                      <div key={i} className="p-1.5 bg-white rounded-lg border border-slate-200/80 font-mono text-[10px]">
                        {JSON.stringify(rec)}
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="p-4 bg-slate-50 border-t border-slate-200 flex justify-end">
          <button
            onClick={onClose}
            className="px-4 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-200 rounded-xl"
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
};
