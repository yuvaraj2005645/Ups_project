import { Link } from "react-router-dom";
import { ChevronRight, Home } from "lucide-react";

export const Breadcrumb = ({ items, className = "" }) => {
  return (
    <nav className={`flex items-center text-xs text-slate-500 min-w-0 ${className}`} aria-label="Breadcrumb">
      <ol className="flex flex-wrap items-center gap-x-1 gap-y-1 sm:gap-x-1.5 min-w-0">
        <li className="inline-flex items-center shrink-0">
          <Link
            to="/dashboard"
            className="inline-flex items-center py-1 text-slate-500 hover:text-primary transition-colors"
          >
            <Home className="w-3.5 h-3.5 mr-1 shrink-0" />
            <span>Home</span>
          </Link>
        </li>
        {items.map((item, index) => {
          const isLast = index === items.length - 1;
          return (
            <li key={index} className="inline-flex items-center min-w-0">
              <ChevronRight className="w-3.5 h-3.5 text-slate-400 mx-0.5 shrink-0" />
              {isLast || !item.path ? (
                <span className="font-semibold text-slate-800 truncate max-w-[180px] sm:max-w-xs py-1">
                  {item.label}
                </span>
              ) : (
                <Link
                  to={item.path}
                  className="text-slate-500 hover:text-primary transition-colors truncate max-w-[140px] sm:max-w-xs py-1"
                >
                  {item.label}
                </Link>
              )}
            </li>
          );
        })}
      </ol>
    </nav>
  );
};
