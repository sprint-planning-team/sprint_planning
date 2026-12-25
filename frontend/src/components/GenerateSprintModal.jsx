import React, { useEffect, useState } from 'react';
import { Sparkles, CheckSquare, Square, Loader2 } from 'lucide-react';
import Modal from './Modal';
import { PriorityBadge } from './Badge';

export default function GenerateSprintModal({
  open,
  onClose,
  employees,
  backlogItems,
  health,
  onGenerate,
}) {
  const [sprintName, setSprintName] = useState('');
  const [sprintGoal, setSprintGoal] = useState('');
  const [durationWeeks, setDurationWeeks] = useState(2);
  const [bufferPercentage, setBufferPercentage] = useState(15);
  const [provider, setProvider] = useState('auto');
  const [selectedEmpIds, setSelectedEmpIds] = useState([]);
  const [selectedTaskIds, setSelectedTaskIds] = useState([]);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (open) {
      setSelectedEmpIds(employees.map((e) => e.id));
      setSelectedTaskIds(backlogItems.map((t) => t.id));
      setSprintName('');
      setSprintGoal('');
    }
  }, [open, employees, backlogItems]);

  const toggleEmp = (id) => {
    setSelectedEmpIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  };

  const toggleTask = (id) => {
    setSelectedTaskIds((prev) =>
      prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]
    );
  };

  const totalTeamCap = employees
    .filter((e) => selectedEmpIds.includes(e.id))
    .reduce((s, e) => s + Number(e.maxCapacityHours || 0), 0);
  const effectiveCap = Math.round(totalTeamCap * (1 - bufferPercentage / 100) * 10) / 10;
  const selectedDemand = backlogItems
    .filter((t) => selectedTaskIds.includes(t.id))
    .reduce((s, t) => s + Number(t.estimatedHours || 0), 0);

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!selectedEmpIds.length || !selectedTaskIds.length) return;
    setSubmitting(true);
    try {
      await onGenerate({
        sprintName: sprintName.trim() || undefined,
        sprintGoal: sprintGoal.trim() || undefined,
        durationWeeks: Number(durationWeeks),
        bufferPercentage: Number(bufferPercentage),
        employeeIds: selectedEmpIds,
        backlogItemIds: selectedTaskIds,
        preferredProvider: provider === 'auto' ? undefined : provider,
      });
      onClose();
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Generate AI Sprint Plan"
      subtitle="Select team members, candidate backlog items, and capacity buffer for strict JSON allocation."
      maxWidth="max-w-3xl"
      footer={
        <div className="w-full flex items-center justify-between gap-3 flex-wrap">
          <div className="text-xs text-slate-600">
            Effective capacity:{' '}
            <strong className="text-slate-900">{effectiveCap}h</strong> ({bufferPercentage}% buffer of {totalTeamCap}h)
            {' · '}Demand: <strong className={selectedDemand > effectiveCap ? 'text-amber-700' : 'text-emerald-700'}>{selectedDemand}h</strong>
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              form="generate-sprint-form"
              disabled={submitting || !selectedEmpIds.length || !selectedTaskIds.length}
              className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 px-4 py-2 text-xs font-semibold text-white shadow-sm disabled:opacity-60"
            >
              {submitting ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              ) : (
                <Sparkles className="h-3.5 w-3.5" />
              )}
              {submitting ? 'Generating Plan...' : 'Generate Sprint Plan'}
            </button>
          </div>
        </div>
      }
    >
      <form id="generate-sprint-form" onSubmit={handleSubmit} className="space-y-5">
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Sprint Name (optional)</label>
            <input
              type="text"
              value={sprintName}
              onChange={(e) => setSprintName(e.target.value)}
              placeholder="e.g. Sprint 25 — Auth & Billing"
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
            />
          </div>
          <div className="grid grid-cols-2 gap-2.5">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Duration</label>
              <select
                value={durationWeeks}
                onChange={(e) => setDurationWeeks(e.target.value)}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm bg-white outline-none"
              >
                <option value={1}>1 week</option>
                <option value={2}>2 weeks</option>
                <option value={3}>3 weeks</option>
                <option value={4}>4 weeks</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Buffer (%)</label>
              <input
                type="number"
                min="0"
                max="35"
                value={bufferPercentage}
                onChange={(e) => setBufferPercentage(e.target.value)}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
              />
            </div>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5">
          <div className="sm:col-span-2">
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Sprint Goal (optional — AI drafts one if blank)
            </label>
            <input
              type="text"
              value={sprintGoal}
              onChange={(e) => setSprintGoal(e.target.value)}
              placeholder="Leave blank for an AI-drafted outcome-focused goal..."
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">AI Provider</label>
            <select
              value={provider}
              onChange={(e) => setProvider(e.target.value)}
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm bg-white outline-none"
            >
              <option value="auto">Auto ({health?.ai?.activeProvider || 'heuristic'})</option>
              <option value="gemini">Google Gemini</option>
              <option value="openai">OpenAI GPT</option>
              <option value="heuristic">Local Heuristic Engine</option>
            </select>
          </div>
        </div>

        {/* Selectable Lists */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="rounded-xl border border-slate-200 overflow-hidden">
            <div className="flex items-center justify-between bg-slate-50 px-3 py-2 border-b border-slate-200">
              <span className="text-xs font-semibold text-slate-800">
                Available Team ({selectedEmpIds.length}/{employees.length})
              </span>
              <button
                type="button"
                onClick={() =>
                  setSelectedEmpIds(
                    selectedEmpIds.length === employees.length ? [] : employees.map((e) => e.id)
                  )
                }
                className="text-[11px] font-semibold text-indigo-600 hover:underline"
              >
                {selectedEmpIds.length === employees.length ? 'Clear' : 'Select all'}
              </button>
            </div>
            <div className="max-h-52 overflow-y-auto divide-y divide-slate-100">
              {employees.map((emp) => {
                const checked = selectedEmpIds.includes(emp.id);
                return (
                  <button
                    key={emp.id}
                    type="button"
                    onClick={() => toggleEmp(emp.id)}
                    className={`w-full flex items-center justify-between gap-2 px-3 py-2 text-left text-xs transition-colors ${
                      checked ? 'bg-indigo-50/40' : 'hover:bg-slate-50'
                    }`}
                  >
                    <div className="flex items-center gap-2 min-w-0">
                      {checked ? (
                        <CheckSquare className="h-4 w-4 text-indigo-600 shrink-0" />
                      ) : (
                        <Square className="h-4 w-4 text-slate-300 shrink-0" />
                      )}
                      <div className="truncate">
                        <span className="font-semibold text-slate-800">{emp.name}</span>{' '}
                        <span className="text-slate-500">· {emp.role}</span>
                      </div>
                    </div>
                    <span className="text-[11px] font-semibold text-slate-600 shrink-0">
                      {emp.maxCapacityHours}h
                    </span>
                  </button>
                );
              })}
            </div>
          </div>

          <div className="rounded-xl border border-slate-200 overflow-hidden">
            <div className="flex items-center justify-between bg-slate-50 px-3 py-2 border-b border-slate-200">
              <span className="text-xs font-semibold text-slate-800">
                Candidate Backlog ({selectedTaskIds.length}/{backlogItems.length})
              </span>
              <button
                type="button"
                onClick={() =>
                  setSelectedTaskIds(
                    selectedTaskIds.length === backlogItems.length ? [] : backlogItems.map((t) => t.id)
                  )
                }
                className="text-[11px] font-semibold text-indigo-600 hover:underline"
              >
                {selectedTaskIds.length === backlogItems.length ? 'Clear' : 'Select all'}
              </button>
            </div>
            <div className="max-h-52 overflow-y-auto divide-y divide-slate-100">
              {backlogItems.map((task) => {
                const checked = selectedTaskIds.includes(task.id);
                return (
                  <button
                    key={task.id}
                    type="button"
                    onClick={() => toggleTask(task.id)}
                    className={`w-full flex items-center justify-between gap-2 px-3 py-2 text-left text-xs transition-colors ${
                      checked ? 'bg-indigo-50/40' : 'hover:bg-slate-50'
                    }`}
                  >
                    <div className="flex items-center gap-2 min-w-0">
                      {checked ? (
                        <CheckSquare className="h-4 w-4 text-indigo-600 shrink-0" />
                      ) : (
                        <Square className="h-4 w-4 text-slate-300 shrink-0" />
                      )}
                      <span className="truncate font-medium text-slate-800">{task.title}</span>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <PriorityBadge priority={task.priority} />
                      <span className="text-[11px] font-semibold text-slate-600">{task.estimatedHours}h</span>
                    </div>
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      </form>
    </Modal>
  );
}
