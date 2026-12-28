import type {
  AppState,
  AuditLog,
  JournalEntry,
  JournalLine,
  TransactionKind,
} from '../types/ledger';
import { getCurrentJalaliYear, getTodayJalali, pad2 } from '../utils/jalali';
import { assertIntegerRial } from '../utils/money';
import { ACCOUNT_CODES, DEFAULT_CHART_OF_ACCOUNTS, DEFAULT_EXPENSE_CATEGORIES } from './chartOfAccounts';

export function makeId(prefix = 'id'): string {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`;
}

export function createEmptyState(): AppState {
  return {
    version: 1,
    settings: {
      displayUnit: 'IRT',
      pinEnabled: false,
      theme: 'light',
      defaultRetentionPercent: 10,
      fiscalYearLabel: String(getCurrentJalaliYear()),
      maskBankNumbers: true,
      organizationName: 'مجموعه پیمانکاری اجرای سازه',
    },
    accounts: [...DEFAULT_CHART_OF_ACCOUNTS],
    projects: [],
    partners: [
      {
        id: 'partner-engineer',
        name: 'مهندس',
        role: 'ENGINEER',
        phone: '',
        ownershipSharePercent: 50,
        notes: 'شریک اول (قابل تنظیم در بخش شرکا)',
        createdAt: new Date().toISOString(),
      },
      {
        id: 'partner-associate',
        name: 'شریک مهندس',
        role: 'PARTNER',
        phone: '',
        ownershipSharePercent: 50,
        notes: 'شریک دوم (قابل تنظیم در بخش شرکا)',
        createdAt: new Date().toISOString(),
      },
    ],
    bankAccounts: [],
    crews: [],
    crewWorkRecords: [],
    crewAdvances: [],
    dailyWorkers: [],
    dailyWages: [],
    contracts: [],
    statements: [],
    retentions: [],
    penalties: [],
    categories: [...DEFAULT_EXPENSE_CATEGORIES],
    capitalAssets: [],
    receipts: [],
    journalEntries: [],
    auditLogs: [],
    backupHistory: [],
    nextEntrySeq: 1,
    hasDemoData: false,
  };
}

export function formatEntryNumber(seq: number, dateJalali?: string): string {
  const yr = (dateJalali || getTodayJalali()).slice(0, 4) || String(getCurrentJalaliYear());
  return `CL-${yr}-${pad2(seq).padStart(4, '0')}`;
}

export function validateBalancedLines(lines: JournalLine[]): { totalDebit: number; totalCredit: number } {
  if (!lines || lines.length < 2) {
    throw new Error('هر سند حسابداری باید حداقل دو ردیف بدهکار و بستانکار داشته باشد.');
  }
  let totalDebit = 0;
  let totalCredit = 0;
  for (const line of lines) {
    const dr = assertIntegerRial(line.debitRial, 'مبلغ بدهکار');
    const cr = assertIntegerRial(line.creditRial, 'مبلغ بستانکار');
    if (dr < 0 || cr < 0) {
      throw new Error('مبالغ بدهکار و بستانکار نمی‌توانند منفی باشند.');
    }
    if (dr > 0 && cr > 0) {
      throw new Error('یک ردیف سند نمی‌تواند هم‌زمان بدهکار و بستانکار باشد.');
    }
    totalDebit += dr;
    totalCredit += cr;
  }
  if (totalDebit <= 0 || totalDebit !== totalCredit) {
    throw new Error(
      `سند حسابداری تراز نیست! جمع بدهکار (${totalDebit}) با جمع بستانکار (${totalCredit}) برابر نیست.`
    );
  }
  return { totalDebit, totalCredit };
}

export function createAuditLog(
  action: string,
  entityType: string,
  entityId: string,
  summary: string,
  details?: string
): AuditLog {
  return {
    id: makeId('aud'),
    timestamp: new Date().toISOString(),
    action,
    entityType,
    entityId,
    summary,
    details,
  };
}

export function postJournalEntry(
  state: AppState,
  params: {
    dateJalali: string;
    kind: TransactionKind;
    description: string;
    projectId?: string;
    stageId?: string;
    receiptId?: string;
    lines: Array<Omit<JournalLine, 'id'>>;
    createdBy?: string;
    reversalOfId?: string;
  }
): { entry: JournalEntry; nextEntrySeq: number; audit: AuditLog } {
  const builtLines: JournalLine[] = params.lines
    .filter((l) => l.debitRial > 0 || l.creditRial > 0)
    .map((l) => ({
      ...l,
      id: makeId('jl'),
      projectId: l.projectId ?? params.projectId,
      stageId: l.stageId ?? params.stageId,
    }));

  const { totalDebit, totalCredit } = validateBalancedLines(builtLines);
  const entryNumber = formatEntryNumber(state.nextEntrySeq, params.dateJalali);
  const entry: JournalEntry = {
    id: makeId('je'),
    entryNumber,
    dateJalali: params.dateJalali,
    kind: params.kind,
    description: params.description.trim(),
    projectId: params.projectId,
    stageId: params.stageId,
    receiptId: params.receiptId,
    lines: builtLines,
    totalDebitRial: totalDebit,
    totalCreditRial: totalCredit,
    status: 'POSTED',
    reversalOfId: params.reversalOfId,
    createdBy: params.createdBy ?? 'کاربر',
    createdAt: new Date().toISOString(),
    confirmedByUser: true,
  };

  const audit = createAuditLog(
    params.reversalOfId ? 'REVERSE_ENTRY' : 'POST_ENTRY',
    'JournalEntry',
    entry.id,
    `ثبت سند ${entryNumber}: ${entry.description}`
  );

  return { entry, nextEntrySeq: state.nextEntrySeq + 1, audit };
}

export function reverseJournalEntry(
  state: AppState,
  originalEntryId: string,
  reason: string,
  dateJalali = getTodayJalali()
): AppState {
  const orig = state.journalEntries.find((e) => e.id === originalEntryId);
  if (!orig) throw new Error('سند مورد نظر یافت نشد.');
  if (orig.status === 'REVERSED') throw new Error('این سند قبلاً برگشت خورده است.');

  const reversedLines: Array<Omit<JournalLine, 'id'>> = orig.lines.map((l) => ({
    accountCode: l.accountCode,
    debitRial: l.creditRial,
    creditRial: l.debitRial,
    projectId: l.projectId,
    stageId: l.stageId,
    partnerId: l.partnerId,
    crewId: l.crewId,
    workerId: l.workerId,
    bankAccountId: l.bankAccountId,
    categoryId: l.categoryId,
    description: `برگشت: ${l.description ?? orig.description}`,
  }));

  const { entry, nextEntrySeq, audit } = postJournalEntry(state, {
    dateJalali,
    kind: 'REVERSAL_ENTRY',
    description: `سند برگشت بابت ${orig.entryNumber} — ${reason || 'اصلاح سند'}`,
    projectId: orig.projectId,
    stageId: orig.stageId,
    lines: reversedLines,
    reversalOfId: orig.id,
  });

  const updatedEntries = state.journalEntries.map((e) =>
    e.id === orig.id ? { ...e, status: 'REVERSED' as const, reversedById: entry.id } : e
  );

  return {
    ...state,
    journalEntries: [entry, ...updatedEntries],
    auditLogs: [audit, ...state.auditLogs],
    nextEntrySeq,
  };
}

/**
 * Reclassify an unforeseen expense entry by posting a balanced reclassification entry
 * (preserves immutable original entry and full audit trail).
 */
export function reclassifyExpenseEntry(
  state: AppState,
  originalEntryId: string,
  newCategoryId: string,
  note: string,
  dateJalali = getTodayJalali()
): AppState {
  const orig = state.journalEntries.find((e) => e.id === originalEntryId);
  if (!orig) throw new Error('سند هزینه یافت نشد.');
  const cat = state.categories.find((c) => c.id === newCategoryId);
  if (!cat) throw new Error('دسته‌بندی جدید معتبر نیست.');

  const unforeseenLines = orig.lines.filter(
    (l) => l.debitRial > 0 && l.accountCode === ACCOUNT_CODES.EXP_UNFORESEEN
  );
  if (unforeseenLines.length === 0) {
    throw new Error('این سند ردیف هزینه پیش‌بینی‌نشده ندارد.');
  }

  const reclassLines: Array<Omit<JournalLine, 'id'>> = [];
  for (const ul of unforeseenLines) {
    reclassLines.push({
      accountCode: cat.accountCode,
      debitRial: ul.debitRial,
      creditRial: 0,
      projectId: ul.projectId,
      stageId: ul.stageId,
      categoryId: cat.id,
      description: `اصلاح طبقه‌بندی از پیش‌بینی‌نشده به ${cat.name}`,
    });
    reclassLines.push({
      accountCode: ACCOUNT_CODES.EXP_UNFORESEEN,
      debitRial: 0,
      creditRial: ul.debitRial,
      projectId: ul.projectId,
      stageId: ul.stageId,
      categoryId: 'cat-unforeseen',
      description: `انتقال به ${cat.name}`,
    });
  }

  const { entry, nextEntrySeq, audit } = postJournalEntry(state, {
    dateJalali,
    kind: 'ADJUSTMENT',
    description: `اصلاح دسته‌بندی سند ${orig.entryNumber} به «${cat.name}»${note ? ` — ${note}` : ''}`,
    projectId: orig.projectId,
    stageId: orig.stageId,
    lines: reclassLines,
  });

  return {
    ...state,
    journalEntries: [entry, ...state.journalEntries],
    auditLogs: [audit, ...state.auditLogs],
    nextEntrySeq,
  };
}

export interface AccountBalanceRow {
  code: string;
  name: string;
  type: string;
  totalDebit: number;
  totalCredit: number;
  netBalance: number; // positive means normal balance side
  debitBalance: number;
  creditBalance: number;
}

export function computeTrialBalance(
  state: AppState,
  filters?: { projectId?: string; fromDate?: string; toDate?: string }
): { rows: AccountBalanceRow[]; sumDebit: number; sumCredit: number; isBalanced: boolean } {
  const totals = new Map<string, { dr: number; cr: number }>();
  for (const acc of state.accounts) {
    if (!acc.isGroup) totals.set(acc.code, { dr: 0, cr: 0 });
  }

  for (const entry of state.journalEntries) {
    if (filters?.fromDate && entry.dateJalali < filters.fromDate) continue;
    if (filters?.toDate && entry.dateJalali > filters.toDate) continue;
    for (const line of entry.lines) {
      if (filters?.projectId && line.projectId !== filters.projectId) continue;
      const prev = totals.get(line.accountCode) ?? { dr: 0, cr: 0 };
      totals.set(line.accountCode, { dr: prev.dr + line.debitRial, cr: prev.cr + line.creditRial });
    }
  }

  let sumDebit = 0;
  let sumCredit = 0;
  const rows: AccountBalanceRow[] = [];

  for (const acc of state.accounts) {
    if (acc.isGroup) continue;
    const t = totals.get(acc.code) ?? { dr: 0, cr: 0 };
    if (t.dr === 0 && t.cr === 0) continue;
    sumDebit += t.dr;
    sumCredit += t.cr;
    const diff = t.dr - t.cr;
    rows.push({
      code: acc.code,
      name: acc.name,
      type: acc.type,
      totalDebit: t.dr,
      totalCredit: t.cr,
      netBalance: acc.normalBalance === 'DEBIT' ? diff : -diff,
      debitBalance: diff > 0 ? diff : 0,
      creditBalance: diff < 0 ? -diff : 0,
    });
  }

  return {
    rows,
    sumDebit,
    sumCredit,
    isBalanced: sumDebit === sumCredit,
  };
}

export function computeBankBalances(state: AppState): Array<{ bankId: string; currentBalanceRial: number; inflowRial: number; outflowRial: number }> {
  return state.bankAccounts.map((bank) => {
    let dr = 0;
    let cr = 0;
    for (const entry of state.journalEntries) {
      for (const line of entry.lines) {
        if (line.accountCode === ACCOUNT_CODES.BANK_AND_CASH && line.bankAccountId === bank.id) {
          dr += line.debitRial;
          cr += line.creditRial;
        }
      }
    }
    return {
      bankId: bank.id,
      inflowRial: dr,
      outflowRial: cr,
      currentBalanceRial: bank.openingBalanceRial + dr - cr,
    };
  });
}

export interface DashboardSummary {
  totalBankBalanceRial: number;
  totalEmployerReceivedRial: number;
  totalPaymentsOutRial: number;
  operatingExpensesRial: number;
  capitalToolsRial: number;
  employerReceivablesRial: number;
  retentionHeldRial: number;
  crewPayablesRial: number;
  crewAdvancesRial: number;
  dailyWorkerPayablesRial: number;
  contractRevenueRial: number;
  netProfitRial: number;
  activeProjectsCount: number;
  totalEntriesCount: number;
  isLedgerBalanced: boolean;
}

export function computeDashboardSummary(state: AppState, projectId?: string): DashboardSummary {
  const bankBalances = computeBankBalances(state);
  const totalBankBalanceRial = bankBalances.reduce((s, b) => s + b.currentBalanceRial, 0);

  const tb = computeTrialBalance(state, projectId ? { projectId } : undefined);
  const bal = (code: string) => tb.rows.find((r) => r.code === code)?.netBalance ?? 0;

  let totalEmployerReceivedRial = 0;
  let totalPaymentsOutRial = 0;

  for (const entry of state.journalEntries) {
    if (projectId && entry.projectId !== projectId && !entry.lines.some((l) => l.projectId === projectId)) {
      continue;
    }
    for (const line of entry.lines) {
      if (projectId && line.projectId !== projectId) continue;
      if (line.accountCode === ACCOUNT_CODES.BANK_AND_CASH) {
        if (entry.kind === 'EMPLOYER_RECEIPT' || entry.kind === 'RECEIVABLE_COLLECTION' || entry.kind === 'RETENTION_COLLECTION') {
          totalEmployerReceivedRial += line.debitRial;
        }
        if (entry.kind !== 'BANK_TRANSFER' && entry.kind !== 'REVERSAL_ENTRY') {
          totalPaymentsOutRial += line.creditRial;
        }
      }
    }
  }

  const operatingExpensesRial = tb.rows
    .filter((r) => r.type === 'EXPENSE')
    .reduce((s, r) => s + r.netBalance, 0);

  const contractRevenueRial = tb.rows
    .filter((r) => r.type === 'REVENUE')
    .reduce((s, r) => s + r.netBalance, 0);

  return {
    totalBankBalanceRial,
    totalEmployerReceivedRial,
    totalPaymentsOutRial,
    operatingExpensesRial,
    capitalToolsRial: bal(ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT),
    employerReceivablesRial: bal(ACCOUNT_CODES.ACCOUNTS_RECEIVABLE) + bal(ACCOUNT_CODES.EMPLOYER_PENALTY_RECEIVABLE),
    retentionHeldRial: bal(ACCOUNT_CODES.RETENTION_RECEIVABLE),
    crewPayablesRial: Math.max(0, bal(ACCOUNT_CODES.CREW_PAYABLE)),
    crewAdvancesRial: Math.max(0, bal(ACCOUNT_CODES.CREW_ADVANCE)),
    dailyWorkerPayablesRial: Math.max(0, bal(ACCOUNT_CODES.DAILY_WORKER_PAYABLE)),
    contractRevenueRial,
    netProfitRial: contractRevenueRial - operatingExpensesRial,
    activeProjectsCount: state.projects.filter((p) => p.status === 'ACTIVE').length,
    totalEntriesCount: state.journalEntries.length,
    isLedgerBalanced: tb.isBalanced,
  };
}

export interface CrewFinancialSummary {
  crewId: string;
  totalWorkRial: number;
  totalDeductionsRial: number;
  totalAdvancesGivenRial: number;
  totalDirectPaidRial: number;
  outstandingAdvanceRial: number; // asset: pre-payment remaining
  remainingDebtToCrewRial: number; // liability: we owe crew
  netPositionRial: number; // positive = we owe crew, negative = crew has excess advance
}

export function computeCrewSummary(state: AppState, crewId: string): CrewFinancialSummary {
  let workGross = 0;
  let deductions = 0;
  for (const w of state.crewWorkRecords) {
    if (w.crewId === crewId) {
      workGross += w.grossAmountRial;
      deductions += w.deductionRial;
    }
  }

  let advDr = 0;
  let advCr = 0;
  let payDr = 0;
  let payCr = 0;
  let directCashPaid = 0;

  for (const entry of state.journalEntries) {
    for (const line of entry.lines) {
      if (line.crewId !== crewId) continue;
      if (line.accountCode === ACCOUNT_CODES.CREW_ADVANCE) {
        advDr += line.debitRial;
        advCr += line.creditRial;
      }
      if (line.accountCode === ACCOUNT_CODES.CREW_PAYABLE) {
        payDr += line.debitRial;
        payCr += line.creditRial;
      }
    }
    if (entry.kind === 'CREW_PAYMENT' || entry.kind === 'CREW_ADVANCE') {
      const bankCredit = entry.lines
        .filter((l) => l.accountCode === ACCOUNT_CODES.BANK_AND_CASH && l.creditRial > 0)
        .reduce((s, l) => s + l.creditRial, 0);
      const hasCrew = entry.lines.some((l) => l.crewId === crewId);
      if (hasCrew) directCashPaid += bankCredit;
    }
  }

  const outstandingAdvanceRial = Math.max(0, advDr - advCr);
  const remainingDebtToCrewRial = Math.max(0, payCr - payDr);

  return {
    crewId,
    totalWorkRial: workGross,
    totalDeductionsRial: deductions,
    totalAdvancesGivenRial: advDr,
    totalDirectPaidRial: directCashPaid,
    outstandingAdvanceRial,
    remainingDebtToCrewRial,
    netPositionRial: remainingDebtToCrewRial - outstandingAdvanceRial,
  };
}

export interface PartnerFinancialSummary {
  partnerId: string;
  capitalContributedRial: number;
  expensesPaidPersonallyRial: number;
  drawingsRial: number;
  executiveWageEarnedRial: number;
  debtToPartnerRial: number; // business owes partner (net credit in 2130)
  debtFromPartnerRial: number; // partner owes business (net debit in 1320)
  profitShareEstimatedRial: number;
}

export function computePartnerSummary(state: AppState, partnerId: string): PartnerFinancialSummary {
  const partner = state.partners.find((p) => p.id === partnerId);
  let capitalContributedRial = 0;
  let expensesPaidPersonallyRial = 0;
  let drawingsRial = 0;
  let executiveWageEarnedRial = 0;
  let payDr = 0;
  let payCr = 0;
  let recDr = 0;
  let recCr = 0;

  for (const entry of state.journalEntries) {
    for (const line of entry.lines) {
      if (line.partnerId !== partnerId) continue;
      if (line.accountCode === ACCOUNT_CODES.PARTNER_CAPITAL) {
        capitalContributedRial += line.creditRial - line.debitRial;
      }
      if (line.accountCode === ACCOUNT_CODES.PARTNER_DRAWING) {
        drawingsRial += line.debitRial - line.creditRial;
      }
      if (line.accountCode === ACCOUNT_CODES.EXP_PARTNER_EXEC_WAGE) {
        executiveWageEarnedRial += line.debitRial - line.creditRial;
      }
      if (line.accountCode === ACCOUNT_CODES.PARTNER_PAYABLE) {
        payDr += line.debitRial;
        payCr += line.creditRial;
        if (entry.kind === 'PARTNER_EXPENSE_PAYMENT') {
          expensesPaidPersonallyRial += line.creditRial - line.debitRial;
        }
      }
      if (line.accountCode === ACCOUNT_CODES.PARTNER_RECEIVABLE) {
        recDr += line.debitRial;
        recCr += line.creditRial;
      }
    }
  }

  const totalProfit = computeDashboardSummary(state).netProfitRial;
  const sharePercent = partner?.ownershipSharePercent ?? 0;
  const profitShareEstimatedRial = Number(
    (BigInt(Math.trunc(totalProfit)) * BigInt(Math.round(sharePercent * 100))) / 10000n
  );

  return {
    partnerId,
    capitalContributedRial,
    expensesPaidPersonallyRial,
    drawingsRial,
    executiveWageEarnedRial,
    debtToPartnerRial: Math.max(0, payCr - payDr),
    debtFromPartnerRial: Math.max(0, recDr - recCr),
    profitShareEstimatedRial,
  };
}

export interface DuplicateCheckResult {
  isLikelyDuplicate: boolean;
  reasons: string[];
  matchedReceiptIds: string[];
}

export function checkDuplicateReceipt(
  state: AppState,
  candidate: {
    trackingNumber?: string;
    referenceNumber?: string;
    transactionNumber?: string;
    amountRial: number;
    dateJalali?: string;
    timeText?: string;
    imageHash?: string;
  }
): DuplicateCheckResult {
  const reasons: string[] = [];
  const matched = new Set<string>();

  for (const r of state.receipts) {
    if (
      candidate.trackingNumber &&
      candidate.trackingNumber !== 'نامشخص' &&
      r.trackingNumber &&
      r.trackingNumber === candidate.trackingNumber
    ) {
      reasons.push(`شماره پیگیری مشابه (${candidate.trackingNumber})`);
      matched.add(r.id);
    }
    if (
      candidate.referenceNumber &&
      candidate.referenceNumber !== 'نامشخص' &&
      r.referenceNumber &&
      r.referenceNumber === candidate.referenceNumber
    ) {
      reasons.push(`شماره ارجاع مشابه (${candidate.referenceNumber})`);
      matched.add(r.id);
    }
    if (
      candidate.transactionNumber &&
      candidate.transactionNumber !== 'نامشخص' &&
      r.transactionNumber &&
      r.transactionNumber === candidate.transactionNumber
    ) {
      reasons.push(`شماره تراکنش مشابه (${candidate.transactionNumber})`);
      matched.add(r.id);
    }
    if (
      candidate.amountRial > 0 &&
      r.amountRial === candidate.amountRial &&
      candidate.dateJalali &&
      r.dateJalali === candidate.dateJalali
    ) {
      const sameTime = candidate.timeText && r.timeText && candidate.timeText === r.timeText;
      reasons.push(
        sameTime
          ? `مبلغ، تاریخ و ساعت دقیقاً مشابه (${candidate.dateJalali} ${candidate.timeText})`
          : `مبلغ و تاریخ مشابه (${candidate.dateJalali})`
      );
      matched.add(r.id);
    }
    if (candidate.imageHash && r.imageHash && candidate.imageHash === r.imageHash) {
      reasons.push('تصویر رسید دقیقاً مشابه رسید قبلی است.');
      matched.add(r.id);
    }
  }

  return {
    isLikelyDuplicate: matched.size > 0,
    reasons: Array.from(new Set(reasons)),
    matchedReceiptIds: Array.from(matched),
  };
}

export function computeBalanceSheet(state: AppState) {
  const tb = computeTrialBalance(state);
  const assets = tb.rows.filter((r) => r.type === 'ASSET');
  const liabilities = tb.rows.filter((r) => r.type === 'LIABILITY');
  const equity = tb.rows.filter((r) => r.type === 'EQUITY');

  const bankOpenings = state.bankAccounts.reduce((s, b) => s + b.openingBalanceRial, 0);
  const totalRevenue = tb.rows.filter((r) => r.type === 'REVENUE').reduce((s, r) => s + r.netBalance, 0);
  const totalExpenses = tb.rows.filter((r) => r.type === 'EXPENSE').reduce((s, r) => s + r.netBalance, 0);
  const currentNetProfit = totalRevenue - totalExpenses;

  const totalAssets = assets.reduce((s, r) => s + r.netBalance, 0) + bankOpenings;
  const totalLiabilities = liabilities.reduce((s, r) => s + r.netBalance, 0);
  const totalEquity =
    equity.reduce((s, r) => {
      const acc = state.accounts.find((a) => a.code === r.code);
      return s + (acc?.normalBalance === 'DEBIT' ? -r.netBalance : r.netBalance);
    }, 0) +
    bankOpenings +
    currentNetProfit;

  return {
    assets,
    bankOpenings,
    liabilities,
    equity,
    currentNetProfit,
    totalAssets,
    totalLiabilities,
    totalEquity,
    isBalanced: totalAssets === totalLiabilities + totalEquity,
  };
}
