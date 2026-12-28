import React, { useMemo } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { ArrowDownLeft, ArrowUpRight, Camera, FolderKanban, Plus } from 'lucide-react';
import type { AppState } from '../types/ledger';
import { computeDashboardSummary } from '../accounting/engine';
import { formatMoney, rialToTomanTrunc } from '../utils/money';
import { formatJalaliDisplay, toPersianDigits } from '../utils/jalali';
import {
  EmptyState,
  MetaRow,
  PageHeader,
  SectionCard,
  TRANSACTION_KIND_LABELS,
  btnPrimary,
  btnSecondary,
} from './ui/Primitives';

const CHART_COLORS = ['#0F3D5E', '#1E6091', '#3B82F6', '#D97706', '#16A34A', '#64748B'];

export const DashboardView: React.FC<{
  state: AppState;
  onNavigate: (page: string, extra?: string) => void;
  onLoadDemo: () => void;
  onClearDemo: () => void;
}> = ({ state, onNavigate, onLoadDemo, onClearDemo }) => {
  const unit = state.settings.displayUnit;
  const summary = useMemo(() => computeDashboardSummary(state), [state]);

  const projectProfitData = useMemo(() => {
    return state.projects.slice(0, 6).map((p) => {
      const s = computeDashboardSummary(state, p.id);
      return {
        name: p.name.length > 16 ? `${p.name.slice(0, 16)}…` : p.name,
        درآمد: unit === 'IRT' ? rialToTomanTrunc(s.contractRevenueRial) : s.contractRevenueRial,
        هزینه: unit === 'IRT' ? rialToTomanTrunc(s.operatingExpensesRial) : s.operatingExpensesRial,
      };
    });
  }, [state, unit]);

  const expenseBreakdown = useMemo(() => {
    const map = new Map<string, number>();
    for (const entry of state.journalEntries) {
      for (const line of entry.lines) {
        if (!line.accountCode.startsWith('5')) continue;
        const acc = state.accounts.find((a) => a.code === line.accountCode);
        const label = acc?.name ?? line.accountCode;
        map.set(label, (map.get(label) ?? 0) + line.debitRial - line.creditRial);
      }
    }
    return Array.from(map.entries())
      .filter(([, v]) => v > 0)
      .sort((a, b) => b[1] - a[1])
      .slice(0, 6)
      .map(([name, value]) => ({
        name,
        value: unit === 'IRT' ? rialToTomanTrunc(value) : value,
      }));
  }, [state, unit]);

  const kpis = [
    {
      label: 'موجودی کل حساب‌های بانکی',
      value: formatMoney(summary.totalBankBalanceRial, unit),
      sub: `${toPersianDigits(state.bankAccounts.filter((b) => b.active).length)} حساب فعال`,
      tone: 'text-slate-900 dark:text-slate-100',
    },
    {
      label: 'مجموع دریافت‌ها از کارفرما',
      value: formatMoney(summary.totalEmployerReceivedRial, unit),
      sub: 'وصولی نقدی صورت‌وضعیت و سپرده',
      tone: 'text-emerald-700 dark:text-emerald-400',
    },
    {
      label: 'مجموع پرداخت‌های خروجی',
      value: formatMoney(summary.totalPaymentsOutRial, unit),
      sub: 'بدون انتقال بین حساب‌های مجموعه',
      tone: 'text-slate-900 dark:text-slate-100',
    },
    {
      label: 'هزینه‌های جاری عملیاتی',
      value: formatMoney(summary.operatingExpensesRial, unit),
      sub: `سرمایه ابزار: ${formatMoney(summary.capitalToolsRial, unit)}`,
      tone: 'text-slate-900 dark:text-slate-100',
    },
    {
      label: 'سود (زیان) خالص شناسایی‌شده',
      value: formatMoney(summary.netProfitRial, unit, { signed: true }),
      sub: `درآمد پیمانکاری: ${formatMoney(summary.contractRevenueRial, unit)}`,
      tone:
        summary.netProfitRial >= 0
          ? 'text-emerald-700 dark:text-emerald-400'
          : 'text-red-700 dark:text-red-400',
    },
    {
      label: 'مطالبات از کارفرمایان',
      value: formatMoney(summary.employerReceivablesRial, unit),
      sub: 'مانده صورت‌وضعیت و جرایم کارفرما',
      tone: 'text-[#0F3D5E] dark:text-sky-400',
    },
    {
      label: 'سپرده حسن انجام کار (۱۰٪)',
      value: formatMoney(summary.retentionHeldRial, unit),
      sub: 'دارایی / مطالبه عندالمطالبه در تحویل نهایی',
      tone: 'text-amber-700 dark:text-amber-400',
    },
    {
      label: 'بدهی به اکیپ‌ها و روزمزد',
      value: formatMoney(summary.crewPayablesRial + summary.dailyWorkerPayablesRial, unit),
      sub: `علی‌الحساب نزد اکیپ: ${formatMoney(summary.crewAdvancesRial, unit)}`,
      tone: 'text-red-700 dark:text-red-400',
    },
  ];

  return (
    <div>
      <PageHeader
        title="داشبورد مدیریت مالی"
        subtitle={`${state.settings.organizationName} · سال مالی ${toPersianDigits(state.settings.fiscalYearLabel)} · ${summary.isLedgerBalanced ? 'دفتر کل تراز است' : 'هشدار: دفتر کل نامتراز است'}`}
        actions={
          <>
            <button
              type="button"
              onClick={() => onNavigate('receipt-scanner')}
              className={btnPrimary}
            >
              <Camera className="w-4 h-4" />
              رسیدخوان هوشمند
            </button>
            <button
              type="button"
              onClick={() => onNavigate('expense-entry')}
              className={btnSecondary}
            >
              <ArrowUpRight className="w-4 h-4" />
              ثبت هزینه
            </button>
            <button
              type="button"
              onClick={() => onNavigate('income-entry')}
              className={btnSecondary}
            >
              <ArrowDownLeft className="w-4 h-4" />
              ثبت دریافت
            </button>
          </>
        }
      />

      {state.hasDemoData && (
        <div className="mb-5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 rounded-xl border border-amber-300 dark:border-amber-700 bg-amber-50 dark:bg-amber-950/40 px-4 py-3 text-sm text-amber-900 dark:text-amber-200">
          <span>
            حالت داده‌های آزمایشی فعال است. داده‌های نمونه از داده‌های واقعی جدا هستند و برای شروع کار واقعی می‌توانید آن‌ها را پاک‌سازی کنید.
          </span>
          <button
            type="button"
            onClick={onClearDemo}
            className="rounded-lg border border-amber-400 dark:border-amber-600 bg-white dark:bg-slate-900 px-3 py-1.5 text-xs font-medium text-amber-900 dark:text-amber-200 hover:bg-amber-100 dark:hover:bg-amber-900/40 whitespace-nowrap shrink-0 cursor-pointer"
          >
            پاک‌سازی داده‌های آزمایشی
          </button>
        </div>
      )}

      {state.projects.length === 0 && state.journalEntries.length === 0 ? (
        <EmptyState
          title="دفتر مالی شما آماده شروع است"
          description="هنوز پروژه یا سند حسابداری ثبت نشده است. می‌توانید اولین پروژه و حساب بانکی خود را تعریف کنید، یا برای بررسی گزارش‌ها و عملکرد رسیدخوان، مجموعه داده‌های آزمایشی مجزا را بارگذاری نمایید."
          action={
            <>
              <button
                type="button"
                onClick={() => onNavigate('projects')}
                className={btnPrimary}
              >
                <Plus className="w-4 h-4" />
                ایجاد اولین پروژه
              </button>
              <button
                type="button"
                onClick={onLoadDemo}
                className={btnSecondary}
              >
                بارگذاری داده‌های آزمایشی مجزا
              </button>
            </>
          }
        />
      ) : (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-3 sm:gap-4 mb-6">
            {kpis.map((item) => (
              <div
                key={item.label}
                className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4"
              >
                <div className="text-xs font-medium text-slate-500 dark:text-slate-400">
                  {item.label}
                </div>
                <div className={`mt-2 text-lg font-bold tabular-nums ${item.tone}`}>
                  {item.value}
                </div>
                <div className="mt-1 text-[11px] text-slate-500 dark:text-slate-400 truncate">
                  {item.sub}
                </div>
              </div>
            ))}
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 mb-6">
            <SectionCard
              title="مقایسه درآمد و هزینه پروژه‌ها"
              subtitle={`واحد نمایش: ${unit === 'IRT' ? 'تومان' : 'ریال'}`}
              className="lg:col-span-2"
            >
              {projectProfitData.length === 0 ? (
                <p className="text-xs text-slate-500 py-10 text-center">پروژه‌ای ثبت نشده است.</p>
              ) : (
                <div className="h-64 w-full" dir="ltr">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={projectProfitData} margin={{ top: 8, right: 12, left: 12, bottom: 8 }}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                      <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#475569' }} />
                      <YAxis
                        tick={{ fontSize: 10, fill: '#64748b' }}
                        tickFormatter={(v) => Number(v).toLocaleString('en-US', { notation: 'compact' })}
                      />
                      <Tooltip
                        formatter={(value) =>
                          `${Number(value ?? 0).toLocaleString('fa-IR')} ${unit === 'IRT' ? 'تومان' : 'ریال'}`
                        }
                      />
                      <Bar dataKey="درآمد" fill="#0F3D5E" radius={[4, 4, 0, 0]} />
                      <Bar dataKey="هزینه" fill="#D97706" radius={[4, 4, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              )}
            </SectionCard>

            <SectionCard title="ترکیب هزینه‌های جاری" subtitle="تفکیک بر اساس سرفصل معین">
              {expenseBreakdown.length === 0 ? (
                <p className="text-xs text-slate-500 py-10 text-center">
                  هنوز هزینه جاری ثبت نشده است.
                </p>
              ) : (
                <div className="flex flex-col gap-3">
                  <div className="h-44 w-full" dir="ltr">
                    <ResponsiveContainer width="100%" height="100%">
                      <PieChart>
                        <Pie
                          data={expenseBreakdown}
                          dataKey="value"
                          nameKey="name"
                          innerRadius={42}
                          outerRadius={68}
                          paddingAngle={2}
                        >
                          {expenseBreakdown.map((_, i) => (
                            <Cell key={i} fill={CHART_COLORS[i % CHART_COLORS.length]} />
                          ))}
                        </Pie>
                        <Tooltip
                          formatter={(value) =>
                            `${Number(value ?? 0).toLocaleString('fa-IR')} ${unit === 'IRT' ? 'تومان' : 'ریال'}`
                          }
                        />
                      </PieChart>
                    </ResponsiveContainer>
                  </div>
                  <div className="space-y-1.5">
                    {expenseBreakdown.map((item, idx) => (
                      <div key={item.name} className="flex items-center justify-between text-xs gap-2">
                        <span className="flex items-center gap-2 min-w-0 truncate text-slate-700 dark:text-slate-300">
                          <span
                            className="w-2.5 h-2.5 rounded-sm shrink-0"
                            style={{ backgroundColor: CHART_COLORS[idx % CHART_COLORS.length] }}
                          />
                          <span className="truncate">{item.name}</span>
                        </span>
                        <span className="font-mono-num text-slate-600 dark:text-slate-400 shrink-0">
                          {toPersianDigits(item.value.toLocaleString('en-US'))}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </SectionCard>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            <SectionCard
              title="وضعیت پروژه‌های فعال"
              headerRight={
                <button
                  type="button"
                  onClick={() => onNavigate('projects')}
                  className="text-xs font-medium text-[#0F3D5E] dark:text-sky-400 hover:underline cursor-pointer"
                >
                  مشاهده همه
                </button>
              }
            >
              {state.projects.length === 0 ? (
                <p className="text-xs text-slate-500 py-4">پروژه‌ای ثبت نشده است.</p>
              ) : (
                <div className="divide-y divide-slate-100 dark:divide-slate-800">
                  {state.projects.slice(0, 5).map((p) => {
                    const ps = computeDashboardSummary(state, p.id);
                    return (
                      <button
                        key={p.id}
                        type="button"
                        onClick={() => onNavigate('project-detail', p.id)}
                        className="w-full flex items-center justify-between gap-3 py-3 text-right hover:bg-slate-50 dark:hover:bg-slate-800/60 px-2 rounded-lg transition-colors cursor-pointer"
                      >
                        <div className="min-w-0">
                          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900 dark:text-slate-100">
                            <FolderKanban className="w-4 h-4 text-slate-400 shrink-0" />
                            <span className="truncate">{p.name}</span>
                          </div>
                          <MetaRow
                            items={[
                              p.code,
                              p.employerName,
                              `${p.stages.length} مرحله`,
                              p.status === 'ACTIVE'
                                ? 'فعال'
                                : p.status === 'COMPLETED'
                                ? 'پایان‌یافته'
                                : p.status === 'ARCHIVED'
                                ? 'بایگانی'
                                : 'متوقف',
                            ]}
                          />
                        </div>
                        <div className="text-left shrink-0">
                          <div className="text-xs font-semibold tabular-nums text-slate-900 dark:text-slate-100">
                            {formatMoney(ps.netProfitRial, unit, { signed: true })}
                          </div>
                          <div className="text-[11px] text-slate-500">سود/زیان</div>
                        </div>
                      </button>
                    );
                  })}
                </div>
              )}
            </SectionCard>

            <SectionCard
              title="آخرین اسناد حسابداری"
              headerRight={
                <button
                  type="button"
                  onClick={() => onNavigate('journal')}
                  className="text-xs font-medium text-[#0F3D5E] dark:text-sky-400 hover:underline cursor-pointer"
                >
                  دفتر اسناد
                </button>
              }
            >
              {state.journalEntries.length === 0 ? (
                <p className="text-xs text-slate-500 py-4">هنوز سندی ثبت نشده است.</p>
              ) : (
                <div className="divide-y divide-slate-100 dark:divide-slate-800">
                  {state.journalEntries.slice(0, 6).map((je) => (
                    <div key={je.id} className="py-2.5 flex items-center justify-between gap-3">
                      <div className="min-w-0">
                        <div className="text-sm font-medium text-slate-900 dark:text-slate-100 truncate">
                          {je.description}
                        </div>
                        <MetaRow
                          items={[
                            je.entryNumber,
                            formatJalaliDisplay(je.dateJalali),
                            TRANSACTION_KIND_LABELS[je.kind],
                            je.status === 'REVERSED' ? 'برگشت‌خورده' : 'قطعی',
                          ]}
                        />
                      </div>
                      <div className="text-xs font-semibold tabular-nums text-slate-800 dark:text-slate-200 shrink-0">
                        {formatMoney(je.totalDebitRial, unit)}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </SectionCard>
          </div>
        </>
      )}
    </div>
  );
};
