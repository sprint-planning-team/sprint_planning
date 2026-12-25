import React from 'react';
import { Clock, Target, AlertTriangle, CheckCircle2 } from 'lucide-react';

export default function StatsStrip({ sprint, workload }) {
  if (!sprint) return null;

  const totalAllocated = Math.round(
    workload.reduce((sum, w) => sum + w.allocatedHours, 0) * 10
  ) / 10;
  const totalCapacity = Math.round(
    workload.reduce((sum, w) => sum + Number(w.maxCapacityHours || 0), 0) * 10
  ) / 10;
  const bufferHrs = Math.round((totalCapacity - Number(sprint.effectiveCapacity || totalCapacity * 0.85)) * 10) / 10;
  const utilPct = totalCapacity > 0 ? Math.round((totalAllocated / totalCapacity) * 100) : 0;
  const highRisks = (sprint.riskFlags || []).filter((f) => f.severity === 'HIGH').length;
  const totalRisks = (sprint.riskFlags || []).length;

  const cards = [
    {
      label: 'Allocated Hours',
      value: `${totalAllocated} / ${totalCapacity}h`,
      sub: `${utilPct}% total · ${bufferHrs}h buffer reserved`,
      icon: Clock,
      iconBg: 'bg-indigo-50 text-indigo-600',
    },
    {
      label: 'Story Points',
      value: `${sprint.totalStoryPoints} pts`,
      sub: `${sprint.allocations?.length || 0} tasks assigned · ${sprint.unassignedTasks?.length || 0} deferred`,
      icon: Target,
      iconBg: 'bg-sky-50 text-sky-600',
    },
    {
      label: 'Duration & Engine',
      value: `${sprint.durationWeeks} weeks`,
      sub: `${sprint.aiProviderUsed} (${sprint.bufferPercentage}% buffer)`,
      icon: CheckCircle2,
      iconBg: 'bg-emerald-50 text-emerald-600',
    },
    {
      label: 'Risk & Flags',
      value: `${totalRisks}`,
      sub: highRisks > 0 ? `${highRisks} high severity flag${highRisks === 1 ? '' : 's'}` : 'All workloads balanced',
      icon: AlertTriangle,
      iconBg: highRisks > 0 ? 'bg-rose-50 text-rose-600' : 'bg-amber-50 text-amber-600',
    },
  ];

  return (
    <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-3.5">
      {cards.map((c) => {
        const Icon = c.icon;
        return (
          <div
            key={c.label}
            className="rounded-2xl bg-white border border-slate-200/80 p-4 shadow-card flex items-start justify-between gap-3"
          >
            <div className="min-w-0">
              <div className="text-xs font-medium text-slate-500">{c.label}</div>
              <div className="mt-1 text-xl font-bold tracking-tight text-slate-900">{c.value}</div>
              <div className="mt-1 text-[11px] text-slate-500 truncate">{c.sub}</div>
            </div>
            <div className={`rounded-xl p-2.5 shrink-0 ${c.iconBg}`}>
              <Icon className="h-4 w-4" />
            </div>
          </div>
        );
      })}
    </div>
  );
}
