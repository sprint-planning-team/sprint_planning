import React, { useRef, useState } from 'react';
import { Plus, Upload, Pencil, Trash2, Search, X, Clock } from 'lucide-react';
import Modal from './Modal';
import { Avatar, ExperienceBadge } from './Badge';
import SkillTag from './SkillTag';
import { EXPERIENCE_LEVELS, ROLE_OPTIONS, SKILL_LEVELS } from '../data/seedData';
import { parseEmployeesFromCsv } from '../utils/csv';

const EMPTY_FORM = {
  id: '',
  name: '',
  role: 'Backend Dev',
  experienceLevel: 'Mid',
  maxCapacityHours: 30,
  skills: [],
  avatarColor: '#6366f1',
};

const COLOR_SWATCHES = ['#6366f1', '#0ea5e9', '#10b981', '#f59e0b', '#ec4899', '#8b5cf6', '#14b8a6', '#f97316'];

export default function EmployeeView({ employees, onCreate, onUpdate, onDelete, onBulkImport, onToast }) {
  const [search, setSearch] = useState('');
  const [modalOpen, setModalOpen] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [skillName, setSkillName] = useState('');
  const [skillLevel, setSkillLevel] = useState('Intermediate');
  const [saving, setSaving] = useState(false);
  const fileRef = useRef(null);

  const filtered = employees.filter((e) => {
    if (!search.trim()) return true;
    const q = search.toLowerCase();
    return (
      e.name.toLowerCase().includes(q) ||
      e.role.toLowerCase().includes(q) ||
      e.id.toLowerCase().includes(q) ||
      (e.skills || []).some((s) => s.name.toLowerCase().includes(q))
    );
  });

  const openAdd = () => {
    setEditingId(null);
    setForm({ ...EMPTY_FORM, skills: [], avatarColor: COLOR_SWATCHES[employees.length % COLOR_SWATCHES.length] });
    setSkillName('');
    setModalOpen(true);
  };

  const openEdit = (emp) => {
    setEditingId(emp.id);
    setForm({
      id: emp.id,
      name: emp.name,
      role: emp.role,
      experienceLevel: emp.experienceLevel,
      maxCapacityHours: emp.maxCapacityHours,
      skills: [...(emp.skills || [])],
      avatarColor: emp.avatarColor || '#6366f1',
    });
    setSkillName('');
    setModalOpen(true);
  };

  const addSkill = () => {
    const trimmed = skillName.trim();
    if (!trimmed) return;
    if (form.skills.some((s) => s.name.toLowerCase() === trimmed.toLowerCase())) {
      setSkillName('');
      return;
    }
    setForm((prev) => ({
      ...prev,
      skills: [...prev.skills, { name: trimmed, level: skillLevel }],
    }));
    setSkillName('');
  };

  const removeSkill = (name) => {
    setForm((prev) => ({
      ...prev,
      skills: prev.skills.filter((s) => s.name !== name),
    }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!form.name.trim()) return;
    setSaving(true);
    try {
      const payload = {
        ...form,
        maxCapacityHours: Number(form.maxCapacityHours),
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
        if (!Array.isArray(parsed)) throw new Error('JSON file must contain an array of employees.');
        await onBulkImport(parsed);
      } else {
        const { records, errors } = parseEmployeesFromCsv(text);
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

  const totalCapacity = Math.round(employees.reduce((s, e) => s + Number(e.maxCapacityHours || 0), 0) * 10) / 10;

  return (
    <div className="space-y-4">
      {/* Toolbar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 bg-white rounded-2xl border border-slate-200/90 p-3.5 shadow-card">
        <div className="flex items-center gap-3 flex-1">
          <div className="relative flex-1 max-w-sm">
            <Search className="h-4 w-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search name, role, or skill..."
              className="w-full rounded-lg border border-slate-200 bg-slate-50 focus:bg-white pl-9 pr-3 py-1.5 text-xs outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
            />
          </div>
          <div className="hidden md:flex items-center gap-1.5 text-xs text-slate-500">
            <Clock className="h-3.5 w-3.5 text-indigo-500" />
            Total team capacity:{' '}
            <span className="font-semibold text-slate-800">{totalCapacity} hrs / sprint</span>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <input
            ref={fileRef}
            type="file"
            accept=".csv,.json"
            className="hidden"
            onChange={handleFileUpload}
          />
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
            Add Employee
          </button>
        </div>
      </div>

      {/* Employee Cards Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        {filtered.map((emp) => (
          <div
            key={emp.id}
            className="rounded-2xl bg-white border border-slate-200/90 hover:border-indigo-200 p-4 shadow-card hover:shadow-soft transition-all flex flex-col gap-3.5"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-center gap-3 min-w-0">
                <Avatar name={emp.name} color={emp.avatarColor} size="lg" />
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-slate-900 truncate">{emp.name}</div>
                  <div className="text-xs text-slate-500 truncate">{emp.role}</div>
                  <div className="flex items-center gap-1.5 mt-1">
                    <ExperienceBadge level={emp.experienceLevel} />
                    <span className="font-mono text-[10px] text-slate-400">{emp.id}</span>
                  </div>
                </div>
              </div>
              <div className="flex items-center gap-1 shrink-0">
                <button
                  type="button"
                  onClick={() => openEdit(emp)}
                  className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-indigo-600 transition-colors"
                  title="Edit employee"
                >
                  <Pencil className="h-3.5 w-3.5" />
                </button>
                <button
                  type="button"
                  onClick={() => onDelete(emp.id)}
                  className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-50 hover:text-rose-600 transition-colors"
                  title="Delete employee"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>

            <div className="flex items-center justify-between rounded-xl bg-slate-50 border border-slate-200/70 px-3 py-2 text-xs">
              <span className="text-slate-500 font-medium">Sprint Capacity</span>
              <span className="font-bold text-slate-900">{emp.maxCapacityHours} hrs / sprint</span>
            </div>

            <div className="flex flex-wrap gap-1.5">
              {(emp.skills || []).map((sk) => (
                <SkillTag key={sk.name} name={sk.name} level={sk.level} />
              ))}
              {(!emp.skills || emp.skills.length === 0) && (
                <span className="text-[11px] text-slate-400 italic">No skills listed yet</span>
              )}
            </div>
          </div>
        ))}
      </div>

      {filtered.length === 0 && (
        <div className="rounded-2xl bg-white border border-dashed border-slate-300 p-10 text-center text-sm text-slate-500">
          No employees found. Click <strong>Add Employee</strong> or import a CSV/JSON file.
        </div>
      )}

      {/* CSV format hint */}
      <div className="rounded-xl bg-slate-100/80 border border-slate-200/80 px-4 py-2.5 text-[11px] text-slate-600">
        <strong>CSV format:</strong>{' '}
        <code className="font-mono bg-white px-1.5 py-0.5 rounded border border-slate-200">
          id,name,role,experience_level,max_capacity_hours,skills
        </code>{' '}
        — e.g. skills separated by <code className="font-mono">;</code> as{' '}
        <code className="font-mono">Java:Expert;Spring Boot:Expert;PostgreSQL:Intermediate</code>
      </div>

      {/* Add / Edit Modal */}
      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editingId ? `Edit ${form.name}` : 'Add Team Member'}
        subtitle="Define role, sprint capacity, and skill proficiency levels."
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
              form="employee-form"
              disabled={saving}
              className="rounded-lg bg-indigo-600 hover:bg-indigo-700 px-4 py-2 text-xs font-semibold text-white shadow-sm disabled:opacity-60"
            >
              {saving ? 'Saving...' : editingId ? 'Save Changes' : 'Add Employee'}
            </button>
          </>
        }
      >
        <form id="employee-form" onSubmit={handleSubmit} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Full Name *</label>
              <input
                type="text"
                required
                value={form.name}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
                placeholder="e.g. Priya Sharma"
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 focus:ring-2 focus:ring-indigo-100"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Employee ID</label>
              <input
                type="text"
                value={form.id}
                disabled={!!editingId}
                onChange={(e) => setForm({ ...form, id: e.target.value })}
                placeholder="Auto-generated if blank"
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm font-mono outline-none focus:border-indigo-400 disabled:bg-slate-50 disabled:text-slate-500"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Role *</label>
              <select
                value={form.role}
                onChange={(e) => setForm({ ...form, role: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 bg-white"
              >
                {ROLE_OPTIONS.map((r) => (
                  <option key={r} value={r}>{r}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Experience *</label>
              <select
                value={form.experienceLevel}
                onChange={(e) => setForm({ ...form, experienceLevel: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400 bg-white"
              >
                {EXPERIENCE_LEVELS.map((l) => (
                  <option key={l} value={l}>{l}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Max Capacity (hrs) *</label>
              <input
                type="number"
                min="0"
                max="120"
                step="0.5"
                required
                value={form.maxCapacityHours}
                onChange={(e) => setForm({ ...form, maxCapacityHours: e.target.value })}
                className="w-full rounded-lg border border-slate-200 px-3 py-2 text-sm outline-none focus:border-indigo-400"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">Avatar Accent</label>
            <div className="flex items-center gap-2">
              {COLOR_SWATCHES.map((c) => (
                <button
                  key={c}
                  type="button"
                  onClick={() => setForm({ ...form, avatarColor: c })}
                  className={`h-6 w-6 rounded-full transition-transform ${
                    form.avatarColor === c ? 'ring-2 ring-offset-2 ring-slate-800 scale-110' : ''
                  }`}
                  style={{ backgroundColor: c }}
                />
              ))}
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1.5">Skills & Proficiency</label>
            <div className="flex gap-2">
              <input
                type="text"
                value={skillName}
                onChange={(e) => setSkillName(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    addSkill();
                  }
                }}
                placeholder="e.g. Spring Boot, React, Docker"
                className="flex-1 rounded-lg border border-slate-200 px-3 py-1.5 text-sm outline-none focus:border-indigo-400"
              />
              <select
                value={skillLevel}
                onChange={(e) => setSkillLevel(e.target.value)}
                className="rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium bg-white outline-none"
              >
                {SKILL_LEVELS.map((l) => (
                  <option key={l} value={l}>{l}</option>
                ))}
              </select>
              <button
                type="button"
                onClick={addSkill}
                className="rounded-lg bg-slate-900 text-white px-3 py-1.5 text-xs font-semibold hover:bg-slate-800"
              >
                Add
              </button>
            </div>
            <div className="mt-2.5 flex flex-wrap gap-1.5">
              {form.skills.map((s) => (
                <span
                  key={s.name}
                  className="inline-flex items-center gap-1.5 rounded-md bg-indigo-50 border border-indigo-200/80 px-2 py-1 text-xs font-medium text-indigo-800"
                >
                  {s.name}: <span className="opacity-75">{s.level}</span>
                  <button
                    type="button"
                    onClick={() => removeSkill(s.name)}
                    className="rounded hover:bg-indigo-200/60 p-0.5"
                  >
                    <X className="h-3 w-3" />
                  </button>
                </span>
              ))}
            </div>
          </div>
        </form>
      </Modal>
    </div>
  );
}
