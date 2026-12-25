import React, { useCallback, useEffect, useState } from 'react';
import { Loader2 } from 'lucide-react';
import Sidebar from './components/Sidebar';
import TopBar from './components/TopBar';
import SprintBoardView from './components/SprintBoardView';
import EmployeeView from './components/EmployeeView';
import BacklogView from './components/BacklogView';
import ProjectAbstractWorkflowView from './components/ProjectAbstractWorkflowView';
import TaskEstimationView from './components/TaskEstimationView';
import AllocationWorkbenchView from './components/AllocationWorkbenchView';
import DelayPredictionView from './components/DelayPredictionView';
import AnalyticsView from './components/AnalyticsView';
import GenerateSprintModal from './components/GenerateSprintModal';
import Toast from './components/Toast';
import { apiClient } from './api/client';

export default function App() {
  const [activeTab, setActiveTab] = useState('sprint');
  const [mobileOpen, setMobileOpen] = useState(false);
  const [generateOpen, setGenerateOpen] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [refreshing, setRefreshing] = useState(false);

  const [health, setHealth] = useState(null);
  const [employees, setEmployees] = useState([]);
  const [backlogItems, setBacklogItems] = useState([]);
  const [sprints, setSprints] = useState([]);
  const [activeSprintId, setActiveSprintId] = useState(null);
  const [toast, setToast] = useState(null);

  const showToast = useCallback((next) => {
    setToast(next);
    window.clearTimeout(window.__smToastTimer);
    window.__smToastTimer = window.setTimeout(() => setToast(null), 3500);
  }, []);

  const loadAll = useCallback(async (isRefresh = false) => {
    if (isRefresh) setRefreshing(true);
    try {
      const h = await apiClient.checkHealth();
      setHealth(h);
      const [emps, tasks, sprs] = await Promise.all([
        apiClient.listEmployees(),
        apiClient.listBacklog(),
        apiClient.listSprints(),
      ]);
      setEmployees(emps);
      setBacklogItems(tasks);
      setSprints(sprs);
      setActiveSprintId((prev) =>
        prev && sprs.some((s) => s.id === prev) ? prev : sprs[0]?.id || null
      );
      if (isRefresh) {
        showToast({
          type: 'success',
          message: h.online ? 'Synced with Spring Boot API.' : 'Demo Sandbox refreshed.',
        });
      }
    } catch (err) {
      showToast({ type: 'error', message: `Failed to load data: ${err.message}` });
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadAll(false);
  }, [loadAll]);

  // Employee CRUD handlers
  const handleCreateEmployee = async (dto) => {
    const created = await apiClient.createEmployee(dto);
    setEmployees((prev) => [...prev, created]);
    showToast({ type: 'success', message: `Added ${created.name} to team directory.` });
  };

  const handleUpdateEmployee = async (id, dto) => {
    const updated = await apiClient.updateEmployee(id, dto);
    setEmployees((prev) => prev.map((e) => (e.id === id ? updated : e)));
    showToast({ type: 'success', message: `Updated ${updated.name}.` });
  };

  const handleDeleteEmployee = async (id) => {
    await apiClient.deleteEmployee(id);
    setEmployees((prev) => prev.filter((e) => e.id !== id));
    showToast({ type: 'info', message: `Removed employee ${id}.` });
  };

  const handleImportEmployees = async (records) => {
    const res = await apiClient.importEmployeesJson(records);
    const fresh = await apiClient.listEmployees();
    setEmployees(fresh);
    showToast({ type: 'success', message: `Imported ${res.importedCount} employee(s).` });
  };

  // Backlog CRUD handlers
  const handleCreateTask = async (dto) => {
    const created = await apiClient.createBacklogItem(dto);
    setBacklogItems((prev) => [...prev, created]);
    showToast({ type: 'success', message: `Created task ${created.id}.` });
  };

  const handleUpdateTask = async (id, dto) => {
    const updated = await apiClient.updateBacklogItem(id, dto);
    setBacklogItems((prev) => prev.map((t) => (t.id === id ? updated : t)));
    showToast({ type: 'success', message: `Updated task ${updated.id}.` });
  };

  const handleDeleteTask = async (id) => {
    await apiClient.deleteBacklogItem(id);
    setBacklogItems((prev) => prev.filter((t) => t.id !== id));
    showToast({ type: 'info', message: `Deleted task ${id}.` });
  };

  const handleImportBacklog = async (records) => {
    const res = await apiClient.importBacklogJson(records);
    const fresh = await apiClient.listBacklog();
    setBacklogItems(fresh);
    showToast({ type: 'success', message: `Imported ${res.importedCount} backlog item(s).` });
  };

  // Sprint Planning handlers
  const handleGenerateSprint = async (request) => {
    setBusy(true);
    try {
      const sprint = await apiClient.generateSprint(request);
      setSprints((prev) => [sprint, ...prev]);
      setActiveSprintId(sprint.id);
      setActiveTab('sprint');
      showToast({
        type: 'success',
        message: `Generated ${sprint.name} (${sprint.allocations.length} tasks assigned).`,
      });
    } catch (err) {
      showToast({ type: 'error', message: `Generation failed: ${err.message}` });
      throw err;
    } finally {
      setBusy(false);
    }
  };

  const handleReassign = async (allocationId, employeeId) => {
    if (!activeSprintId) return;
    setBusy(true);
    try {
      const updated = await apiClient.reassignAllocation(activeSprintId, allocationId, employeeId);
      setSprints((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
      const target = employees.find((e) => e.id === employeeId);
      showToast({
        type: 'success',
        message: `Reassigned task to ${target?.name || employeeId}. Capacity bars updated.`,
      });
    } catch (err) {
      showToast({ type: 'error', message: `Reassignment failed: ${err.message}` });
    } finally {
      setBusy(false);
    }
  };

  const handleStatusChange = async (allocationId, status) => {
    if (!activeSprintId) return;
    setBusy(true);
    try {
      const updated = await apiClient.updateAllocationStatus(activeSprintId, allocationId, status);
      setSprints((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
    } catch (err) {
      showToast({ type: 'error', message: `Status update failed: ${err.message}` });
    } finally {
      setBusy(false);
    }
  };

  const handleTrackingChange = async (allocationId, payload) => {
    if (!activeSprintId) return;
    setBusy(true);
    try {
      const updated = await apiClient.updateAllocationTracking(activeSprintId, allocationId, payload);
      setSprints((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
      showToast({ type: 'success', message: 'Task tracking updated.' });
    } catch (err) {
      showToast({ type: 'error', message: `Tracking update failed: ${err.message}` });
    } finally {
      setBusy(false);
    }
  };

  const handleSprintStatusChange = async (sprintId, status) => {
    setBusy(true);
    try {
      const updated = await apiClient.updateSprintStatus(sprintId, status);
      setSprints((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
      showToast({ type: 'success', message: `Sprint marked as ${status}.` });
    } catch (err) {
      showToast({ type: 'error', message: `Status change failed: ${err.message}` });
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteSprint = async (id) => {
    await apiClient.deleteSprint(id);
    setSprints((prev) => {
      const next = prev.filter((s) => s.id !== id);
      if (activeSprintId === id) setActiveSprintId(next[0]?.id || null);
      return next;
    });
    showToast({ type: 'info', message: `Deleted sprint ${id}.` });
  };

  return (
    <div className="min-h-screen flex bg-slate-50 text-slate-900">
      <Sidebar
        activeTab={activeTab}
        onTabChange={setActiveTab}
        onOpenGenerate={() => setGenerateOpen(true)}
        counts={{
          sprints: sprints.length,
          employees: employees.length,
          backlog: backlogItems.length,
        }}
        health={health}
        mobileOpen={mobileOpen}
        onCloseMobile={() => setMobileOpen(false)}
      />

      <div className="flex-1 flex flex-col min-w-0">
        <TopBar
          activeTab={activeTab}
          onOpenMobile={() => setMobileOpen(true)}
          onOpenGenerate={() => setGenerateOpen(true)}
          onRefresh={() => loadAll(true)}
          refreshing={refreshing}
        />

        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-[1600px] w-full mx-auto">
          {loading ? (
            <div className="flex flex-col items-center justify-center py-28 text-slate-400 gap-3">
              <Loader2 className="h-7 w-7 animate-spin text-indigo-500" />
              <span className="text-sm font-medium">Loading SprintMind AI workspace...</span>
            </div>
          ) : activeTab === 'sprint' ? (
            <SprintBoardView
              sprints={sprints}
              activeSprintId={activeSprintId}
              onSelectSprint={setActiveSprintId}
              employees={employees}
              onReassign={handleReassign}
              onStatusChange={handleStatusChange}
              onTrackingChange={handleTrackingChange}
              onSprintStatusChange={handleSprintStatusChange}
              onDeleteSprint={handleDeleteSprint}
              onOpenGenerate={() => setGenerateOpen(true)}
              busy={busy}
            />
          ) : activeTab === 'abstract' ? (
            <ProjectAbstractWorkflowView
              employees={employees}
              onSprintCreated={async (sprint) => {
                await loadAll(false);
                setActiveSprintId(sprint.id);
                setActiveTab('sprint');
              }}
              onToast={showToast}
            />
          ) : activeTab === 'estimation' ? (
            <TaskEstimationView
              backlogItems={backlogItems}
              onBacklogChanged={() => loadAll(false)}
              onToast={showToast}
            />
          ) : activeTab === 'allocation' ? (
            <AllocationWorkbenchView
              sprints={sprints}
              activeSprintId={activeSprintId}
              employees={employees}
              onGenerateWithWeights={handleGenerateSprint}
              onReassign={handleReassign}
              onToast={showToast}
            />
          ) : activeTab === 'prediction' ? (
            <DelayPredictionView
              sprints={sprints}
              activeSprintId={activeSprintId}
              onSelectSprint={setActiveSprintId}
              onToast={showToast}
            />
          ) : activeTab === 'analytics' ? (
            <AnalyticsView sprints={sprints} />
          ) : activeTab === 'employees' ? (
            <EmployeeView
              employees={employees}
              onCreate={handleCreateEmployee}
              onUpdate={handleUpdateEmployee}
              onDelete={handleDeleteEmployee}
              onBulkImport={handleImportEmployees}
              onToast={showToast}
            />
          ) : (
            <BacklogView
              items={backlogItems}
              onCreate={handleCreateTask}
              onUpdate={handleUpdateTask}
              onDelete={handleDeleteTask}
              onBulkImport={handleImportBacklog}
              onToast={showToast}
            />
          )}
        </main>
      </div>

      <GenerateSprintModal
        open={generateOpen}
        onClose={() => setGenerateOpen(false)}
        employees={employees}
        backlogItems={backlogItems}
        health={health}
        onGenerate={handleGenerateSprint}
      />

      <Toast toast={toast} onDismiss={() => setToast(null)} />
    </div>
  );
}
