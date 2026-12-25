import React, { useCallback, useEffect, useState } from 'react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  CartesianGrid,
  PieChart,
  Pie,
  Cell,
  LineChart,
  Line,
  Legend,
} from 'recharts';
import { BarChart3, RefreshCw, Info, Loader2 } from 'lucide-react';
import { apiClient } from '../api/client';

const COLORS = ['#6366f1', '#0ea5e9', '#10b981', '#f59e0b', '#f43f5e'];

function mapToChartData(mapObj) {
  return Object.entries(mapObj || {}).map(([name, value]) => ({ name, value }));
}

export default function AnalyticsView({ sprints }) {
  const [sprintFilter, setSprintFilter] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [loading, setLoading] = useState(true);
  const [overview, setOverview] = useState(null);
  const [empMetrics, setEmpMetrics] = useState([]);
  const [taskSummary, setTaskSummary] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const params = {};
      if (sprintFilter) params.sprintId = sprintFilter;
      if (fromDate) params.from = fromDate;
      if (toDate) params.to = toDate;
      const [ov, emps, tasks] = await Promise.all([
        apiClient.getAnalyticsOverview(params),
        apiClient.getAnalyticsEmployees(params),
        apiClient.getAnalyticsTasks(),
      ]);
      setOverview(ov);
      setEmpMetrics(emps);
      setTaskSummary(tasks);
    } finally {
      setLoading(false);
    }
  }, [sprintFilter, fromDate, toDate]);

  useEffect(() => {
    load();
  }, [load]);

  const complexityData = mapToChartData(overview?.tasksByComplexity);
  const priorityData = mapToChartData(overview?.tasksByPriority);
  const statusData = mapToChartData(overview?.tasksByStatus);

  return (
    <div className="space-y-5">
      {/* Filters */}
      <div className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-4 flex flex-wrap items-end gap-3 justify-between">
        <div className="flex flex-wrap items-end gap-3">
          <div>
            <label className="block text-[10px] font-semibold uppercase text-slate-400 mb-1">Sprint Filter</label>
            <select
              value={sprintFilter}
              onChange={(e) => setSprintFilter(e.target.value)}
              className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-800 outline-none"
            >
              <option value="">All Sprints</option>
              {sprints.map((s) => (
                <option key={s.id} value={s.id}>{s.name}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="block text-[10px] font-semibold uppercase text-slate-400 mb-1">From</label>
            <input
              type="date"
              value={fromDate}
              onChange={(e) => setFromDate(e.target.value)}
              className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs outline-none"
            />
          </div>
          <div>
            <label className="block text-[10px] font-semibold uppercase text-slate-400 mb-1">To</label>
            <input
              type="date"
              value={toDate}
              onChange={(e) => setToDate(e.target.value)}
              className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs outline-none"
            />
          </div>
        </div>
        <button
          type="button"
          onClick={load}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-50 px-3 py-1.5 text-xs font-semibold text-slate-700"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>

      {loading && !overview ? (
        <div className="py-20 flex flex-col items-center gap-2 text-slate-400">
          <Loader2 className="h-6 w-6 animate-spin text-indigo-500" />
          <span className="text-xs">Computing real-time database metrics...</span>
        </div>
      ) : (
        <>
          {/* KPI Strip */}
          <div className="grid grid-cols-2 lg:grid-cols-5 gap-3.5">
            {[
              { label: 'Total Sprints', value: overview?.totalSprints ?? 0 },
              { label: 'Completed Sprints', value: overview?.completedSprints ?? 0 },
              { label: 'Active Sprints', value: overview?.activeSprints ?? 0 },
              { label: 'Delayed Sprints', value: overview?.delayedSprints ?? 0 },
              {
                label: 'Avg Completion',
                value: overview?.averageCompletionRate != null ? `${overview.averageCompletionRate}%` : '—',
              },
            ].map((k) => (
              <div key={k.label} className="rounded-2xl bg-white border border-slate-200/90 shadow-card p-4">
                <div className="text-xs font-medium text-slate-500">{k.label}</div>
                <div className="mt-1 text-2xl font-bold text-slate-900">{k.value}</div>
              </div>
            ))}
          </div>

          {!overview?.hasActualHoursData && (
            <div className="rounded-xl bg-amber-50 border border-amber-200/80 px-4 py-2.5 text-xs text-amber-900 flex items-start gap-2">
              <Info className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
              <span>
                No actual task hours have been recorded yet. All metrics shown reflect real database values only — record actual hours in <strong>AI Task Estimation</strong> or on sprint task cards to unlock Estimated vs Actual variance analytics.
              </span>
            </div>
          )}

          {/* Sprint Trends + Employee Utilization */}
          <div className="grid grid-cols-1 xl:grid-cols-2 gap-5">
            <div className="rounded-2xl bg-white border border-slate-200 shadow-card p-5">
              <h3 className="text-sm font-bold text-slate-900 mb-4 flex items-center gap-2">
                <BarChart3 className="h-4 w-4 text-indigo-600" />
                Planned vs Completed Story Points &amp; Delay Risk
              </h3>
              {(overview?.sprintTrends || []).length === 0 ? (
                <div className="h-60 flex items-center justify-center text-xs text-slate-400 border border-dashed border-slate-200 rounded-xl">
                  No sprint trend data in selected range.
                </div>
              ) : (
                <div className="h-64">
                  <ResponsiveContainer width="100%" height="100%">
                    <LineChart data={overview.sprintTrends}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                      <XAxis dataKey="sprintName" tick={{ fontSize: 10 }} />
                      <YAxis tick={{ fontSize: 10 }} />
                      <Tooltip />
                      <Legend wrapperStyle={{ fontSize: 11 }} />
                      <Line type="monotone" dataKey="plannedStoryPoints" name="Planned Pts" stroke="#6366f1" strokeWidth={2} />
                      <Line type="monotone" dataKey="completedStoryPoints" name="Completed Pts" stroke="#10b981" strokeWidth={2} />
                      <Line type="monotone" dataKey="delayProbability" name="Delay Risk %" stroke="#f43f5e" strokeWidth={2} strokeDasharray="4 4" connectNulls />
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>

            <div className="rounded-2xl bg-white border border-slate-200 shadow-card p-5">
              <h3 className="text-sm font-bold text-slate-900 mb-4">Employee Workload Distribution (Hours)</h3>
              {empMetrics.length === 0 ? (
                <div className="h-60 flex items-center justify-center text-xs text-slate-400 border border-dashed border-slate-200 rounded-xl">
                  No employee data available.
                </div>
              ) : (
                <div className="h-64">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={empMetrics}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                      <XAxis dataKey="employeeName" tick={{ fontSize: 10 }} />
                      <YAxis tick={{ fontSize: 10 }} />
                      <Tooltip />
                      <Legend wrapperStyle={{ fontSize: 11 }} />
                      <Bar dataKey="allocatedHours" name="Allocated hrs" fill="#6366f1" radius={[6, 6, 0, 0]} />
                      <Bar dataKey="maxCapacityHours" name="Sprint Cap" fill="#cbd5e1" radius={[6, 6, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>
          </div>

          {/* Task Analytics Breakdown */}
          <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
            {[
              { title: 'Tasks by Complexity', data: complexityData },
              { title: 'Tasks by Priority', data: priorityData },
              { title: 'Tasks by Status', data: statusData },
            ].map((chart) => (
              <div key={chart.title} className="rounded-2xl bg-white border border-slate-200 shadow-card p-4">
                <h3 className="text-xs font-bold text-slate-800 mb-3">{chart.title}</h3>
                <div className="h-48">
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie data={chart.data} dataKey="value" nameKey="name" innerRadius={42} outerRadius={68} paddingAngle={2}>
                        {chart.data.map((_, idx) => (
                          <Cell key={idx} fill={COLORS[idx % COLORS.length]} />
                        ))}
                      </Pie>
                      <Tooltip />
                      <Legend wrapperStyle={{ fontSize: 10 }} />
                    </PieChart>
                  </ResponsiveContainer>
                </div>
              </div>
            ))}
          </div>

          {/* Employee Performance Table */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-card overflow-hidden">
            <div className="px-4 py-3 border-b border-slate-100 text-xs font-bold text-slate-900">
              Employee Performance &amp; Task Completion
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs min-w-[700px]">
                <thead>
                  <tr className="bg-slate-50 border-b border-slate-200 text-[10px] uppercase text-slate-500">
                    <th className="py-2.5 px-4">Employee</th>
                    <th className="py-2.5 px-4">Role</th>
                    <th className="py-2.5 px-4">Utilization</th>
                    <th className="py-2.5 px-4">Assigned</th>
                    <th className="py-2.5 px-4">Completed</th>
                    <th className="py-2.5 px-4">Pending</th>
                    <th className="py-2.5 px-4">Blocked</th>
                    <th className="py-2.5 px-4">Actual hrs</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {empMetrics.map((m) => (
                    <tr key={m.employeeId} className="hover:bg-slate-50">
                      <td className="py-2.5 px-4 font-semibold text-slate-900">{m.employeeName}</td>
                      <td className="py-2.5 px-4 text-slate-500">{m.role}</td>
                      <td className="py-2.5 px-4 font-semibold">{m.utilizationPercentage}%</td>
                      <td className="py-2.5 px-4">{m.tasksAssigned}</td>
                      <td className="py-2.5 px-4 text-emerald-700 font-semibold">{m.tasksCompleted}</td>
                      <td className="py-2.5 px-4 text-slate-600">{m.tasksPending}</td>
                      <td className="py-2.5 px-4 text-rose-600 font-semibold">{m.tasksBlocked}</td>
                      <td className="py-2.5 px-4">{m.actualHours != null ? `${m.actualHours}h` : '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {/* Estimated vs Actual Variance */}
          <div className="rounded-2xl bg-white border border-slate-200 shadow-card p-4">
            <div className="flex items-center justify-between mb-3">
              <h3 className="text-xs font-bold text-slate-900">Estimated vs Actual Hours</h3>
              <span className="text-[11px] text-slate-500">
                Avg Est: <strong>{taskSummary?.averageEstimatedHours ?? '—'}h</strong> · Avg Actual:{' '}
                <strong>{taskSummary?.averageActualHours != null ? `${taskSummary.averageActualHours}h` : 'No data yet'}</strong>
              </span>
            </div>
            {(!taskSummary?.varianceSamples || taskSummary.varianceSamples.length === 0) ? (
              <div className="py-8 text-center text-xs text-slate-400 border border-dashed border-slate-200 rounded-xl">
                No actual hours recorded yet. Log actual hours on sprint cards or in AI Task Estimation.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="bg-slate-50 border-b border-slate-200 text-[10px] uppercase text-slate-500">
                      <th className="py-2 px-3">Task</th>
                      <th className="py-2 px-3">Complexity</th>
                      <th className="py-2 px-3">Estimated</th>
                      <th className="py-2 px-3">Actual</th>
                      <th className="py-2 px-3">Variance</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {taskSummary.varianceSamples.map((v) => (
                      <tr key={v.taskId}>
                        <td className="py-2 px-3 font-medium">{v.taskId} · {v.title}</td>
                        <td className="py-2 px-3">{v.complexity}</td>
                        <td className="py-2 px-3">{v.estimatedHours}h</td>
                        <td className="py-2 px-3">{v.actualHours}h</td>
                        <td className={`py-2 px-3 font-semibold ${v.varianceHours > 0 ? 'text-rose-600' : 'text-emerald-700'}`}>
                          {v.varianceHours > 0 ? '+' : ''}{v.varianceHours}h
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </>
      )}
    </div>
  );
}
