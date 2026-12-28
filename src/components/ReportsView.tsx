import React, { useMemo, useState } from 'react';
import { FileSpreadsheet, Printer } from 'lucide-react';
import type { AppState } from '../types/ledger';
import { ACCOUNT_CODES } from '../accounting/chartOfAccounts';
import { computeCrewSummary, computeDashboardSummary, computePartnerSummary } from '../accounting/engine';
import { formatJalaliDisplay, getTodayJalali, isDateInRange } from '../utils/jalali';
import { formatMoney, rialToTomanTrunc } from '../utils/money';
import { exportRowsToXlsx, triggerPrintA4Pdf } from '../utils/exporters';
import {
  FieldLabel,
  PageHeader,
  SectionCard,
  TRANSACTION_KIND_LABELS,
  btnPrimary,
  btnSecondary,
  inputClass,
} from './ui/Primitives';

const REPORT_TYPES = [
  { id: 'all-cashflow', label: '۱. گردش مالی کل' },
  { id: 'project-cashflow', label: '۲. گردش مالی هر پروژه' },
  { id: 'project-pl', label: '۳. سود و زیان هر پروژه' },
  { id: 'exp-by-cat', label: '۴. هزینه‌ها بر اساس دسته‌بندی' },
  { id: 'exp-by-stage', label: '۵. هزینه‌ها بر اساس مرحله اجرایی' },
  { id: 'crew-wages', label: '۶. دستمزد اکیپ‌ها' },
  { id: 'crew-advances', label: '۷. علی‌الحساب اکیپ‌ها' },
  { id: 'daily-workers', label: '۸. کارگران روزمزد' },
  { id: 'partner-ledger', label: '۹. حساب جاری شرکا' },
  { id: 'partner-cap-draw', label: '۱۰. آورده و برداشت شرکا' },
  { id: 'partner-exec-wage', label: '۱۱. دستمزد اجرایی شرکا' },
  { id: 'capital-tools', label: '۱۲. سرمایه ابزار و ادوات' },
  { id: 'receivables', label: '۱۳. مطالبات از کارفرمایان' },
  { id: 'retentions', label: '۱۴. سپرده حسن انجام کار' },
  { id: 'penalties', label: '۱۵. جرایم قراردادی' },
  { id: 'unforeseen', label: '۱۶. هزینه‌های پیش‌بینی‌نشده' },
  { id: 'debts-credits', label: '۱۷. بدهی‌ها و طلب‌ها' },
  { id: 'receipts', label: '۱۸. اسناد بانکی و رسیدها' },
] as const;

type ReportId = (typeof REPORT_TYPES)[number]['id'];

export const ReportsView: React.FC<{ state: AppState }> = ({ state }) => {
  const unit = state.settings.displayUnit;
  const unitLabel = unit === 'IRT' ? 'تومان' : 'ریال';
  const [reportId, setReportId] = useState<ReportId>('project-pl');
  const [projectId, setProjectId] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');

  const filteredEntries = useMemo(() => {
    return state.journalEntries.filter((je) => {
      if (!isDateInRange(je.dateJalali, fromDate, toDate)) return false;
      if (projectId && je.projectId !== projectId && !je.lines.some((l) => l.projectId === projectId)) return false;
      return true;
    });
  }, [state.journalEntries, projectId, fromDate, toDate]);

  const tableData = useMemo((): { columns: string[]; rows: Array<Record<string, string | number>>; totalLabel?: string; totalRial?: number } => {
    const val = (rial: number) => (unit === 'IRT' ? rialToTomanTrunc(rial) : rial);

    switch (reportId) {
      case 'project-pl': {
        const rows = state.projects
          .filter((p) => !projectId || p.id === projectId)
          .map((p) => {
            const s = computeDashboardSummary(state, p.id);
            return {
              پروژه: p.name,
              کارفرما: p.employerName,
              [`درآمد (${unitLabel})`]: val(s.contractRevenueRial),
              [`هزینه جاری (${unitLabel})`]: val(s.operatingExpensesRial),
              [`سود/زیان (${unitLabel})`]: val(s.netProfitRial),
              [`سپرده ۱۰٪ (${unitLabel})`]: val(s.retentionHeldRial),
            };
          });
        const total = state.projects.reduce((s, p) => s + computeDashboardSummary(state, p.id).netProfitRial, 0);
        return { columns: ['پروژه', 'کارفرما', `درآمد (${unitLabel})`, `هزینه جاری (${unitLabel})`, `سود/زیان (${unitLabel})`, `سپرده ۱۰٪ (${unitLabel})`], rows, totalLabel: 'جمع سود/زیان کل', totalRial: total };
      }

      case 'exp-by-cat': {
        const map = new Map<string, number>();
        for (const je of filteredEntries) {
          for (const l of je.lines) {
            if (!l.accountCode.startsWith('5')) continue;
            if (projectId && l.projectId !== projectId) continue;
            const acc = state.accounts.find((a) => a.code === l.accountCode)?.name ?? l.accountCode;
            map.set(acc, (map.get(acc) ?? 0) + l.debitRial - l.creditRial);
          }
        }
        const rows = Array.from(map.entries()).map(([k, v]) => ({ دسته‌بندی: k, [`مبلغ (${unitLabel})`]: val(v) }));
        const total = Array.from(map.values()).reduce((a, b) => a + b, 0);
        return { columns: ['دسته‌بندی', `مبلغ (${unitLabel})`], rows, totalLabel: 'جمع کل هزینه‌ها', totalRial: total };
      }

      case 'exp-by-stage': {
        const map = new Map<string, number>();
        for (const je of filteredEntries) {
          for (const l of je.lines) {
            if (!l.accountCode.startsWith('5')) continue;
            if (projectId && l.projectId !== projectId) continue;
            const proj = state.projects.find((p) => p.id === l.projectId);
            const stg = proj?.stages.find((s) => s.id === l.stageId)?.name ?? 'بدون مرحله';
            const key = `${proj?.name ?? 'عمومی'} / ${stg}`;
            map.set(key, (map.get(key) ?? 0) + l.debitRial - l.creditRial);
          }
        }
        const rows = Array.from(map.entries()).map(([k, v]) => ({ 'پروژه / مرحله': k, [`مبلغ (${unitLabel})`]: val(v) }));
        return { columns: ['پروژه / مرحله', `مبلغ (${unitLabel})`], rows, totalLabel: 'جمع', totalRial: Array.from(map.values()).reduce((a, b) => a + b, 0) };
      }

      case 'crew-wages':
      case 'crew-advances': {
        const rows = state.crews
          .filter((c) => !projectId || c.projectId === projectId)
          .map((c) => {
            const cs = computeCrewSummary(state, c.id);
            return {
              اکیپ: c.name,
              سرگروه: c.leaderName,
              [`کل کارکرد (${unitLabel})`]: val(cs.totalWorkRial),
              [`علی‌الحساب داده‌شده (${unitLabel})`]: val(cs.totalAdvancesGivenRial),
              [`مانده پیش‌پرداخت (${unitLabel})`]: val(cs.outstandingAdvanceRial),
              [`مانده بدهی به اکیپ (${unitLabel})`]: val(cs.remainingDebtToCrewRial),
            };
          });
        return { columns: ['اکیپ', 'سرگروه', `کل کارکرد (${unitLabel})`, `علی‌الحساب داده‌شده (${unitLabel})`, `مانده پیش‌پرداخت (${unitLabel})`, `مانده بدهی به اکیپ (${unitLabel})`], rows };
      }

      case 'partner-ledger':
      case 'partner-cap-draw':
      case 'partner-exec-wage': {
        const rows = state.partners.map((p) => {
          const ps = computePartnerSummary(state, p.id);
          return {
            شریک: p.name,
            [`آورده (${unitLabel})`]: val(ps.capitalContributedRial),
            [`پرداخت شخصی هزینه (${unitLabel})`]: val(ps.expensesPaidPersonallyRial),
            [`برداشت (${unitLabel})`]: val(ps.drawingsRial),
            [`دستمزد اجرایی (${unitLabel})`]: val(ps.executiveWageEarnedRial),
            [`بدهی مجموعه به شریک (${unitLabel})`]: val(ps.debtToPartnerRial),
          };
        });
        return { columns: ['شریک', `آورده (${unitLabel})`, `پرداخت شخصی هزینه (${unitLabel})`, `برداشت (${unitLabel})`, `دستمزد اجرایی (${unitLabel})`, `بدهی مجموعه به شریک (${unitLabel})`], rows };
      }

      case 'retentions': {
        const rows = state.retentions
          .filter((r) => !projectId || r.projectId === projectId)
          .map((r) => ({
            پروژه: state.projects.find((p) => p.id === r.projectId)?.name ?? '—',
            'تاریخ آزادسازی': r.expectedReleaseJalali,
            وضعیت: r.status === 'COLLECTED' ? 'وصول‌شده' : 'نزد کارفرما',
            [`مبلغ سپرده (${unitLabel})`]: val(r.amountRial),
            [`مانده (${unitLabel})`]: val(r.amountRial - r.collectedAmountRial),
          }));
        const total = state.retentions.reduce((s, r) => s + (r.amountRial - r.collectedAmountRial), 0);
        return { columns: ['پروژه', 'تاریخ آزادسازی', 'وضعیت', `مبلغ سپرده (${unitLabel})`, `مانده (${unitLabel})`], rows, totalLabel: 'جمع سپرده باقی‌مانده', totalRial: total };
      }

      case 'daily-workers': {
        const rows = state.dailyWages
          .filter((d) => !projectId || d.projectId === projectId)
          .map((d) => ({
            کارگر: state.dailyWorkers.find((w) => w.id === d.workerId)?.name ?? '—',
            پروژه: state.projects.find((p) => p.id === d.projectId)?.name ?? '—',
            تاریخ: d.dateJalali,
            [`مبلغ (${unitLabel})`]: val(d.totalAmountRial),
            وضعیت: d.paidAmountRial >= d.totalAmountRial ? 'پرداخت‌شده' : 'بدهکار',
          }));
        return { columns: ['کارگر', 'پروژه', 'تاریخ', `مبلغ (${unitLabel})`, 'وضعیت'], rows };
      }

      case 'capital-tools': {
        const rows = state.capitalAssets.map((c) => ({
          عنوان: c.title,
          تاریخ: c.dateJalali,
          فروشنده: c.vendor || '—',
          [`مبلغ سرمایه‌ای (${unitLabel})`]: val(c.amountRial),
        }));
        return { columns: ['عنوان', 'تاریخ', 'فروشنده', `مبلغ سرمایه‌ای (${unitLabel})`], rows, totalLabel: 'جمع سرمایه ابزار', totalRial: state.capitalAssets.reduce((s, c) => s + c.amountRial, 0) };
      }

      case 'penalties': {
        const rows = state.penalties
          .filter((p) => !projectId || p.projectId === projectId)
          .map((p) => ({
            پروژه: state.projects.find((x) => x.id === p.projectId)?.name ?? '—',
            طرف: p.party === 'EMPLOYER' ? 'کارفرما' : 'پیمانکار',
            تاریخ: p.dateJalali,
            مبنا: p.basisDescription || '—',
            [`مبلغ (${unitLabel})`]: val(p.amountRial),
          }));
        return { columns: ['پروژه', 'طرف', 'تاریخ', 'مبنا', `مبلغ (${unitLabel})`], rows };
      }

      case 'unforeseen': {
        const rows = filteredEntries
          .filter((je) => je.lines.some((l) => l.accountCode === ACCOUNT_CODES.EXP_UNFORESEEN && l.debitRial > 0))
          .map((je) => ({
            شماره: je.entryNumber,
            تاریخ: je.dateJalali,
            شرح: je.description,
            [`مبلغ (${unitLabel})`]: val(je.lines.filter((l) => l.accountCode === ACCOUNT_CODES.EXP_UNFORESEEN).reduce((s, l) => s + l.debitRial, 0)),
          }));
        return { columns: ['شماره', 'تاریخ', 'شرح', `مبلغ (${unitLabel})`], rows };
      }

      case 'receipts': {
        const rows = state.receipts.map((r) => ({
          تاریخ: r.dateJalali || 'نامشخص',
          'بانک مبدأ': r.sourceBankName || 'نامشخص',
          'شماره پیگیری': r.trackingNumber || 'نامشخص',
          'شماره ارجاع': r.referenceNumber || 'نامشخص',
          [`مبلغ (${unitLabel})`]: val(r.amountRial),
        }));
        return { columns: ['تاریخ', 'بانک مبدأ', 'شماره پیگیری', 'شماره ارجاع', `مبلغ (${unitLabel})`], rows };
      }

      default: {
        const rows = filteredEntries.map((je) => ({
          'شماره سند': je.entryNumber,
          تاریخ: je.dateJalali,
          نوع: TRANSACTION_KIND_LABELS[je.kind],
          شرح: je.description,
          [`مبلغ (${unitLabel})`]: val(je.totalDebitRial),
        }));
        return { columns: ['شماره سند', 'تاریخ', 'نوع', 'شرح', `مبلغ (${unitLabel})`], rows, totalLabel: 'جمع کل گردش', totalRial: filteredEntries.reduce((s, e) => s + e.totalDebitRial, 0) };
      }
    }
  }, [reportId, state, filteredEntries, projectId, unit, unitLabel]);

  const activeTitle = REPORT_TYPES.find((r) => r.id === reportId)?.label ?? 'گزارش';
  const activeProjectName = state.projects.find((p) => p.id === projectId)?.name;

  return (
    <div>
      <div className="no-print">
        <PageHeader
          title="گزارش‌های تفصیلی و خروجی PDF / Excel"
          subtitle="۱۸ گزارش جامع مالی پیمانکاری با فیلتر پروژه و بازه زمانی شمسی و خروجی واقعی XLSX و چاپ A4 راست‌چین"
          actions={
            <>
              <button
                type="button"
                onClick={() => exportRowsToXlsx(activeTitle, `CivilLedger_${reportId}`, tableData.rows)}
                className={btnPrimary}
              >
                <FileSpreadsheet className="w-4 h-4" />
                خروجی Excel (XLSX)
              </button>
              <button type="button" onClick={() => triggerPrintA4Pdf(activeTitle)} className={btnSecondary}>
                <Printer className="w-4 h-4" />
                خروجی PDF / چاپ A4
              </button>
            </>
          }
        />

        <SectionCard className="mb-5">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            <FieldLabel label="انتخاب گزارش">
              <select value={reportId} onChange={(e) => setReportId(e.target.value as ReportId)} className={inputClass}>
                {REPORT_TYPES.map((r) => <option key={r.id} value={r.id}>{r.label}</option>)}
              </select>
            </FieldLabel>
            <FieldLabel label="فیلتر پروژه">
              <select value={projectId} onChange={(e) => setProjectId(e.target.value)} className={inputClass}>
                <option value="">همه پروژه‌ها</option>
                {state.projects.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
              </select>
            </FieldLabel>
            <FieldLabel label="از تاریخ شمسی">
              <input type="text" dir="ltr" value={fromDate} onChange={(e) => setFromDate(e.target.value)} placeholder="1405/01/01" className={`${inputClass} font-mono-num text-right`} />
            </FieldLabel>
            <FieldLabel label="تا تاریخ شمسی">
              <input type="text" dir="ltr" value={toDate} onChange={(e) => setToDate(e.target.value)} placeholder="1405/12/29" className={`${inputClass} font-mono-num text-right`} />
            </FieldLabel>
          </div>
        </SectionCard>
      </div>

      {/* Print-only A4 Header */}
      <div className="print-only mb-4 border-b border-slate-400 pb-3">
        <div className="flex justify-between items-start">
          <div>
            <h1 className="text-lg font-bold">CivilLedger AI — {activeTitle}</h1>
            <p className="text-xs text-slate-600 mt-1">
              {state.settings.organizationName} {activeProjectName ? `· پروژه: ${activeProjectName}` : '· همه پروژه‌ها'}
            </p>
          </div>
          <div className="text-xs text-slate-600">تاریخ گزارش: {formatJalaliDisplay(getTodayJalali())}</div>
        </div>
      </div>

      <SectionCard title={activeTitle} subtitle={tableData.totalLabel ? `${tableData.totalLabel}: ${formatMoney(tableData.totalRial ?? 0, unit)}` : undefined}>
        {tableData.rows.length === 0 ? (
          <p className="text-xs text-slate-500 py-8 text-center">داده‌ای با فیلتر انتخاب‌شده یافت نشد.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs print-table">
              <thead>
                <tr className="border-b border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300">
                  {tableData.columns.map((col) => (
                    <th key={col} className="py-2.5 px-2 text-right font-semibold whitespace-nowrap">{col}</th>
                  ))}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {tableData.rows.map((row, idx) => (
                  <tr key={idx}>
                    {tableData.columns.map((col) => {
                      const v = row[col];
                      return (
                        <td key={col} className={`py-2 px-2 ${typeof v === 'number' ? 'tabular-nums font-medium' : ''}`}>
                          {typeof v === 'number' ? v.toLocaleString('fa-IR') : String(v)}
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </SectionCard>

      <div className="print-only print-footer">
        <span>تهیه‌شده با سیستم حسابداری دوطرفه CivilLedger AI · توسعه‌دهنده: Omidsa596</span>
        <span>تاریخ چاپ: {formatJalaliDisplay(getTodayJalali())}</span>
      </div>
    </div>
  );
};
