import React, { useState } from 'react';
import { Plus, Trash2 } from 'lucide-react';
import type { AppState, JournalLine } from '../types/ledger';
import { ACCOUNT_CODES } from '../accounting/chartOfAccounts';
import { makeId, postJournalEntry } from '../accounting/engine';
import { getTodayJalali, normalizeJalaliDate } from '../utils/jalali';
import { formatMoney, parseRialInput } from '../utils/money';
import {
  FieldLabel,
  MoneyTextField,
  PageHeader,
  SectionCard,
  btnPrimary,
  btnSecondary,
  inputClass,
} from './ui/Primitives';

interface SplitAllocation {
  id: string;
  projectId: string;
  stageId: string;
  categoryId: string;
  amountText: string;
  description: string;
}

export const TransactionsView: React.FC<{
  state: AppState;
  mode: 'expense' | 'income' | 'payment' | 'categories';
  onUpdateState: (updater: (prev: AppState) => AppState) => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}> = ({ state, mode, onUpdateState, onNotify }) => {
  const unit = state.settings.displayUnit;

  // Expense form (supports manual multi-project split — NEVER auto-splits shared expenses!)
  const [expDate, setExpDate] = useState(getTodayJalali());
  const [expPaidBy, setExpPaidBy] = useState<'BANK' | 'PARTNER'>('BANK');
  const [expBankId, setExpBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [expPartnerId, setExpPartnerId] = useState(state.partners[0]?.id ?? '');
  const [expDesc, setExpDesc] = useState('');
  const [splits, setSplits] = useState<SplitAllocation[]>([
    {
      id: makeId('spl'),
      projectId: state.projects[0]?.id ?? '',
      stageId: '',
      categoryId: state.categories.find((c) => !c.isCapital && c.code !== 'C02')?.id ?? 'cat-misc',
      amountText: '',
      description: '',
    },
  ]);

  // Income form (receipt from employer)
  const [incDate, setIncDate] = useState(getTodayJalali());
  const [incProjId, setIncProjId] = useState(state.projects[0]?.id ?? '');
  const [incStageId, setIncStageId] = useState('');
  const [incBankId, setIncBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [incAmount, setIncAmount] = useState('');
  const [incSource, setIncSource] = useState<'AR' | 'DIRECT_REVENUE' | 'RETENTION'>('AR');
  const [incDesc, setIncDesc] = useState('');

  // Payment form (general debt / partner payable / daily worker payable)
  const [payDate, setPayDate] = useState(getTodayJalali());
  const [payBankId, setPayBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [payTarget, setPayTarget] = useState<'CREW' | 'DAILY' | 'PARTNER' | 'GENERAL'>('GENERAL');
  const [payCrewId, setPayCrewId] = useState(state.crews[0]?.id ?? '');
  const [payWorkerId, setPayWorkerId] = useState(state.dailyWorkers[0]?.id ?? '');
  const [payPartnerId, setPayPartnerId] = useState(state.partners[0]?.id ?? '');
  const [payAmount, setPayAmount] = useState('');
  const [payDesc, setPayDesc] = useState('');

  // New Category form
  const [newCatName, setNewCatName] = useState('');
  const [newCatAccountCode, setNewCatAccountCode] = useState<string>(ACCOUNT_CODES.EXP_MISC);

  const handleSubmitExpense = (e: React.FormEvent) => {
    e.preventDefault();
    if (expPaidBy === 'BANK' && !expBankId) {
      onNotify('لطفاً حساب بانکی پرداخت‌کننده را انتخاب کنید.', 'error');
      return;
    }
    if (expPaidBy === 'PARTNER' && !expPartnerId) {
      onNotify('لطفاً شریک پرداخت‌کننده را انتخاب کنید.', 'error');
      return;
    }

    try {
      const debitLines: Array<Omit<JournalLine, 'id'>> = [];
      let total = 0;

      for (const sp of splits) {
        const amt = parseRialInput(sp.amountText, unit);
        if (amt <= 0) {
          onNotify('مبلغ تمام ردیف‌ها باید بزرگ‌تر از صفر باشد.', 'error');
          return;
        }
        const cat = state.categories.find((c) => c.id === sp.categoryId);
        if (!cat) {
          onNotify('دسته‌بندی نامعتبر است.', 'error');
          return;
        }
        if (cat.code === 'C02') {
          onNotify('علی‌الحساب اکیپ را از بخش «اکیپ‌های اجرایی» ثبت کنید تا دوباره‌شماری نشود.', 'error');
          return;
        }
        total += amt;
        debitLines.push({
          accountCode: cat.accountCode,
          debitRial: amt,
          creditRial: 0,
          projectId: sp.projectId || undefined,
          stageId: sp.stageId || undefined,
          categoryId: cat.id,
          description: sp.description.trim() || `${cat.name}${expDesc ? ` — ${expDesc}` : ''}`,
        });
      }

      const creditLine: Omit<JournalLine, 'id'> =
        expPaidBy === 'BANK'
          ? {
              accountCode: ACCOUNT_CODES.BANK_AND_CASH,
              bankAccountId: expBankId,
              debitRial: 0,
              creditRial: total,
              description: expDesc.trim() || 'پرداخت هزینه از حساب بانکی',
            }
          : {
              accountCode: ACCOUNT_CODES.PARTNER_PAYABLE,
              partnerId: expPartnerId,
              debitRial: 0,
              creditRial: total,
              description: `پرداخت هزینه پروژه از حساب شخصی ${state.partners.find((p) => p.id === expPartnerId)?.name ?? ''}`,
            };

      const isPartnerPay = expPaidBy === 'PARTNER';
      onUpdateState((prev) => {
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(expDate),
          kind: isPartnerPay ? 'PARTNER_EXPENSE_PAYMENT' : 'PROJECT_EXPENSE',
          description: expDesc.trim() || (splits.length > 1 ? `ثبت هزینه چندردیفی (${splits.length} تخصیص دستی)` : debitLines[0].description || 'ثبت هزینه'),
          projectId: splits.length === 1 ? splits[0].projectId || undefined : undefined,
          stageId: splits.length === 1 ? splits[0].stageId || undefined : undefined,
          lines: [...debitLines, creditLine],
        });
        return {
          ...prev,
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });

      setExpDesc('');
      setSplits([
        {
          id: makeId('spl'),
          projectId: state.projects[0]?.id ?? '',
          stageId: '',
          categoryId: state.categories.find((c) => !c.isCapital && c.code !== 'C02')?.id ?? 'cat-misc',
          amountText: '',
          description: '',
        },
      ]);
      onNotify(`سند هزینه به مبلغ ${formatMoney(total, unit)} ثبت قطعی شد.`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت هزینه', 'error');
    }
  };

  const handleSubmitIncome = (e: React.FormEvent) => {
    e.preventDefault();
    const bank = state.bankAccounts.find((b) => b.id === incBankId);
    if (!bank) {
      onNotify('لطفاً حساب بانکی دریافت‌کننده را انتخاب کنید.', 'error');
      return;
    }
    try {
      const amt = parseRialInput(incAmount, unit);
      if (amt <= 0) {
        onNotify('مبلغ دریافت باید بزرگ‌تر از صفر باشد.', 'error');
        return;
      }
      const creditCode =
        incSource === 'AR'
          ? ACCOUNT_CODES.ACCOUNTS_RECEIVABLE
          : incSource === 'RETENTION'
          ? ACCOUNT_CODES.RETENTION_RECEIVABLE
          : ACCOUNT_CODES.CONTRACT_REVENUE;

      onUpdateState((prev) => {
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(incDate),
          kind: incSource === 'RETENTION' ? 'RETENTION_COLLECTION' : 'EMPLOYER_RECEIPT',
          description: incDesc.trim() || `دریافت از کارفرما — ${prev.projects.find((p) => p.id === incProjId)?.name ?? ''}`,
          projectId: incProjId || undefined,
          stageId: incStageId || undefined,
          lines: [
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: amt, creditRial: 0 },
            { accountCode: creditCode, debitRial: 0, creditRial: amt },
          ],
        });
        return {
          ...prev,
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setIncAmount('');
      setIncDesc('');
      onNotify('دریافت وجه با موفقیت در دفتر کل ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت دریافت', 'error');
    }
  };

  const handleSubmitPayment = (e: React.FormEvent) => {
    e.preventDefault();
    const bank = state.bankAccounts.find((b) => b.id === payBankId);
    if (!bank) {
      onNotify('لطفاً حساب بانکی مبدأ را انتخاب کنید.', 'error');
      return;
    }
    try {
      const amt = parseRialInput(payAmount, unit);
      if (amt <= 0) {
        onNotify('مبلغ پرداخت باید مثبت باشد.', 'error');
        return;
      }
      const debitLine: Omit<JournalLine, 'id'> =
        payTarget === 'CREW'
          ? { accountCode: ACCOUNT_CODES.CREW_PAYABLE, crewId: payCrewId, debitRial: amt, creditRial: 0 }
          : payTarget === 'DAILY'
          ? { accountCode: ACCOUNT_CODES.DAILY_WORKER_PAYABLE, workerId: payWorkerId, debitRial: amt, creditRial: 0 }
          : payTarget === 'PARTNER'
          ? { accountCode: ACCOUNT_CODES.PARTNER_PAYABLE, partnerId: payPartnerId, debitRial: amt, creditRial: 0 }
          : { accountCode: ACCOUNT_CODES.GENERAL_PAYABLE, debitRial: amt, creditRial: 0 };

      onUpdateState((prev) => {
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(payDate),
          kind: 'DEBT_PAYMENT',
          description: payDesc.trim() || 'پرداخت بدهی / تسویه حساب',
          lines: [
            debitLine,
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: amt },
          ],
        });
        return {
          ...prev,
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setPayAmount('');
      setPayDesc('');
      onNotify('سند پرداخت ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت پرداخت', 'error');
    }
  };

  const handleAddCategory = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newCatName.trim()) {
      onNotify('نام دسته‌بندی الزامی است.', 'error');
      return;
    }
    onUpdateState((prev) => ({
      ...prev,
      categories: [
        ...prev.categories,
        {
          id: makeId('cat'),
          code: `C${String(prev.categories.length + 1).padStart(2, '0')}`,
          name: newCatName.trim(),
          accountCode: newCatAccountCode,
        },
      ],
    }));
    setNewCatName('');
    onNotify('دسته‌بندی جدید اضافه شد.');
  };

  if (mode === 'income') {
    const proj = state.projects.find((p) => p.id === incProjId);
    return (
      <div>
        <PageHeader
          title="ثبت دریافت از کارفرما"
          subtitle="ثبت نقدی دریافتی‌ها بابت صورت‌وضعیت‌ها، سپرده حسن انجام کار یا دریافت مستقیم"
        />
        <SectionCard title="فرم دریافت سریع">
          <form onSubmit={handleSubmitIncome} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <FieldLabel label="پروژه" required>
              <select value={incProjId} onChange={(e) => setIncProjId(e.target.value)} className={inputClass}>
                <option value="">عمومی / بدون پروژه</option>
                {state.projects.map((p) => (
                  <option key={p.id} value={p.id}>{p.name}</option>
                ))}
              </select>
            </FieldLabel>
            <FieldLabel label="مرحله اجرایی">
              <select value={incStageId} onChange={(e) => setIncStageId(e.target.value)} className={inputClass}>
                <option value="">کل پروژه</option>
                {(proj?.stages ?? []).map((st) => (
                  <option key={st.id} value={st.id}>{st.name}</option>
                ))}
              </select>
            </FieldLabel>
            <FieldLabel label="بابت حساب">
              <select value={incSource} onChange={(e) => setIncSource(e.target.value as 'AR' | 'DIRECT_REVENUE' | 'RETENTION')} className={inputClass}>
                <option value="AR">وصول مطالبه صورت‌وضعیت</option>
                <option value="RETENTION">وصول سپرده حسن انجام کار</option>
                <option value="DIRECT_REVENUE">درآمد مستقیم قرارداد</option>
              </select>
            </FieldLabel>
            <FieldLabel label="حساب بانکی واریزی" required>
              <select value={incBankId} onChange={(e) => setIncBankId(e.target.value)} className={inputClass} required>
                <option value="">انتخاب حساب…</option>
                {state.bankAccounts.map((b) => (
                  <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>
                ))}
              </select>
            </FieldLabel>
            <FieldLabel label={`مبلغ (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required>
              <MoneyTextField value={incAmount} onChange={setIncAmount} unit={unit} required />
            </FieldLabel>
            <FieldLabel label="تاریخ شمسی">
              <input type="text" dir="ltr" value={incDate} onChange={(e) => setIncDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
            </FieldLabel>
            <div className="sm:col-span-2 lg:col-span-3">
              <FieldLabel label="توضیحات">
                <input type="text" value={incDesc} onChange={(e) => setIncDesc(e.target.value)} placeholder="مثلاً واریز یک هفته پس از بتن‌ریزی طبقه اول" className={inputClass} />
              </FieldLabel>
            </div>
            <div className="sm:col-span-2 lg:col-span-3 flex justify-end">
              <button type="submit" className={btnPrimary}>ثبت قطعی دریافت</button>
            </div>
          </form>
        </SectionCard>
      </div>
    );
  }

  if (mode === 'payment') {
    return (
      <div>
        <PageHeader
          title="ثبت پرداخت بدهی‌ها"
          subtitle="پرداخت به اکیپ‌ها، کارگران روزمزد، بازپرداخت جاری شریک یا سایر بدهی‌ها"
        />
        <SectionCard title="فرم پرداخت">
          <form onSubmit={handleSubmitPayment} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            <FieldLabel label="طرف پرداخت">
              <select value={payTarget} onChange={(e) => setPayTarget(e.target.value as 'CREW' | 'DAILY' | 'PARTNER' | 'GENERAL')} className={inputClass}>
                <option value="CREW">بدهی به اکیپ اجرایی</option>
                <option value="DAILY">بدهی به کارگر روزمزد</option>
                <option value="PARTNER">بدهی مجموعه به شریک</option>
                <option value="GENERAL">سایر حساب‌های پرداختنی</option>
              </select>
            </FieldLabel>
            {payTarget === 'CREW' && (
              <FieldLabel label="اکیپ">
                <select value={payCrewId} onChange={(e) => setPayCrewId(e.target.value)} className={inputClass}>
                  {state.crews.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </FieldLabel>
            )}
            {payTarget === 'DAILY' && (
              <FieldLabel label="کارگر روزمزد">
                <select value={payWorkerId} onChange={(e) => setPayWorkerId(e.target.value)} className={inputClass}>
                  {state.dailyWorkers.map((w) => <option key={w.id} value={w.id}>{w.name}</option>)}
                </select>
              </FieldLabel>
            )}
            {payTarget === 'PARTNER' && (
              <FieldLabel label="شریک">
                <select value={payPartnerId} onChange={(e) => setPayPartnerId(e.target.value)} className={inputClass}>
                  {state.partners.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                </select>
              </FieldLabel>
            )}
            <FieldLabel label="حساب بانکی مبدأ" required>
              <select value={payBankId} onChange={(e) => setPayBankId(e.target.value)} className={inputClass} required>
                <option value="">انتخاب…</option>
                {state.bankAccounts.map((b) => <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>)}
              </select>
            </FieldLabel>
            <FieldLabel label={`مبلغ (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required>
              <MoneyTextField value={payAmount} onChange={setPayAmount} unit={unit} required />
            </FieldLabel>
            <FieldLabel label="تاریخ">
              <input type="text" dir="ltr" value={payDate} onChange={(e) => setPayDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
            </FieldLabel>
            <div className="sm:col-span-2 lg:col-span-3">
              <FieldLabel label="شرح پرداخت">
                <input type="text" value={payDesc} onChange={(e) => setPayDesc(e.target.value)} className={inputClass} />
              </FieldLabel>
            </div>
            <div className="sm:col-span-2 lg:col-span-3 flex justify-end">
              <button type="submit" className={btnPrimary}>ثبت قطعی پرداخت</button>
            </div>
          </form>
        </SectionCard>
      </div>
    );
  }

  if (mode === 'categories') {
    return (
      <div>
        <PageHeader title="مدیریت دسته‌بندی هزینه‌ها" subtitle="ایجاد و مشاهده دسته‌بندی‌های هزینه متصل به کدینگ حسابداری" />
        <SectionCard title="افزودن دسته‌بندی جدید" className="mb-5">
          <form onSubmit={handleAddCategory} className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <FieldLabel label="نام دسته‌بندی" required>
              <input type="text" value={newCatName} onChange={(e) => setNewCatName(e.target.value)} className={inputClass} required />
            </FieldLabel>
            <FieldLabel label="حساب معین مرتبط">
              <select value={newCatAccountCode} onChange={(e) => setNewCatAccountCode(e.target.value)} className={inputClass}>
                {state.accounts.filter((a) => !a.isGroup && (a.type === 'EXPENSE' || a.code === ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT)).map((a) => (
                  <option key={a.code} value={a.code}>{a.code} — {a.name}</option>
                ))}
              </select>
            </FieldLabel>
            <div className="flex items-end">
              <button type="submit" className={`${btnPrimary} w-full`}><Plus className="w-4 h-4" />افزودن</button>
            </div>
          </form>
        </SectionCard>
        <SectionCard title="فهرست دسته‌بندی‌ها">
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {state.categories.map((c) => (
              <div key={c.id} className="py-2.5 flex items-center justify-between text-sm">
                <div>
                  <span className="font-medium">{c.name}</span>
                  {c.isUnforeseen && <span className="text-xs text-amber-700 mr-2">(قابل اصلاح دسته‌بندی با حفظ تاریخچه)</span>}
                  {c.isCapital && <span className="text-xs text-[#0F3D5E] dark:text-sky-400 mr-2">(ثبت سرمایه‌ای)</span>}
                </div>
                <span className="font-mono-num text-xs text-slate-500">{c.accountCode}</span>
              </div>
            ))}
          </div>
        </SectionCard>
      </div>
    );
  }

  return (
    <div>
      <PageHeader
        title="ثبت هزینه"
        subtitle="هزینه‌های مشترک هرگز به‌صورت خودکار تقسیم نمی‌شوند؛ در صورت نیاز با دکمه «تقسیم به ردیف جدید» سهم هر پروژه را دستی تعیین کنید."
      />
      <SectionCard title="فرم ثبت سریع هزینه">
        <form onSubmit={handleSubmitExpense} className="space-y-5">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <FieldLabel label="تاریخ شمسی">
              <input type="text" dir="ltr" value={expDate} onChange={(e) => setExpDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
            </FieldLabel>
            <FieldLabel label="روش پرداخت">
              <select value={expPaidBy} onChange={(e) => setExpPaidBy(e.target.value as 'BANK' | 'PARTNER')} className={inputClass}>
                <option value="BANK">از حساب بانکی مجموعه</option>
                <option value="PARTNER">از حساب شخصی شریک (منعکس در جاری شریک)</option>
              </select>
            </FieldLabel>
            {expPaidBy === 'BANK' ? (
              <FieldLabel label="حساب بانکی" required>
                <select value={expBankId} onChange={(e) => setExpBankId(e.target.value)} className={inputClass} required>
                  <option value="">انتخاب حساب…</option>
                  {state.bankAccounts.map((b) => (
                    <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>
                  ))}
                </select>
              </FieldLabel>
            ) : (
              <FieldLabel label="شریک پرداخت‌کننده" required>
                <select value={expPartnerId} onChange={(e) => setExpPartnerId(e.target.value)} className={inputClass} required>
                  {state.partners.map((p) => (
                    <option key={p.id} value={p.id}>{p.name}</option>
                  ))}
                </select>
              </FieldLabel>
            )}
            <FieldLabel label="شرح کلی سند">
              <input type="text" value={expDesc} onChange={(e) => setExpDesc(e.target.value)} placeholder="اختیاری" className={inputClass} />
            </FieldLabel>
          </div>

          <div className="space-y-3 border-t border-slate-100 dark:border-slate-800 pt-4">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold">ردیف‌های هزینه (تخصیص دستی پروژه و دسته‌بندی)</h3>
              <button
                type="button"
                onClick={() =>
                  setSplits((prev) => [
                    ...prev,
                    {
                      id: makeId('spl'),
                      projectId: state.projects[0]?.id ?? '',
                      stageId: '',
                      categoryId: 'cat-misc',
                      amountText: '',
                      description: '',
                    },
                  ])
                }
                className={btnSecondary}
              >
                <Plus className="w-4 h-4" />
                تقسیم به ردیف جدید
              </button>
            </div>

            {splits.map((sp) => {
              const proj = state.projects.find((p) => p.id === sp.projectId);
              return (
                <div
                  key={sp.id}
                  className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 p-3 rounded-lg bg-slate-50 dark:bg-slate-950/60 border border-slate-200 dark:border-slate-800"
                >
                  <FieldLabel label="پروژه">
                    <select
                      value={sp.projectId}
                      onChange={(e) =>
                        setSplits((prev) => prev.map((x) => (x.id === sp.id ? { ...x, projectId: e.target.value, stageId: '' } : x)))
                      }
                      className={inputClass}
                    >
                      <option value="">بدون پروژه / عمومی</option>
                      {state.projects.map((p) => (
                        <option key={p.id} value={p.id}>{p.name}</option>
                      ))}
                    </select>
                  </FieldLabel>
                  <FieldLabel label="مرحله">
                    <select
                      value={sp.stageId}
                      onChange={(e) =>
                        setSplits((prev) => prev.map((x) => (x.id === sp.id ? { ...x, stageId: e.target.value } : x)))
                      }
                      className={inputClass}
                    >
                      <option value="">—</option>
                      {(proj?.stages ?? []).map((st) => (
                        <option key={st.id} value={st.id}>{st.name}</option>
                      ))}
                    </select>
                  </FieldLabel>
                  <FieldLabel label="دسته‌بندی">
                    <select
                      value={sp.categoryId}
                      onChange={(e) =>
                        setSplits((prev) => prev.map((x) => (x.id === sp.id ? { ...x, categoryId: e.target.value } : x)))
                      }
                      className={inputClass}
                    >
                      {state.categories.filter((c) => c.code !== 'C02').map((c) => (
                        <option key={c.id} value={c.id}>{c.name}</option>
                      ))}
                    </select>
                  </FieldLabel>
                  <FieldLabel label={`مبلغ (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required>
                    <MoneyTextField
                      value={sp.amountText}
                      onChange={(v) => setSplits((prev) => prev.map((x) => (x.id === sp.id ? { ...x, amountText: v } : x)))}
                      unit={unit}
                      required
                    />
                  </FieldLabel>
                  <div className="flex items-end gap-2">
                    <FieldLabel label="شرح ردیف">
                      <input
                        type="text"
                        value={sp.description}
                        onChange={(e) =>
                          setSplits((prev) => prev.map((x) => (x.id === sp.id ? { ...x, description: e.target.value } : x)))
                        }
                        className={inputClass}
                      />
                    </FieldLabel>
                    {splits.length > 1 && (
                      <button
                        type="button"
                        onClick={() => setSplits((prev) => prev.filter((x) => x.id !== sp.id))}
                        className="p-2.5 rounded-lg border border-red-200 dark:border-red-900 text-red-600 hover:bg-red-50 cursor-pointer shrink-0"
                        aria-label="حذف ردیف"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>

          <div className="flex justify-end">
            <button type="submit" className={btnPrimary}>ثبت قطعی سند هزینه</button>
          </div>
        </form>
      </SectionCard>
    </div>
  );
};
