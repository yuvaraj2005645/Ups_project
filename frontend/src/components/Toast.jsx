import { createContext, useContext, useState, useCallback, useRef, useEffect, useMemo } from "react";
import { CheckCircle2, AlertCircle, AlertTriangle, Info, X } from "lucide-react";

const ToastContext = createContext(void 0);

export const ToastProvider = ({ children }) => {
  const [toasts, setToasts] = useState([]);
  const timersRef = useRef(new Map());

  const removeToast = useCallback((id) => {
    const timer = timersRef.current.get(id);
    if (timer) {
      clearTimeout(timer);
      timersRef.current.delete(id);
    }
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  useEffect(() => {
    const timers = timersRef.current;
    return () => {
      timers.forEach((timer) => clearTimeout(timer));
      timers.clear();
    };
  }, []);

  const addToast = useCallback(
    (type, title, message, duration = 4e3) => {
      const id = Math.random().toString(36).substring(2, 9);
      let added = false;
      setToasts((prev) => {
        if (prev.some((t) => t.type === type && t.title === title && t.message === message)) {
          return prev;
        }
        added = true;
        return [...prev.slice(-3), { id, type, title, message, duration }];
      });
      if (duration > 0) {
        const timer = setTimeout(() => {
          removeToast(id);
        }, duration);
        timersRef.current.set(id, timer);
      }
      void added;
    },
    [removeToast]
  );

  const success = useCallback((title, message) => addToast("success", title, message), [addToast]);
  const error = useCallback((title, message) => addToast("error", title, message, 5e3), [addToast]);
  const warning = useCallback((title, message) => addToast("warning", title, message), [addToast]);
  const info = useCallback((title, message) => addToast("info", title, message), [addToast]);
  const contextValue = useMemo(
    () => ({ toast: addToast, success, error, warning, info }),
    [addToast, success, error, warning, info]
  );

  return (
    <ToastContext.Provider value={contextValue}>
      {children}
      {/* Toast Container */}
      <div className="fixed bottom-4 left-4 right-4 sm:left-auto sm:right-4 z-50 flex flex-col space-y-2 sm:max-w-sm sm:w-full pointer-events-none">
        {toasts.map((t) => {
          let bg = "bg-white border-slate-200 text-slate-800";
          let icon = <Info className="w-5 h-5 text-blue-500 shrink-0" />;
          if (t.type === "success") {
            bg = "bg-white border-emerald-200 text-slate-800";
            icon = <CheckCircle2 className="w-5 h-5 text-emerald-500 shrink-0" />;
          } else if (t.type === "error") {
            bg = "bg-white border-rose-200 text-slate-800";
            icon = <AlertCircle className="w-5 h-5 text-rose-500 shrink-0" />;
          } else if (t.type === "warning") {
            bg = "bg-white border-amber-200 text-slate-800";
            icon = <AlertTriangle className="w-5 h-5 text-amber-500 shrink-0" />;
          }
          return (
            <div
              key={t.id}
              className={`pointer-events-auto flex items-start space-x-3 p-3.5 sm:p-4 rounded-xl border shadow-lg ${bg} transition-all transform animate-in fade-in slide-in-from-bottom-2 duration-200`}
            >
              {icon}
              <div className="flex-1 min-w-0">
                <h5 className="text-sm font-semibold break-words">{t.title}</h5>
                {t.message && (
                  <p className="mt-0.5 text-xs text-slate-500 leading-snug break-words">{t.message}</p>
                )}
              </div>
              <button
                type="button"
                onClick={() => removeToast(t.id)}
                aria-label="Dismiss notification"
                className="text-slate-400 hover:text-slate-600 transition-colors p-1.5 -m-1 rounded-lg shrink-0"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          );
        })}
      </div>
    </ToastContext.Provider>
  );
};

export const useToast = () => {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error("useToast must be used within a ToastProvider");
  }
  return context;
};
