import { SEED_BACKLOG, SEED_EMPLOYEES } from '../data/seedData';
import {
  computeRiskFlagsLocal,
  generateLocalSprintPlan,
  scoreEmployeeForTask,
} from '../utils/capacity';

const STORAGE_KEY = 'sprintmind_demo_state_v1';
const PALETTE = ['#6366f1', '#0ea5e9', '#10b981', '#f59e0b', '#ec4899', '#8b5cf6', '#14b8a6', '#f97316'];

function loadDemoState() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) return JSON.parse(raw);
  } catch {
    // ignore storage errors
  }
  const initialSprint = generateLocalSprintPlan({
    employees: SEED_EMPLOYEES,
    backlogItems: SEED_BACKLOG,
    sprintName: 'Sprint 24 — Checkout & Reliability',
    sprintGoal: 'Launch OAuth2 SSO login, harden payment webhook reliability, and ship the real-time analytics dashboard.',
    durationWeeks: 2,
    bufferPercentage: 15,
    sprintNumber: 24,
  });
  const state = {
    employees: SEED_EMPLOYEES,
    backlog: SEED_BACKLOG,
    sprints: [initialSprint],
  };
  saveDemoState(state);
  return state;
}

function saveDemoState(state) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    // ignore quota errors
  }
}

async function fetchJson(url, options = {}) {
  const res = await fetch(url, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  if (!res.ok) {
    let msg = `Request failed (${res.status})`;
    try {
      const err = await res.json();
      msg = err.message || err.error || msg;
    } catch {
      // ignore
    }
    throw new Error(msg);
  }
  if (res.status === 204) return null;
  return res.json();
}

export const apiClient = {
  mode: 'live', // 'live' | 'demo'

  async checkHealth() {
    try {
      const controller = new AbortController();
      const timeout = setTimeout(() => controller.abort(), 1800);
      const data = await fetch('/api/health', { signal: controller.signal }).then((r) => {
        clearTimeout(timeout);
        if (!r.ok) throw new Error('unhealthy');
        return r.json();
      });
      this.mode = 'live';
      return { online: true, ...data };
    } catch {
      this.mode = 'demo';
      return {
        online: false,
        status: 'DEMO_SANDBOX',
        ai: {
          activeProvider: 'demo-heuristic',
          configuredProvider: 'gemini',
          geminiConfigured: false,
          openaiConfigured: false,
          defaultBufferPercentage: 15,
        },
      };
    }
  },

  async listEmployees() {
    if (this.mode === 'live') return fetchJson('/api/employees');
    return loadDemoState().employees;
  },

  async createEmployee(dto) {
    if (this.mode === 'live') {
      return fetchJson('/api/employees', { method: 'POST', body: JSON.stringify(dto) });
    }
    const state = loadDemoState();
    const id = dto.id?.trim() || `EMP-${Math.random().toString(36).slice(2, 6).toUpperCase()}`;
    const color = dto.avatarColor || PALETTE[Math.abs(dto.name.length * 7) % PALETTE.length];
    const record = { ...dto, id, avatarColor: color };
    state.employees = [...state.employees.filter((e) => e.id !== id), record];
    saveDemoState(state);
    return record;
  },

  async updateEmployee(id, dto) {
    if (this.mode === 'live') {
      return fetchJson(`/api/employees/${encodeURIComponent(id)}`, {
        method: 'PUT',
        body: JSON.stringify(dto),
      });
    }
    const state = loadDemoState();
    const updated = { ...dto, id };
    state.employees = state.employees.map((e) => (e.id === id ? { ...e, ...updated } : e));
    saveDemoState(state);
    return updated;
  },

  async deleteEmployee(id) {
    if (this.mode === 'live') {
      return fetchJson(`/api/employees/${encodeURIComponent(id)}`, { method: 'DELETE' });
    }
    const state = loadDemoState();
    state.employees = state.employees.filter((e) => e.id !== id);
    saveDemoState(state);
  },

  async importEmployeesJson(records) {
    if (this.mode === 'live') {
      return fetchJson('/api/employees/import', {
        method: 'POST',
        body: JSON.stringify(records),
      });
    }
    const state = loadDemoState();
    const map = new Map(state.employees.map((e) => [e.id, e]));
    records.forEach((r) => {
      const id = r.id?.trim() || `EMP-${Math.random().toString(36).slice(2, 6).toUpperCase()}`;
      map.set(id, {
        ...r,
        id,
        avatarColor: r.avatarColor || PALETTE[Math.abs(id.charCodeAt(id.length - 1)) % PALETTE.length],
      });
    });
    state.employees = Array.from(map.values());
    saveDemoState(state);
    return { importedCount: records.length, skippedCount: 0, errors: [] };
  },

  async listBacklog() {
    if (this.mode === 'live') return fetchJson('/api/backlog');
    return loadDemoState().backlog;
  },

  async createBacklogItem(dto) {
    if (this.mode === 'live') {
      return fetchJson('/api/backlog', { method: 'POST', body: JSON.stringify(dto) });
    }
    const state = loadDemoState();
    const id = dto.id?.trim() || `TASK-${Math.floor(300 + Math.random() * 699)}`;
    const record = { ...dto, id, status: dto.status || 'READY' };
    state.backlog = [...state.backlog.filter((t) => t.id !== id), record];
    saveDemoState(state);
    return record;
  },

  async updateBacklogItem(id, dto) {
    if (this.mode === 'live') {
      return fetchJson(`/api/backlog/${encodeURIComponent(id)}`, {
        method: 'PUT',
        body: JSON.stringify(dto),
      });
    }
    const state = loadDemoState();
    const updated = { ...dto, id };
    state.backlog = state.backlog.map((t) => (t.id === id ? { ...t, ...updated } : t));
    saveDemoState(state);
    return updated;
  },

  async deleteBacklogItem(id) {
    if (this.mode === 'live') {
      return fetchJson(`/api/backlog/${encodeURIComponent(id)}`, { method: 'DELETE' });
    }
    const state = loadDemoState();
    state.backlog = state.backlog.filter((t) => t.id !== id);
    saveDemoState(state);
  },

  async importBacklogJson(records) {
    if (this.mode === 'live') {
      return fetchJson('/api/backlog/import', {
        method: 'POST',
        body: JSON.stringify(records),
      });
    }
    const state = loadDemoState();
    const map = new Map(state.backlog.map((t) => [t.id, t]));
    records.forEach((r) => {
      const id = r.id?.trim() || `TASK-${Math.floor(300 + Math.random() * 699)}`;
      map.set(id, { ...r, id, status: r.status || 'READY' });
    });
    state.backlog = Array.from(map.values());
    saveDemoState(state);
    return { importedCount: records.length, skippedCount: 0, errors: [] };
  },

  async listSprints() {
    if (this.mode === 'live') return fetchJson('/api/sprints');
    return loadDemoState().sprints;
  },

  async generateSprint(request) {
    if (this.mode === 'live') {
      return fetchJson('/api/sprints/generate', {
        method: 'POST',
        body: JSON.stringify(request),
      });
    }
    const state = loadDemoState();
    const employees = request.employeeIds?.length
      ? state.employees.filter((e) => request.employeeIds.includes(e.id))
      : state.employees;
    const backlogItems = request.backlogItemIds?.length
      ? state.backlog.filter((t) => request.backlogItemIds.includes(t.id))
      : state.backlog;

    const sprint = generateLocalSprintPlan({
      employees,
      backlogItems,
      sprintName: request.sprintName,
      sprintGoal: request.sprintGoal,
      durationWeeks: request.durationWeeks || 2,
      bufferPercentage: request.bufferPercentage ?? 15,
      sprintNumber: 24 + state.sprints.length,
    });
    state.sprints = [sprint, ...state.sprints];
    saveDemoState(state);
    return sprint;
  },

  async reassignAllocation(sprintId, allocationId, employeeId, reason) {
    if (this.mode === 'live') {
      return fetchJson(
        `/api/sprints/${encodeURIComponent(sprintId)}/allocations/${encodeURIComponent(allocationId)}/reassign`,
        { method: 'PATCH', body: JSON.stringify({ employeeId, reason }) }
      );
    }
    const state = loadDemoState();
    const sprint = state.sprints.find((s) => s.id === sprintId);
    const emp = state.employees.find((e) => e.id === employeeId);
    if (!sprint || !emp) throw new Error('Sprint or employee not found');

    const backlogMap = Object.fromEntries(state.backlog.map((t) => [t.id, t]));
    sprint.allocations = sprint.allocations.map((a) => {
      if (a.id !== allocationId) return a;
      const task = backlogMap[a.backlogItemId] || { requiredSkills: a.requiredSkills };
      const match = scoreEmployeeForTask(emp, task);
      return {
        ...a,
        previousEmployeeId: a.assignedEmployeeId,
        assignedEmployeeId: emp.id,
        assignedEmployeeName: emp.name,
        assignedEmployeeRole: emp.role,
        assignedEmployeeAvatarColor: emp.avatarColor,
        manuallyOverridden: true,
        skillMatchScore: match.score,
        allocationReason:
          reason?.trim() ||
          `Manually reassigned to ${emp.name} (${emp.experienceLevel} ${emp.role}) — ${match.explanation}.`,
      };
    });

    const team = sprint.teamMembers?.length ? sprint.teamMembers : state.employees;
    sprint.riskFlags = computeRiskFlagsLocal(
      team,
      backlogMap,
      sprint.allocations,
      sprint.unassignedTaskIds || [],
      sprint.bufferPercentage
    );
    saveDemoState(state);
    return { ...sprint };
  },

  async updateAllocationStatus(sprintId, allocationId, status) {
    if (this.mode === 'live') {
      return fetchJson(
        `/api/sprints/${encodeURIComponent(sprintId)}/allocations/${encodeURIComponent(allocationId)}/status`,
        { method: 'PATCH', body: JSON.stringify({ status }) }
      );
    }
    const state = loadDemoState();
    const sprint = state.sprints.find((s) => s.id === sprintId);
    if (!sprint) throw new Error('Sprint not found');
    sprint.allocations = sprint.allocations.map((a) =>
      a.id === allocationId ? { ...a, status } : a
    );
    saveDemoState(state);
    return { ...sprint };
  },

  async deleteSprint(id) {
    if (this.mode === 'live') {
      return fetchJson(`/api/sprints/${encodeURIComponent(id)}`, { method: 'DELETE' });
    }
    const state = loadDemoState();
    state.sprints = state.sprints.filter((s) => s.id !== id);
    saveDemoState(state);
  },

  async generateProjectPlan(request) {
    if (this.mode === 'live') {
      return fetchJson('/api/projects/plan', {
        method: 'POST',
        body: JSON.stringify(request),
      });
    }
    throw new Error('Abstract-to-Sprint planning requires the Spring Boot backend running on port 8080.');
  },

  async estimateTask(request) {
    return fetchJson('/api/tasks/estimate', { method: 'POST', body: JSON.stringify(request) });
  },

  async overrideTaskEstimate(id, request) {
    return fetchJson(`/api/backlog/${encodeURIComponent(id)}/estimate`, {
      method: 'PUT',
      body: JSON.stringify(request),
    });
  },

  async uploadAbstractFile(file, projectName) {
    const fd = new FormData();
    fd.append('file', file);
    if (projectName) fd.append('projectName', projectName);
    const res = await fetch('/api/projects/abstract/upload', { method: 'POST', body: fd });
    if (!res.ok) {
      let msg = `Upload failed (${res.status})`;
      try {
        const err = await res.json();
        msg = err.message || err.error || msg;
      } catch { /* ignore */ }
      throw new Error(msg);
    }
    return res.json();
  },

  async analyzeAbstract(request) {
    return fetchJson('/api/projects/abstract/analyze', { method: 'POST', body: JSON.stringify(request) });
  },

  async listAbstracts() {
    return fetchJson('/api/projects/abstracts');
  },

  async updateAbstractTask(abstractId, taskId, request) {
    return fetchJson(`/api/projects/abstracts/${encodeURIComponent(abstractId)}/tasks/${encodeURIComponent(taskId)}`, {
      method: 'PUT',
      body: JSON.stringify(request),
    });
  },

  async approveAllAbstractTasks(abstractId) {
    return fetchJson(`/api/projects/abstracts/${encodeURIComponent(abstractId)}/approve-all`, { method: 'POST' });
  },

  async regenerateAbstractTask(abstractId, taskId) {
    return fetchJson(`/api/projects/abstracts/${encodeURIComponent(abstractId)}/tasks/${encodeURIComponent(taskId)}/regenerate`, {
      method: 'POST',
    });
  },

  async generateSprintFromAbstract(request) {
    return fetchJson('/api/sprints/generate-from-abstract', { method: 'POST', body: JSON.stringify(request) });
  },

  async predictSprintDelay(sprintId) {
    return fetchJson(`/api/sprints/${encodeURIComponent(sprintId)}/predict-delay`, { method: 'POST' });
  },

  async getPredictionHistory(sprintId) {
    return fetchJson(`/api/sprints/${encodeURIComponent(sprintId)}/predictions`);
  },

  async updateAllocationTracking(sprintId, allocationId, payload) {
    return fetchJson(`/api/sprints/${encodeURIComponent(sprintId)}/allocations/${encodeURIComponent(allocationId)}/tracking`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    });
  },

  async updateSprintStatus(sprintId, status, actualEndDate) {
    return fetchJson(`/api/sprints/${encodeURIComponent(sprintId)}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status, actualEndDate }),
    });
  },

  async getAllocationWeights() {
    return fetchJson('/api/allocation/weights');
  },

  async getAnalyticsOverview(params = {}) {
    const qs = new URLSearchParams(params).toString();
    return fetchJson(`/api/analytics/overview${qs ? '?' + qs : ''}`);
  },

  async getAnalyticsEmployees(params = {}) {
    const qs = new URLSearchParams(params).toString();
    return fetchJson(`/api/analytics/employees${qs ? '?' + qs : ''}`);
  },

  async getAnalyticsTasks() {
    return fetchJson('/api/analytics/tasks');
  },
};
