import assert from 'node:assert/strict';
import { ACCOUNT_CODES } from './chartOfAccounts';
import {
  checkDuplicateReceipt,
  computeBalanceSheet,
  computeCrewSummary,
  computeDashboardSummary,
  computePartnerSummary,
  computeTrialBalance,
  createEmptyState,
  postJournalEntry,
  reclassifyExpenseEntry,
  reverseJournalEntry,
} from './engine';
import { computePercentRial, parseRialInput, rialToTomanTrunc } from '../utils/money';
import { gregorianToJalali } from '../utils/jalali';

function runTests() {
  let state = createEmptyState();
  state.bankAccounts.push(
    {
      id: 'b1',
      bankName: 'رسالت',
      ownerName: 'مهندس',
      accountNumber: '111122223333',
      openingBalanceRial: 0,
      active: true,
      createdAt: '',
    },
    {
      id: 'b2',
      bankName: 'ملت',
      ownerName: 'شریک',
      accountNumber: '444455556666',
      openingBalanceRial: 0,
      active: true,
      createdAt: '',
    }
  );
  state.crews.push({
    id: 'c1',
    name: 'اکیپ الف',
    leaderName: 'سرگروه',
    phone: '',
    projectId: 'p1',
    operationType: 'قالب‌بندی',
    contractAmountRial: 1_000_000_000,
    ratePerMeterRial: 4_000_000,
    settlementMethodNote: '',
    active: true,
    createdAt: '',
  });

  const post = (p: Parameters<typeof postJournalEntry>[1]) => {
    const res = postJournalEntry(state, p);
    state = {
      ...state,
      journalEntries: [res.entry, ...state.journalEntries],
      auditLogs: [res.audit, ...state.auditLogs],
      nextEntrySeq: res.nextEntrySeq,
    };
    return res.entry;
  };

  // 1. Money math: exact integer Rial/Toman conversions
  assert.equal(parseRialInput('۱٬۲۵۰٬۰۰۰', 'IRT'), 12_500_000);
  assert.equal(rialToTomanTrunc(12_500_000), 1_250_000);
  assert.equal(computePercentRial(4_500_000_000, 10), 450_000_000);

  // 2. Jalali calendar accuracy check (2024-03-20 = 1403/01/01)
  const [jy, jm, jd] = gregorianToJalali(2024, 3, 20);
  assert.deepEqual([jy, jm, jd], [1403, 1, 1]);

  // 3. Reject unbalanced entry
  assert.throws(() => {
    postJournalEntry(state, {
      dateJalali: '1405/01/10',
      kind: 'PROJECT_EXPENSE',
      description: 'نامتراز',
      lines: [
        { accountCode: ACCOUNT_CODES.EXP_MISC, debitRial: 100_000, creditRial: 0 },
        { accountCode: ACCOUNT_CODES.BANK_AND_CASH, debitRial: 0, creditRial: 90_000 },
      ],
    });
  });

  // 4. Partner capital contribution is NOT revenue
  post({
    dateJalali: '1405/01/10',
    kind: 'PARTNER_CONTRIBUTION',
    description: 'آورده مهندس',
    lines: [
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b1', debitRial: 1_000_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.PARTNER_CAPITAL, partnerId: 'partner-engineer', debitRial: 0, creditRial: 1_000_000_000 },
    ],
  });
  assert.equal(computeDashboardSummary(state).contractRevenueRial, 0);

  // 5. Inter-bank transfer is NOT income or expense
  post({
    dateJalali: '1405/01/11',
    kind: 'BANK_TRANSFER',
    description: 'انتقال بین بانکی',
    lines: [
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b2', debitRial: 200_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b1', debitRial: 0, creditRial: 200_000_000 },
    ],
  });
  assert.equal(computeDashboardSummary(state).operatingExpensesRial, 0);
  assert.equal(computeDashboardSummary(state).contractRevenueRial, 0);
  assert.equal(computeDashboardSummary(state).totalBankBalanceRial, 1_000_000_000);

  // 6. Progress statement with 10% retention = Receivable Asset, NOT lost expense
  post({
    dateJalali: '1405/01/12',
    kind: 'RECEIVABLE_COLLECTION',
    description: 'صورت‌وضعیت ۱',
    projectId: 'p1',
    lines: [
      { accountCode: ACCOUNT_CODES.ACCOUNTS_RECEIVABLE, debitRial: 900_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.RETENTION_RECEIVABLE, debitRial: 100_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.CONTRACT_REVENUE, debitRial: 0, creditRial: 1_000_000_000 },
    ],
  });
  assert.equal(computeDashboardSummary(state).retentionHeldRial, 100_000_000);
  assert.equal(computeDashboardSummary(state).operatingExpensesRial, 0);
  assert.equal(computeDashboardSummary(state).contractRevenueRial, 1_000_000_000);

  // 7. Crew advance & work record — NO double counting!
  post({
    dateJalali: '1405/01/14',
    kind: 'CREW_ADVANCE',
    description: 'علی‌الحساب',
    projectId: 'p1',
    lines: [
      { accountCode: ACCOUNT_CODES.CREW_ADVANCE, crewId: 'c1', debitRial: 300_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b1', debitRial: 0, creditRial: 300_000_000 },
    ],
  });
  assert.equal(computeDashboardSummary(state).operatingExpensesRial, 0); // Advance is asset!
  assert.equal(computeCrewSummary(state, 'c1').outstandingAdvanceRial, 300_000_000);

  post({
    dateJalali: '1405/01/20',
    kind: 'CREW_PAYMENT',
    description: 'کارکرد متری',
    projectId: 'p1',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_CREW_LABOR, crewId: 'c1', debitRial: 500_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.CREW_PAYABLE, crewId: 'c1', debitRial: 0, creditRial: 500_000_000 },
    ],
  });
  state.crewWorkRecords.push({
    id: 'w1',
    crewId: 'c1',
    projectId: 'p1',
    dateJalali: '1405/01/20',
    description: 'قالب‌بندی',
    quantityMeter: 125,
    rateRial: 4_000_000,
    grossAmountRial: 500_000_000,
    deductionRial: 0,
    netAmountRial: 500_000_000,
    journalEntryId: 'je-w1',
    createdAt: '',
  });
  // Settle advance against payable + pay remaining 200M
  post({
    dateJalali: '1405/01/22',
    kind: 'CREW_PAYMENT',
    description: 'تسویه اکیپ با کسر علی‌الحساب',
    projectId: 'p1',
    lines: [
      { accountCode: ACCOUNT_CODES.CREW_PAYABLE, crewId: 'c1', debitRial: 500_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.CREW_ADVANCE, crewId: 'c1', debitRial: 0, creditRial: 300_000_000 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b1', debitRial: 0, creditRial: 200_000_000 },
    ],
  });
  const crewSum = computeCrewSummary(state, 'c1');
  assert.equal(crewSum.outstandingAdvanceRial, 0);
  assert.equal(crewSum.remainingDebtToCrewRial, 0);
  assert.equal(computeDashboardSummary(state).operatingExpensesRial, 500_000_000); // NOT 800M!

  // 8. Tool purchase (Capital Asset) vs Tool repair (Expense)
  post({
    dateJalali: '1405/01/23',
    kind: 'TOOL_PURCHASE',
    description: 'خرید دریل و ویبره',
    lines: [
      { accountCode: ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT, debitRial: 150_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b1', debitRial: 0, creditRial: 150_000_000 },
    ],
  });
  assert.equal(computeDashboardSummary(state).capitalToolsRial, 150_000_000);
  assert.equal(computeDashboardSummary(state).operatingExpensesRial, 500_000_000); // Capital NOT in expense!

  // 9. Partner drawing NOT expense; Partner personal expense payment creates payable; Partner executive wage separate
  post({
    dateJalali: '1405/01/24',
    kind: 'PARTNER_DRAWING',
    description: 'برداشت شخصی مهندس',
    lines: [
      { accountCode: ACCOUNT_CODES.PARTNER_DRAWING, partnerId: 'partner-engineer', debitRial: 50_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b1', debitRial: 0, creditRial: 50_000_000 },
    ],
  });
  post({
    dateJalali: '1405/01/25',
    kind: 'PARTNER_EXPENSE_PAYMENT',
    description: 'پرداخت تعمیر ویبره از حساب شخصی شریک',
    projectId: 'p1',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_REPAIR_GAS_VIBRATOR, debitRial: 30_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.PARTNER_PAYABLE, partnerId: 'partner-associate', debitRial: 0, creditRial: 30_000_000 },
    ],
  });
  post({
    dateJalali: '1405/01/26',
    kind: 'PARTNER_EXECUTIVE_WAGE',
    description: 'دستمزد اجرایی مهندس',
    projectId: 'p1',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_PARTNER_EXEC_WAGE, partnerId: 'partner-engineer', debitRial: 70_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.PARTNER_PAYABLE, partnerId: 'partner-engineer', debitRial: 0, creditRial: 70_000_000 },
    ],
  });

  const pEng = computePartnerSummary(state, 'partner-engineer');
  assert.equal(pEng.drawingsRial, 50_000_000);
  assert.equal(pEng.executiveWageEarnedRial, 70_000_000);
  assert.equal(pEng.debtToPartnerRial, 70_000_000);
  const pAssoc = computePartnerSummary(state, 'partner-associate');
  assert.equal(pAssoc.expensesPaidPersonallyRial, 30_000_000);
  assert.equal(pAssoc.debtToPartnerRial, 30_000_000);
  assert.equal(computeDashboardSummary(state).operatingExpensesRial, 600_000_000); // 500 + 30 + 70
  assert.equal(computeDashboardSummary(state).netProfitRial, 400_000_000); // 1000 - 600

  // 10. Unforeseen expense & reclassification preserving original
  const unf = post({
    dateJalali: '1405/01/27',
    kind: 'PROJECT_EXPENSE',
    description: 'هزینه پیش‌بینی‌نشده',
    projectId: 'p1',
    lines: [
      { accountCode: ACCOUNT_CODES.EXP_UNFORESEEN, categoryId: 'cat-unforeseen', debitRial: 20_000_000, creditRial: 0 },
      { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: 'b1', debitRial: 0, creditRial: 20_000_000 },
    ],
  });
  state = reclassifyExpenseEntry(state, unf.id, 'cat-tool-transport', 'کرایه نیسان بود');
  const tbAfterReclass = computeTrialBalance(state);
  assert.equal(tbAfterReclass.isBalanced, true);
  assert.equal(tbAfterReclass.rows.find((r) => r.code === ACCOUNT_CODES.EXP_UNFORESEEN)?.netBalance, 0);
  assert.equal(tbAfterReclass.rows.find((r) => r.code === ACCOUNT_CODES.EXP_TOOL_TRANSPORT)?.netBalance, 20_000_000);

  // 11. Reversal entry immutability (never deletes original)
  const countBefore = state.journalEntries.length;
  state = reverseJournalEntry(state, unf.id, 'ثبت اشتباه');
  assert.equal(state.journalEntries.length, countBefore + 1);
  assert.equal(state.journalEntries.find((e) => e.id === unf.id)?.status, 'REVERSED');
  assert.equal(computeBalanceSheet(state).isBalanced, true);

  // 12. Duplicate receipt detection
  state.receipts.push({
    id: 'rec-1',
    trackingNumber: '123456',
    referenceNumber: '998877',
    amountRial: 50_000_000,
    dateJalali: '1405/01/20',
    timeText: '14:30',
    items: [],
    journalEntryId: 'je-1',
    createdAt: '',
  });
  const dup = checkDuplicateReceipt(state, {
    trackingNumber: '123456',
    amountRial: 50_000_000,
    dateJalali: '1405/01/20',
  });
  assert.equal(dup.isLikelyDuplicate, true);
  assert.ok(dup.reasons.length >= 1);

  console.log('ALL CIVILLEDGER AI ACCOUNTING TESTS PASSED ✓');
}

runTests();
