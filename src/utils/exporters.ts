import * as XLSX from 'xlsx';
import type { AppState, CurrencyUnit } from '../types/ledger';
import { getTodayJalali } from './jalali';
import { rialToTomanTrunc } from './money';

export interface ExportRow {
  [header: string]: string | number;
}

export function exportRowsToXlsx(
  sheetName: string,
  fileNamePrefix: string,
  rows: ExportRow[]
): void {
  const ws = XLSX.utils.json_to_sheet(rows.length > 0 ? rows : [{ پیام: 'داده‌ای برای نمایش وجود ندارد' }]);
  const keys = rows.length > 0 ? Object.keys(rows[0]) : ['پیام'];
  ws['!cols'] = keys.map((k) => ({ wch: Math.max(14, k.length + 6) }));
  if (rows.length > 0) {
    ws['!autofilter'] = {
      ref: XLSX.utils.encode_range({
        s: { r: 0, c: 0 },
        e: { r: rows.length, c: keys.length - 1 },
      }),
    };
  }
  const wb = XLSX.utils.book_new();
  wb.Workbook = { Views: [{ RTL: true }] };
  XLSX.utils.book_append_sheet(wb, ws, sheetName.slice(0, 30));
  const safeDate = getTodayJalali().replace(/\//g, '-');
  XLSX.writeFile(wb, `${fileNamePrefix}_${safeDate}.xlsx`);
}

export function exportJournalEntriesExcel(
  state: AppState,
  unit: CurrencyUnit,
  projectId?: string
): void {
  const unitLabel = unit === 'IRT' ? 'تومان' : 'ریال';
  const rows: ExportRow[] = [];

  for (const entry of state.journalEntries) {
    if (projectId && entry.projectId !== projectId && !entry.lines.some((l) => l.projectId === projectId)) {
      continue;
    }
    for (const line of entry.lines) {
      if (projectId && line.projectId !== projectId) continue;
      const acc = state.accounts.find((a) => a.code === line.accountCode);
      const proj = state.projects.find((p) => p.id === line.projectId);
      const stage = proj?.stages.find((s) => s.id === line.stageId);
      rows.push({
        'شماره سند': entry.entryNumber,
        'تاریخ شمسی': entry.dateJalali,
        'وضعیت سند': entry.status === 'REVERSED' ? 'برگشت‌شده' : 'قطعی',
        'کد حساب': line.accountCode,
        'نام حساب': acc?.name ?? line.accountCode,
        'پروژه': proj?.name ?? 'عمومی',
        'مرحله': stage?.name ?? '—',
        'نوع تراکنش': entry.kind,
        [`بدهکار (${unitLabel})`]: unit === 'IRT' ? rialToTomanTrunc(line.debitRial) : line.debitRial,
        [`بستانکار (${unitLabel})`]: unit === 'IRT' ? rialToTomanTrunc(line.creditRial) : line.creditRial,
        'شرح': line.description || entry.description,
      });
    }
  }

  exportRowsToXlsx('اسناد حسابداری', 'CivilLedger_Journal', rows);
}

export function triggerPrintA4Pdf(title: string): void {
  const prevTitle = document.title;
  document.title = `CivilLedger_${title}_${getTodayJalali().replace(/\//g, '-')}`;
  window.print();
  setTimeout(() => {
    document.title = prevTitle;
  }, 500);
}
