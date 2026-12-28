import React, { useMemo, useState } from 'react';
import { ArrowLeftRight, Plus, RotateCcw } from 'lucide-react';
import type { AppState, BankAccount, JournalEntry } from '../types/ledger';
import { ACCOUNT_CODES } from '../accounting/chartOfAccounts';
import {
  computeBalanceSheet,
  computeBankBalances,
  computePartnerSummary,
  computeTrialBalance,
  makeId,
  postJournalEntry,
  reclassifyExpenseEntry,
  reverseJournalEntry,
} from '../accounting/engine';
import { formatJalaliDisplay, getTodayJalali, normalizeJalaliDate, toPersianDigits } from '../utils/jalali';
import { formatMoney, maskBankNumber, maskCardNumber, parseRialInput } from '../utils/money';
import {
  ConfirmModal,
  EmptyState,
  FieldLabel,
  MetaRow,
  MoneyTextField,
  PageHeader,
  SectionCard,
  TRANSACTION_KIND_LABELS,
  btnPrimary,
  btnSecondary,
  inputClass,
} from './ui/Primitives';

export const FinanceCoreView: React.FC<{
  state: AppState;
  section: 'banks' | 'partners' | 'capital' | 'journal';
  onUpdateState: (updater: (prev: AppState) => AppState) => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}> = ({ state, section, onUpdateState, onNotify }) => {
  const unit = state.settings.displayUnit;

  // Bank form
  const [bName, setBName] = useState('');
  const [bOwner, setBOwner] = useState('');
  const [bPartnerId, setBPartnerId] = useState('');
  const [bAccNum, setBAccNum] = useState('');
  const [bCardNum, setBCardNum] = useState('');
  const [bOpenBal, setBOpenBal] = useState('');

  // Bank Transfer
  const [trFrom, setTrFrom] = useState(state.bankAccounts[0]?.id ?? '');
  const [trTo, setTrTo] = useState(state.bankAccounts[1]?.id ?? '');
  const [trAmt, setTrAmt] = useState('');
  const [trDate, setTrDate] = useState(getTodayJalali());
  const [trDesc, setTrDesc] = useState('');

  // Partner op
  const [ptId, setPtId] = useState(state.partners[0]?.id ?? '');
  const [ptOp, setPtOp] = useState<'CONTRIBUTION' | 'DRAWING' | 'EXEC_WAGE' | 'EXPENSE_PERSONAL'>('CONTRIBUTION');
  const [ptAmt, setPtAmt] = useState('');
  const [ptBankId, setPtBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [ptProjId, setPtProjId] = useState(state.projects[0]?.id ?? '');
  const [ptDate, setPtDate] = useState(getTodayJalali());
  const [ptDesc, setPtDesc] = useState('');

  // Capital tool purchase
  const [capTitle, setCapTitle] = useState('');
  const [capVendor, setCapVendor] = useState('');
  const [capAmt, setCapAmt] = useState('');
  const [capBankId, setCapBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [capDate, setCapDate] = useState(getTodayJalali());
  const [capDesc, setCapDesc] = useState('');

  // Journal sub-tabs
  const [jTab, setJTab] = useState<'entries' | 'trial' | 'balance' | 'coa' | 'audit'>('entries');
  const [reverseTarget, setReverseTarget] = useState<JournalEntry | null>(null);
  const [reclassTarget, setReclassTarget] = useState<JournalEntry | null>(null);
  const [reclassCatId, setReclassCatId] = useState('cat-misc');

  const bankBalances = useMemo(() => computeBankBalances(state), [state]);
  const tb = useMemo(() => computeTrialBalance(state), [state]);
  const bs = useMemo(() => computeBalanceSheet(state), [state]);

  const handleAddBank = (e: React.FormEvent) => {
    e.preventDefault();
    if (!bName.trim() || !bOwner.trim()) {
      onNotify('نام بانک و نام صاحب حساب الزامی است.', 'error');
      return;
    }
    try {
      const acc: BankAccount = {
        id: makeId('bank'),
        bankName: bName.trim(),
        ownerName: bOwner.trim(),
        partnerId: bPartnerId || undefined,
        accountNumber: bAccNum.trim(),
        cardNumber: bCardNum.trim() || undefined,
        openingBalanceRial: parseRialInput(bOpenBal || '0', unit),
        active: true,
        createdAt: new Date().toISOString(),
      };
      onUpdateState((prev) => ({ ...prev, bankAccounts: [...prev.bankAccounts, acc] }));
      setBName('');
      setBOwner('');
      setBAccNum('');
      setBCardNum('');
      setBOpenBal('');
      onNotify('حساب بانکی جدید ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا', 'error');
    }
  };

  const handleTransfer = (e: React.FormEvent) => {
    e.preventDefault();
    if (!trFrom || !trTo || trFrom === trTo) {
      onNotify('حساب مبدأ و مقصد باید متفاوت و معتبر باشند.', 'error');
      return;
    }
    try {
      const amt = parseRialInput(trAmt, unit);
      if (amt <= 0) {
        onNotify('مبلغ انتقال باید مثبت باشد.', 'error');
        return;
      }
      const fromBank = state.bankAccounts.find((b) => b.id === trFrom);
      const toBank = state.bankAccounts.find((b) => b.id === trTo);
      onUpdateState((prev) => {
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(trDate),
          kind: 'BANK_TRANSFER',
          description: `انتقال وجه از ${fromBank?.bankName} به ${toBank?.bankName}${trDesc ? ` — ${trDesc}` : ''}`,
          lines: [
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: trTo, debitRial: amt, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: trFrom, debitRial: 0, creditRial: amt },
          ],
        });
        return {
          ...prev,
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setTrAmt('');
      setTrDesc('');
      onNotify('انتقال بین حساب‌های بانکی انجام شد (درآمد یا هزینه محسوب نشد).');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا', 'error');
    }
  };

  const handlePartnerOp = (e: React.FormEvent) => {
    e.preventDefault();
    const partner = state.partners.find((p) => p.id === ptId);
    if (!partner) return;
    try {
      const amt = parseRialInput(ptAmt, unit);
      if (amt <= 0) {
        onNotify('مبلغ باید مثبت باشد.', 'error');
        return;
      }
      const bank = state.bankAccounts.find((b) => b.id === ptBankId);
      if ((ptOp === 'CONTRIBUTION' || ptOp === 'DRAWING') && !bank) {
        onNotify('حساب بانکی را انتخاب کنید.', 'error');
        return;
      }

      onUpdateState((prev) => {
        const dateJalali = normalizeJalaliDate(ptDate);
        const lines =
          ptOp === 'CONTRIBUTION'
            ? [
                { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank!.id, debitRial: amt, creditRial: 0 },
                { accountCode: ACCOUNT_CODES.PARTNER_CAPITAL, partnerId: partner.id, debitRial: 0, creditRial: amt },
              ]
            : ptOp === 'DRAWING'
            ? [
                { accountCode: ACCOUNT_CODES.PARTNER_DRAWING, partnerId: partner.id, debitRial: amt, creditRial: 0 },
                { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank!.id, debitRial: 0, creditRial: amt },
              ]
            : ptOp === 'EXEC_WAGE'
            ? [
                { accountCode: ACCOUNT_CODES.EXP_PARTNER_EXEC_WAGE, partnerId: partner.id, debitRial: amt, creditRial: 0 },
                { accountCode: ACCOUNT_CODES.PARTNER_PAYABLE, partnerId: partner.id, debitRial: 0, creditRial: amt },
              ]
            : [
                { accountCode: ACCOUNT_CODES.EXP_MISC, debitRial: amt, creditRial: 0 },
                { accountCode: ACCOUNT_CODES.PARTNER_PAYABLE, partnerId: partner.id, debitRial: 0, creditRial: amt },
              ];

        const kind =
          ptOp === 'CONTRIBUTION'
            ? 'PARTNER_CONTRIBUTION'
            : ptOp === 'DRAWING'
            ? 'PARTNER_DRAWING'
            : ptOp === 'EXEC_WAGE'
            ? 'PARTNER_EXECUTIVE_WAGE'
            : 'PARTNER_EXPENSE_PAYMENT';

        const posted = postJournalEntry(prev, {
          dateJalali,
          kind,
          description: `${TRANSACTION_KIND_LABELS[kind]} — ${partner.name}${ptDesc ? ` (${ptDesc})` : ''}`,
          projectId: ptOp === 'EXEC_WAGE' || ptOp === 'EXPENSE_PERSONAL' ? ptProjId || undefined : undefined,
          lines,
        });
        return {
          ...prev,
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setPtAmt('');
      setPtDesc('');
      onNotify('عملیات حساب جاری شریک با تفکیک دقیق ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا', 'error');
    }
  };

  const handleAddCapitalTool = (e: React.FormEvent) => {
    e.preventDefault();
    const bank = state.bankAccounts.find((b) => b.id === capBankId);
    if (!capTitle.trim() || !bank) {
      onNotify('نام ابزار و حساب بانکی پرداخت‌کننده الزامی هستند.', 'error');
      return;
    }
    try {
      const amt = parseRialInput(capAmt, unit);
      if (amt <= 0) {
        onNotify('مبلغ خرید باید مثبت باشد.', 'error');
        return;
      }
      onUpdateState((prev) => {
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(capDate),
          kind: 'TOOL_PURCHASE',
          description: `خرید ابزار جدید (سرمایه): ${capTitle.trim()}${capVendor ? ` — ${capVendor}` : ''}`,
          lines: [
            { accountCode: ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT, debitRial: amt, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: amt },
          ],
        });
        return {
          ...prev,
          capitalAssets: [
            {
              id: makeId('cap'),
              title: capTitle.trim(),
              dateJalali: normalizeJalaliDate(capDate),
              amountRial: amt,
              paidFromBankId: bank.id,
              vendor: capVendor.trim(),
              description: capDesc.trim(),
              journalEntryId: posted.entry.id,
              createdAt: new Date().toISOString(),
            },
            ...prev.capitalAssets,
          ],
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setCapTitle('');
      setCapVendor('');
      setCapAmt('');
      setCapDesc('');
      onNotify('خرید ابزار در حساب «سرمایه ابزار و ادوات» ثبت شد (نه هزینه جاری).');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا', 'error');
    }
  };

  if (section === 'banks') {
    return (
      <div>
        <PageHeader
          title="حساب‌های بانکی و انتقال وجه"
          subtitle="شماره حساب و کارت در نمایش عمومی ماسک می‌شوند. انتقال بین حساب‌های مجموعه درآمد یا هزینه محسوب نمی‌شود."
        />

        {state.bankAccounts.length > 0 && (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 mb-6">
            {state.bankAccounts.map((b) => {
              const bal = bankBalances.find((x) => x.bankId === b.id);
              return (
                <div key={b.id} className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
                  <div className="flex items-start justify-between">
                    <div>
                      <div className="text-sm font-bold">{b.bankName}</div>
                      <div className="text-xs text-slate-500">{b.ownerName}</div>
                    </div>
                    <span className="text-[11px] text-slate-500">{b.active ? 'فعال' : 'غیرفعال'}</span>
                  </div>
                  <div className="mt-3 text-lg font-bold tabular-nums text-[#0F3D5E] dark:text-sky-400">
                    {formatMoney(bal?.currentBalanceRial ?? b.openingBalanceRial, unit)}
                  </div>
                  <div className="mt-2 pt-2 border-t border-slate-100 dark:border-slate-800 text-[11px] text-slate-500 font-mono-num space-y-0.5 text-right">
                    <div>حساب: {maskBankNumber(b.accountNumber, state.settings.maskBankNumbers)}</div>
                    {b.cardNumber && <div>کارت: {maskCardNumber(b.cardNumber, state.settings.maskBankNumbers)}</div>}
                  </div>
                </div>
              );
            })}
          </div>
        )}

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <SectionCard title="تعریف حساب بانکی جدید">
            <form onSubmit={handleAddBank} className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <FieldLabel label="نام بانک" required><input type="text" value={bName} onChange={(e) => setBName(e.target.value)} placeholder="مثلاً قرض‌الحسنه رسالت" className={inputClass} required /></FieldLabel>
              <FieldLabel label="صاحب حساب" required><input type="text" value={bOwner} onChange={(e) => setBOwner(e.target.value)} className={inputClass} required /></FieldLabel>
              <FieldLabel label="متعلق به شریک"><select value={bPartnerId} onChange={(e) => setBPartnerId(e.target.value)} className={inputClass}><option value="">مشترک / نامشخص</option>{state.partners.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></FieldLabel>
              <FieldLabel label={`موجودی اولیه (${unit === 'IRT' ? 'تومان' : 'ریال'})`}><MoneyTextField value={bOpenBal} onChange={setBOpenBal} unit={unit} placeholder="۰" /></FieldLabel>
              <FieldLabel label="شماره حساب"><input type="text" dir="ltr" value={bAccNum} onChange={(e) => setBAccNum(e.target.value)} className={`${inputClass} font-mono-num text-right`} /></FieldLabel>
              <FieldLabel label="شماره کارت (اختیاری)"><input type="text" dir="ltr" value={bCardNum} onChange={(e) => setBCardNum(e.target.value)} className={`${inputClass} font-mono-num text-right`} /></FieldLabel>
              <div className="sm:col-span-2 flex justify-end"><button type="submit" className={btnPrimary}><Plus className="w-4 h-4" />افزودن حساب</button></div>
            </form>
          </SectionCard>

          <SectionCard title="انتقال بین حساب‌های بانکی مجموعه" subtitle="خنثی از نظر سود و زیان">
            <form onSubmit={handleTransfer} className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <FieldLabel label="حساب مبدأ" required><select value={trFrom} onChange={(e) => setTrFrom(e.target.value)} className={inputClass}><option value="">انتخاب…</option>{state.bankAccounts.map((b) => <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>)}</select></FieldLabel>
              <FieldLabel label="حساب مقصد" required><select value={trTo} onChange={(e) => setTrTo(e.target.value)} className={inputClass}><option value="">انتخاب…</option>{state.bankAccounts.map((b) => <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>)}</select></FieldLabel>
              <FieldLabel label="مبلغ انتقال" required><MoneyTextField value={trAmt} onChange={setTrAmt} unit={unit} required /></FieldLabel>
              <FieldLabel label="تاریخ"><input type="text" dir="ltr" value={trDate} onChange={(e) => setTrDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} /></FieldLabel>
              <div className="sm:col-span-2"><FieldLabel label="توضیحات"><input type="text" value={trDesc} onChange={(e) => setTrDesc(e.target.value)} className={inputClass} /></FieldLabel></div>
              <div className="sm:col-span-2 flex justify-end"><button type="submit" className={btnSecondary}><ArrowLeftRight className="w-4 h-4" />ثبت انتقال</button></div>
            </form>
          </SectionCard>
        </div>
      </div>
    );
  }

  if (section === 'partners') {
    return (
      <div>
        <PageHeader
          title="حساب جاری شرکا"
          subtitle="تفکیک دقیق آورده نقدی، پرداخت شخصی هزینه پروژه، برداشت شخصی، دستمزد واقعی کار اجرایی و سهم سود"
        />

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4 mb-6">
          {state.partners.map((p) => {
            const s = computePartnerSummary(state, p.id);
            return (
              <SectionCard
                key={p.id}
                title={p.name}
                subtitle={`سهم سود تنظیمی: ${toPersianDigits(p.ownershipSharePercent)}٪ (مستقل از دستمزد اجرایی)`}
              >
                <div className="grid grid-cols-2 gap-3 text-xs">
                  <div><span className="text-slate-500 block">آورده نقدی</span><span className="font-bold tabular-nums">{formatMoney(s.capitalContributedRial, unit)}</span></div>
                  <div><span className="text-slate-500 block">پرداخت هزینه از حساب شخصی</span><span className="font-bold tabular-nums">{formatMoney(s.expensesPaidPersonallyRial, unit)}</span></div>
                  <div><span className="text-slate-500 block">برداشت شخصی (غیرهزینه)</span><span className="font-bold tabular-nums text-amber-700 dark:text-amber-400">{formatMoney(s.drawingsRial, unit)}</span></div>
                  <div><span className="text-slate-500 block">دستمزد واقعی کار اجرایی</span><span className="font-bold tabular-nums text-[#0F3D5E] dark:text-sky-400">{formatMoney(s.executiveWageEarnedRial, unit)}</span></div>
                  <div><span className="text-slate-500 block">بدهی مجموعه به شریک</span><span className="font-bold tabular-nums text-red-700 dark:text-red-400">{formatMoney(s.debtToPartnerRial, unit)}</span></div>
                  <div><span className="text-slate-500 block">سهم سود برآوردی (مستقل)</span><span className="font-bold tabular-nums text-emerald-700 dark:text-emerald-400">{formatMoney(s.profitShareEstimatedRial, unit, { signed: true })}</span></div>
                </div>
              </SectionCard>
            );
          })}
        </div>

        <SectionCard title="ثبت تراکنش شریک">
          <form onSubmit={handlePartnerOp} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <FieldLabel label="شریک"><select value={ptId} onChange={(e) => setPtId(e.target.value)} className={inputClass}>{state.partners.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></FieldLabel>
            <FieldLabel label="نوع عملیات">
              <select value={ptOp} onChange={(e) => setPtOp(e.target.value as typeof ptOp)} className={inputClass}>
                <option value="CONTRIBUTION">آورده نقدی شریک (درآمد نیست)</option>
                <option value="EXPENSE_PERSONAL">پرداخت هزینه پروژه از حساب شخصی</option>
                <option value="DRAWING">برداشت شخصی شریک (هزینه پروژه نیست)</option>
                <option value="EXEC_WAGE">دستمزد واقعی کار اجرایی شریک</option>
              </select>
            </FieldLabel>
            <FieldLabel label={`مبلغ (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required><MoneyTextField value={ptAmt} onChange={setPtAmt} unit={unit} required /></FieldLabel>
            {(ptOp === 'CONTRIBUTION' || ptOp === 'DRAWING') && (
              <FieldLabel label="حساب بانکی مجموعه"><select value={ptBankId} onChange={(e) => setPtBankId(e.target.value)} className={inputClass}>{state.bankAccounts.map((b) => <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>)}</select></FieldLabel>
            )}
            {(ptOp === 'EXEC_WAGE' || ptOp === 'EXPENSE_PERSONAL') && (
              <FieldLabel label="پروژه مرتبط"><select value={ptProjId} onChange={(e) => setPtProjId(e.target.value)} className={inputClass}><option value="">عمومی</option>{state.projects.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></FieldLabel>
            )}
            <FieldLabel label="تاریخ"><input type="text" dir="ltr" value={ptDate} onChange={(e) => setPtDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} /></FieldLabel>
            <FieldLabel label="توضیحات"><input type="text" value={ptDesc} onChange={(e) => setPtDesc(e.target.value)} className={inputClass} /></FieldLabel>
            <div className="sm:col-span-2 lg:col-span-3 flex justify-end"><button type="submit" className={btnPrimary}>ثبت در حساب جاری شریک</button></div>
          </form>
        </SectionCard>
      </div>
    );
  }

  if (section === 'capital') {
    const totalCapital = state.capitalAssets.reduce((s, c) => s + c.amountRial, 0);
    return (
      <div>
        <PageHeader
          title="سرمایه ابزار و ادوات"
          subtitle="خرید ابزار جدید (قالب، دریل، قیچی هیدرولیک، ویبره) فقط در حساب سرمایه‌ای ثبت می‌شود؛ تعمیر ابزار هزینه جاری است."
        />
        <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4 mb-5 max-w-sm">
          <div className="text-xs text-slate-500">جمع سرمایه ابزار و ادوات ثبت‌شده</div>
          <div className="mt-1 text-xl font-bold tabular-nums text-[#0F3D5E] dark:text-sky-400">
            {formatMoney(totalCapital, unit)}
          </div>
        </div>
        <SectionCard title="ثبت خرید ابزار جدید (سرمایه‌ای)" className="mb-5">
          <form onSubmit={handleAddCapitalTool} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <FieldLabel label="عنوان ابزار" required><input type="text" value={capTitle} onChange={(e) => setCapTitle(e.target.value)} placeholder="مثلاً ویبره برقی" className={inputClass} required /></FieldLabel>
            <FieldLabel label="مبلغ خرید" required><MoneyTextField value={capAmt} onChange={setCapAmt} unit={unit} required /></FieldLabel>
            <FieldLabel label="حساب بانکی پرداخت‌کننده" required><select value={capBankId} onChange={(e) => setCapBankId(e.target.value)} className={inputClass} required><option value="">انتخاب…</option>{state.bankAccounts.map((b) => <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>)}</select></FieldLabel>
            <FieldLabel label="فروشنده"><input type="text" value={capVendor} onChange={(e) => setCapVendor(e.target.value)} className={inputClass} /></FieldLabel>
            <FieldLabel label="تاریخ خرید"><input type="text" dir="ltr" value={capDate} onChange={(e) => setCapDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} /></FieldLabel>
            <FieldLabel label="توضیحات"><input type="text" value={capDesc} onChange={(e) => setCapDesc(e.target.value)} className={inputClass} /></FieldLabel>
            <div className="sm:col-span-2 lg:col-span-3 flex justify-end"><button type="submit" className={btnPrimary}>ثبت در سرمایه ابزار</button></div>
          </form>
        </SectionCard>
        <SectionCard title="سوابق خرید ابزار سرمایه‌ای">
          {state.capitalAssets.length === 0 ? (
            <EmptyState title="خرید سرمایه‌ای ثبت نشده است" description="خرید ابزار جدید در اینجا و تعمیر ابزار در بخش ثبت هزینه نگهداری می‌شوند." />
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {state.capitalAssets.map((c) => (
                <div key={c.id} className="py-2.5 flex items-center justify-between gap-2 text-sm">
                  <div>
                    <div className="font-medium">{c.title}</div>
                    <MetaRow items={[formatJalaliDisplay(c.dateJalali), c.vendor, c.description]} />
                  </div>
                  <span className="font-bold tabular-nums">{formatMoney(c.amountRial, unit)}</span>
                </div>
              ))}
            </div>
          )}
        </SectionCard>
      </div>
    );
  }

  // Double-entry Accounting section
  return (
    <div>
      <PageHeader
        title="اسناد حسابداری و دفاتر دوطرفه"
        subtitle="اسناد قطعی هرگز فیزیکی حذف نمی‌شوند؛ اصلاح فقط با سند برگشتی یا اصلاح طبقه‌بندی با حفظ تاریخچه انجام می‌شود."
      />

      <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-200/70 dark:bg-slate-800 rounded-lg w-fit mb-5">
        {(
          [
            ['entries', 'اسناد حسابداری'],
            ['trial', 'تراز آزمایشی'],
            ['balance', 'ترازنامه'],
            ['coa', 'کدینگ حساب‌ها'],
            ['audit', 'تاریخچه تغییرات'],
          ] as const
        ).map(([k, lbl]) => (
          <button
            key={k}
            type="button"
            onClick={() => setJTab(k)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md cursor-pointer whitespace-nowrap ${
              jTab === k ? 'bg-white dark:bg-slate-900 shadow-sm text-slate-900 dark:text-slate-100' : 'text-slate-600 dark:text-slate-400'
            }`}
          >
            {lbl}
          </button>
        ))}
      </div>

      {jTab === 'entries' && (
        <SectionCard title={`دفتر روزنامه (${toPersianDigits(state.journalEntries.length)} سند)`}>
          {state.journalEntries.length === 0 ? (
            <EmptyState title="سندی ثبت نشده است" description="با ثبت هزینه، دریافت، صورت‌وضعیت یا رسیدخوان هوشمند، اسناد دوطرفه تراز اینجا ایجاد می‌شوند." />
          ) : (
            <div className="space-y-3">
              {state.journalEntries.map((je) => {
                const hasUnforeseen = je.lines.some((l) => l.debitRial > 0 && l.accountCode === ACCOUNT_CODES.EXP_UNFORESEEN);
                return (
                  <div key={je.id} className="border border-slate-200 dark:border-slate-800 rounded-lg p-3.5">
                    <div className="flex flex-wrap items-start justify-between gap-2 mb-2">
                      <div>
                        <div className="text-sm font-semibold">{je.description}</div>
                        <MetaRow
                          items={[
                            je.entryNumber,
                            formatJalaliDisplay(je.dateJalali),
                            TRANSACTION_KIND_LABELS[je.kind],
                            je.status === 'REVERSED' ? 'برگشت‌خورده (بایگانی)' : 'قطعی و تراز',
                          ]}
                        />
                      </div>
                      <div className="flex items-center gap-2 shrink-0">
                        {hasUnforeseen && je.status === 'POSTED' && (
                          <button type="button" onClick={() => setReclassTarget(je)} className="text-xs text-amber-700 dark:text-amber-400 hover:underline cursor-pointer">
                            اصلاح دسته‌بندی
                          </button>
                        )}
                        {je.status === 'POSTED' && je.kind !== 'REVERSAL_ENTRY' && (
                          <button type="button" onClick={() => setReverseTarget(je)} className="inline-flex items-center gap-1 text-xs text-red-700 dark:text-red-400 hover:underline cursor-pointer">
                            <RotateCcw className="w-3.5 h-3.5" />سند برگشت
                          </button>
                        )}
                      </div>
                    </div>
                    <div className="overflow-x-auto">
                      <table className="w-full text-xs">
                        <thead>
                          <tr className="border-b border-slate-100 dark:border-slate-800 text-slate-500">
                            <th className="py-1.5 text-right">حساب</th>
                            <th className="py-1.5 text-left">بدهکار</th>
                            <th className="py-1.5 text-left">بستانکار</th>
                          </tr>
                        </thead>
                        <tbody>
                          {je.lines.map((l) => {
                            const acc = state.accounts.find((a) => a.code === l.accountCode);
                            return (
                              <tr key={l.id} className="border-b border-slate-50 dark:border-slate-800/40 last:border-0">
                                <td className="py-1.5">
                                  <span className="font-mono-num text-slate-500 ml-1.5">{l.accountCode}</span>
                                  {acc?.name ?? l.accountCode}
                                </td>
                                <td className="py-1.5 text-left tabular-nums">{l.debitRial > 0 ? formatMoney(l.debitRial, unit, { withUnit: false }) : '—'}</td>
                                <td className="py-1.5 text-left tabular-nums">{l.creditRial > 0 ? formatMoney(l.creditRial, unit, { withUnit: false }) : '—'}</td>
                              </tr>
                            );
                          })}
                        </tbody>
                      </table>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </SectionCard>
      )}

      {jTab === 'trial' && (
        <SectionCard
          title="تراز آزمایشی"
          subtitle={tb.isBalanced ? 'مجموع بدهکار و بستانکار دقیقاً برابر است.' : 'هشدار: تراز آزمایشی متوازن نیست!'}
        >
          <div className="overflow-x-auto">
            <table className="w-full text-xs">
              <thead>
                <tr className="border-b border-slate-200 dark:border-slate-800 text-slate-500">
                  <th className="py-2 text-right">کد</th>
                  <th className="py-2 text-right">نام حساب</th>
                  <th className="py-2 text-left">گردش بدهکار</th>
                  <th className="py-2 text-left">گردش بستانکار</th>
                  <th className="py-2 text-left">مانده بدهکار</th>
                  <th className="py-2 text-left">مانده بستانکار</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {tb.rows.map((r) => (
                  <tr key={r.code}>
                    <td className="py-2 font-mono-num">{r.code}</td>
                    <td className="py-2">{r.name}</td>
                    <td className="py-2 text-left tabular-nums">{formatMoney(r.totalDebit, unit, { withUnit: false })}</td>
                    <td className="py-2 text-left tabular-nums">{formatMoney(r.totalCredit, unit, { withUnit: false })}</td>
                    <td className="py-2 text-left tabular-nums">{r.debitBalance ? formatMoney(r.debitBalance, unit, { withUnit: false }) : '—'}</td>
                    <td className="py-2 text-left tabular-nums">{r.creditBalance ? formatMoney(r.creditBalance, unit, { withUnit: false }) : '—'}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr className="border-t-2 border-slate-300 dark:border-slate-700 font-bold">
                  <td colSpan={2} className="py-2.5">جمع کل</td>
                  <td className="py-2.5 text-left tabular-nums">{formatMoney(tb.sumDebit, unit, { withUnit: false })}</td>
                  <td className="py-2.5 text-left tabular-nums">{formatMoney(tb.sumCredit, unit, { withUnit: false })}</td>
                  <td colSpan={2} className="py-2.5 text-left">{tb.isBalanced ? 'تراز است' : 'نامتراز'}</td>
                </tr>
              </tfoot>
            </table>
          </div>
        </SectionCard>
      )}

      {jTab === 'balance' && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <SectionCard title="دارایی‌ها" subtitle={`جمع کل: ${formatMoney(bs.totalAssets, unit)}`}>
            <div className="divide-y divide-slate-100 dark:divide-slate-800 text-xs">
              {bs.bankOpenings > 0 && (
                <div className="py-2 flex justify-between"><span>موجودی اولیه بانک‌ها</span><span className="tabular-nums font-semibold">{formatMoney(bs.bankOpenings, unit)}</span></div>
              )}
              {bs.assets.map((a) => (
                <div key={a.code} className="py-2 flex justify-between"><span>{a.name}</span><span className="tabular-nums font-semibold">{formatMoney(a.netBalance, unit)}</span></div>
              ))}
            </div>
          </SectionCard>
          <SectionCard title="بدهی‌ها و حقوق شرکا" subtitle={`جمع کل: ${formatMoney(bs.totalLiabilities + bs.totalEquity, unit)} (${bs.isBalanced ? 'تراز است' : 'نامتراز'})`}>
            <div className="divide-y divide-slate-100 dark:divide-slate-800 text-xs">
              {bs.liabilities.map((l) => (
                <div key={l.code} className="py-2 flex justify-between"><span>{l.name}</span><span className="tabular-nums font-semibold">{formatMoney(l.netBalance, unit)}</span></div>
              ))}
              {bs.equity.map((e) => (
                <div key={e.code} className="py-2 flex justify-between"><span>{e.name}</span><span className="tabular-nums font-semibold">{formatMoney(e.netBalance, unit)}</span></div>
              ))}
              <div className="py-2 flex justify-between font-bold"><span>سود (زیان) دوره جاری</span><span className="tabular-nums">{formatMoney(bs.currentNetProfit, unit, { signed: true })}</span></div>
            </div>
          </SectionCard>
        </div>
      )}

      {jTab === 'coa' && (
        <SectionCard title="کدینگ استاندارد حسابداری پیمانکاری">
          <div className="divide-y divide-slate-100 dark:divide-slate-800 text-xs">
            {state.accounts.map((a) => (
              <div key={a.code} className={`py-2 flex items-center justify-between ${a.isGroup ? 'font-bold bg-slate-50 dark:bg-slate-950/60 px-2 rounded' : 'pr-4'}`}>
                <span><span className="font-mono-num text-slate-500 ml-2">{a.code}</span>{a.name}</span>
                <span className="text-slate-500">{a.normalBalance === 'DEBIT' ? 'بدهکار' : 'بستانکار'}</span>
              </div>
            ))}
          </div>
        </SectionCard>
      )}

      {jTab === 'audit' && (
        <SectionCard title="تاریخچه تغییرات و عملیات مالی (Audit Log)">
          {state.auditLogs.length === 0 ? (
            <p className="text-xs text-slate-500 py-4 text-center">موردی ثبت نشده است.</p>
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800 text-xs">
              {state.auditLogs.slice(0, 100).map((log) => (
                <div key={log.id} className="py-2 flex items-center justify-between gap-2">
                  <span>{log.summary}</span>
                  <span className="font-mono-num text-slate-400 shrink-0">{new Date(log.timestamp).toLocaleString('fa-IR')}</span>
                </div>
              ))}
            </div>
          )}
        </SectionCard>
      )}

      <ConfirmModal
        open={Boolean(reverseTarget)}
        title="صدور سند برگشتی"
        message={`سند ${reverseTarget?.entryNumber ?? ''} فیزیکی حذف نمی‌شود و یک سند برگشتی معکوس برای آن ثبت خواهد شد تا تاریخچه کاملاً حفظ شود. ادامه می‌دهید؟`}
        confirmLabel="ثبت سند برگشت"
        danger
        onCancel={() => setReverseTarget(null)}
        onConfirm={() => {
          if (!reverseTarget) return;
          try {
            onUpdateState((prev) => reverseJournalEntry(prev, reverseTarget.id, 'اصلاح توسط کاربر'));
            onNotify('سند برگشتی ثبت شد و سند اصلی با تاریخچه حفظ گردید.');
          } catch (err) {
            onNotify(err instanceof Error ? err.message : 'خطا', 'error');
          } finally {
            setReverseTarget(null);
          }
        }}
      />

      {reclassTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4 no-print">
          <div className="w-full max-w-md rounded-xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-5 space-y-4">
            <h3 className="text-base font-bold">اصلاح دسته‌بندی هزینه پیش‌بینی‌نشده</h3>
            <p className="text-xs text-slate-500">سند اصلی حفظ شده و یک سند اصلاحی طبقه‌بندی برای سند {reclassTarget.entryNumber} صادر می‌شود.</p>
            <FieldLabel label="دسته‌بندی جدید">
              <select value={reclassCatId} onChange={(e) => setReclassCatId(e.target.value)} className={inputClass}>
                {state.categories.filter((c) => !c.isUnforeseen && !c.isCapital && c.code !== 'C02').map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </FieldLabel>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setReclassTarget(null)} className={btnSecondary}>انصراف</button>
              <button
                type="button"
                onClick={() => {
                  try {
                    onUpdateState((prev) => reclassifyExpenseEntry(prev, reclassTarget.id, reclassCatId, 'اصلاح از بخش پیش‌بینی‌نشده'));
                    onNotify('دسته‌بندی با حفظ تاریخچه اصلاح شد.');
                  } catch (err) {
                    onNotify(err instanceof Error ? err.message : 'خطا', 'error');
                  } finally {
                    setReclassTarget(null);
                  }
                }}
                className={btnPrimary}
              >
                ثبت سند اصلاحی
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
