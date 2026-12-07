import { useState, useRef, useEffect } from "react";
import {
  MessageSquare,
  Send,
  Database,
  X,
  RefreshCw,
  AlertCircle,
  ShieldAlert,
  RotateCcw,
  Trash2,
  User
} from "lucide-react";
import { aiService } from "../../services/aiService";
import { useAuth } from "../../contexts/AuthContext";
import { useToast } from "../Toast";
import { AiBadge } from "./AiBadge";

const SUGGESTED_QUERIES_BY_ROLE = {
  ADMIN: [
    "Which vehicles are currently unavailable?",
    "Which shipments need attention today?",
    "Which areas had the most failed deliveries?",
    "How many drivers are available for assignment?",
    "How many shipments were delivered this month?",
    "Which vehicles have low utilization?",
    "How many active routes are currently running?"
  ],
  DISPATCHER: [
    "Which shipments are delayed?",
    "Which drivers are available for assignment?",
    "Which routes have incomplete deliveries?",
    "Which shipments have failed delivery attempts?",
    "Which vehicles are available for my routes?",
    "Which routes need attention?"
  ],
  DRIVER: [
    "Which routes are assigned to me?",
    "How many shipments are pending for me?",
    "Which delivery should I complete next?",
    "Which of my shipments have failed delivery attempts?",
    "What is the status of my assigned deliveries?"
  ]
};

const ROLE_ENGINE_LABELS = {
  ADMIN: "Admin Query Engine",
  DISPATCHER: "Dispatcher Query Engine",
  DRIVER: "Driver Query Engine"
};

function formatRecordValue(val) {
  if (val === null || val === undefined || val === "") return "—";
  if (typeof val === "boolean") return val ? "Yes" : "No";
  return String(val);
}

function formatErrorMessage(err) {
  const status = err?.response?.status;
  const serverMessage = err?.response?.data?.message;

  if (status === 401) {
    return "Your session has expired or is invalid. Please sign in again.";
  }
  if (status === 403) {
    return serverMessage || "Access denied: You do not have permission to query this information.";
  }
  if (status === 503) {
    return serverMessage || "The AI operations provider is temporarily unavailable. Please retry.";
  }
  if (err?.code === "ECONNABORTED" || err?.message?.toLowerCase().includes("timeout")) {
    return "The request timed out while querying operations data. Please retry.";
  }
  return serverMessage || err?.message || "Failed to execute operations query. Please try again.";
}

export const OperationsAssistantModal = ({ isOpen, onClose }) => {
  const { user } = useAuth();
  const { error: toastError } = useToast();
  const [query, setQuery] = useState("");
  const [validationError, setValidationError] = useState("");
  const [loading, setLoading] = useState(false);
  const [turns, setTurns] = useState([]);
  const [lastFailedQuery, setLastFailedQuery] = useState(null);
  const inFlightRef = useRef(false);
  const scrollEndRef = useRef(null);

  const normalizedRole =
    typeof user?.role === "string"
      ? user.role.trim().toUpperCase().replace(/^ROLE_/, "")
      : "DISPATCHER";

  const effectiveRole = normalizedRole === "SUPER_ADMIN" ? "ADMIN" : normalizedRole;

  const suggestedQueries =
    SUGGESTED_QUERIES_BY_ROLE[effectiveRole] || SUGGESTED_QUERIES_BY_ROLE.DISPATCHER;
  const engineLabel = ROLE_ENGINE_LABELS[effectiveRole] || "Operations Query Engine";

  useEffect(() => {
    if (isOpen && scrollEndRef.current) {
      scrollEndRef.current.scrollIntoView({ behavior: "smooth" });
    }
  }, [turns, loading, isOpen]);

  if (!isOpen) return null;

  const handleAsk = async (questionText) => {
    if (inFlightRef.current || loading) return;

    const raw = typeof questionText === "string" ? questionText : query;
    const trimmed = raw.trim();
    if (!trimmed) {
      setValidationError("Please enter an operational question before submitting.");
      return;
    }

    setValidationError("");
    setLastFailedQuery(null);
    inFlightRef.current = true;
    setLoading(true);

    const history = turns
      .filter((t) => t.response?.answer)
      .slice(-4)
      .flatMap((t) => [
        { role: "user", content: t.question },
        { role: "assistant", content: t.response.answer }
      ]);

    if (!questionText) {
      setQuery("");
    }

    const turnId = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;

    try {
      const res = await aiService.askOperationsQuery({
        query: trimmed,
        history
      });
      setTurns((prev) => [...prev, { id: turnId, question: trimmed, response: res, error: null }]);
    } catch (err) {
      const msg = formatErrorMessage(err);
      const status = err?.response?.status || null;
      setLastFailedQuery(trimmed);
      setTurns((prev) => [
        ...prev,
        { id: turnId, question: trimmed, response: null, error: { message: msg, status } }
      ]);
      toastError(status === 403 ? "Authorization Denied" : "Assistant Error", msg);
    } finally {
      inFlightRef.current = false;
      setLoading(false);
    }
  };

  const handleRetry = () => {
    if (!lastFailedQuery || loading) return;
    handleAsk(lastFailedQuery);
  };

  const handleClear = () => {
    if (loading) return;
    setTurns([]);
    setLastFailedQuery(null);
    setValidationError("");
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-slate-900/60 backdrop-blur-sm animate-fadeIn"
      role="dialog"
      aria-modal="true"
      aria-labelledby="operations-assistant-title"
    >
      <div className="bg-white rounded-3xl shadow-2xl border border-slate-100 w-full max-w-2xl max-h-[90dvh] flex flex-col overflow-hidden">
        {/* Header — Dark Navy & Blue FleetOps Theme */}
        <div className="p-4 sm:p-6 bg-slate-900 text-white flex items-start sm:items-center justify-between gap-3 border-b border-slate-800 shrink-0">
          <div className="flex items-start sm:items-center gap-3 min-w-0">
            <div className="p-2.5 bg-blue-600 rounded-xl text-white shrink-0">
              <MessageSquare className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h3 id="operations-assistant-title" className="text-sm sm:text-base font-bold text-white break-words">
                  Natural-Language Operations Assistant
                </h3>
                <AiBadge label={engineLabel} />
              </div>
              <p className="text-xs text-slate-300 mt-0.5 break-words">
                Role-authorized queries answered strictly from actual FleetOps registry data.
              </p>
            </div>
          </div>
          <div className="flex items-center gap-1 shrink-0">
            {turns.length > 0 && (
              <button
                type="button"
                onClick={handleClear}
                disabled={loading}
                aria-label="Clear conversation"
                title="Clear conversation"
                className="min-w-[38px] min-h-[38px] flex items-center justify-center text-slate-400 hover:text-white rounded-xl hover:bg-slate-800 disabled:opacity-40"
              >
                <Trash2 className="w-4 h-4" />
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              aria-label="Close assistant"
              className="min-w-[38px] min-h-[38px] flex items-center justify-center text-slate-400 hover:text-white rounded-xl hover:bg-slate-800"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Body */}
        <div className="p-4 sm:p-6 overflow-y-auto space-y-4 flex-1">
          {/* Quick suggestions pills */}
          <div className="space-y-1.5">
            <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider block">
              Suggested Operational Questions
            </span>
            <div className="flex flex-wrap gap-1.5">
              {suggestedQueries.map((sq, i) => (
                <button
                  key={i}
                  type="button"
                  disabled={loading}
                  onClick={() => {
                    setQuery(sq);
                    handleAsk(sq);
                  }}
                  className="px-3 py-1.5 bg-slate-100 hover:bg-blue-50 hover:text-blue-700 text-slate-700 rounded-full text-xs font-medium transition-colors disabled:opacity-50 disabled:cursor-not-allowed text-left"
                >
                  {sq}
                </button>
              ))}
            </div>
          </div>

          {/* Query Input */}
          <div className="space-y-1.5">
            <div className="flex flex-col sm:flex-row gap-2">
              <input
                type="text"
                value={query}
                disabled={loading}
                onChange={(e) => {
                  setQuery(e.target.value);
                  if (validationError) setValidationError("");
                }}
                onKeyDown={(e) => {
                  if (e.key === "Enter") {
                    e.preventDefault();
                    handleAsk();
                  }
                }}
                placeholder="Ask anything about your authorized routes, shipments, drivers, or fleet..."
                className="flex-1 px-4 py-2.5 rounded-xl border border-slate-200 text-xs focus:ring-2 focus:ring-blue-500 focus:outline-none disabled:bg-slate-50"
              />
              <button
                type="button"
                onClick={() => handleAsk()}
                disabled={loading || !query.trim()}
                className="px-5 py-2.5 bg-blue-600 hover:bg-blue-700 text-white rounded-xl text-xs font-bold disabled:opacity-50 transition-all flex items-center justify-center gap-1.5 shrink-0"
              >
                {loading ? <RefreshCw className="w-3.5 h-3.5 animate-spin" /> : <Send className="w-3.5 h-3.5" />}
                <span>{loading ? "Querying..." : "Ask"}</span>
              </button>
            </div>
            {validationError && (
              <p className="text-[11px] text-rose-600 font-medium">{validationError}</p>
            )}
          </div>

          {/* Empty Conversation Hint */}
          {turns.length === 0 && !loading && (
            <div className="p-4 bg-slate-50 border border-dashed border-slate-200 rounded-2xl text-xs text-slate-500 text-center">
              Select a suggested question above or type your own operational question to query live FleetOps records.
            </div>
          )}

          {/* Conversation Turns */}
          <div className="space-y-4">
            {turns.map((turn) => (
              <div key={turn.id} className="space-y-2.5">
                {/* User question bubble */}
                <div className="flex items-start justify-end gap-2">
                  <div className="bg-blue-600 text-white px-4 py-2.5 rounded-2xl rounded-tr-sm text-xs font-medium max-w-[85%] shadow-sm">
                    {turn.question}
                  </div>
                  <div className="w-7 h-7 rounded-full bg-slate-200 text-slate-700 flex items-center justify-center shrink-0">
                    <User className="w-3.5 h-3.5" />
                  </div>
                </div>

                {/* Error response */}
                {turn.error && (
                  <div
                    role="alert"
                    className="p-4 bg-rose-50 border border-rose-200 rounded-2xl space-y-2.5 text-xs"
                  >
                    <div className="flex items-start gap-2 text-rose-800">
                      {turn.error.status === 403 ? (
                        <ShieldAlert className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
                      ) : (
                        <AlertCircle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
                      )}
                      <div className="space-y-1 flex-1">
                        <p className="font-bold">
                          {turn.error.status === 403 ? "Authorization Denied" : "Query Error"}
                        </p>
                        <p className="text-rose-700 leading-relaxed">{turn.error.message}</p>
                      </div>
                    </div>
                    {turn.error.status !== 403 && turn.error.status !== 401 && (
                      <div className="flex justify-end">
                        <button
                          type="button"
                          onClick={handleRetry}
                          disabled={loading}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 bg-white border border-rose-200 hover:bg-rose-100 text-rose-700 rounded-lg text-[11px] font-semibold transition-colors disabled:opacity-50"
                        >
                          <RotateCcw className="w-3 h-3" />
                          <span>Retry</span>
                        </button>
                      </div>
                    )}
                  </div>
                )}

                {/* Successful response */}
                {turn.response && (
                  <div className="p-4 sm:p-5 bg-slate-50 border border-slate-200 rounded-2xl space-y-3">
                    <div className="flex flex-wrap items-center justify-between gap-2 text-xs pb-2 border-b border-slate-200/60">
                      <span className="font-semibold text-slate-600 flex items-center gap-1.5">
                        <Database className="w-3.5 h-3.5 text-blue-600 shrink-0" />
                        <span>Source: {turn.response.dataContext}</span>
                      </span>
                      <div className="flex items-center gap-1.5">
                        {turn.response.metadata && (
                          <AiBadge metadata={turn.response.metadata} />
                        )}
                        <span className="text-[10px] bg-blue-100 text-blue-800 px-2 py-0.5 rounded font-bold">
                          {turn.response.supportingRecordsCount} matching record(s)
                        </span>
                      </div>
                    </div>

                    <div className="text-xs text-slate-800 leading-relaxed font-medium whitespace-pre-line">
                      {turn.response.answer}
                    </div>

                    {Array.isArray(turn.response.supportingData) && turn.response.supportingData.length > 0 ? (
                      <div className="mt-2 pt-2 border-t border-slate-200 text-[11px] text-slate-600">
                        <span className="font-semibold block mb-1.5 text-slate-700">
                          Relevant Operational Records ({Math.min(turn.response.supportingData.length, 6)}
                          {turn.response.supportingData.length > 6 ? ` of ${turn.response.supportingData.length}` : ""}):
                        </span>
                        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                          {turn.response.supportingData.slice(0, 6).map((rec, i) => (
                            <div
                              key={i}
                              className="p-2.5 bg-white rounded-xl border border-slate-200/80 text-[11px] space-y-1"
                            >
                              {Object.entries(rec).map(([k, v]) => (
                                <div key={k} className="flex items-start justify-between gap-2">
                                  <span className="text-slate-400 capitalize">{k}:</span>
                                  <span className="text-slate-800 font-medium text-right break-all">
                                    {formatRecordValue(v)}
                                  </span>
                                </div>
                              ))}
                            </div>
                          ))}
                        </div>
                      </div>
                    ) : (
                      turn.response.supportingRecordsCount === 0 && (
                        <div className="text-[11px] text-slate-400 italic pt-1">
                          No matching records returned for this query.
                        </div>
                      )
                    )}

                    {/* Follow-up suggestions */}
                    {Array.isArray(turn.response.suggestedFollowUps) &&
                      turn.response.suggestedFollowUps.length > 0 && (
                        <div className="pt-2 border-t border-slate-200/70">
                          <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block mb-1.5">
                            Follow-Up Questions
                          </span>
                          <div className="flex flex-wrap gap-1.5">
                            {turn.response.suggestedFollowUps.slice(0, 3).map((fu, idx) => (
                              <button
                                key={idx}
                                type="button"
                                disabled={loading}
                                onClick={() => {
                                  setQuery(fu);
                                  handleAsk(fu);
                                }}
                                className="px-3 py-1.5 min-h-[32px] bg-white border border-slate-200 hover:border-blue-300 hover:text-blue-700 text-slate-600 rounded-full text-[11px] font-medium transition-colors disabled:opacity-50 text-left"
                              >
                                {fu}
                              </button>
                            ))}
                          </div>
                        </div>
                      )}
                  </div>
                )}
              </div>
            ))}

            {/* Loading indicator */}
            {loading && (
              <div className="p-4 bg-blue-50/60 border border-blue-100 rounded-2xl flex items-center gap-3 text-xs text-blue-800">
                <RefreshCw className="w-4 h-4 animate-spin text-blue-600 shrink-0" />
                <span>Querying authorized FleetOps operational records...</span>
              </div>
            )}
            <div ref={scrollEndRef} />
          </div>
        </div>

        {/* Footer */}
        <div className="p-4 bg-slate-50 border-t border-slate-200 flex flex-wrap items-center justify-between gap-2 shrink-0">
          <span className="text-[11px] text-slate-400">
            Signed in as <strong className="text-slate-600">{user?.name || "User"}</strong> ({normalizedRole})
          </span>
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 min-h-[36px] text-xs font-semibold text-slate-600 hover:bg-slate-200 rounded-xl"
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
};
