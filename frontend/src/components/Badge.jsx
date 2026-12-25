import React from 'react';

export function PriorityBadge({ priority }) {
  const styles = {
    High: 'bg-rose-50 text-rose-700 ring-rose-200/80',
    Medium: 'bg-amber-50 text-amber-700 ring-amber-200/80',
    Low: 'bg-slate-100 text-slate-600 ring-slate-200/80',
  };
  const dot = {
    High: 'bg-rose-500',
    Medium: 'bg-amber-500',
    Low: 'bg-slate-400',
  };
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ring-inset ${
        styles[priority] || styles.Medium
      }`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${dot[priority] || dot.Medium}`} />
      {priority}
    </span>
  );
}

export function ExperienceBadge({ level }) {
  const styles = {
    Senior: 'bg-indigo-50 text-indigo-700 ring-indigo-200/80',
    Mid: 'bg-sky-50 text-sky-700 ring-sky-200/80',
    Junior: 'bg-emerald-50 text-emerald-700 ring-emerald-200/80',
  };
  return (
    <span
      className={`inline-flex items-center rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${
        styles[level] || styles.Mid
      }`}
    >
      {level}
    </span>
  );
}

export function Avatar({ name, color = '#6366f1', size = 'md' }) {
  const initials = (name || '?')
    .split(' ')
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0].toUpperCase())
    .join('');

  const sizeClasses = {
    xs: 'h-6 w-6 text-[10px]',
    sm: 'h-7 w-7 text-[11px]',
    md: 'h-9 w-9 text-xs',
    lg: 'h-11 w-11 text-sm',
  };

  return (
    <div
      className={`inline-flex items-center justify-center rounded-full font-semibold text-white shrink-0 ring-2 ring-white shadow-sm ${
        sizeClasses[size] || sizeClasses.md
      }`}
      style={{ backgroundColor: color }}
      title={name}
    >
      {initials}
    </div>
  );
}
