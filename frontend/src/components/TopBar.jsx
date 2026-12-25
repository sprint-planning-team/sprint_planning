import React from 'react';
import { Menu, Sparkles, RefreshCw } from 'lucide-react';

const TITLES = {
  sprint: {
    title: 'Sprint Planning Board',
    subtitle: 'Review AI-generated allocations, inspect rationales, track actuals, and rebalance workloads.',
  },
  abstract: {
    title: 'Project Abstract → Sprint',
    subtitle: 'Upload PDF/DOCX/TXT abstract, analyze requirements, review & approve tasks, then allocate your selected team.',
  },
  estimation: {
    title: 'AI Task Complexity Estimation',
    subtitle: 'Estimate complexity, Fibonacci story points, hours, and risks — with manual override locks.',
  },
  allocation: {
    title: 'Employee Allocation Workbench',
    subtitle: 'Tune weighted scoring (skill, capacity, experience, balance) and inspect candidate breakdowns.',
  },
  prediction: {
    title: 'Sprint Delay Prediction',
    subtitle: 'Transparent rule-based baseline estimating delay risk, factors, and corrective actions.',
  },
  analytics: {
    title: 'Analytical Insights',
    subtitle: 'Live database-backed sprint trends, workload distribution, task analytics, and variance tracking.',
  },
  employees: {
    title: 'Team Directory',
    subtitle: 'Manage engineers, skill proficiency levels, and sprint hour capacities.',
  },
  backlog: {
    title: 'Product Backlog',
    subtitle: 'Prioritize user stories, define required skills, estimates, and task dependencies.',
  },
};

export default function TopBar({ activeTab, onOpenMobile, onOpenGenerate, onRefresh, refreshing }) {
  const meta = TITLES[activeTab] || TITLES.sprint;

  return (
    <header className="sticky top-0 z-30 bg-white/85 backdrop-blur-md border-b border-slate-200/80">
      <div className="flex items-center justify-between gap-4 px-4 sm:px-6 lg:px-8 py-3.5">
        <div className="flex items-center gap-3 min-w-0">
          <button
            type="button"
            onClick={onOpenMobile}
            className="lg:hidden rounded-lg p-2 text-slate-600 hover:bg-slate-100"
            aria-label="Open menu"
          >
            <Menu className="h-5 w-5" />
          </button>
          <div className="min-w-0">
            <h1 className="text-lg sm:text-xl font-bold tracking-tight text-slate-900 truncate">
              {meta.title}
            </h1>
            <p className="hidden sm:block text-xs text-slate-500 truncate mt-0.5">{meta.subtitle}</p>
          </div>
        </div>

        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={onRefresh}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors"
            title="Sync with server"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${refreshing ? 'animate-spin' : ''}`} />
            <span className="hidden sm:inline">Sync</span>
          </button>
          <button
            type="button"
            onClick={onOpenGenerate}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white shadow-sm hover:bg-indigo-700 transition-colors lg:hidden"
          >
            <Sparkles className="h-3.5 w-3.5" />
            Generate
          </button>
        </div>
      </div>
    </header>
  );
}
