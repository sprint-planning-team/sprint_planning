import React, { useEffect, useRef, useState } from 'react';
import {
  FileUp,
  Loader2,
  CheckCircle2,
  XCircle,
  RefreshCw,
  Wand2,
  Sparkles,
  CheckSquare,
  Square,
  AlertTriangle,
} from 'lucide-react';
import { apiClient } from '../api/client';
import { PriorityBadge } from './Badge';
import SkillTag from './SkillTag';

const STATUS_BADGE = {
  PENDING: 'bg-slate-100 text-slate-600 border-slate-200',
  APPROVED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  REJECTED: 'bg-rose-50 text-rose-700 border-rose-200',
};

export default function ProjectAbstractWorkflowView({
  employees,
  onSprintCreated,
  onToast,
}) {
  const fileRef = useRef(null);
  const [abstracts, setAbstracts] = useState([]);
  const [active, setActive] = useState(null);

  const [projectName, setProjectName] = useState('');
  const [pastedText, setPastedText] = useState('');
  const [uploading, setUploading] = useState(false);
  const [analyzing, setAnalyzing] = useState(false);
  const [generatingSprint, setGeneratingSprint] = useState(false);

  const [selectedEmpIds, setSelectedEmpIds] = useState([]);
  const [sprintName, setSprintName] = useState('');
  const [durationWeeks, setDurationWeeks] = useState(2);
  const [bufferPercentage, setBufferPercentage] = useState(15);

  useEffect(() => {
    setSelectedEmpIds(employees.map((e) => e.id));
  }, [employees]);

  useEffect(() => {
    apiClient.listAbstracts()
      .then((list) => {
        setAbstracts(list);
        if (list[0]) setActive(list[0]);
      })
      .catch(() => {});
  }, []);

  const handleFileUpload = async (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    setUploading(true);
    try {
      const rec = await apiClient.uploadAbstractFile(file, projectName.trim() || undefined);
      setActive(rec);
      setAbstracts((prev) => [rec, ...prev.filter((a) => a.id !== rec.id)]);
      setProjectName(rec.projectName);
      setPastedText(rec.extractedText);
      onToast?.({ type: 'success', message: `Extracted ${rec.characterCount} chars from ${rec.originalFilename} (${rec.fileType}).` });
    } catch (err) {
      onToast?.({ type: 'error', message: err.message });
    } finally {
      setUploading(false);
    }
  };

  const handleAnalyze = async () => {
    if (!active && !pastedText.trim()) return;
    setAnalyzing(true);
    try {
      const updated = await apiClient.analyzeAbstract({
        abstractId: active?.id,
        projectName: projectName.trim() || active?.projectName || 'Untitled Project',
        abstractText: pastedText.trim() || active?.extractedText,
        totalProjectDurationWeeks: 6,
        sprintDurationWeeks: Number(durationWeeks),
        bufferPercentage: Number(bufferPercentage),
      });
      setActive(updated);
      setAbstracts((prev) => [updated, ...prev.filter((a) => a.id !== updated.id)]);
      onToast?.({
        type: 'success',
        message: `Generated ${updated.generatedTasks.length} reviewable tasks. Approve tasks before allocating employees.`,
      });
    } catch (err) {
      onToast?.({ type: 'error', message: err.message });
    } finally {
      setAnalyzing(false);
    }
  };

  const handleTaskUpdate = async (taskId, patch) => {
    if (!active) return;
    try {
      const updated = await apiClient.updateAbstractTask(active.id, taskId, patch);
      setActive(updated);
    } catch (err) {
      onToast?.({ type: 'error', message: err.message });
    }
  };

  const handleRegenerate = async (taskId) => {
    if (!active) return;
    try {
      const updated = await apiClient.regenerateAbstractTask(active.id, taskId);
      setActive(updated);
      onToast?.({ type: 'info', message: `Re-estimated task ${taskId}.` });
    } catch (err) {
      onToast?.({ type: 'error', message: err.message });
    }
  };

  const handleApproveAll = async () => {
    if (!active) return;
    try {
      const updated = await apiClient.approveAllAbstractTasks(active.id);
      setActive(updated);
      onToast?.({ type: 'success', message: `Approved ${updated.approvedTaskIds.length} task(s).` });
    } catch (err) {
      onToast?.({ type: 'error', message: err.message });
    }
  };

  const handleGenerateSprint = async () => {
    if (!active || !active.approvedTaskIds?.length || !selectedEmpIds.length) return;
    setGeneratingSprint(true);
    try {
      const sprint = await apiClient.generateSprintFromAbstract({
        abstractId: active.id,
        sprintName: sprintName.trim() || `${active.projectName} — Sprint 1`,
        durationWeeks: Number(durationWeeks),
        bufferPercentage: Number(bufferPercentage),
        approvedTaskIds: active.approvedTaskIds,
        employeeIds: selectedEmpIds,
      });
      onToast?.({ type: 'success', message: `Created sprint "${sprint.name}" with ${sprint.allocations.length} allocated tasks.` });
      await onSprintCreated?.(sprint);
    } catch (err) {
      onToast?.({ type: 'error', message: err.message });
    } finally {
      setGeneratingSprint(false);
    }
  };

  const approvedCount = active?.approvedTaskIds?.length || 0;

  return (
    <div className="space-y-5">
      {/* Step 1: Upload PDF / DOCX / TXT or Paste */}
      <div className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
              <FileUp className="h-4 w-4 text-indigo-600" />
              1. Upload or Paste Project Abstract (PDF, DOCX, TXT)
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              No employees are allocated until you review, edit, and approve the generated backlog tasks.
            </p>
          </div>
          {abstracts.length > 0 && (
            <select
              value={active?.id || ''}
              onChange={(e) => {
                const found = abstracts.find((a) => a.id === e.target.value);
                setActive(found || null);
                if (found) {
                  setProjectName(found.projectName);
                  setPastedText(found.extractedText);
                }
              }}
              className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium outline-none"
            >
              {abstracts.map((a) => (
                <option key={a.id} value={a.id}>{a.projectName} ({a.status})</option>
              ))}
            </select>
          )}
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          <div className="md:col-span-2">
            <label className="block text-xs font-semibold text-slate-700 mb-1">Project Name</label>
            <input
              type="text"
              value={projectName}
              onChange={(e) => setProjectName(e.target.value)}
              placeholder="e.g. ClinicFlow Healthcare Portal"
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
            />
          </div>
          <div className="flex items-end">
            <input ref={fileRef} type="file" accept=".pdf,.docx,.txt,.md" className="hidden" onChange={handleFileUpload} />
            <button
              type="button"
              disabled={uploading}
              onClick={() => fileRef.current?.click()}
              className="w-full inline-flex items-center justify-center gap-2 rounded-lg border-2 border-dashed border-indigo-300 bg-indigo-50/50 hover:bg-indigo-50 px-4 py-2 text-xs font-semibold text-indigo-700 transition-colors"
            >
              {uploading ? <Loader2 className="h-4 w-4 animate-spin" /> : <FileUp className="h-4 w-4" />}
              {uploading ? 'Extracting Text...' : 'Upload PDF / DOCX / TXT'}
            </button>
          </div>
        </div>

        <div>
          <label className="block text-xs font-semibold text-slate-700 mb-1">
            Extracted / Pasted Abstract Text
          </label>
          <textarea
            rows={4}
            value={pastedText}
            onChange={(e) => setPastedText(e.target.value)}
            placeholder="Upload a PDF/DOCX/TXT document above or paste your project abstract here..."
            className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm leading-relaxed outline-none focus:border-indigo-400"
          />
        </div>

        <div className="flex justify-end">
          <button
            type="button"
            disabled={analyzing || (!pastedText.trim() && !active?.extractedText)}
            onClick={handleAnalyze}
            className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 px-5 py-2.5 text-xs font-semibold text-white shadow-sm disabled:opacity-60"
          >
            {analyzing ? <Loader2 className="h-4 w-4 animate-spin" /> : <Wand2 className="h-4 w-4" />}
            {analyzing ? 'Analyzing Abstract...' : '2. Analyze & Generate Reviewable Backlog'}
          </button>
        </div>
      </div>

      {/* Step 2: Review / Edit / Approve / Reject / Regenerate Tasks */}
      {active?.generatedTasks?.length > 0 && (
        <div className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-5 space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <h3 className="text-base font-bold text-slate-900">
                3. Review Generated Backlog ({approvedCount} / {active.generatedTasks.length} approved)
              </h3>
              <p className="text-xs text-slate-500">
                Inferred infrastructure/QA tasks are labeled clearly. Edit hours, approve, reject, or regenerate any individual task.
              </p>
            </div>
            <button
              type="button"
              onClick={handleApproveAll}
              className="self-start sm:self-auto inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 px-3.5 py-2 text-xs font-semibold text-white"
            >
              <CheckCircle2 className="h-3.5 w-3.5" />
              Approve All Pending
            </button>
          </div>

          <div className="space-y-2.5">
            {active.generatedTasks.map((t) => (
              <div key={t.id} className="rounded-xl border border-slate-200 p-3.5 flex flex-col lg:flex-row lg:items-center justify-between gap-3">
                <div className="space-y-1.5 min-w-0 flex-1">
                  <div className="flex items-center gap-2 flex-wrap">
                    <span className="font-mono text-[11px] font-semibold text-slate-500">{t.id}</span>
                    <PriorityBadge priority={t.priority} />
                    <span className="rounded-md bg-slate-100 border border-slate-200 px-1.5 py-0.5 text-[10px] font-bold text-slate-700">{t.complexity}</span>
                    <span className="rounded-md bg-indigo-50 text-indigo-700 px-1.5 py-0.5 text-[10px] font-semibold">{t.taskType}</span>
                    {t.inferredRequirement && (
                      <span className="inline-flex items-center gap-1 rounded-md bg-amber-50 border border-amber-200 text-amber-800 px-1.5 py-0.5 text-[10px] font-semibold">
                        <AlertTriangle className="h-3 w-3" /> Inferred
                      </span>
                    )}
                    <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold ${STATUS_BADGE[t.reviewStatus] || STATUS_BADGE.PENDING}`}>
                      {t.reviewStatus}
                    </span>
                  </div>
                  <div className="text-sm font-semibold text-slate-900">{t.title}</div>
                  <div className="text-xs text-slate-500">{t.description}</div>
                  <div className="flex flex-wrap gap-1.5">
                    {(t.requiredSkills || []).map((s) => <SkillTag key={s} name={s} />)}
                  </div>
                </div>

                <div className="flex items-center flex-wrap gap-2 shrink-0">
                  <div className="flex items-center gap-1 text-xs">
                    <input
                      type="number"
                      min="0.5"
                      step="0.5"
                      defaultValue={t.estimatedHours}
                      onBlur={(e) => handleTaskUpdate(t.id, { estimatedHours: Number(e.target.value) })}
                      className="w-16 rounded-lg border border-slate-200 px-2 py-1 text-xs font-semibold text-right"
                      title="Edit estimated hours"
                    />
                    <span className="text-slate-500">h · {t.storyPoints}pt</span>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleRegenerate(t.id)}
                    className="rounded-lg border border-slate-200 hover:bg-slate-50 p-1.5 text-slate-600"
                    title="Regenerate estimate"
                  >
                    <RefreshCw className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    onClick={() => handleTaskUpdate(t.id, { reviewStatus: 'APPROVED' })}
                    className="inline-flex items-center gap-1 rounded-lg bg-emerald-50 hover:bg-emerald-100 border border-emerald-200 px-2.5 py-1.5 text-[11px] font-semibold text-emerald-700"
                  >
                    <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                  </button>
                  <button
                    type="button"
                    onClick={() => handleTaskUpdate(t.id, { reviewStatus: 'REJECTED' })}
                    className="inline-flex items-center gap-1 rounded-lg bg-rose-50 hover:bg-rose-100 border border-rose-200 px-2.5 py-1.5 text-[11px] font-semibold text-rose-700"
                  >
                    <XCircle className="h-3.5 w-3.5" /> Reject
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Step 3: Select Team & Generate Sprint from Approved Tasks */}
      {active && approvedCount > 0 && (
        <div className="rounded-2xl bg-gradient-to-br from-slate-900 via-indigo-950 to-slate-900 text-white p-5 space-y-4 shadow-soft">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
            <div>
              <h3 className="text-base font-bold">4. Confirm Team &amp; Generate Optimized Sprint</h3>
              <p className="text-xs text-indigo-200">
                Runs the weighted allocation engine (40% skill, 30% capacity, 20% experience, 10% balance) ONLY on your {approvedCount} approved tasks.
              </p>
            </div>
            <button
              type="button"
              disabled={generatingSprint || !selectedEmpIds.length}
              onClick={handleGenerateSprint}
              className="inline-flex items-center justify-center gap-2 rounded-xl bg-white text-slate-900 hover:bg-indigo-50 px-5 py-2.5 text-xs font-bold shadow-sm disabled:opacity-60 shrink-0"
            >
              {generatingSprint ? <Loader2 className="h-4 w-4 animate-spin" /> : <Sparkles className="h-4 w-4" />}
              Generate Sprint from Approved Backlog
            </button>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <input
              type="text"
              value={sprintName}
              onChange={(e) => setSprintName(e.target.value)}
              placeholder={`${active.projectName} — Sprint 1`}
              className="rounded-lg bg-white/10 border border-white/20 px-3 py-2 text-xs text-white placeholder:text-indigo-200/70 outline-none"
            />
            <select
              value={durationWeeks}
              onChange={(e) => setDurationWeeks(e.target.value)}
              className="rounded-lg bg-white/10 border border-white/20 px-3 py-2 text-xs text-white outline-none"
            >
              <option value={1} className="text-slate-900">1 week sprint</option>
              <option value={2} className="text-slate-900">2 week sprint</option>
              <option value={3} className="text-slate-900">3 week sprint</option>
              <option value={4} className="text-slate-900">4 week sprint</option>
            </select>
            <input
              type="number"
              min="0"
              max="35"
              value={bufferPercentage}
              onChange={(e) => setBufferPercentage(e.target.value)}
              className="rounded-lg bg-white/10 border border-white/20 px-3 py-2 text-xs text-white outline-none"
              placeholder="Buffer %"
            />
          </div>

          <div className="flex flex-wrap gap-2">
            {employees.map((emp) => {
              const checked = selectedEmpIds.includes(emp.id);
              return (
                <button
                  key={emp.id}
                  type="button"
                  onClick={() => setSelectedEmpIds((prev) => prev.includes(emp.id) ? prev.filter((x) => x !== emp.id) : [...prev, emp.id])}
                  className={`inline-flex items-center gap-1.5 rounded-lg border px-2.5 py-1.5 text-xs font-medium transition-colors ${
                    checked ? 'bg-indigo-500/35 border-indigo-300 text-white' : 'bg-white/5 border-white/15 text-indigo-200 hover:bg-white/10'
                  }`}
                >
                  {checked ? <CheckSquare className="h-3.5 w-3.5" /> : <Square className="h-3.5 w-3.5" />}
                  {emp.name} ({emp.maxCapacityHours}h)
                </button>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
