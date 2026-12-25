import React from 'react';
import { CheckCircle2, AlertTriangle, Info, X } from 'lucide-react';

export default function Toast({ toast, onDismiss }) {
  if (!toast) return null;
  const styles = {
    success: 'bg-emerald-950 text-emerald-50 border-emerald-800',
    error: 'bg-rose-950 text-rose-50 border-rose-800',
    info: 'bg-slate-900 text-white border-slate-700',
  };
  const icons = {
    success: <CheckCircle2 className="h-4 w-4 text-emerald-400 shrink-0" />,
    error: <AlertTriangle className="h-4 w-4 text-rose-400 shrink-0" />,
    info: <Info className="h-4 w-4 text-indigo-400 shrink-0" />,
  };

  return (
    <div className="fixed bottom-5 right-5 z-[60] max-w-md animate-fade-in">
      <div
        className={`flex items-center gap-3 rounded-xl border px-4 py-3 text-sm font-medium shadow-xl ${
          styles[toast.type] || styles.info
        }`}
      >
        {icons[toast.type] || icons.info}
        <span className="leading-snug">{toast.message}</span>
        <button
          type="button"
          onClick={onDismiss}
          className="ml-2 rounded p-0.5 opacity-70 hover:opacity-100"
          aria-label="Dismiss notification"
        >
          <X className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}
