import React, { useState } from 'react';
import {
  Wand2,
  Loader2,
  AlertTriangle,
  CheckCircle2,
  Layers,
  ListChecks,
  CalendarRange,
  Users,
  Code2,
  Download,
  HelpCircle,
  Save,
} from 'lucide-react';
import { PriorityBadge } from './Badge';
import SkillTag from './SkillTag';
import AiPromptInspector from './AiPromptInspector';
import { downloadFile } from '../utils/csv';

const SAMPLE_ABSTRACT =
  'Build a multi-tenant SaaS Expense & Travel Reimbursement platform. Employees submit receipts with role-based approval workflows, SSO/OAuth2 login, automated payment payouts via Stripe, real-time analytics dashboard for finance leaders, email/Slack notifications for approval status, CSV export for accounting, and AI-powered receipt categorization with strict schema validation.';

const TYPE_STYLES = {
  DEVELOPMENT: 'bg-indigo-50 text-indigo-700 border-indigo-200/80',
  TESTING: 'bg-emerald-50 text-emerald-700 border-emerald-200/80',
  INTEGRATION: 'bg-sky-50 text-sky-700 border-sky-200/80',
  DEVOPS: 'bg-amber-50 text-amber-800 border-amber-200/80',
  DOCUMENTATION: 'bg-slate-100 text-slate-700 border-slate-200',
};

export default function AbstractPlannerView({ employees, health, onGeneratePlan, onPlanPersisted, onToast }) {
  const [projectName, setProjectName] = useState('');
  const [projectAbstract, setProjectAbstract] = useState('');
  const [totalWeeks, setTotalWeeks] = useState(6);
  const [sprintWeeks, setSprintWeeks] = useState(2);
  const [bufferPercentage, setBufferPercentage] = useState(15);
  const [provider, setProvider] = useState('auto');
  const [persistToWorkspace, setPersistToWorkspace] = useState(false);
  const [existingWorkload, setExistingWorkload] = useState({});
  const [showWorkload, setShowWorkload] = useState(false);

  const [generating, setGenerating] = useState(false);
  const [plan, setPlan] = useState(null);
  const [resultTab, setResultTab] = useState('overview');
  const [inspectorOpen, setInspectorOpen] = useState(false);

  const handleLoadSample = () => {
    setProjectName('TripLedger SaaS Platform');
    setProjectAbstract(SAMPLE_ABSTRACT);
    setTotalWeeks(6);
    setSprintWeeks(2);
    setBufferPercentage(15);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!projectName.trim() || !projectAbstract.trim()) return;
    setGenerating(true);
    try {
      const workloadPayload = {};
      Object.entries(existingWorkload).forEach(([empId, val]) => {
        const num = Number(val);
        if (!Number.isNaN(num) && num > 0) workloadPayload[empId] = num;
      });
      const result = await onGeneratePlan({
        projectName: projectName.trim(),
        projectAbstract: projectAbstract.trim(),
        totalProjectDurationWeeks: Number(totalWeeks),
        sprintDurationWeeks: Number(sprintWeeks),
        bufferPercentage: Number(bufferPercentage),
        existingWorkloadByEmployee: workloadPayload,
        preferredProvider: provider === 'auto' ? undefined : provider,
        persistToWorkspace,
      });
      setPlan(result);
      setResultTab(result?.projectOverview?.planStatus === 'NEEDS_CLARIFICATION' ? 'overview' : 'sprints');
      if (result?.metadata?.persistedToWorkspace) {
        onToast?.({
          type: 'success',
          message: `Saved ${result.metadata.persistedTaskIds.length} tasks and ${result.metadata.persistedSprintIds.length} sprint(s) to workspace.`,
        });
        await onPlanPersisted?.(result.metadata.persistedSprintIds[0]);
      } else {
        onToast?.({
          type: result?.projectOverview?.planStatus === 'NEEDS_CLARIFICATION' ? 'info' : 'success',
          message:
            result?.projectOverview?.planStatus === 'NEEDS_CLARIFICATION'
              ? 'Abstract needs clarification before generating tasks.'
              : `Generated ${result.generatedBacklog.length} tasks across ${result.sprints.length} sprint(s).`,
        });
      }
    } catch (err) {
      onToast?.({ type: 'error', message: `Failed to generate plan: ${err.message}` });
    } finally {
      setGenerating(false);
    }
  };

  const handleExportJson = () => {
    if (!plan) return;
    const slug = (plan.projectOverview?.projectName || 'project-plan').toLowerCase().replace(/[^a-z0-9]+/g, '-');
    downloadFile(`${slug}-plan.json`, JSON.stringify(plan, null, 2), 'application/json');
  };

  const allocByTask = {};
  (plan?.employeeAllocations || []).forEach((a) => {
    allocByTask[a.taskId] = a;
  });
  const taskById = {};
  (plan?.generatedBacklog || []).forEach((t) => {
    taskById[t.id] = t;
  });

  const inspectorSprintShim = plan
    ? {
        aiProviderUsed: plan.metadata?.providerUsed || 'heuristic',
        aiModelUsed: plan.metadata?.modelUsed || 'abstract-to-sprint-engine-v1',
        rawPrompt: plan.metadata?.rawPrompt || '',
        rawAiResponse: plan.metadata?.rawAiResponse || JSON.stringify(plan, null, 2),
      }
    : null;

  return (
    <div className="space-y-5">
      {/* Input Form */}
      <form
        onSubmit={handleSubmit}
        className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-5 space-y-4"
      >
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
              <Wand2 className="h-4 w-4 text-indigo-600" />
              Project Abstract → Multi-Sprint Agile Plan
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Analyze requirements, generate dev/testing/integration backlog items, divide across sprints, allocate real team members, and flag risks.
            </p>
          </div>
          <button
            type="button"
            onClick={handleLoadSample}
            className="self-start sm:self-auto rounded-lg border border-indigo-200 bg-indigo-50 hover:bg-indigo-100 px-3 py-1.5 text-xs font-semibold text-indigo-700 transition-colors"
          >
            Load Sample Abstract
          </button>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-4 gap-3.5">
          <div className="lg:col-span-2">
            <label className="block text-xs font-semibold text-slate-700 mb-1">Project Name *</label>
            <input
              type="text"
              required
              value={projectName}
              onChange={(e) => setProjectName(e.target.value)}
              placeholder="e.g. TripLedger SaaS Platform"
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Total Duration (weeks)</label>
            <input
              type="number"
              min="1"
              max="52"
              value={totalWeeks}
              onChange={(e) => setTotalWeeks(e.target.value)}
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
            />
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Sprint (wks)</label>
              <select
                value={sprintWeeks}
                onChange={(e) => setSprintWeeks(e.target.value)}
                className="w-full rounded-lg border border-slate-200 px-2.5 py-2 text-sm bg-white outline-none"
              >
                <option value={1}>1w</option>
                <option value={2}>2w</option>
                <option value={3}>3w</option>
                <option value={4}>4w</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Buffer (%)</label>
              <input
                type="number"
                min="0"
                max="40"
                value={bufferPercentage}
                onChange={(e) => setBufferPercentage(e.target.value)}
                className="w-full rounded-lg border border-slate-200 px-2.5 py-2 text-sm outline-none"
              />
            </div>
          </div>
        </div>

        <div>
          <label className="block text-xs font-semibold text-slate-700 mb-1">
            Project Abstract *{' '}
            <span className="font-normal text-slate-400">(describe users, modules, workflows, integrations — vague abstracts trigger clarification questions)</span>
          </label>
          <textarea
            rows={4}
            required
            value={projectAbstract}
            onChange={(e) => setProjectAbstract(e.target.value)}
            placeholder="Describe the software system you want to build..."
            className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100 leading-relaxed"
          />
        </div>

        {/* Optional existing workload accordion */}
        <div className="rounded-xl border border-slate-200/80 bg-slate-50/60 overflow-hidden">
          <button
            type="button"
            onClick={() => setShowWorkload((s) => !s)}
            className="w-full flex items-center justify-between px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100/70 transition-colors"
          >
            <span>Optional: Existing Unfinished Workload in Sprint 1 ({employees.length} team members)</span>
            <span className="text-indigo-600">{showWorkload ? 'Hide' : 'Configure'}</span>
          </button>
          {showWorkload && (
            <div className="px-3.5 pb-3 pt-1 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2.5 border-t border-slate-200/70">
              {employees.map((emp) => (
                <div key={emp.id} className="flex items-center justify-between gap-2 bg-white border border-slate-200 rounded-lg px-2.5 py-1.5">
                  <div className="min-w-0">
                    <div className="text-xs font-semibold text-slate-800 truncate">{emp.name}</div>
                    <div className="text-[10px] text-slate-400">Max {emp.maxCapacityHours}h/sprint</div>
                  </div>
                  <input
                    type="number"
                    min="0"
                    max={emp.maxCapacityHours}
                    step="0.5"
                    placeholder="0"
                    value={existingWorkload[emp.id] || ''}
                    onChange={(e) =>
                      setExistingWorkload((prev) => ({ ...prev, [emp.id]: e.target.value }))
                    }
                    className="w-16 rounded border border-slate-200 px-2 py-1 text-xs text-right outline-none focus:border-indigo-400"
                  />
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pt-1">
          <div className="flex items-center flex-wrap gap-4">
            <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
              <input
                type="checkbox"
                checked={persistToWorkspace}
                onChange={(e) => setPersistToWorkspace(e.target.checked)}
                className="rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
              />
              <Save className="h-3.5 w-3.5 text-slate-400" />
              Save generated backlog & sprints to live workspace
            </label>
            <select
              value={provider}
              onChange={(e) => setProvider(e.target.value)}
              className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 outline-none"
            >
              <option value="auto">AI: Auto ({health?.ai?.activeProvider || 'heuristic'})</option>
              <option value="gemini">Google Gemini</option>
              <option value="openai">OpenAI GPT</option>
              <option value="heuristic">Local Engine</option>
            </select>
          </div>

          <button
            type="submit"
            disabled={generating || !projectName.trim() || !projectAbstract.trim()}
            className="inline-flex items-center justify-center gap-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 px-5 py-2.5 text-xs font-semibold text-white shadow-sm disabled:opacity-60 transition-colors"
          >
            {generating ? <Loader2 className="h-4 w-4 animate-spin" /> : <Wand2 className="h-4 w-4" />}
            {generating ? 'Analyzing & Planning...' : 'Generate Project Plan'}
          </button>
        </div>
      </form>

      {/* Output Panel */}
      {plan && (
        <section className="space-y-4">
          {/* Header Banner */}
          <div className="rounded-2xl bg-gradient-to-br from-slate-900 via-indigo-950 to-slate-900 text-white p-5 flex flex-col lg:flex-row lg:items-center justify-between gap-4 shadow-soft">
            <div className="space-y-1.5 max-w-3xl">
              <div className="flex items-center gap-2 flex-wrap">
                <span
                  className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                    plan.projectOverview?.planStatus === 'NEEDS_CLARIFICATION'
                      ? 'bg-amber-500/25 text-amber-100 border border-amber-400/40'
                      : 'bg-emerald-500/25 text-emerald-100 border border-emerald-400/40'
                  }`}
                >
                  {plan.projectOverview?.planStatus === 'NEEDS_CLARIFICATION' ? (
                    <HelpCircle className="h-3 w-3" />
                  ) : (
                    <CheckCircle2 className="h-3 w-3" />
                  )}
                  {plan.projectOverview?.planStatus}
                </span>
                <span className="text-[11px] text-indigo-200">
                  {plan.projectOverview?.totalDurationWeeks}w total · {plan.projectOverview?.totalSprints} sprint(s) · {plan.projectOverview?.bufferPercentage}% buffer
                </span>
                <span className="text-[11px] text-slate-300 bg-white/10 px-2 py-0.5 rounded-full">
                  {plan.metadata?.providerUsed}
                </span>
              </div>
              <h3 className="text-lg font-bold">{plan.projectOverview?.projectName}</h3>
              <p className="text-xs text-indigo-100/90 leading-relaxed">{plan.overallSummary}</p>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => setInspectorOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-lg bg-white/10 hover:bg-white/20 border border-white/15 px-3 py-2 text-xs font-semibold text-white"
              >
                <Code2 className="h-3.5 w-3.5" /> Inspect JSON
              </button>
              <button
                type="button"
                onClick={handleExportJson}
                className="inline-flex items-center gap-1.5 rounded-lg bg-white text-slate-900 hover:bg-indigo-50 px-3 py-2 text-xs font-semibold"
              >
                <Download className="h-3.5 w-3.5" /> Export JSON
              </button>
            </div>
          </div>

          {/* Clarification Questions */}
          {plan.projectOverview?.planStatus === 'NEEDS_CLARIFICATION' && (
            <div className="rounded-2xl bg-amber-50 border border-amber-200 p-5 space-y-2.5">
              <h4 className="text-sm font-bold text-amber-900 flex items-center gap-2">
                <HelpCircle className="h-4 w-4 text-amber-600" />
                Clarification Required Before Generating a Plan
              </h4>
              <p className="text-xs text-amber-900/80">{plan.projectOverview?.summary}</p>
              <ul className="list-disc pl-5 space-y-1 text-xs text-amber-950">
                {(plan.projectOverview?.clarificationQuestions || []).map((q, i) => (
                  <li key={i}>{q}</li>
                ))}
              </ul>
            </div>
          )}

          {/* Result Tabs */}
          <div className="flex items-center gap-1.5 flex-wrap bg-white p-1.5 rounded-xl border border-slate-200/90 shadow-card w-fit">
            {[
              { id: 'overview', label: 'Requirements & Modules', icon: Layers },
              { id: 'backlog', label: `Backlog (${plan.generatedBacklog?.length || 0})`, icon: ListChecks },
              { id: 'sprints', label: `Sprints & Allocations (${plan.sprints?.length || 0})`, icon: CalendarRange },
              { id: 'capacity', label: `Capacity & Risks (${plan.riskFlags?.length || 0})`, icon: Users },
            ].map((t) => {
              const Icon = t.icon;
              const active = resultTab === t.id;
              return (
                <button
                  key={t.id}
                  type="button"
                  onClick={() => setResultTab(t.id)}
                  className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active ? 'bg-indigo-600 text-white shadow-sm' : 'text-slate-600 hover:bg-slate-100'
                  }`}
                >
                  <Icon className="h-3.5 w-3.5" />
                  {t.label}
                </button>
              );
            })}
          </div>

          {resultTab === 'overview' && (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
              <div className="rounded-2xl bg-white border border-slate-200 p-4 space-y-3 shadow-card">
                <h4 className="text-sm font-bold text-slate-900">Objectives & Requirements</h4>
                <div>
                  <div className="text-[11px] font-semibold uppercase text-slate-400 mb-1">Objectives</div>
                  <ul className="list-disc pl-4 text-xs text-slate-700 space-y-1">
                    {(plan.requirementsAnalysis?.objectives || []).map((o, i) => <li key={i}>{o}</li>)}
                  </ul>
                </div>
                <div>
                  <div className="text-[11px] font-semibold uppercase text-slate-400 mb-1">Functional</div>
                  <ul className="list-disc pl-4 text-xs text-slate-700 space-y-1">
                    {(plan.requirementsAnalysis?.functionalRequirements || []).map((o, i) => <li key={i}>{o}</li>)}
                  </ul>
                </div>
                <div>
                  <div className="text-[11px] font-semibold uppercase text-slate-400 mb-1">Non-Functional</div>
                  <ul className="list-disc pl-4 text-xs text-slate-700 space-y-1">
                    {(plan.requirementsAnalysis?.nonFunctionalRequirements || []).map((o, i) => <li key={i}>{o}</li>)}
                  </ul>
                </div>
              </div>

              <div className="space-y-4">
                <div className="rounded-2xl bg-white border border-slate-200 p-4 space-y-2.5 shadow-card">
                  <h4 className="text-sm font-bold text-slate-900">Major Modules</h4>
                  {(plan.requirementsAnalysis?.modules || []).map((m, i) => (
                    <div key={i} className="rounded-xl bg-slate-50 border border-slate-200/80 p-3">
                      <div className="text-xs font-semibold text-slate-900">{m.name}</div>
                      <div className="text-[11px] text-slate-500 mt-0.5">{m.description}</div>
                      {m.dependencies?.length > 0 && (
                        <div className="text-[10px] text-amber-700 mt-1 font-medium">
                          Depends on: {m.dependencies.join(', ')}
                        </div>
                      )}
                    </div>
                  ))}
                </div>

                <div className="rounded-2xl bg-white border border-slate-200 p-4 space-y-2.5 shadow-card">
                  <h4 className="text-sm font-bold text-slate-900">Roles, Integrations & Assumptions</h4>
                  <div className="flex flex-wrap gap-1.5">
                    {(plan.requirementsAnalysis?.userRoles || []).map((r) => (
                      <span key={r} className="rounded-md bg-indigo-50 text-indigo-700 px-2 py-0.5 text-[11px] font-medium">{r}</span>
                    ))}
                    {(plan.requirementsAnalysis?.externalIntegrations || []).map((r) => (
                      <span key={r} className="rounded-md bg-sky-50 text-sky-700 px-2 py-0.5 text-[11px] font-medium">{r}</span>
                    ))}
                  </div>
                  <ul className="list-disc pl-4 text-xs text-slate-600 space-y-1">
                    {(plan.assumptions || []).map((a, i) => <li key={i}>{a}</li>)}
                  </ul>
                </div>
              </div>
            </div>
          )}

          {resultTab === 'backlog' && (
            <div className="rounded-2xl bg-white border border-slate-200 shadow-card overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-left border-collapse min-w-[820px]">
                  <thead>
                    <tr className="bg-slate-50 border-b border-slate-200 text-[11px] font-semibold uppercase text-slate-500">
                      <th className="py-3 px-4">ID</th>
                      <th className="py-3 px-4">Task & Module</th>
                      <th className="py-3 px-4">Type</th>
                      <th className="py-3 px-4">Priority</th>
                      <th className="py-3 px-4">Skills</th>
                      <th className="py-3 px-4">Est.</th>
                      <th className="py-3 px-4">Deps</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 text-xs">
                    {(plan.generatedBacklog || []).map((t) => (
                      <tr key={t.id} className="hover:bg-slate-50/70">
                        <td className="py-3 px-4 font-mono text-[11px] font-semibold text-slate-500">{t.id}</td>
                        <td className="py-3 px-4 max-w-sm">
                          <div className="font-semibold text-slate-900">{t.title}</div>
                          <div className="text-[11px] text-slate-500">{t.module}</div>
                        </td>
                        <td className="py-3 px-4">
                          <span className={`inline-flex rounded-md border px-2 py-0.5 text-[10px] font-semibold ${TYPE_STYLES[t.taskType] || TYPE_STYLES.DEVELOPMENT}`}>
                            {t.taskType}
                          </span>
                        </td>
                        <td className="py-3 px-4"><PriorityBadge priority={t.priority} /></td>
                        <td className="py-3 px-4">
                          <div className="flex flex-wrap gap-1">
                            {(t.requiredSkills || []).map((s) => <SkillTag key={s} name={s} />)}
                          </div>
                        </td>
                        <td className="py-3 px-4 whitespace-nowrap font-semibold text-slate-800">
                          {t.estimatedHours}h · {t.storyPoints}pt
                        </td>
                        <td className="py-3 px-4 font-mono text-[11px] text-amber-700">
                          {t.dependencies?.length ? t.dependencies.join(', ') : '—'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {resultTab === 'sprints' && (
            <div className="space-y-4">
              {(plan.sprints || []).map((sp) => (
                <div key={sp.sprintNumber} className="rounded-2xl bg-white border border-slate-200 shadow-card p-4 space-y-3">
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 pb-3 border-b border-slate-100">
                    <div>
                      <h4 className="text-sm font-bold text-slate-900">{sp.sprintName}</h4>
                      <p className="text-xs text-slate-500 mt-0.5">{sp.sprintGoal}</p>
                    </div>
                    <div className="flex items-center gap-2 text-[11px] font-semibold shrink-0 flex-wrap">
                      <span className="rounded-full bg-indigo-50 text-indigo-700 px-2.5 py-1">
                        {sp.totalAllocatedHours} / {sp.effectiveCapacityHours}h
                      </span>
                      <span className="rounded-full bg-emerald-50 text-emerald-700 px-2.5 py-1">
                        QA/Int Reserve: {sp.testingAndIntegrationReserveHours}h
                      </span>
                      <span className="rounded-full bg-slate-100 text-slate-700 px-2.5 py-1">
                        {sp.totalStoryPoints} pts
                      </span>
                    </div>
                  </div>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                    {(sp.taskIds || []).map((tid) => {
                      const task = taskById[tid];
                      const alloc = allocByTask[tid];
                      if (!task || !alloc) return null;
                      return (
                        <div key={tid} className="rounded-xl border border-slate-200 p-3 space-y-2">
                          <div className="flex items-center justify-between gap-2 flex-wrap">
                            <span className="font-mono text-[11px] font-semibold text-slate-500">{tid}</span>
                            <div className="flex items-center gap-1.5">
                              <span className={`rounded-md border px-2 py-0.5 text-[10px] font-semibold ${TYPE_STYLES[task.taskType] || TYPE_STYLES.DEVELOPMENT}`}>
                                {task.taskType}
                              </span>
                              <PriorityBadge priority={task.priority} />
                            </div>
                          </div>
                          <div className="text-xs font-semibold text-slate-900">{task.title}</div>
                          <div className="text-[11px] text-indigo-900 bg-indigo-50/70 border border-indigo-200/70 rounded-lg px-2.5 py-1.5 leading-snug">
                            <strong>{alloc.assignedEmployeeName}</strong> ({alloc.skillMatchScore}% match · {alloc.estimatedAllocatedHours}h): {alloc.allocationReason}
                          </div>
                          {alloc.flaggedException && (
                            <div className="text-[10px] text-rose-700 bg-rose-50 border border-rose-200 rounded-md px-2 py-1 font-medium">
                              Exception flagged: {alloc.exceptionReason}
                            </div>
                          )}
                        </div>
                      );
                    })}
                    {(!sp.taskIds || sp.taskIds.length === 0) && (
                      <div className="text-xs text-slate-400 italic py-4">No tasks scheduled in this sprint.</div>
                    )}
                  </div>
                </div>
              ))}
              {plan.unassignedTasks?.length > 0 && (
                <div className="rounded-2xl bg-amber-50/70 border border-amber-200 p-4 space-y-2">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-amber-900">
                    Unassigned Tasks ({plan.unassignedTasks.length})
                  </h4>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                    {plan.unassignedTasks.map((u) => (
                      <div key={u.taskId} className="rounded-xl bg-white border border-amber-200 p-2.5 text-xs">
                        <span className="font-mono font-semibold text-slate-500">{u.taskId}</span>{' '}
                        <span className="font-semibold text-slate-900">{u.taskTitle}</span>
                        <div className="text-[11px] text-slate-600 mt-0.5">{u.reason}</div>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}

          {resultTab === 'capacity' && (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
              <div className="rounded-2xl bg-white border border-slate-200 shadow-card p-4 space-y-3">
                <h4 className="text-sm font-bold text-slate-900">Employee Utilization (Across Project)</h4>
                <div className="text-xs text-slate-500">
                  Allocated <strong className="text-slate-900">{plan.capacitySummary?.totalAllocatedHours}h</strong> of{' '}
                  <strong className="text-slate-900">{plan.capacitySummary?.totalProjectEffectiveCapacity}h</strong> effective capacity
                  ({plan.capacitySummary?.bufferPercentage}% buffer reserved).
                </div>
                <div className="space-y-2.5">
                  {(plan.capacitySummary?.utilizationByEmployee || []).map((u) => {
                    const barColor = u.utilizationPercentage > 100 ? 'bg-rose-500' : u.utilizationPercentage >= 85 ? 'bg-amber-500' : 'bg-emerald-500';
                    return (
                      <div key={u.employeeId} className="rounded-xl border border-slate-200/80 p-3">
                        <div className="flex items-center justify-between text-xs mb-1">
                          <span className="font-semibold text-slate-900">{u.employeeName}</span>
                          <span className="font-semibold text-slate-700">{u.utilizationPercentage}%</span>
                        </div>
                        <div className="text-[11px] text-slate-500 mb-1.5">
                          {u.totalAllocatedHours}h planned
                          {u.existingWorkloadHours > 0 ? ` + ${u.existingWorkloadHours}h existing` : ''} · max {u.maxCapacityPerSprint}h/sprint
                        </div>
                        <div className="h-2 rounded-full bg-slate-100 overflow-hidden">
                          <div className={`h-full rounded-full ${barColor}`} style={{ width: `${Math.min(100, u.utilizationPercentage)}%` }} />
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              <div className="rounded-2xl bg-white border border-slate-200 shadow-card p-4 space-y-3">
                <h4 className="text-sm font-bold text-slate-900 flex items-center gap-2">
                  <AlertTriangle className="h-4 w-4 text-amber-600" />
                  Risk Analysis & Mitigations ({plan.riskFlags?.length || 0})
                </h4>
                <div className="space-y-2.5">
                  {(plan.riskFlags || []).map((r, i) => (
                    <div key={i} className={`rounded-xl border p-3 text-xs ${r.severity === 'HIGH' ? 'bg-rose-50/70 border-rose-200' : 'bg-slate-50 border-slate-200'}`}>
                      <div className="flex items-center justify-between gap-2 mb-1">
                        <span className="font-semibold text-slate-900">{r.title}</span>
                        <span className={`text-[10px] font-bold px-1.5 py-0.5 rounded uppercase ${r.severity === 'HIGH' ? 'bg-rose-200/80 text-rose-800' : 'bg-amber-100 text-amber-800'}`}>
                          {r.type}
                        </span>
                      </div>
                      <p className="text-[11px] text-slate-700">{r.description}</p>
                      <p className="text-[11px] text-indigo-800 font-medium mt-1">
                        Mitigation: {r.mitigation}
                      </p>
                    </div>
                  ))}
                  {(!plan.riskFlags || plan.riskFlags.length === 0) && (
                    <div className="text-xs text-slate-500">No significant risks detected.</div>
                  )}
                </div>
              </div>
            </div>
          )}
        </section>
      )}

      <AiPromptInspector
        open={inspectorOpen}
        onClose={() => setInspectorOpen(false)}
        sprint={inspectorSprintShim}
      />
    </div>
  );
}
