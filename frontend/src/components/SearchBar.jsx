import { useState, useEffect, useRef } from "react";
import { Search, X } from "lucide-react";

export const SearchBar = ({
  value: initialValue = "",
  onChange,
  placeholder = "Search...",
  debounceMs = 300,
  className = ""
}) => {
  const [searchTerm, setSearchTerm] = useState(initialValue);
  const isFirstRenderRef = useRef(true);
  const onChangeRef = useRef(onChange);

  useEffect(() => {
    onChangeRef.current = onChange;
  }, [onChange]);

  useEffect(() => {
    setSearchTerm(initialValue);
  }, [initialValue]);

  useEffect(() => {
    if (isFirstRenderRef.current) {
      isFirstRenderRef.current = false;
      return;
    }
    const handler = setTimeout(() => {
      onChangeRef.current?.(searchTerm);
    }, debounceMs);
    return () => clearTimeout(handler);
  }, [searchTerm, debounceMs]);

  return (
    <div className={`relative flex items-center min-w-0 ${className}`}>
      <Search className="absolute left-3.5 w-4 h-4 text-slate-400 pointer-events-none" />
      <input
        type="text"
        value={searchTerm}
        onChange={(e) => setSearchTerm(e.target.value)}
        placeholder={placeholder}
        aria-label={placeholder}
        className="w-full min-h-[42px] sm:min-h-[38px] pl-10 pr-10 py-2 bg-white border border-slate-200 rounded-lg text-sm text-slate-800 placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition-colors"
      />
      {searchTerm && (
        <button
          type="button"
          onClick={() => {
            setSearchTerm("");
            onChange("");
          }}
          aria-label="Clear search"
          className="absolute right-1.5 min-w-[34px] min-h-[34px] flex items-center justify-center rounded-full text-slate-400 hover:text-slate-600 hover:bg-slate-100 transition-colors"
        >
          <X className="w-3.5 h-3.5" />
        </button>
      )}
    </div>
  );
};
