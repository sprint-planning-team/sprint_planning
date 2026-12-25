import React from 'react';
import {
  KanbanSquare,
  Users,
  ListChecks,
  Sparkles,
  Server,
  FlaskConical,
  Wand2,
  Calculator,
  SlidersHorizontal,
  Activity,
  BarChart3,
  X,
} from 'lucide-react';

const NAV_ITEMS = [
  { id: 'abstract', label: 'Project Abstract', icon: Wand2, description: 'Upload & approve tasks' },
  { id: 'estimation', label: 'AI Task Estimation', icon: Calculator, description: 'Complexity & points' },
  { id: 'sprint', label: 'Sprint Planning', icon: KanbanSquare, description: 'Board & rationales' },
  { id: 'allocation', label: 'Employee Allocation', icon: SlidersHorizontal, description: 'Weighted balancing' },
  { id: 'prediction', label: 'Delay Prediction', icon: Activity, description: 'Baseline risk forecast' },
  { id: 'analytics', label: 'Analytics', icon: BarChart3, description: 'Insights & trends' },
  { id: 'employees', label: 'Team Directory', icon: Users, description: 'Skills & capacity' },
  { id: 'backlog', label: 'Product Backlog', icon: ListChecks, description: 'Stories & tasks' },
];

export default function Sidebar({
  activeTab,
  onTabChange,
  onOpenGenerate,
  counts,
  health,
  mobileOpen,
  onCloseMobile,
}) {
  const isLive = health?.online;
  const aiProvider = health?.ai?.activeProvider || 'heuristic';

  const content = (
    <div className="flex h-full flex-col bg-white border-r border-slate-200">
      <div className="flex items-center justify-between px-5 py-4 border-b border-slate-100">
        <div className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-indigo-600 to-violet-600 text-white shadow-sm">
            <Sparkles className="h-5 w-5" />
          </div>
          <div>
            <div className="text-sm font-bold tracking-tight text-slate-900">SprintMind AI</div>
            <div className="text-[11px] font-medium text-slate-500">Intelligent Agile Suite</div>
          </div>
        </div>
        <button
          type="button"
          onClick={onCloseMobile}
          className="lg:hidden rounded-lg p-1 text-slate-400 hover:bg-slate-100"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      <div className="px-3.5 pt-4 pb-2">
        <button
          type="button"
          onClick={() => {
            onOpenGenerate();
            onCloseMobile?.();
          }}
          className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-sm hover:bg-indigo-700 active:scale-[0.99] transition-all"
        >
          <Sparkles className="h-4 w-4" />
          Generate Sprint Plan
        </button>
      </div>

      <nav className="flex-1 px-3 py-2 space-y-0.5 overflow-y-auto">
        <div className="px-2.5 pb-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400">
          Workflow
        </div>
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          const badge =
            item.id === 'employees'
              ? counts.employees
              : item.id === 'backlog'
              ? counts.backlog
              : item.id === 'sprint'
              ? counts.sprints
              : null;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => {
                onTabChange(item.id);
                onCloseMobile?.();
              }}
              className={`w-full flex items-center justify-between gap-2 rounded-xl px-3 py-2 text-left transition-colors ${
                active
                  ? 'bg-indigo-50 text-indigo-700'
                  : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
              }`}
            >
              <div className="flex items-center gap-2.5 min-w-0">
                <Icon className={`h-4 w-4 shrink-0 ${active ? 'text-indigo-600' : 'text-slate-400'}`} />
                <div className="min-w-0">
                  <div className="text-[13px] font-medium leading-tight truncate">{item.label}</div>
                  <div className="text-[10px] text-slate-400 leading-tight mt-0.5 truncate">{item.description}</div>
                </div>
              </div>
              {badge != null && (
                <span
                  className={`rounded-full px-2 py-0.5 text-[10px] font-semibold shrink-0 ${
                    active ? 'bg-indigo-100 text-indigo-700' : 'bg-slate-100 text-slate-500'
                  }`}
                >
                  {badge}
                </span>
              )}
            </button>
          );
        })}
      </nav>

      <div className="p-3.5 border-t border-slate-100">
        <div className="rounded-xl bg-slate-50 border border-slate-200/80 p-3 space-y-1.5">
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-700">
              {isLive ? (
                <Server className="h-3.5 w-3.5 text-emerald-600" />
              ) : (
                <FlaskConical className="h-3.5 w-3.5 text-amber-600" />
              )}
              {isLive ? 'Spring Boot API' : 'Demo Sandbox'}
            </span>
            <span className={`h-2 w-2 rounded-full ${isLive ? 'bg-emerald-500' : 'bg-amber-500'}`} />
          </div>
          <div className="text-[11px] text-slate-500">
            AI: <span className="font-semibold text-slate-700 capitalize">{aiProvider.replace('-', ' ')}</span>
          </div>
        </div>
      </div>
    </div>
  );

  return (
    <>
      <aside className="hidden lg:block lg:w-64 lg:shrink-0 lg:sticky lg:top-0 lg:h-screen">
        {content}
      </aside>
      {mobileOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="fixed inset-0 bg-slate-900/40 backdrop-blur-[1px]" onClick={onCloseMobile} />
          <div className="relative w-72 max-w-[85vw] h-full shadow-2xl">{content}</div>
        </div>
      )}
    </>
  );
}
