import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  Code2,
  Download,
  FileJson,
  FileSpreadsheet,
  LayoutGrid,
  Columns3,
  Search,
  Sparkles,
  Trash2,
  Clock,
  Link2,
} from 'lucide-react';
import StatsStrip from './StatsStrip';
import AllocationCard from './AllocationCard';
import TeamCapacityPanel from './TeamCapacityPanel';
import AiPromptInspector from './AiPromptInspector';
import { PriorityBadge } from './Badge';
import { computeTeamWorkload } from '../utils/capacity';
import { downloadFile, sprintToCsv } from '../utils/csv';

const COLUMNS = [
  { id: 'TODO', label: 'To Do', accent: 'bg-slate-400' },
  { id: 'IN_PROGRESS', label: 'In Progress', accent: 'bg-sky-500' },
  { id: 'REVIEW', label: 'In Review', accent: 'bg-amber-500' },
  { id: 'DONE', label: 'Done', accent: 'bg-emerald-500' },
];

export default function SprintBoardView({
  sprints,
  activeSprintId,
  onSelectSprint,
  employees,
  onReassign,
  onStatusChange,
  onTrackingChange,
  onSprintStatusChange,
  onDeleteSprint,
  onOpenGenerate,
  busy,
}) {
  const [search, setSearch] = useState('');
  const [priorityFilter, setPriorityFilter] = useState('ALL');
  const [empFilter, setEmpFilter] = useState(null);
  const [layout, setLayout] = useState('grid'); // 'grid' | 'kanban'
  const [inspectorOpen, setInspectorOpen] = useState(false);

  const sprint = sprints.find((s) => s.id === activeSprintId) || sprints[0] || null;

  const workload = useMemo(
    () => computeTeamWorkload(sprint, employees),
    [sprint, employees]
  );

  const workloadByEmp = useMemo(() => {
    const map = {};
    workload.forEach((w) => {
      map[w.id] = w;
    });
    return map;
  }, [workload]);

  const filteredAllocations = useMemo(() => {
    if (!sprint) return [];
    return (sprint.allocations || []).filter((a) => {
      if (empFilter && a.assignedEmployeeId !== empFilter) return false;
      if (priorityFilter !== 'ALL' && a.priority !== priorityFilter) return false;
      if (search.trim()) {
        const q = search.trim().toLowerCase();
        const hit =
          a.backlogItemId?.toLowerCase().includes(q) ||
          a.taskTitle?.toLowerCase().includes(q) ||
          a.assignedEmployeeName?.toLowerCase().includes(q) ||
          a.allocationReason?.toLowerCase().includes(q);
        if (!hit) return false;
      }
      return true;
    });
  }, [sprint, empFilter, priorityFilter, search]);

  if (!sprint) {
    return (
      <div className="rounded-3xl bg-white border border-dashed border-slate-300 p-12 text-center shadow-card">
        <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-indigo-50 text-indigo-600 mb-4">
          <Sparkles className="h-7 w-7" />
        </div>
        <h2 className="text-lg font-bold text-slate-900">No Sprint Plans Yet</h2>
        <p className="mt-1.5 text-sm text-slate-500 max-w-md mx-auto">
          Run the AI Sprint Generator to automatically prioritize your backlog, reserve a capacity buffer,
          and produce explainable task assignments.
        </p>
        <button
          type="button"
          onClick={onOpenGenerate}
          className="mt-6 inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white hover:bg-indigo-700 shadow-sm transition-colors"
        >
          <Sparkles className="h-4 w-4" />
          Generate Your First Sprint
        </button>
      </div>
    );
  }

  const handleExportJson = () => {
    downloadFile(
      `${sprint.id}.json`,
      JSON.stringify(sprint, null, 2),
      'application/json'
    );
  };

  const handleExportCsv = () => {
    downloadFile(`${sprint.id}.csv`, sprintToCsv(sprint), 'text/csv;charset=utf-8;');
  };

  const riskFlags = sprint.riskFlags || [];
  const availableTeam = sprint.teamMembers?.length ? sprint.teamMembers : employees;

  return (
    <div className="space-y-5">
      {/* Sprint Switcher + Goal Banner */}
      <section className="rounded-2xl bg-gradient-to-br from-slate-900 via-indigo-950 to-slate-900 text-white p-5 sm:p-6 shadow-soft relative overflow-hidden">
        <div className="absolute -right-12 -top-12 h-48 w-48 rounded-full bg-indigo-500/20 blur-3xl pointer-events-none" />
        <div className="relative flex flex-col lg:flex-row lg:items-start lg:justify-between gap-4">
          <div className="space-y-2 max-w-3xl">
            <div className="flex items-center gap-2 flex-wrap">
              <select
                value={sprint.id}
                onChange={(e) => {
                  setEmpFilter(null);
                  onSelectSprint(e.target.value);
                }}
                className="rounded-lg bg-white/10 hover:bg-white/15 border border-white/15 px-3 py-1.5 text-xs font-semibold text-white outline-none cursor-pointer"
                aria-label="Select sprint"
              >
                {sprints.map((s) => (
                  <option key={s.id} value={s.id} className="text-slate-900 bg-white">
                    {s.name} ({s.id})
                  </option>
                ))}
              </select>
              <span className="inline-flex items-center gap-1 rounded-full bg-indigo-500/25 border border-indigo-400/30 px-2.5 py-0.5 text-[11px] font-medium text-indigo-100">
                <Sparkles className="h-3 w-3" />
                {sprint.aiProviderUsed}
              </span>
              {onSprintStatusChange && (
                <select
                  value={sprint.status || 'ACTIVE'}
                  onChange={(e) => onSprintStatusChange(sprint.id, e.target.value)}
                  className="rounded-full bg-emerald-500/20 border border-emerald-400/30 px-2.5 py-0.5 text-[11px] font-semibold text-emerald-100 outline-none cursor-pointer"
                  aria-label="Sprint lifecycle status"
                >
                  <option value="PLANNED" className="text-slate-900 bg-white">PLANNED</option>
                  <option value="ACTIVE" className="text-slate-900 bg-white">ACTIVE</option>
                  <option value="COMPLETED" className="text-slate-900 bg-white">COMPLETED</option>
                  <option value="DELAYED" className="text-slate-900 bg-white">DELAYED</option>
                </select>
              )}
            </div>
            <h2 className="text-lg sm:text-xl font-bold tracking-tight">{sprint.name}</h2>
            <p className="text-sm text-indigo-100/90 leading-relaxed">
              <span className="font-semibold text-white">Sprint Goal:</span> {sprint.goal}
            </p>
            {sprint.aiSummary && (
              <p className="text-xs text-slate-300/90">{sprint.aiSummary}</p>
            )}
          </div>

          <div className="flex items-center flex-wrap gap-2 shrink-0">
            <button
              type="button"
              onClick={() => setInspectorOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 hover:bg-white/20 border border-white/15 px-3 py-2 text-xs font-semibold text-white transition-colors"
            >
              <Code2 className="h-3.5 w-3.5" />
              Inspect AI JSON
            </button>
            <button
              type="button"
              onClick={handleExportCsv}
              className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 hover:bg-white/20 border border-white/15 px-3 py-2 text-xs font-semibold text-white transition-colors"
            >
              <FileSpreadsheet className="h-3.5 w-3.5" />
              CSV
            </button>
            <button
              type="button"
              onClick={handleExportJson}
              className="inline-flex items-center gap-1.5 rounded-lg bg-white text-slate-900 hover:bg-indigo-50 px-3 py-2 text-xs font-semibold transition-colors shadow-sm"
            >
              <FileJson className="h-3.5 w-3.5" />
              <Download className="h-3 w-3 -ml-0.5" />
              Export JSON
            </button>
            {sprints.length > 1 && (
              <button
                type="button"
                onClick={() => onDeleteSprint(sprint.id)}
                className="inline-flex items-center rounded-lg bg-rose-500/20 hover:bg-rose-500/35 border border-rose-400/30 p-2 text-rose-100 transition-colors"
                title="Delete this sprint"
              >
                <Trash2 className="h-3.5 w-3.5" />
              </button>
            )}
          </div>
        </div>
      </section>

      {/* KPI Strip */}
      <StatsStrip sprint={sprint} workload={workload} />

      {/* Risk & Flags Strip */}
      {riskFlags.length > 0 && (
        <section className="rounded-2xl bg-amber-50/70 border border-amber-200/80 p-4">
          <div className="flex items-center gap-2 mb-2.5">
            <AlertTriangle className="h-4 w-4 text-amber-600" />
            <h3 className="text-xs font-bold uppercase tracking-wider text-amber-900">
              AI Risk Flags & Planning Alerts ({riskFlags.length})
            </h3>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-2.5">
            {riskFlags.map((flag, i) => {
              const isHigh = flag.severity === 'HIGH';
              return (
                <div
                  key={`${flag.type}-${flag.referenceId}-${i}`}
                  className={`rounded-xl border px-3 py-2.5 text-xs ${
                    isHigh
                      ? 'bg-rose-50 border-rose-200 text-rose-950'
                      : 'bg-white border-amber-200 text-slate-800'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2 mb-0.5">
                    <span className="font-semibold truncate">{flag.title}</span>
                    <span
                      className={`text-[10px] font-bold px-1.5 py-0.5 rounded uppercase shrink-0 ${
                        isHigh ? 'bg-rose-200/80 text-rose-800' : 'bg-amber-100 text-amber-800'
                      }`}
                    >
                      {flag.type.replace('_', ' ')}
                    </span>
                  </div>
                  <p className="text-[11px] opacity-80 leading-snug">{flag.description}</p>
                </div>
              );
            })}
          </div>
        </section>
      )}

      {/* Main Split: Board + Sticky Team Capacity Panel */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
        <div className="xl:col-span-8 space-y-4">
          {/* Toolbar */}
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 bg-white rounded-2xl border border-slate-200/90 p-3 shadow-card">
            <div className="relative flex-1 max-w-sm">
              <Search className="h-4 w-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search task, assignee, or reason..."
                className="w-full rounded-lg border border-slate-200 bg-slate-50 focus:bg-white pl-9 pr-3 py-1.5 text-xs text-slate-800 outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100 transition-colors"
              />
            </div>

            <div className="flex items-center gap-2 flex-wrap">
              <select
                value={priorityFilter}
                onChange={(e) => setPriorityFilter(e.target.value)}
                className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-medium text-slate-700 outline-none"
                aria-label="Filter by priority"
              >
                <option value="ALL">All Priorities</option>
                <option value="High">High Priority</option>
                <option value="Medium">Medium Priority</option>
                <option value="Low">Low Priority</option>
              </select>

              <div className="inline-flex rounded-lg bg-slate-100 p-0.5">
                <button
                  type="button"
                  onClick={() => setLayout('grid')}
                  className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-semibold transition-colors ${
                    layout === 'grid' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600'
                  }`}
                >
                  <LayoutGrid className="h-3.5 w-3.5" /> Cards
                </button>
                <button
                  type="button"
                  onClick={() => setLayout('kanban')}
                  className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-semibold transition-colors ${
                    layout === 'kanban' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600'
                  }`}
                >
                  <Columns3 className="h-3.5 w-3.5" /> Board
                </button>
              </div>
            </div>
          </div>

          {/* Allocation Cards or Kanban Columns */}
          {layout === 'grid' ? (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
              {filteredAllocations.map((alloc) => (
                <AllocationCard
                  key={alloc.id}
                  allocation={alloc}
                  employees={availableTeam}
                  workloadByEmp={workloadByEmp}
                  onReassign={onReassign}
                  onStatusChange={onStatusChange}
                  onTrackingChange={onTrackingChange}
                  busy={busy}
                />
              ))}
              {filteredAllocations.length === 0 && (
                <div className="md:col-span-2 rounded-2xl bg-white border border-dashed border-slate-300 p-10 text-center text-sm text-slate-500">
                  No allocated tasks match the current filters.
                </div>
              )}
            </div>
          ) : (
            <div className="overflow-x-auto pb-2">
              <div className="grid grid-cols-4 gap-3 min-w-[920px]">
                {COLUMNS.map((col) => {
                  const colItems = filteredAllocations.filter((a) => (a.status || 'TODO') === col.id);
                  return (
                    <div
                      key={col.id}
                      className="rounded-2xl bg-slate-100/80 border border-slate-200/80 p-2.5 flex flex-col gap-2.5 min-h-[260px]"
                    >
                      <div className="flex items-center justify-between px-1.5 py-1">
                        <span className="inline-flex items-center gap-2 text-xs font-bold text-slate-700">
                          <span className={`h-2 w-2 rounded-full ${col.accent}`} />
                          {col.label}
                        </span>
                        <span className="rounded-full bg-white border border-slate-200 px-2 py-0.5 text-[11px] font-semibold text-slate-600">
                          {colItems.length}
                        </span>
                      </div>
                      {colItems.map((alloc) => (
                        <AllocationCard
                          key={alloc.id}
                          allocation={alloc}
                          employees={availableTeam}
                          workloadByEmp={workloadByEmp}
                          onReassign={onReassign}
                          onStatusChange={onStatusChange}
                          busy={busy}
                        />
                      ))}
                      {colItems.length === 0 && (
                        <div className="flex-1 flex items-center justify-center text-[11px] text-slate-400 border border-dashed border-slate-300/70 rounded-xl p-4">
                          No tasks
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {/* Unassigned / Deferred Tasks */}
          {sprint.unassignedTasks?.length > 0 && (
            <section className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-4">
              <h3 className="text-sm font-semibold text-slate-900 mb-3">
                Deferred / Unassigned Tasks ({sprint.unassignedTasks.length})
              </h3>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
                {sprint.unassignedTasks.map((task) => (
                  <div
                    key={task.id}
                    className="rounded-xl border border-dashed border-slate-300 bg-slate-50/70 p-3 space-y-1.5"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono text-[11px] font-semibold text-slate-500">{task.id}</span>
                      <PriorityBadge priority={task.priority} />
                    </div>
                    <div className="text-xs font-semibold text-slate-800">{task.title}</div>
                    <div className="flex items-center gap-3 text-[11px] text-slate-500">
                      <span className="inline-flex items-center gap-1">
                        <Clock className="h-3 w-3" /> {task.estimatedHours} hrs
                      </span>
                      <span>{task.storyPoints} pts</span>
                      {task.dependencies?.length > 0 && (
                        <span className="inline-flex items-center gap-1 text-amber-700">
                          <Link2 className="h-3 w-3" /> {task.dependencies.join(', ')}
                        </span>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </section>
          )}
        </div>

        {/* Team Capacity Sidebar Panel */}
        <div className="xl:col-span-4 xl:sticky xl:top-20">
          <TeamCapacityPanel
            workload={workload}
            selectedEmpFilter={empFilter}
            onSelectEmpFilter={setEmpFilter}
          />
        </div>
      </div>

      <AiPromptInspector
        open={inspectorOpen}
        onClose={() => setInspectorOpen(false)}
        sprint={sprint}
      />
    </div>
  );
}
