import React, { useState } from 'react';
import { Calculator, Sparkles, Lock, CheckCircle2, AlertTriangle, Loader2, Save } from 'lucide-react';
import { apiClient } from '../api/client';

const FIBONACCI = [1, 2, 3, 5, 8, 13];
const COMPLEXITY_STYLE = {
  LOW: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  MEDIUM: 'bg-amber-50 text-amber-800 border-amber-200',
  HIGH: 'bg-rose-50 text-rose-700 border-rose-200',
};

export default function TaskEstimationView({ backlogItems, onBacklogChanged, onToast }) {
  const [selectedId, setSelectedId] = useState('');
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [requiredSkillsText, setRequiredSkillsText] = useState('');
  const [dependenciesText, setDependenciesText] = useState('');
  const [expectedFunctionality, setExpectedFunctionality] = useState('');
  const [forceOverride, setForceOverride] = useState(false);

  const [estimating, setEstimating] = useState(false);
  const [result, setResult] = useState(null);

  // Manual override form
  const [overrideComplexity, setOverrideComplexity] = useState('MEDIUM');
  const [overridePoints, setOverridePoints] = useState(5);
  const [overrideHours, setOverrideHours] = useState(10);
  const [actualHours, setActualHours] = useState('');
  const [savingOverride, setSavingOverride] = useState(false);

  const handleSelectTask = (id) => {
    setSelectedId(id);
    setResult(null);
    const task = backlogItems.find((b) => b.id === id);
    if (task) {
      setTitle(task.title);
      setDescription(task.description || '');
      setRequiredSkillsText((task.requiredSkills || []).join(', '));
      setDependenciesText((task.dependencies || []).join(', '));
      setExpectedFunctionality('');
      setOverrideComplexity(task.complexity || 'MEDIUM');
      setOverridePoints(task.storyPoints || 3);
      setOverrideHours(task.estimatedHours || 8);
      setActualHours(task.actualHours != null ? String(task.actualHours) : '');
    } else {
      setTitle('');
      setDescription('');
      setRequiredSkillsText('');
      setDependenciesText('');
      setActualHours('');
    }
  };

  const handleEstimate = async (e) => {
    e.preventDefault();
    if (!title.trim() && !selectedId) return;
    setEstimating(true);
    try {
      const res = await apiClient.estimateTask({
        backlogItemId: selectedId || undefined,
        title: title.trim(),
        description: description.trim(),
        requiredSkills: requiredSkillsText.split(',').map((s) => s.trim()).filter(Boolean),
        dependencies: dependenciesText.split(',').map((s) => s.trim()).filter(Boolean),
        expectedFunctionality: expectedFunctionality.trim() || undefined,
        forceOverrideManual: forceOverride,
        persistToBacklog: Boolean(selectedId),
      });
      setResult(res);
      setOverrideComplexity(res.complexity);
      setOverridePoints(res.storyPoints);
      setOverrideHours(res.estimatedHours);
      if (selectedId) {
        await onBacklogChanged?.();
      }
      onToast?.({
        type: res.skippedDueToManualOverride ? 'info' : 'success',
        message: res.skippedDueToManualOverride
          ? 'Kept manually approved estimate (enable force re-estimate to overwrite).'
          : `Estimated ${res.complexity} complexity · ${res.storyPoints} pts · ${res.estimatedHours}h.`,
      });
    } catch (err) {
      onToast?.({ type: 'error', message: `Estimation failed: ${err.message}` });
    } finally {
      setEstimating(false);
    }
  };

  const handleSaveManualOverride = async () => {
    if (!selectedId) return;
    setSavingOverride(true);
    try {
      await apiClient.overrideTaskEstimate(selectedId, {
        complexity: overrideComplexity,
        storyPoints: Number(overridePoints),
        estimatedHours: Number(overrideHours),
        actualHours: actualHours !== '' ? Number(actualHours) : null,
        approved: true,
      });
      await onBacklogChanged?.();
      onToast?.({ type: 'success', message: `Saved and locked manual estimate for ${selectedId}.` });
    } catch (err) {
      onToast?.({ type: 'error', message: `Failed to save override: ${err.message}` });
    } finally {
      setSavingOverride(false);
    }
  };

  const selectedTask = backlogItems.find((b) => b.id === selectedId);

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
        {/* Input Panel */}
        <form
          onSubmit={handleEstimate}
          className="xl:col-span-7 rounded-2xl bg-white border border-slate-200/90 shadow-card p-5 space-y-4"
        >
          <div>
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
              <Calculator className="h-4 w-4 text-indigo-600" />
              AI Task Complexity Estimator
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Select an existing backlog item (persists estimate &amp; respects manual lock) or describe a new task to estimate via LLM / structured rules.
            </p>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Existing Backlog Task (optional)
            </label>
            <select
              value={selectedId}
              onChange={(e) => handleSelectTask(e.target.value)}
              className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm outline-none focus:border-indigo-400"
            >
              <option value="">— Estimate a brand-new / ad-hoc task —</option>
              {backlogItems.map((b) => (
                <option key={b.id} value={b.id}>
                  {b.id} · {b.title} ({b.complexity || 'MEDIUM'}, {b.storyPoints}pt / {b.estimatedHours}h)
                  {b.estimateManuallyOverridden ? ' 🔒' : ''}
                </option>
              ))}
            </select>
          </div>

          {selectedTask?.estimateManuallyOverridden && (
            <div className="rounded-xl bg-violet-50 border border-violet-200 px-3.5 py-2.5 text-xs text-violet-900 flex items-center justify-between gap-2">
              <span className="inline-flex items-center gap-1.5 font-medium">
                <Lock className="h-3.5 w-3.5" />
                This task has a manually approved estimate. AI will not silently overwrite it.
              </span>
              <label className="inline-flex items-center gap-1.5 text-[11px] font-semibold cursor-pointer shrink-0">
                <input
                  type="checkbox"
                  checked={forceOverride}
                  onChange={(e) => setForceOverride(e.target.checked)}
                />
                Force re-estimate
              </label>
            </div>
          )}

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Task Title *</label>
            <input
              type="text"
              required
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g. Build OAuth2 SSO & Payment Webhook Service"
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Description</label>
            <textarea
              rows={3}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Technical details, integrations, edge cases..."
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Required Skills</label>
              <input
                type="text"
                value={requiredSkillsText}
                onChange={(e) => setRequiredSkillsText(e.target.value)}
                placeholder="Java, Spring Boot, PostgreSQL"
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Dependencies</label>
              <input
                type="text"
                value={dependenciesText}
                onChange={(e) => setDependenciesText(e.target.value)}
                placeholder="TASK-201, TASK-202"
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm font-mono outline-none focus:border-indigo-400"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Expected Functionality (optional)</label>
            <input
              type="text"
              value={expectedFunctionality}
              onChange={(e) => setExpectedFunctionality(e.target.value)}
              placeholder="e.g. Zero duplicate charges under concurrent Stripe webhook retries"
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
            />
          </div>

          <button
            type="submit"
            disabled={estimating || !title.trim()}
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 px-5 py-2.5 text-xs font-semibold text-white shadow-sm disabled:opacity-60"
          >
            {estimating ? <Loader2 className="h-4 w-4 animate-spin" /> : <Sparkles className="h-4 w-4" />}
            {estimating ? 'Analyzing Task...' : 'Estimate Complexity & Effort'}
          </button>
        </form>

        {/* Output + Manual Override Panel */}
        <div className="xl:col-span-5 space-y-4">
          <div className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-5 space-y-4">
            <h3 className="text-sm font-bold text-slate-900">AI Estimation Result</h3>
            {!result ? (
              <div className="rounded-xl border border-dashed border-slate-300 bg-slate-50/70 p-8 text-center text-xs text-slate-500">
                Select a task or fill in the form and click <strong>Estimate Complexity &amp; Effort</strong> to generate structured estimates.
              </div>
            ) : (
              <div className="space-y-3.5">
                <div className="grid grid-cols-3 gap-2.5">
                  <div className="rounded-xl border border-slate-200 p-3 text-center">
                    <div className="text-[10px] font-semibold uppercase text-slate-400">Complexity</div>
                    <span className={`mt-1 inline-flex rounded-md border px-2 py-0.5 text-xs font-bold ${COMPLEXITY_STYLE[result.complexity] || COMPLEXITY_STYLE.MEDIUM}`}>
                      {result.complexity}
                    </span>
                  </div>
                  <div className="rounded-xl border border-slate-200 p-3 text-center">
                    <div className="text-[10px] font-semibold uppercase text-slate-400">Story Points</div>
                    <div className="mt-0.5 text-xl font-bold text-slate-900">{result.storyPoints}</div>
                  </div>
                  <div className="rounded-xl border border-slate-200 p-3 text-center">
                    <div className="text-[10px] font-semibold uppercase text-slate-400">Est. Hours</div>
                    <div className="mt-0.5 text-xl font-bold text-indigo-700">{result.estimatedHours}h</div>
                  </div>
                </div>

                <div className="rounded-xl bg-indigo-50/70 border border-indigo-200/70 px-3 py-2.5 text-xs text-indigo-950 leading-relaxed">
                  <div className="text-[10px] font-bold uppercase tracking-wider opacity-75 mb-1">
                    Reasoning ({result.providerUsed})
                  </div>
                  {result.reason}
                </div>

                <div>
                  <div className="text-[11px] font-semibold text-slate-500 mb-1.5">Required Skills</div>
                  <div className="flex flex-wrap gap-1.5">
                    {(result.requiredSkills || []).map((sk) => (
                      <span key={sk} className="rounded-md bg-slate-100 border border-slate-200 px-2 py-0.5 text-[11px] font-medium text-slate-700">
                        {sk}
                      </span>
                    ))}
                  </div>
                </div>

                <div>
                  <div className="text-[11px] font-semibold text-slate-500 mb-1.5 flex items-center gap-1">
                    <AlertTriangle className="h-3.5 w-3.5 text-amber-500" />
                    Implementation Risks
                  </div>
                  <ul className="space-y-1 text-xs text-slate-700 list-disc pl-4">
                    {(result.risks || []).map((r, i) => <li key={i}>{r}</li>)}
                  </ul>
                </div>
              </div>
            )}
          </div>

          {/* Manual Override & Actual Hours */}
          {selectedId && (
            <div className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-5 space-y-3.5">
              <div className="flex items-center justify-between">
                <h3 className="text-sm font-bold text-slate-900 flex items-center gap-1.5">
                  <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                  Manual Override &amp; Actuals
                </h3>
                <span className="font-mono text-[11px] text-slate-400">{selectedId}</span>
              </div>
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
                <div>
                  <label className="block text-[10px] font-semibold uppercase text-slate-500 mb-1">Complexity</label>
                  <select
                    value={overrideComplexity}
                    onChange={(e) => setOverrideComplexity(e.target.value)}
                    className="w-full rounded-lg border border-slate-200 px-2 py-1.5 text-xs bg-white"
                  >
                    <option value="LOW">LOW</option>
                    <option value="MEDIUM">MEDIUM</option>
                    <option value="HIGH">HIGH</option>
                  </select>
                </div>
                <div>
                  <label className="block text-[10px] font-semibold uppercase text-slate-500 mb-1">Points</label>
                  <select
                    value={overridePoints}
                    onChange={(e) => setOverridePoints(e.target.value)}
                    className="w-full rounded-lg border border-slate-200 px-2 py-1.5 text-xs bg-white"
                  >
                    {FIBONACCI.map((f) => <option key={f} value={f}>{f}</option>)}
                  </select>
                </div>
                <div>
                  <label className="block text-[10px] font-semibold uppercase text-slate-500 mb-1">Est. hrs</label>
                  <input
                    type="number"
                    min="0.5"
                    step="0.5"
                    value={overrideHours}
                    onChange={(e) => setOverrideHours(e.target.value)}
                    className="w-full rounded-lg border border-slate-200 px-2 py-1.5 text-xs"
                  />
                </div>
                <div>
                  <label className="block text-[10px] font-semibold uppercase text-slate-500 mb-1">Actual hrs</label>
                  <input
                    type="number"
                    min="0"
                    step="0.5"
                    placeholder="—"
                    value={actualHours}
                    onChange={(e) => setActualHours(e.target.value)}
                    className="w-full rounded-lg border border-slate-200 px-2 py-1.5 text-xs"
                  />
                </div>
              </div>
              <button
                type="button"
                disabled={savingOverride}
                onClick={handleSaveManualOverride}
                className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-slate-900 hover:bg-slate-800 px-4 py-2 text-xs font-semibold text-white disabled:opacity-60"
              >
                <Save className="h-3.5 w-3.5" />
                {savingOverride ? 'Saving...' : 'Approve & Lock Manual Estimate'}
              </button>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
