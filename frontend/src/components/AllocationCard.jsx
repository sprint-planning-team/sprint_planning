import React from 'react';
import {
  Sparkles,
  Clock,
  Link2,
  UserCog,
  CheckCircle2,
  AlertCircle,
} from 'lucide-react';
import { Avatar, PriorityBadge } from './Badge';
import SkillTag from './SkillTag';
import { TASK_STATUSES } from '../data/seedData';

const STATUS_LABELS = {
  TODO: 'To Do',
  IN_PROGRESS: 'In Progress',
  REVIEW: 'In Review',
  DONE: 'Done',
};

const STATUS_STYLES = {
  TODO: 'bg-slate-100 text-slate-700 border-slate-200',
  IN_PROGRESS: 'bg-sky-50 text-sky-700 border-sky-200',
  REVIEW: 'bg-amber-50 text-amber-700 border-amber-200',
  DONE: 'bg-emerald-50 text-emerald-700 border-emerald-200',
};

export default function AllocationCard({
  allocation,
  employees,
  workloadByEmp,
  onReassign,
  onStatusChange,
  onTrackingChange,
  busy,
}) {
  const matchColor =
    allocation.skillMatchScore >= 80
      ? 'text-emerald-700 bg-emerald-50 border-emerald-200/80'
      : allocation.skillMatchScore >= 55
      ? 'text-amber-700 bg-amber-50 border-amber-200/80'
      : 'text-rose-700 bg-rose-50 border-rose-200/80';

  const currentEmpLoad = workloadByEmp?.[allocation.assignedEmployeeId];

  return (
    <article className="group rounded-2xl bg-white border border-slate-200/90 hover:border-indigo-200 shadow-card hover:shadow-soft transition-all p-4 flex flex-col gap-3.5">
      {/* Top Row: ID, Priority, Status */}
      <div className="flex items-start justify-between gap-2 flex-wrap">
        <div className="flex items-center gap-2 flex-wrap">
          <span className="font-mono text-[11px] font-semibold text-slate-500 bg-slate-100 px-2 py-0.5 rounded-md">
            {allocation.backlogItemId}
          </span>
          <PriorityBadge priority={allocation.priority} />
          {allocation.manuallyOverridden && (
            <span className="inline-flex items-center gap-1 rounded-full bg-violet-50 text-violet-700 ring-1 ring-inset ring-violet-200 px-2 py-0.5 text-[11px] font-medium">
              <UserCog className="h-3 w-3" />
              Manual Override
            </span>
          )}
        </div>

        <select
          value={allocation.status || 'TODO'}
          onChange={(e) => onStatusChange(allocation.id, e.target.value)}
          disabled={busy}
          className={`rounded-lg border px-2 py-1 text-[11px] font-semibold outline-none cursor-pointer transition-colors ${
            STATUS_STYLES[allocation.status] || STATUS_STYLES.TODO
          }`}
          aria-label={`Change status for ${allocation.taskTitle}`}
        >
          {TASK_STATUSES.map((st) => (
            <option key={st} value={st} className="bg-white text-slate-800">
              {STATUS_LABELS[st]}
            </option>
          ))}
        </select>
      </div>

      {/* Title & Description */}
      <div>
        <h3 className="text-sm font-semibold text-slate-900 leading-snug">
          {allocation.taskTitle}
        </h3>
        {allocation.taskDescription && (
          <p className="mt-1 text-xs text-slate-500 leading-relaxed line-clamp-2">
            {allocation.taskDescription}
          </p>
        )}
      </div>

      {/* Metadata pills: Hours, Points, Skill Match, Dependencies */}
      <div className="flex items-center flex-wrap gap-2 text-[11px]">
        <span className="inline-flex items-center gap-1 rounded-md bg-slate-50 border border-slate-200/80 px-2 py-0.5 font-medium text-slate-700">
          <Clock className="h-3 w-3 text-slate-400" />
          {allocation.estimatedHours} hrs
        </span>
        <span className="inline-flex items-center rounded-md bg-slate-50 border border-slate-200/80 px-2 py-0.5 font-medium text-slate-700">
          {allocation.storyPoints} pts
        </span>
        <span
          className={`inline-flex items-center gap-1 rounded-md border px-2 py-0.5 font-semibold ${matchColor}`}
          title="Computed skill match score"
        >
          {allocation.skillMatchScore >= 55 ? (
            <CheckCircle2 className="h-3 w-3" />
          ) : (
            <AlertCircle className="h-3 w-3" />
          )}
          {allocation.skillMatchScore}% Match
        </span>
        {allocation.dependencies?.length > 0 && (
          <span
            className="inline-flex items-center gap-1 rounded-md bg-amber-50 border border-amber-200/80 px-2 py-0.5 font-medium text-amber-800"
            title={`Depends on: ${allocation.dependencies.join(', ')}`}
          >
            <Link2 className="h-3 w-3" />
            Deps: {allocation.dependencies.join(', ')}
          </span>
        )}
      </div>

      {/* Required Skills */}
      {allocation.requiredSkills?.length > 0 && (
        <div className="flex flex-wrap gap-1.5">
          {allocation.requiredSkills.map((sk) => (
            <SkillTag key={sk} name={sk} />
          ))}
        </div>
      )}

      {/* Explainable AI Allocation Reason Callout */}
      <div
        className={`rounded-xl border px-3 py-2.5 text-xs leading-relaxed ${
          allocation.manuallyOverridden
            ? 'bg-violet-50/70 border-violet-200/80 text-violet-900'
            : 'bg-indigo-50/70 border-indigo-200/70 text-indigo-950'
        }`}
      >
        <div className="flex items-center justify-between gap-2 text-[10px] font-bold uppercase tracking-wider mb-1 opacity-80">
          <span className="inline-flex items-center gap-1.5">
            <Sparkles className="h-3 w-3 shrink-0" />
            {allocation.manuallyOverridden ? 'Override Rationale' : 'AI Allocation Reason'}
          </span>
          {allocation.allocationScore > 0 && (
            <span className="font-mono">Score {Number(allocation.allocationScore).toFixed(1)}</span>
          )}
        </div>
        <p>{allocation.allocationReason}</p>
      </div>

      {/* Monitoring Controls: Actual Hours, Blocked, Delayed */}
      {onTrackingChange && (
        <div className="flex items-center justify-between gap-2 flex-wrap text-[11px] bg-slate-50 border border-slate-200/70 rounded-lg px-2.5 py-1.5">
          <div className="flex items-center gap-1.5">
            <span className="text-slate-500 font-medium">Actual:</span>
            <input
              type="number"
              min="0"
              step="0.5"
              defaultValue={allocation.actualHours ?? ''}
              placeholder="hrs"
              onBlur={(e) => {
                if (e.target.value !== '') {
                  onTrackingChange(allocation.id, { actualHours: Number(e.target.value) });
                }
              }}
              className="w-14 rounded border border-slate-200 bg-white px-1.5 py-0.5 text-[11px] text-right outline-none focus:border-indigo-400"
            />
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => onTrackingChange(allocation.id, { blocked: !allocation.blocked })}
              className={`rounded-md px-2 py-0.5 text-[10px] font-bold border transition-colors ${
                allocation.blocked
                  ? 'bg-rose-100 text-rose-700 border-rose-300'
                  : 'bg-white text-slate-500 border-slate-200 hover:bg-slate-100'
              }`}
            >
              {allocation.blocked ? 'Blocked ✓' : 'Blocked'}
            </button>
            <button
              type="button"
              onClick={() => onTrackingChange(allocation.id, { delayed: !allocation.delayed })}
              className={`rounded-md px-2 py-0.5 text-[10px] font-bold border transition-colors ${
                allocation.delayed
                  ? 'bg-amber-100 text-amber-800 border-amber-300'
                  : 'bg-white text-slate-500 border-slate-200 hover:bg-slate-100'
              }`}
            >
              {allocation.delayed ? 'Delayed ✓' : 'Delayed'}
            </button>
          </div>
        </div>
      )}

      {/* Assignee + Human-in-the-loop Override Selector */}
      <div className="pt-2.5 border-t border-slate-100 flex items-center justify-between gap-3 flex-wrap mt-auto">
        <div className="flex items-center gap-2.5 min-w-0">
          <Avatar
            name={allocation.assignedEmployeeName}
            color={allocation.assignedEmployeeAvatarColor}
            size="sm"
          />
          <div className="min-w-0">
            <div className="text-xs font-semibold text-slate-900 truncate">
              {allocation.assignedEmployeeName}
            </div>
            <div className="text-[11px] text-slate-500 truncate">
              {allocation.assignedEmployeeRole}
              {currentEmpLoad ? (
                <span
                  className={
                    currentEmpLoad.overloaded
                      ? ' text-rose-600 font-semibold'
                      : ' text-slate-400'
                  }
                >
                  {' '}
                  · {currentEmpLoad.allocatedHours}/{currentEmpLoad.maxCapacityHours}h
                </span>
              ) : null}
            </div>
          </div>
        </div>

        <div className="flex items-center gap-1.5">
          <label className="sr-only" htmlFor={`reassign-${allocation.id}`}>
            Reassign {allocation.taskTitle}
          </label>
          <select
            id={`reassign-${allocation.id}`}
            value={allocation.assignedEmployeeId || ''}
            disabled={busy}
            onChange={(e) => {
              if (e.target.value && e.target.value !== allocation.assignedEmployeeId) {
                onReassign(allocation.id, e.target.value);
              }
            }}
            className="max-w-[165px] rounded-lg border border-slate-200 bg-slate-50 hover:bg-white px-2.5 py-1.5 text-[11px] font-medium text-slate-700 outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100 cursor-pointer transition-colors"
            title="Manually reassign task (updates capacity bars dynamically)"
          >
            {employees.map((emp) => {
              const wl = workloadByEmp?.[emp.id];
              const rem = wl ? wl.remainingHours : emp.maxCapacityHours;
              return (
                <option key={emp.id} value={emp.id}>
                  {emp.name} ({rem}h free)
                </option>
              );
            })}
          </select>
        </div>
      </div>
    </article>
  );
}
