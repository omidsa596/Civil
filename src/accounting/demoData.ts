import type { AppState } from '../types/ledger';
import { getCurrentJalaliYear } from '../utils/jalali';
import { ACCOUNT_CODES } from './chartOfAccounts';
import { createEmptyState, makeId, postJournalEntry } from './engine';

/**
 * Optional, isolated sample dataset for testing reports and workflows.
 * Never loaded automatically; always tagged with hasDemoData = true and
 * removable cleanly before entering real accounting records.
 */
export function buildDemoState(): AppState {
  const yr = getCurrentJalaliYear();
  let state = createEmptyState();
  state.hasDemoData = true;
  state.settings.organizationName = 'گروه پیمانکاری نمونه (حالت آزمایشی)';

  // Banks
  const b1 = {
    id: 'bank-resalat',
    bankName: 'بانک قرض‌الحسنه رسالت',
    ownerName: 'مهندس (حساب مشترک)',
    partnerId: 'partner-engineer',
    accountNumber: '1000000123456',
    cardNumber: '5041721000001111',
    iban: 'IR000700000000000000000001',
    openingBalanceRial: 0,
    active: true,
    createdAt: new Date().toISOString(),
  };
  const b2 = {
    id: 'bank-mellat',
    bankName: 'بانک ملت',
    ownerName: 'شریک مهندس',
    partnerId: 'partner-associate',
    accountNumber: '2200000654321',
    cardNumber: '6104337700002222',
    openingBalanceRial: 0,
    active: true,
    createdAt: new Date().toISOString(),
  };
  state.bankAccounts = [b1, b2];

  // Projects (3 active structural contracting projects)
  const p1 = {
    id: 'proj-1',
    code: 'PRJ-01',
    name: 'ساختمان مسکونی بهار',
    employerName: 'آقای رضایی (کارفرما نمونه)',
    location: 'منطقه ۴، خیابان گلستان',
    startDateJalali: `${yr}/01/15`,
    expectedEndDateJalali: `${yr}/09/30`,
    status: 'ACTIVE' as const,
    contractAmountRial: 18_500_000_000,
    retentionPercent: 10,
    scopeDescription: 'اجرای فونداسیون، اسکلت بتنی و طبقات اول تا سوم (مصالح با کارفرما)',
    stages: [
      { id: 'st-1-1', projectId: 'proj-1', name: 'فونداسیون', orderIndex: 1, budgetRial: 4_500_000_000, status: 'DELIVERED' as const },
      { id: 'st-1-2', projectId: 'proj-1', name: 'طبقه اول', orderIndex: 2, budgetRial: 4_800_000_000, status: 'CONCRETED' as const },
      { id: 'st-1-3', projectId: 'proj-1', name: 'طبقه دوم', orderIndex: 3, budgetRial: 4_600_000_000, status: 'IN_PROGRESS' as const },
      { id: 'st-1-4', projectId: 'proj-1', name: 'طبقه سوم', orderIndex: 4, budgetRial: 4_600_000_000, status: 'PENDING' as const },
    ],
    createdAt: new Date().toISOString(),
    isDemo: true,
  };
  const p2 = {
    id: 'proj-2',
    code: 'PRJ-02',
    name: 'پروژه تجاری پارک‌وی',
    employerName: 'شرکت ساختمانی افق (نمونه)',
    location: 'بلوار استقلال',
    startDateJalali: `${yr}/02/10`,
    expectedEndDateJalali: `${yr}/08/20`,
    status: 'ACTIVE' as const,
    contractAmountRial: 12_000_000_000,
    retentionPercent: 10,
    scopeDescription: 'قالب‌بندی و بتن‌ریزی فونداسیون و همکف',
    stages: [
      { id: 'st-2-1', projectId: 'proj-2', name: 'فونداسیون', orderIndex: 1, budgetRial: 6_000_000_000, status: 'CONCRETED' as const },
      { id: 'st-2-2', projectId: 'proj-2', name: 'طبقه همکف', orderIndex: 2, budgetRial: 6_000_000_000, status: 'IN_PROGRESS' as const },
    ],
    createdAt: new Date().toISOString(),
    isDemo: true,
  };
  state.projects = [p1, p2];

  // Crews (2 crews, fixed to projects)
  const c1 = {
    id: 'crew-1',
    name: 'اکیپ قالب‌بندی الف',
    leaderName: 'استاد کریمی (نمونه)',
    phone: '09120000001',
    projectId: p1.id,
    operationType: 'قالب‌بندی و بتن‌ریزی سازه',
    contractAmountRial: 7_200_000_000,
    ratePerMeterRial: 4_500_000,
    settlementMethodNote: 'تسویه مرحله‌ای پس از بتن‌ریزی و کسر علی‌الحساب‌ها',
    active: true,
    createdAt: new Date().toISOString(),
  };
  const c2 = {
    id: 'crew-2',
    name: 'اکیپ سازه ب',
    leaderName: 'استاد مرادی (نمونه)',
    phone: '09120000002',
    projectId: p2.id,
    operationType: 'اجرای فونداسیون و سقف',
    contractAmountRial: 5_000_000_000,
    ratePerMeterRial: 4_200_000,
    settlementMethodNote: 'متری — پرداخت به سرگروه اکیپ',
    active: true,
    createdAt: new Date().toISOString(),
  };
  state.crews = [c1, c2];

  // Daily worker
  state.dailyWorkers = [
    {
      id: 'worker-1',
      name: 'حسن رحیمی (نمونه)',
      phone: '09120000003',
      defaultDailyRateRial: 14_000_000,
      active: true,
    },
  ];

  // Helper to post and attach
  const post = (params: Parameters<typeof postJournalEntry>[1]) => {
    const res = postJournalEntry(state, params);
    state = {
      ...state,
      journalEntries: [res.entry, ...state.journalEntries],
      auditLogs: [res.audit, ...state.auditLogs],
      nextEntrySeq: res.nextEntrySeq,
    };
    return res.entry;
  };

  // 1. Partner capital contributions (NOT revenue)
  post({
    dateJalali: `${yr}/01/10`,
    kind: 'PARTNER_CONTRIBUTION',
    description: 'آورده نقدی اولیه مهندس',
    lines: [
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b1.id, debitRial: 2_000_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.PARTNER_CAPITAL, partnerId: 'partner-engineer', debitRial: 0, creditRial: 2_000_000_000 },
    ],
  });
  post({
    dateJalali: `${yr}/01/12`,
    kind: 'PARTNER_CONTRIBUTION',
    description: 'آورده نقدی اولیه شریک مهندس',
    lines: [
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b2.id, debitRial: 1_500_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.PARTNER_CAPITAL, partnerId: 'partner-associate', debitRial: 0, creditRial: 1_500_000_000 },
    ],
  });

  // 2. Contract & Statement with 10% Retention (Asset, NOT lost expense)
  state.contracts = [
    {
      id: 'cnt-1',
      contractNumber: `${yr}-101`,
      dateJalali: `${yr}/01/15`,
      employerName: p1.employerName,
      projectId: p1.id,
      subject: 'اجرای سازه بتنی چهار مرحله',
      amountRial: p1.contractAmountRial,
      durationText: '۸ ماه',
      startDateJalali: `${yr}/01/15`,
      endDateJalali: `${yr}/09/30`,
      paymentTerms: 'پرداخت حدود یک هفته پس از بتن‌ریزی هر مرحله',
      retentionPercent: 10,
      penaltyTerms: 'تعیین‌شده در پیوست قرارداد (قابل تنظیم)',
      description: 'تهیه مصالح بر عهده کارفرما است.',
      createdAt: new Date().toISOString(),
    },
  ];

  const st1Gross = 4_500_000_000;
  const st1Ret = 450_000_000; // 10%
  const st1Net = st1Gross - st1Ret;
  const jeSt1 = post({
    dateJalali: `${yr}/02/05`,
    kind: 'RECEIVABLE_COLLECTION',
    description: 'ثبت صورت‌وضعیت شماره ۱ — فونداسیون ساختمان بهار (۱۰٪ سپرده حسن انجام کار)',
    projectId: p1.id,
    stageId: 'st-1-1',
    lines: [
      { accountCode: ACCOUNT_CODES.ACCOUNTS_RECEIVABLE, debitRial: st1Net, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.RETENTION_RECEIVABLE, debitRial: st1Ret, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.CONTRACT_REVENUE, debitRial: 0, creditRial: st1Gross },
    ],
  });
  state.statements.push({
    id: 'stmt-1',
    statementNumber: 'PS-101',
    projectId: p1.id,
    stageId: 'st-1-1',
    contractId: 'cnt-1',
    dateJalali: `${yr}/02/05`,
    dueDateJalali: `${yr}/02/12`,
    grossAmountRial: st1Gross,
    deductionsRial: 0,
    retentionPercent: 10,
    retentionAmountRial: st1Ret,
    penaltyAmountRial: 0,
    netPayableRial: st1Net,
    receivedAmountRial: st1Net,
    description: 'صورت‌وضعیت اجرای فونداسیون',
    journalEntryId: jeSt1.id,
    createdAt: new Date().toISOString(),
  });
  state.retentions.push({
    id: 'ret-1',
    projectId: p1.id,
    stageId: 'st-1-1',
    statementId: 'stmt-1',
    amountRial: st1Ret,
    collectedAmountRial: 0,
    expectedReleaseJalali: `${yr}/10/01`,
    status: 'HELD',
    createdAt: new Date().toISOString(),
  });

  // Receipt from employer for statement 1
  post({
    dateJalali: `${yr}/02/12`,
    kind: 'EMPLOYER_RECEIPT',
    description: 'دریافت از کارفرما بابت صورت‌وضعیت فونداسیون بهار',
    projectId: p1.id,
    stageId: 'st-1-1',
    lines: [
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b1.id, debitRial: st1Net, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.ACCOUNTS_RECEIVABLE, debitRial: 0, creditRial: st1Net },
    ],
  });

  // 3. Tool Purchase (Capital Asset, NOT operating expense)
  const jeCap = post({
    dateJalali: `${yr}/02/15`,
    kind: 'TOOL_PURCHASE',
    description: 'خرید دستگاه ویبره بنزینی جدید (سرمایه ابزار و ادوات)',
    projectId: p1.id,
    lines: [
      { accountCode: ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT, debitRial: 380_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b1.id, debitRial: 0, creditRial: 380_000_000 },
    ],
  });
  state.capitalAssets.push({
    id: 'cap-1',
    title: 'ویبره بنزینی صنعتی',
    dateJalali: `${yr}/02/15`,
    projectId: p1.id,
    amountRial: 380_000_000,
    paidFromBankId: b1.id,
    vendor: 'تجهیزات کارگاهی مرکزی',
    description: 'خرید ابزار جدید (ثبت سرمایه‌ای)',
    journalEntryId: jeCap.id,
    createdAt: new Date().toISOString(),
  });

  // 4. Crew Advance (Asset — NOT expense yet)
  const jeAdv1 = post({
    dateJalali: `${yr}/02/18`,
    kind: 'CREW_ADVANCE',
    description: 'علی‌الحساب اکیپ قالب‌بندی الف (سرگروه: استاد کریمی)',
    projectId: p1.id,
    stageId: 'st-1-1',
    lines: [
      { accountCode: ACCOUNT_CODES.CREW_ADVANCE, crewId: c1.id, debitRial: 500_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b1.id, debitRial: 0, creditRial: 500_000_000 },
    ],
  });
  state.crewAdvances.push({
    id: 'adv-1',
    crewId: c1.id,
    projectId: p1.id,
    stageId: 'st-1-1',
    bankAccountId: b1.id,
    dateJalali: `${yr}/02/18`,
    amountRial: 500_000_000,
    settledAmountRial: 500_000_000,
    description: 'خرج‌کرد هفتگی اکیپ',
    journalEntryId: jeAdv1.id,
    createdAt: new Date().toISOString(),
  });

  // 5. Crew Work Record (Expense + Payable — NO double counting!)
  const jeWork1 = post({
    dateJalali: `${yr}/02/25`,
    kind: 'CREW_PAYMENT',
    description: 'ثبت کارکرد متری فونداسیون — اکیپ قالب‌بندی الف (۳۵۰ متر مربع)',
    projectId: p1.id,
    stageId: 'st-1-1',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_CREW_LABOR, crewId: c1.id, debitRial: 1_575_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.CREW_PAYABLE, crewId: c1.id, debitRial: 0, creditRial: 1_575_000_000 },
    ],
  });
  state.crewWorkRecords.push({
    id: 'cw-1',
    crewId: c1.id,
    projectId: p1.id,
    stageId: 'st-1-1',
    dateJalali: `${yr}/02/25`,
    description: 'قالب‌بندی و بتن‌ریزی فونداسیون',
    quantityMeter: 350,
    rateRial: 4_500_000,
    grossAmountRial: 1_575_000_000,
    deductionRial: 0,
    netAmountRial: 1_575_000_000,
    journalEntryId: jeWork1.id,
    createdAt: new Date().toISOString(),
  });

  // Settle advance & pay part of crew payable
  post({
    dateJalali: `${yr}/02/28`,
    kind: 'CREW_PAYMENT',
    description: 'تسویه بخشی از دستمزد اکیپ الف با کسر علی‌الحساب ۵۰ میلیون تومانی',
    projectId: p1.id,
    stageId: 'st-1-1',
    lines: [
      { accountCode: ACCOUNT_CODES.CREW_PAYABLE, crewId: c1.id, debitRial: 1_100_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.CREW_ADVANCE, crewId: c1.id, debitRial: 0, creditRial: 500_000_000 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b1.id, debitRial: 0, creditRial: 600_000_000 },
    ],
  });

  // 6. Operating expense: Tool repair (Expense, NOT capital)
  post({
    dateJalali: `${yr}/03/02`,
    kind: 'PROJECT_EXPENSE',
    description: 'تعمیر قیچی هیدرولیک پروژه بهار',
    projectId: p1.id,
    stageId: 'st-1-2',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_REPAIR_HYD_CUTTER, categoryId: 'cat-repair-cutter', debitRial: 65_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b1.id, debitRial: 0, creditRial: 65_000_000 },
    ],
  });

  // 7. Daily worker expense (separate from crews)
  const jeDw = post({
    dateJalali: `${yr}/03/04`,
    kind: 'DAILY_WORKER_PAYMENT',
    description: 'دستمزد ۳ روز کارگر روزمزد حسن رحیمی — پروژه پارک‌وی',
    projectId: p2.id,
    stageId: 'st-2-1',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_DAILY_LABOR, workerId: 'worker-1', categoryId: 'cat-daily-wage', debitRial: 42_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.DAILY_WORKER_PAYABLE, workerId: 'worker-1', debitRial: 0, creditRial: 42_000_000 },
    ],
  });
  state.dailyWages.push({
    id: makeId('dw'),
    workerId: 'worker-1',
    projectId: p2.id,
    stageId: 'st-2-1',
    dateJalali: `${yr}/03/04`,
    unitType: 'DAY',
    units: 3,
    rateRial: 14_000_000,
    totalAmountRial: 42_000_000,
    paidAmountRial: 0,
    description: 'نظافت و آماده‌سازی قالب',
    journalEntryId: jeDw.id,
    paymentJournalEntryIds: [],
    createdAt: new Date().toISOString(),
  });

  // 8. Partner personal payment of project expense
  post({
    dateJalali: `${yr}/03/05`,
    kind: 'PARTNER_EXPENSE_PAYMENT',
    description: 'پرداخت هزینه حمل ابزار از حساب شخصی شریک مهندس',
    projectId: p2.id,
    stageId: 'st-2-1',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_TOOL_TRANSPORT, categoryId: 'cat-tool-transport', debitRial: 48_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.PARTNER_PAYABLE, partnerId: 'partner-associate', debitRial: 0, creditRial: 48_000_000 },
    ],
  });

  // 9. Partner executive wage (independent of profit share & drawing)
  post({
    dateJalali: `${yr}/03/06`,
    kind: 'PARTNER_EXECUTIVE_WAGE',
    description: 'دستمزد واقعی کار اجرایی مهندس در طبقه اول بهار',
    projectId: p1.id,
    stageId: 'st-1-2',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_PARTNER_EXEC_WAGE, partnerId: 'partner-engineer', debitRial: 180_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.PARTNER_PAYABLE, partnerId: 'partner-engineer', debitRial: 0, creditRial: 180_000_000 },
    ],
  });

  // 10. Unforeseen expense (ready for reclassification)
  post({
    dateJalali: `${yr}/03/08`,
    kind: 'PROJECT_EXPENSE',
    description: 'خرید اضطراری لوازم ایمنی و چراغ کارگاهی',
    projectId: p1.id,
    stageId: 'st-1-2',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_UNFORESEEN, categoryId: 'cat-unforeseen', debitRial: 35_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: b1.id, debitRial: 0, creditRial: 35_000_000 },
    ],
  });

  return state;
}
