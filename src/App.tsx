import React, { useCallback, useEffect, useState } from 'react';
import {
  ArrowDownLeft,
  ArrowUpRight,
  BarChart3,
  BookOpen,
  Camera,
  FileText,
  FolderKanban,
  HardHat,
  Info,
  Landmark,
  LayoutDashboard,
  Lock,
  Menu,
  Settings,
  Users,
  Wallet,
  Wrench,
  X,
} from 'lucide-react';
import type { AppState } from './types/ledger';
import { buildDemoState } from './accounting/demoData';
import { createEmptyState } from './accounting/engine';
import { loadAppState, saveAppState, sha256Hex } from './utils/storage';
import { DashboardView } from './components/DashboardView';
import { ProjectsView } from './components/ProjectsView';
import { ContractsView } from './components/ContractsView';
import { CrewsView } from './components/CrewsView';
import { TransactionsView } from './components/TransactionsView';
import { ReceiptScannerView } from './components/ReceiptScannerView';
import { FinanceCoreView } from './components/FinanceCoreView';
import { ReportsView } from './components/ReportsView';
import { SettingsView } from './components/SettingsView';
import { ConfirmModal, btnPrimary, inputClass } from './components/ui/Primitives';

type PageId =
  | 'dashboard'
  | 'projects'
  | 'project-detail'
  | 'contracts'
  | 'statements'
  | 'crews'
  | 'daily-workers'
  | 'expense-entry'
  | 'income-entry'
  | 'payment-entry'
  | 'categories'
  | 'receipt-scanner'
  | 'banks'
  | 'partners'
  | 'capital'
  | 'journal'
  | 'reports'
  | 'settings'
  | 'backup'
  | 'about';

interface NavGroup {
  label: string;
  items: Array<{ id: PageId; label: string; icon: React.ComponentType<{ className?: string }> }>;
}

const NAV_GROUPS: NavGroup[] = [
  {
    label: 'نمای کلی',
    items: [
      { id: 'dashboard', label: 'داشبورد', icon: LayoutDashboard },
      { id: 'receipt-scanner', label: 'رسیدخوان هوشمند', icon: Camera },
    ],
  },
  {
    label: 'عملیات سریع',
    items: [
      { id: 'expense-entry', label: 'ثبت هزینه', icon: ArrowUpRight },
      { id: 'income-entry', label: 'ثبت دریافت', icon: ArrowDownLeft },
      { id: 'payment-entry', label: 'ثبت پرداخت', icon: Wallet },
    ],
  },
  {
    label: 'پروژه و پیمانکاری',
    items: [
      { id: 'projects', label: 'پروژه‌ها', icon: FolderKanban },
      { id: 'contracts', label: 'قراردادها و صورت‌وضعیت', icon: FileText },
      { id: 'crews', label: 'اکیپ‌ها و روزمزد', icon: HardHat },
    ],
  },
  {
    label: 'هسته مالی و حسابداری',
    items: [
      { id: 'banks', label: 'حساب‌های بانکی', icon: Landmark },
      { id: 'partners', label: 'حساب شرکا', icon: Users },
      { id: 'capital', label: 'سرمایه ابزار و ادوات', icon: Wrench },
      { id: 'journal', label: 'اسناد حسابداری', icon: BookOpen },
      { id: 'reports', label: 'گزارش‌ها و خروجی', icon: BarChart3 },
    ],
  },
  {
    label: 'سیستم',
    items: [
      { id: 'categories', label: 'دسته‌بندی هزینه‌ها', icon: FileText },
      { id: 'settings', label: 'تنظیمات و پشتیبان', icon: Settings },
      { id: 'about', label: 'درباره برنامه', icon: Info },
    ],
  },
];

export default function App() {
  const [state, setState] = useState<AppState>(() => loadAppState());
  const [page, setPage] = useState<PageId>('dashboard');
  const [selectedProjectId, setSelectedProjectId] = useState<string | undefined>();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [toast, setToast] = useState<{ msg: string; tone: 'success' | 'error' } | null>(null);
  const [confirmClearDemo, setConfirmClearDemo] = useState(false);

  // PIN lock state
  const [unlocked, setUnlocked] = useState<boolean>(() => !loadAppState().settings.pinEnabled);
  const [pinAttempt, setPinAttempt] = useState('');
  const [pinError, setPinError] = useState('');

  useEffect(() => {
    saveAppState(state);
  }, [state]);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', state.settings.theme === 'dark');
  }, [state.settings.theme]);

  const notify = useCallback((msg: string, tone: 'success' | 'error' = 'success') => {
    setToast({ msg, tone });
    setTimeout(() => {
      setToast((curr) => (curr?.msg === msg ? null : curr));
    }, 3800);
  }, []);

  const updateState = useCallback((updater: (prev: AppState) => AppState) => {
    setState((prev) => updater(prev));
  }, []);

  const handleNavigate = useCallback((nextPage: string, extra?: string) => {
    const p = nextPage as PageId;
    if (p === 'project-detail' && extra) {
      setSelectedProjectId(extra);
    } else if (p === 'projects') {
      setSelectedProjectId(undefined);
    }
    setPage(p);
    setDrawerOpen(false);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }, []);

  const handleUnlock = async (e: React.FormEvent) => {
    e.preventDefault();
    const hash = await sha256Hex(pinAttempt);
    if (hash === state.settings.pinHash) {
      setUnlocked(true);
      setPinAttempt('');
      setPinError('');
    } else {
      setPinError('رمز عبور نادرست است.');
    }
  };

  if (state.settings.pinEnabled && !unlocked) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-[#F6F7F9] dark:bg-[#0B1220] p-4">
        <form
          onSubmit={handleUnlock}
          className="w-full max-w-sm rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-6 space-y-4 shadow-sm"
        >
          <div className="flex items-center gap-2.5">
            <Lock className="w-5 h-5 text-[#0F3D5E] dark:text-sky-400" />
            <h1 className="text-lg font-bold">CivilLedger AI</h1>
          </div>
          <p className="text-xs text-slate-500">برای ورود به اطلاعات مالی رمز عبور خود را وارد کنید.</p>
          <input
            type="password"
            dir="ltr"
            autoFocus
            value={pinAttempt}
            onChange={(e) => setPinAttempt(e.target.value)}
            placeholder="••••"
            className={`${inputClass} font-mono-num text-center text-lg tracking-widest`}
          />
          {pinError && <p className="text-xs text-red-600">{pinError}</p>}
          <button type="submit" className={`${btnPrimary} w-full`}>ورود</button>
        </form>
      </div>
    );
  }

  const renderSidebarContent = () => (
    <div className="flex flex-col h-full">
      <div className="px-4 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between">
        <span className="text-base font-bold tracking-tight text-[#0F3D5E] dark:text-sky-400 whitespace-nowrap">
          CivilLedger AI
        </span>
        <button
          type="button"
          onClick={() => setDrawerOpen(false)}
          className="lg:hidden p-1.5 rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
          aria-label="بستن منو"
        >
          <X className="w-5 h-5" />
        </button>
      </div>
      <nav className="flex-1 overflow-y-auto px-3 py-3 space-y-4">
        {NAV_GROUPS.map((group) => (
          <div key={group.label}>
            <div className="px-2.5 mb-1 text-[11px] font-medium text-slate-400 dark:text-slate-500">
              {group.label}
            </div>
            <div className="space-y-0.5">
              {group.items.map((item) => {
                const Icon = item.icon;
                const active =
                  page === item.id ||
                  (item.id === 'projects' && page === 'project-detail') ||
                  (item.id === 'contracts' && page === 'statements') ||
                  (item.id === 'crews' && page === 'daily-workers') ||
                  (item.id === 'settings' && page === 'backup');
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => handleNavigate(item.id)}
                    className={`w-full flex items-center gap-2.5 px-2.5 py-2 rounded-lg text-sm font-medium transition-colors cursor-pointer whitespace-nowrap ${
                      active
                        ? 'bg-[#0F3D5E]/10 text-[#0F3D5E] dark:bg-sky-500/15 dark:text-sky-300'
                        : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800/70'
                    }`}
                  >
                    <Icon className="w-4 h-4 shrink-0" />
                    <span className="truncate">{item.label}</span>
                  </button>
                );
              })}
            </div>
          </div>
        ))}
      </nav>
      <div className="px-4 py-3 border-t border-slate-200 dark:border-slate-800 text-[11px] text-slate-500 dark:text-slate-400 flex items-center justify-between">
        <span>توسعه‌دهنده</span>
        <span className="font-mono-num font-semibold text-slate-700 dark:text-slate-200">Omidsa596</span>
      </div>
    </div>
  );

  const renderPage = () => {
    switch (page) {
      case 'dashboard':
        return (
          <DashboardView
            state={state}
            onNavigate={handleNavigate}
            onLoadDemo={() => {
              setState(buildDemoState());
              notify('داده‌های آزمایشی مجزا بارگذاری شدند.');
            }}
            onClearDemo={() => setConfirmClearDemo(true)}
          />
        );
      case 'projects':
      case 'project-detail':
        return (
          <ProjectsView
            state={state}
            selectedProjectId={page === 'project-detail' ? selectedProjectId : undefined}
            onSelectProject={(id) => {
              setSelectedProjectId(id);
              setPage(id ? 'project-detail' : 'projects');
            }}
            onUpdateState={updateState}
            onNotify={notify}
          />
        );
      case 'contracts':
      case 'statements':
        return (
          <ContractsView
            state={state}
            initialTab={page === 'statements' ? 'statements' : 'contracts'}
            onUpdateState={updateState}
            onNotify={notify}
          />
        );
      case 'crews':
      case 'daily-workers':
        return (
          <CrewsView
            state={state}
            initialTab={page === 'daily-workers' ? 'daily' : 'crews'}
            onUpdateState={updateState}
            onNotify={notify}
          />
        );
      case 'expense-entry':
        return <TransactionsView state={state} mode="expense" onUpdateState={updateState} onNotify={notify} />;
      case 'income-entry':
        return <TransactionsView state={state} mode="income" onUpdateState={updateState} onNotify={notify} />;
      case 'payment-entry':
        return <TransactionsView state={state} mode="payment" onUpdateState={updateState} onNotify={notify} />;
      case 'categories':
        return <TransactionsView state={state} mode="categories" onUpdateState={updateState} onNotify={notify} />;
      case 'receipt-scanner':
        return <ReceiptScannerView state={state} onUpdateState={updateState} onNotify={notify} />;
      case 'banks':
        return <FinanceCoreView state={state} section="banks" onUpdateState={updateState} onNotify={notify} />;
      case 'partners':
        return <FinanceCoreView state={state} section="partners" onUpdateState={updateState} onNotify={notify} />;
      case 'capital':
        return <FinanceCoreView state={state} section="capital" onUpdateState={updateState} onNotify={notify} />;
      case 'journal':
        return <FinanceCoreView state={state} section="journal" onUpdateState={updateState} onNotify={notify} />;
      case 'reports':
        return <ReportsView state={state} />;
      case 'settings':
      case 'backup':
      case 'about':
        return (
          <SettingsView
            key={page}
            state={state}
            initialTab={page === 'about' ? 'about' : page === 'backup' ? 'backup' : 'settings'}
            onUpdateState={updateState}
            onReplaceState={(next) => setState(next)}
            onNotify={notify}
          />
        );
      default:
        return null;
    }
  };

  return (
    <div className="min-h-screen flex bg-[#F6F7F9] dark:bg-[#0B1220] text-slate-900 dark:text-slate-100">
      {/* Desktop Persistent Sidebar (Right side in RTL) */}
      <aside className="hidden lg:block w-64 shrink-0 bg-white dark:bg-slate-900 border-l border-slate-200 dark:border-slate-800 sticky top-0 h-screen no-print">
        {renderSidebarContent()}
      </aside>

      {/* Mobile Drawer */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 lg:hidden no-print">
          <div className="fixed inset-0 bg-slate-950/50" onClick={() => setDrawerOpen(false)} />
          <aside className="fixed top-0 bottom-0 right-0 w-72 max-w-[85vw] bg-white dark:bg-slate-900 border-l border-slate-200 dark:border-slate-800 shadow-xl">
            {renderSidebarContent()}
          </aside>
        </div>
      )}

      {/* Main Content */}
      <div className="flex-1 min-w-0 flex flex-col">
        {/* Compact Mobile Top Bar */}
        <header className="lg:hidden sticky top-0 z-30 h-13 bg-white/95 dark:bg-slate-900/95 backdrop-blur border-b border-slate-200 dark:border-slate-800 px-3 flex items-center justify-between no-print">
          <button
            type="button"
            onClick={() => setDrawerOpen(true)}
            className="p-2 rounded-lg text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800"
            aria-label="باز کردن منو"
          >
            <Menu className="w-5 h-5" />
          </button>
          <span className="text-sm font-bold text-[#0F3D5E] dark:text-sky-400">CivilLedger AI</span>
          <button
            type="button"
            onClick={() => handleNavigate('receipt-scanner')}
            className="p-2 rounded-lg text-[#0F3D5E] dark:text-sky-400 hover:bg-slate-100 dark:hover:bg-slate-800"
            aria-label="رسیدخوان هوشمند"
          >
            <Camera className="w-5 h-5" />
          </button>
        </header>

        <main className="flex-1 w-full max-w-[1320px] mx-auto px-4 sm:px-6 py-5 sm:py-6 pb-24 lg:pb-10">
          {renderPage()}
        </main>

        {/* Compact Mobile Bottom Thumb Navigation (<= 15% viewport cap) */}
        <nav className="lg:hidden fixed bottom-0 left-0 right-0 z-30 h-14 bg-white/95 dark:bg-slate-900/95 backdrop-blur border-t border-slate-200 dark:border-slate-800 grid grid-cols-5 items-center no-print">
          {(
            [
              ['dashboard', 'داشبورد', LayoutDashboard],
              ['projects', 'پروژه‌ها', FolderKanban],
              ['receipt-scanner', 'رسیدخوان', Camera],
              ['expense-entry', 'هزینه', ArrowUpRight],
              ['reports', 'گزارش', BarChart3],
            ] as Array<[PageId, string, React.ComponentType<{ className?: string }>]>
          ).map(([id, label, Icon]) => {
            const active = page === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => handleNavigate(id)}
                className={`flex flex-col items-center justify-center h-full text-[10px] font-medium transition-colors ${
                  active ? 'text-[#0F3D5E] dark:text-sky-400' : 'text-slate-500 dark:text-slate-400'
                }`}
              >
                <Icon className="w-4.5 h-4.5 mb-0.5" />
                <span>{label}</span>
              </button>
            );
          })}
        </nav>
      </div>

      {/* Toast Notification */}
      {toast && (
        <div
          className={`fixed bottom-18 lg:bottom-6 left-4 z-50 rounded-lg px-4 py-2.5 text-xs font-medium shadow-lg border no-print ${
            toast.tone === 'error'
              ? 'bg-red-900 text-white border-red-700'
              : 'bg-slate-900 text-white border-slate-700 dark:bg-slate-100 dark:text-slate-900'
          }`}
        >
          {toast.msg}
        </div>
      )}

      <ConfirmModal
        open={confirmClearDemo}
        title="پاک‌سازی داده‌های آزمایشی"
        message="آیا می‌خواهید تمام داده‌های نمونه پاک شوند تا کار با اطلاعات واقعی پیمانکاری را شروع کنید؟"
        confirmLabel="پاک‌سازی کامل"
        danger
        onCancel={() => setConfirmClearDemo(false)}
        onConfirm={() => {
          setState(createEmptyState());
          setConfirmClearDemo(false);
          notify('داده‌های آزمایشی پاک‌سازی شدند. دفتر شما آماده ثبت اطلاعات واقعی است.');
        }}
      />
    </div>
  );
}
