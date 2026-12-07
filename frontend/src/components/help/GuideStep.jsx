export const GuideStep = ({ number, title, description }) => (
  <li className="flex items-start gap-3 p-3 rounded-xl bg-slate-50/90 border border-slate-200/80">
    <span className="w-6 h-6 rounded-full bg-primary text-white text-xs font-bold flex items-center justify-center shrink-0 mt-0.5">
      {number}
    </span>
    <div className="min-w-0 space-y-0.5">
      <p className="text-xs font-bold text-slate-900">{title}</p>
      <p className="text-xs text-slate-600 leading-relaxed">{description}</p>
    </div>
  </li>
);
