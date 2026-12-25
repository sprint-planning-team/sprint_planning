import React from 'react';

export default function SkillTag({ name, level }) {
  const levelStyles = {
    Expert: 'bg-indigo-50/80 text-indigo-700 border-indigo-200/70',
    Intermediate: 'bg-slate-50 text-slate-700 border-slate-200',
    Beginner: 'bg-slate-50 text-slate-500 border-slate-200/80',
  };

  const levelDot = {
    Expert: 'bg-indigo-500',
    Intermediate: 'bg-sky-500',
    Beginner: 'bg-slate-400',
  };

  if (!level) {
    return (
      <span className="inline-flex items-center rounded-md border border-slate-200 bg-slate-50 px-2 py-0.5 text-[11px] font-medium text-slate-700">
        {name}
      </span>
    );
  }

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-md border px-2 py-0.5 text-[11px] font-medium ${
        levelStyles[level] || levelStyles.Intermediate
      }`}
      title={`${name}: ${level}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${levelDot[level] || levelDot.Intermediate}`} />
      <span>{name}</span>
      <span className="text-[10px] opacity-70">{level.slice(0, 3)}</span>
    </span>
  );
}
