import React, { useEffect, useState } from 'react';
import { SlidersHorizontal, Users, Sparkles, Loader2 } from 'lucide-react';
import { apiClient } from '../api/client';
import { computeTeamWorkload } from '../utils/capacity';
import TeamCapacityPanel from './TeamCapacityPanel';

export default function AllocationWorkbenchView({
  sprints,
  activeSprintId,
  employees,
  onGenerateWithWeights,
  onReassign,
  onToast,
}) {
  const [weights, setWeights] = useState({
    skillWeight: 40,
    capacityWeight: 30,
    experienceWeight: 20,
    balanceWeight: 10,
    allowSkillMismatch: false,
  });
  const [running, setRunning] = useState(false);

  useEffect(() => {
    apiClient.getAllocationWeights()
      .then((w) => {
        if (!w) return;
        setWeights({
          skillWeight: Math.round((w.skillWeight ?? 0.4) * 100),
          capacityWeight: Math.round((w.capacityWeight ?? 0.3) * 100),
          experienceWeight: Math.round((w.experienceWeight ?? 0.2) * 100),
          balanceWeight: Math.round((w.balanceWeight ?? 0.1) * 100),
          allowSkillMismatch: Boolean(w.allowSkillMismatch),
        });
      })
      .catch(() => {});
  }, []);

  const sprint = sprints.find((s) => s.id === activeSprintId) || sprints[0];
  const workload = computeTeamWorkload(sprint, employees);

  const handleRunWeighted = async () => {
    setRunning(true);
    try {
      await onGenerateWithWeights({
        sprintName: `Weighted Re-Allocation (${weights.skillWeight}/${weights.capacityWeight}/${weights.experienceWeight}/${weights.balanceWeight})`,
        durationWeeks: 2,
        bufferPercentage: 15,
        weights: {
          skillWeight: weights.skillWeight / 100,
          capacityWeight: weights.capacityWeight / 100,
          experienceWeight: weights.experienceWeight / 100,
          balanceWeight: weights.balanceWeight / 100,
          allowSkillMismatch: weights.allowSkillMismatch,
        },
      });
    } catch (err) {
      onToast?.({ type: 'error', message: err.message });
    } finally {
      setRunning(false);
    }
  };

  const sum = weights.skillWeight + weights.capacityWeight + weights.experienceWeight + weights.balanceWeight;

  return (
    <div className="space-y-5">
      <div className="rounded-2xl bg-white border border-slate-200 shadow-card p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
              <SlidersHorizontal className="h-4 w-4 text-indigo-600" />
              Configurable Weighted Allocation Engine
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Adjust scoring weights (auto-normalized on backend). Enforces capacity protection and skill mismatch gating.
            </p>
          </div>
          <button
            type="button"
            disabled={running}
            onClick={handleRunWeighted}
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 px-4 py-2 text-xs font-semibold text-white shadow-sm disabled:opacity-60"
          >
            {running ? <Loader2 className="h-4 w-4 animate-spin" /> : <Sparkles className="h-4 w-4" />}
            Generate Weighted Sprint
          </button>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {[
            { key: 'skillWeight', label: 'Skill Match' },
            { key: 'capacityWeight', label: 'Available Capacity' },
            { key: 'experienceWeight', label: 'Experience Suitability' },
            { key: 'balanceWeight', label: 'Workload Balance' },
          ].map((item) => (
            <div key={item.key} className="rounded-xl bg-slate-50 border border-slate-200 p-3">
              <div className="flex items-center justify-between text-xs font-semibold text-slate-700 mb-2">
                <span>{item.label}</span>
                <span className="text-indigo-700">{weights[item.key]}%</span>
              </div>
              <input
                type="range"
                min="0"
                max="100"
                value={weights[item.key]}
                onChange={(e) => setWeights((prev) => ({ ...prev, [item.key]: Number(e.target.value) }))}
                className="w-full accent-indigo-600"
              />
            </div>
          ))}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
          <label className="inline-flex items-center gap-2 font-medium text-slate-700 cursor-pointer">
            <input
              type="checkbox"
              checked={weights.allowSkillMismatch}
              onChange={(e) => setWeights((prev) => ({ ...prev, allowSkillMismatch: e.target.checked }))}
              className="rounded border-slate-300 text-indigo-600"
            />
            Allow assigning tasks to employees without matching skills (off by default)
          </label>
          <span className="text-slate-500">
            Weight sum: <strong className={sum === 100 ? 'text-emerald-700' : 'text-amber-700'}>{sum}%</strong> (normalized to 100% server-side)
          </span>
        </div>
      </div>

      {sprint && (
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
          <div className="xl:col-span-8 rounded-2xl bg-white border border-slate-200 shadow-card overflow-hidden">
            <div className="px-4 py-3 border-b border-slate-100 flex items-center gap-2 text-sm font-bold text-slate-900">
              <Users className="h-4 w-4 text-indigo-600" />
              Allocation Score Breakdown — {sprint.name}
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs min-w-[780px]">
                <thead>
                  <tr className="bg-slate-50 border-b border-slate-200 text-[10px] uppercase text-slate-500">
                    <th className="py-2.5 px-4">Task</th>
                    <th className="py-2.5 px-4">Assignee</th>
                    <th className="py-2.5 px-4">Score</th>
                    <th className="py-2.5 px-4">Skill / Cap / Exp / Bal</th>
                    <th className="py-2.5 px-4">Override</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {(sprint.allocations || []).map((a) => {
                    const bd = a.scoreBreakdown || {};
                    return (
                      <tr key={a.id} className="hover:bg-slate-50">
                        <td className="py-3 px-4">
                          <div className="font-semibold text-slate-900">{a.taskTitle}</div>
                          <div className="text-[10px] font-mono text-slate-400">{a.backlogItemId} · {a.estimatedHours}h</div>
                        </td>
                        <td className="py-3 px-4 font-medium">{a.assignedEmployeeName}</td>
                        <td className="py-3 px-4">
                          <span className="rounded-md bg-indigo-50 text-indigo-700 font-bold px-2 py-0.5">
                            {a.allocationScore ? `${a.allocationScore.toFixed(1)}` : `${a.skillMatchScore}`}
                          </span>
                        </td>
                        <td className="py-3 px-4 font-mono text-[11px] text-slate-600">
                          {bd.skill ?? a.skillMatchScore} / {bd.capacity ?? '—'} / {bd.experience ?? '—'} / {bd.balance ?? '—'}
                        </td>
                        <td className="py-3 px-4">
                          <select
                            value={a.assignedEmployeeId || ''}
                            onChange={(e) => onReassign(a.id, e.target.value)}
                            className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-[11px]"
                          >
                            {employees.map((e) => (
                              <option key={e.id} value={e.id}>{e.name}</option>
                            ))}
                          </select>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          <div className="xl:col-span-4">
            <TeamCapacityPanel workload={workload} selectedEmpFilter={null} onSelectEmpFilter={() => {}} />
          </div>
        </div>
      )}
    </div>
  );
}
