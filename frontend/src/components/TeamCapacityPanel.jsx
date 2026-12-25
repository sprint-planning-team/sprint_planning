import React from 'react';
import { AlertTriangle, CheckCircle2, Users } from 'lucide-react';
import { Avatar, ExperienceBadge } from './Badge';

export default function TeamCapacityPanel({ workload, selectedEmpFilter, onSelectEmpFilter }) {
  const totalAllocated = Math.round(workload.reduce((s, e) => s + e.allocatedHours, 0) * 10) / 10;
  const totalCapacity = Math.round(workload.reduce((s, e) => s + Number(e.maxCapacityHours || 0), 0) * 10) / 10;
  const totalPct = totalCapacity > 0 ? Math.round((totalAllocated / totalCapacity) * 100) : 0;

  return (
    <section className="rounded-2xl bg-white border border-slate-200/90 shadow-card overflow-hidden">
      <div className="px-4 py-3.5 border-b border-slate-100 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Users className="h-4 w-4 text-indigo-600" />
          <h2 className="text-sm font-semibold text-slate-900">Team Capacity & Workload</h2>
        </div>
        <span className="text-[11px] font-semibold text-slate-600 bg-slate-100 px-2 py-0.5 rounded-full">
          {totalAllocated} / {totalCapacity} hrs · {totalPct}%
        </span>
      </div>

      <div className="p-3.5 space-y-2.5">
        {selectedEmpFilter && (
          <button
            type="button"
            onClick={() => onSelectEmpFilter(null)}
            className="w-full text-center rounded-lg border border-indigo-200 bg-indigo-50 py-1.5 text-[11px] font-semibold text-indigo-700 hover:bg-indigo-100 transition-colors"
          >
            Clear assignee filter
          </button>
        )}

        {workload.map((member) => {
          const isSelected = selectedEmpFilter === member.id;
          const barWidth = Math.min(100, Math.max(0, member.utilizationPct));
          const barColor = member.overloaded
            ? 'bg-rose-500'
            : member.nearLimit
            ? 'bg-amber-500'
            : 'bg-emerald-500';
          const badgeColor = member.overloaded
            ? 'text-rose-700'
            : member.nearLimit
            ? 'text-amber-700'
            : 'text-emerald-700';

          return (
            <button
              key={member.id}
              type="button"
              onClick={() => onSelectEmpFilter(isSelected ? null : member.id)}
              className={`w-full text-left rounded-xl border p-3 transition-all ${
                isSelected
                  ? 'border-indigo-400 bg-indigo-50/40 ring-2 ring-indigo-100'
                  : member.overloaded
                  ? 'border-rose-200 bg-rose-50/30 hover:border-rose-300'
                  : 'border-slate-200/80 hover:border-slate-300 hover:bg-slate-50/60'
              }`}
            >
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2.5 min-w-0">
                  <Avatar name={member.name} color={member.avatarColor} size="sm" />
                  <div className="min-w-0">
                    <div className="text-xs font-semibold text-slate-900 truncate flex items-center gap-1.5">
                      <span>{member.name}</span>
                      {member.overloaded && (
                        <AlertTriangle className="h-3.5 w-3.5 text-rose-500 shrink-0" title="Overloaded" />
                      )}
                    </div>
                    <div className="flex items-center gap-1.5 mt-0.5">
                      <span className="text-[11px] text-slate-500 truncate">{member.role}</span>
                      <ExperienceBadge level={member.experienceLevel} />
                    </div>
                  </div>
                </div>
                <span className="text-[11px] font-medium text-slate-500 shrink-0">
                  {member.taskCount} task{member.taskCount === 1 ? '' : 's'}
                </span>
              </div>

              <div className="mt-3">
                <div className="flex items-center justify-between text-[11px] mb-1.5">
                  <span className="font-semibold text-slate-700">
                    {member.allocatedHours} / {member.maxCapacityHours} hrs
                  </span>
                  <span className={`font-semibold inline-flex items-center gap-1 ${badgeColor}`}>
                    {member.overloaded ? (
                      <>+{Math.abs(member.remainingHours)}h over ({member.utilizationPct}%)</>
                    ) : (
                      <>
                        {member.utilizationPct}%
                        {member.utilizationPct <= 85 && <CheckCircle2 className="h-3 w-3" />}
                      </>
                    )}
                  </span>
                </div>
                <div className="h-2 w-full rounded-full bg-slate-100 overflow-hidden">
                  <div
                    className={`h-full rounded-full transition-all duration-300 ${barColor}`}
                    style={{ width: `${barWidth}%` }}
                  />
                </div>
              </div>
            </button>
          );
        })}

        {workload.length === 0 && (
          <div className="py-8 text-center text-xs text-slate-400">
            No team members in this sprint.
          </div>
        )}

        <div className="pt-2 border-t border-slate-100 flex items-center justify-between text-[10px] text-slate-500 px-1">
          <span className="inline-flex items-center gap-1">
            <span className="h-2 w-2 rounded-full bg-emerald-500" /> Healthy (&lt;85%)
          </span>
          <span className="inline-flex items-center gap-1">
            <span className="h-2 w-2 rounded-full bg-amber-500" /> High (85–100%)
          </span>
          <span className="inline-flex items-center gap-1">
            <span className="h-2 w-2 rounded-full bg-rose-500" /> Overloaded
          </span>
        </div>
      </div>
    </section>
  );
}
