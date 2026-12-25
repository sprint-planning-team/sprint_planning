import React, { useRef, useState } from 'react';
import { Plus, Upload, Pencil, Trash2, Search, Clock, Link2 } from 'lucide-react';
import Modal from './Modal';
import { PriorityBadge } from './Badge';
import SkillTag from './SkillTag';
import { PRIORITY_OPTIONS } from '../data/seedData';
import { parseBacklogFromCsv } from '../utils/csv';

const EMPTY_TASK = {
  id: '',
  title: '',
  description: '',
  priority: 'High',
  requiredSkillsText: '',
  estimatedHours: 8,
  storyPoints: 3,
  dependenciesText: '',
  status: 'READY',
};

export default function BacklogView({ items, onCreate, onUpdate, onDelete, onBulkImport, onToast }) {
  const [search, setSearch] = useState('');
  const [priorityFilter, setPriorityFilter] = useState('ALL');
  const [modalOpen, setModalOpen] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(EMPTY_TASK);
  const [saving, setSaving] = useState(false);
  const fileRef = useRef(null);

  const filtered = items.filter((t) => {
    if (priorityFilter !== 'ALL' && t.priority !== priorityFilter) return false;
    if (!search.trim()) return true;
    const q = search.toLowerCase();
    return (
      t.id.toLowerCase().includes(q) ||
      t.title.toLowerCase().includes(q) ||
      (t.description || '').toLowerCase().includes(q) ||
      (t.requiredSkills || []).some((s) => s.toLowerCase().includes(q))
    );
  });

  const openAdd = () => {
    setEditingId(null);
    setForm(EMPTY_TASK);
    setModalOpen(true);
  };

  const openEdit = (item) => {
    setEditingId(item.id);
    setForm({
      id: item.id,
      title: item.title,
      description: item.description || '',
      priority: item.priority || 'Medium',
      requiredSkillsText: (item.requiredSkills || []).join(', '),
      estimatedHours: item.estimatedHours,
      storyPoints: item.storyPoints,
      dependenciesText: (item.dependencies || []).join(', '),
      status: item.status || 'READY',
    });
    setModalOpen(true);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!form.title.trim()) return;
    setSaving(true);
    try {
      const payload = {
        id: form.id.trim(),
        title: form.title.trim(),
        description: form.description.trim(),
        priority: form.priority,
        requiredSkills: form.requiredSkillsText.split(',').map((s) => s.trim()).filter(Boolean),
        estimatedHours: Number(form.estimatedHours),
        storyPoints: Number(form.storyPoints),
        dependencies: form.dependenciesText.split(',').map((s) => s.trim()).filter(Boolean),
        status: form.status,
      };
      if (editingId) {
        await onUpdate(editingId, payload);
      } else {
        await onCreate(payload);
      }
      setModalOpen(false);
    } finally {
      setSaving(false);
    }
  };

  const handleFileUpload = async (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    try {
      const text = await file.text();
      if (file.name.toLowerCase().endsWith('.json')) {
        const parsed = JSON.parse(text);
        if (!Array.isArray(parsed)) throw new Error('JSON file must contain an array of backlog tasks.');
        await onBulkImport(parsed);
      } else {
        const { records, errors } = parseBacklogFromCsv(text);
        if (errors.length && !records.length) {
          onToast?.({ type: 'error', message: errors[0] });
          return;
        }
        await onBulkImport(records);
        if (errors.length) {
          onToast?.({ type: 'info', message: `Imported ${records.length}; ${errors.length} row(s) skipped.` });
        }
      }
    } catch (err) {
      onToast?.({ type: 'error', message: `Import failed: ${err.message}` });
    }
  };

  const totalHours = Math.round(items.reduce((s, t) => s + Number(t.estimatedHours || 0), 0) * 10) / 10;
  const totalPts = items.reduce((s, t) => s + Number(t.storyPoints || 0), 0);

  return (
    <div className="space-y-4">
      {/* Toolbar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 bg-white rounded-2xl border border-slate-200/90 p-3.5 shadow-card">
        <div className="flex items-center gap-2.5 flex-wrap flex-1">
          <div className="relative flex-1 min-w-[200px] max-w-sm">
            <Search className="h-4 w-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search ID, title, or skill..."
              className="w-full rounded-lg border border-slate-200 bg-slate-50 focus:bg-white pl-9 pr-3 py-1.5 text-xs outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
            />
          </div>
          <select
            value={priorityFilter}
            onChange={(e) => setPriorityFilter(e.target.value)}
            className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-medium text-slate-700 outline-none"
          >
            <option value="ALL">All Priorities</option>
            {PRIORITY_OPTIONS.map((p) => (
              <option key={p} value={p}>{p} Priority</option>
            ))}
          </select>
          <span className="hidden lg:inline text-xs text-slate-500">
            Total: <strong className="text-slate-800">{totalHours}h</strong> ·{' '}
            <strong className="text-slate-800">{totalPts} pts</strong>
          </span>
        </div>

        <div className="flex items-center gap-2">
          <input ref={fileRef} type="file" accept=".csv,.json" className="hidden" onChange={handleFileUpload} />
          <button
            type="button"
            onClick={() => fileRef.current?.click()}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-700 transition-colors"
          >
            <Upload className="h-3.5 w-3.5" />
            Import CSV / JSON
          </button>
          <button
            type="button"
            onClick={openAdd}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 hover:bg-indigo-700 px-3.5 py-2 text-xs font-semibold text-white shadow-sm transition-colors"
          >
            <Plus className="h-3.5 w-3.5" />
            Add Task
          </button>
        </div>
      </div>

      {/* Responsive Table */}
      <div className="rounded-2xl bg-white border border-slate-200/90 shadow-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[780px]">
            <thead>
              <tr className="bg-slate-50/90 border-b border-slate-200/80 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <th className="py-3 px-4">ID</th>
                <th className="py-3 px-4">User Story / Task</th>
                <th className="py-3 px-4">Priority</th>
                <th className="py-3 px-4">Required Skills</th>
                <th className="py-3 px-4">Estimate</th>
                <th className="py-3 px-4">Dependencies</th>
                <th className="py-3 px-4 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 text-xs">
              {filtered.map((item) => (
                <tr key={item.id} className="hover:bg-slate-50/70 transition-colors">
                  <td className="py-3.5 px-4 font-mono text-[11px] font-semibold text-slate-500 whitespace-nowrap">
                    {item.id}
                  </td>
                  <td className="py-3.5 px-4 max-w-xs">
                    <div className="font-semibold text-slate-900">{item.title}</div>
                    {item.description && (
                      <div className="text-[11px] text-slate-500 mt-0.5 line-clamp-2">{item.description}</div>
                    )}
                  </td>
                  <td className="py-3.5 px-4 whitespace-nowrap">
                    <PriorityBadge priority={item.priority} />
                  </td>
                  <td className="py-3.5 px-4">
                    <div className="flex flex-wrap gap-1">
                      {(item.requiredSkills || []).map((sk) => (
                        <SkillTag key={sk} name={sk} />
                      ))}
                    </div>
                  </td>
                  <td className="py-3.5 px-4 whitespace-nowrap">
                    <div className="inline-flex items-center gap-1 font-semibold text-slate-800">
                      <Clock className="h-3 w-3 text-slate-400" />
                      {item.estimatedHours}h
                    </div>
                    <div className="text-[11px] text-slate-500">{item.storyPoints} pts</div>
                  </td>
                  <td className="py-3.5 px-4 whitespace-nowrap">
                    {item.dependencies?.length > 0 ? (
                      <span className="inline-flex items-center gap-1 rounded-md bg-amber-50 border border-amber-200/80 px-2 py-0.5 text-[11px] font-medium text-amber-800">
                        <Link2 className="h-3 w-3" />
                        {item.dependencies.join(', ')}
                      </span>
                    ) : (
                      <span className="text-slate-400">—</span>
                    )}
                  </td>
                  <td className="py-3.5 px-4 whitespace-nowrap text-right">
                    <div className="inline-flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => openEdit(item)}
                        className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-indigo-600 transition-colors"
                        title="Edit task"
                      >
                        <Pencil className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => onDelete(item.id)}
                        className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600 transition-colors"
                        title="Delete task"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
              {filtered.length === 0 && (
                <tr>
                  <td colSpan={7} className="py-10 text-center text-sm text-slate-400">
                    No backlog items match your filter.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* CSV format hint */}
      <div className="rounded-xl bg-slate-100/80 border border-slate-200/80 px-4 py-2.5 text-[11px] text-slate-600">
        <strong>CSV format:</strong>{' '}
        <code className="font-mono bg-white px-1.5 py-0.5 rounded border border-slate-200">
          id,title,description,priority,required_skills,estimated_hours,story_points,dependencies
        </code>{' '}
        — separate multiple skills or dependencies with <code className="font-mono">;</code>
      </div>

      {/* Add / Edit Modal */}
      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editingId ? `Edit ${form.id}` : 'Add Backlog Item'}
        subtitle="Specify priority, required skills, effort estimate, and optional task dependencies."
        maxWidth="max-w-xl"
        footer={
          <>
            <button
              type="button"
              onClick={() => setModalOpen(false)}
              className="rounded-lg border border-slate-200 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              form="backlog-form"
              disabled={saving}
              className="rounded-lg bg-indigo-600 hover:bg-indigo-700 px-4 py-2 text-xs font-semibold text-white shadow-sm disabled:opacity-60"
            >
              {saving ? 'Saving...' : editingId ? 'Save Changes' : 'Create Task'}
            </button>
          </>
        }
      >
        <form id="backlog-form" onSubmit={handleSubmit} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5">
            <div className="sm:col-span-2">
              <label className="block text-xs font-semibold text-slate-700 mb-1">Title *</label>
              <input
                type="text"
                required
                value={form.title}
                onChange={(e) => setForm({ ...form, title: e.target.value })}
                placeholder="e.g. OAuth2 Login API"
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Task ID</label>
              <input
                type="text"
                value={form.id}
                disabled={!!editingId}
                onChange={(e) => setForm({ ...form, id: e.target.value })}
                placeholder="Auto"
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm font-mono outline-none disabled:bg-slate-50 disabled:text-slate-500"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Description</label>
            <textarea
              rows={3}
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              placeholder="Acceptance criteria and technical context..."
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Priority *</label>
              <select
                value={form.priority}
                onChange={(e) => setForm({ ...form, priority: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm bg-white outline-none focus:border-indigo-400"
              >
                {PRIORITY_OPTIONS.map((p) => (
                  <option key={p} value={p}>{p}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Estimated Hours *</label>
              <input
                type="number"
                min="0.5"
                step="0.5"
                required
                value={form.estimatedHours}
                onChange={(e) => setForm({ ...form, estimatedHours: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Story Points</label>
              <input
                type="number"
                min="0"
                step="1"
                value={form.storyPoints}
                onChange={(e) => setForm({ ...form, storyPoints: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Required Skills (comma-separated)
            </label>
            <input
              type="text"
              value={form.requiredSkillsText}
              onChange={(e) => setForm({ ...form, requiredSkillsText: e.target.value })}
              placeholder="Java, Spring Boot, PostgreSQL"
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Dependencies (optional task IDs, comma-separated)
            </label>
            <input
              type="text"
              value={form.dependenciesText}
              onChange={(e) => setForm({ ...form, dependenciesText: e.target.value })}
              placeholder="TASK-201, TASK-202"
              className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm font-mono outline-none focus:border-indigo-400"
            />
          </div>
        </form>
      </Modal>
    </div>
  );
}
