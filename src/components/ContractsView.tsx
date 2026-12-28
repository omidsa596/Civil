import React, { useState } from 'react';
import { Plus, Upload } from 'lucide-react';
import type { AppState, Contract, PenaltyRecord, ProgressStatement, RetentionRecord } from '../types/ledger';
import { ACCOUNT_CODES } from '../accounting/chartOfAccounts';
import { makeId, postJournalEntry } from '../accounting/engine';
import { formatJalaliDisplay, getTodayJalali, normalizeJalaliDate, toPersianDigits } from '../utils/jalali';
import { computePercentRial, formatMoney, parseRialInput } from '../utils/money';
import {
  EmptyState,
  FieldLabel,
  MetaRow,
  MoneyTextField,
  PageHeader,
  SectionCard,
  btnPrimary,
  btnSecondary,
  inputClass,
} from './ui/Primitives';

type TabKey = 'contracts' | 'statements' | 'retentions' | 'penalties';

export const ContractsView: React.FC<{
  state: AppState;
  initialTab?: TabKey;
  onUpdateState: (updater: (prev: AppState) => AppState) => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}> = ({ state, initialTab = 'contracts', onUpdateState, onNotify }) => {
  const unit = state.settings.displayUnit;
  const [tab, setTab] = useState<TabKey>(initialTab);

  // Contract form
  const [cNum, setCNum] = useState('');
  const [cProjectId, setCProjectId] = useState(state.projects[0]?.id ?? '');
  const [cSubject, setCSubject] = useState('');
  const [cAmount, setCAmount] = useState('');
  const [cRetentionPct, setCRetentionPct] = useState(String(state.settings.defaultRetentionPercent));
  const [cDuration, setCDuration] = useState('');
  const [cStart, setCStart] = useState(getTodayJalali());
  const [cEnd, setCEnd] = useState(getTodayJalali());
  const [cTerms, setCTerms] = useState('حدود یک هفته پس از بتن‌ریزی هر مرحله (قابل تنظیم)');
  const [cPenaltyTerms, setCPenaltyTerms] = useState('');
  const [cDesc, setCDesc] = useState('');
  const [cAttachUrl, setCAttachUrl] = useState<string | undefined>();
  const [cAttachName, setCAttachName] = useState<string | undefined>();

  // Statement form
  const [sNum, setSNum] = useState('');
  const [sProjectId, setSProjectId] = useState(state.projects[0]?.id ?? '');
  const [sStageId, setSStageId] = useState('');
  const [sDate, setSDate] = useState(getTodayJalali());
  const [sDueDate, setSDueDate] = useState(getTodayJalali());
  const [sGross, setSGross] = useState('');
  const [sDeductions, setSDeductions] = useState('');
  const [sRetentionPct, setSRetentionPct] = useState(String(state.settings.defaultRetentionPercent));
  const [sPenalty, setSPenalty] = useState('');
  const [sReleaseDate, setSReleaseDate] = useState('');
  const [sDesc, setSDesc] = useState('');

  // Penalty form
  const [pProjectId, setPProjectId] = useState(state.projects[0]?.id ?? '');
  const [pParty, setPParty] = useState<'EMPLOYER' | 'CONTRACTOR'>('CONTRACTOR');
  const [pDate, setPDate] = useState(getTodayJalali());
  const [pAmount, setPAmount] = useState('');
  const [pBasis, setPBasis] = useState('');

  // Collection state for retention
  const [collectBankId, setCollectBankId] = useState(state.bankAccounts[0]?.id ?? '');

  const handleAttachFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 4 * 1024 * 1024) {
      onNotify('حداکثر حجم پیوست ۴ مگابایت است.', 'error');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      setCAttachUrl(String(reader.result));
      setCAttachName(file.name);
    };
    reader.readAsDataURL(file);
  };

  const handleCreateContract = (e: React.FormEvent) => {
    e.preventDefault();
    const proj = state.projects.find((p) => p.id === cProjectId);
    if (!proj || !cNum.trim() || !cSubject.trim()) {
      onNotify('پروژه، شماره قرارداد و موضوع الزامی هستند.', 'error');
      return;
    }
    try {
      const amountRial = parseRialInput(cAmount || '0', unit);
      const contract: Contract = {
        id: makeId('cnt'),
        contractNumber: cNum.trim(),
        dateJalali: normalizeJalaliDate(cStart),
        employerName: proj.employerName,
        projectId: proj.id,
        subject: cSubject.trim(),
        amountRial,
        durationText: cDuration.trim(),
        startDateJalali: normalizeJalaliDate(cStart),
        endDateJalali: normalizeJalaliDate(cEnd),
        paymentTerms: cTerms.trim(),
        retentionPercent: Math.max(0, Math.min(100, Number(cRetentionPct) || 0)),
        penaltyTerms: cPenaltyTerms.trim(),
        description: cDesc.trim(),
        attachmentDataUrl: cAttachUrl,
        attachmentName: cAttachName,
        createdAt: new Date().toISOString(),
      };
      onUpdateState((prev) => ({ ...prev, contracts: [contract, ...prev.contracts] }));
      setCNum('');
      setCSubject('');
      setCAmount('');
      setCDesc('');
      setCAttachUrl(undefined);
      setCAttachName(undefined);
      onNotify('قرارداد با موفقیت ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت قرارداد', 'error');
    }
  };

  const handleCreateStatement = (e: React.FormEvent) => {
    e.preventDefault();
    const proj = state.projects.find((p) => p.id === sProjectId);
    if (!proj) {
      onNotify('ابتدا پروژه را انتخاب کنید.', 'error');
      return;
    }
    try {
      const gross = parseRialInput(sGross, unit);
      const deductions = parseRialInput(sDeductions || '0', unit);
      const penalty = parseRialInput(sPenalty || '0', unit);
      const retPct = Math.max(0, Math.min(100, Number(sRetentionPct) || 0));
      const retentionAmount = computePercentRial(gross, retPct);
      const netPayable = gross - deductions - retentionAmount - penalty;

      if (gross <= 0 || netPayable < 0) {
        onNotify('مبلغ ناخالص باید مثبت باشد و کسورات/سپرده از آن بیشتر نشود.', 'error');
        return;
      }

      onUpdateState((prev) => {
        const lines = [
          { accountCode: ACCOUNT_CODES.ACCOUNTS_RECEIVABLE, debitRial: netPayable, creditRial: 0 },
          ...(retentionAmount > 0
            ? [{ accountCode: ACCOUNT_CODES.RETENTION_RECEIVABLE, debitRial: retentionAmount, creditRial: 0 }]
            : []),
          ...(deductions + penalty > 0
            ? [{ accountCode: ACCOUNT_CODES.EXP_CONTRACTOR_PENALTY, debitRial: deductions + penalty, creditRial: 0 }]
            : []),
          { accountCode: ACCOUNT_CODES.CONTRACT_REVENUE, debitRial: 0, creditRial: gross },
        ];
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(sDate),
          kind: 'RECEIVABLE_COLLECTION',
          description: `صورت‌وضعیت ${sNum.trim() || 'جدید'} — ${proj.name}${sDesc ? ` (${sDesc})` : ''}`,
          projectId: proj.id,
          stageId: sStageId || undefined,
          lines,
        });

        const st: ProgressStatement = {
          id: makeId('stmt'),
          statementNumber: sNum.trim() || `PS-${prev.statements.length + 1}`,
          projectId: proj.id,
          stageId: sStageId || undefined,
          dateJalali: normalizeJalaliDate(sDate),
          dueDateJalali: normalizeJalaliDate(sDueDate),
          grossAmountRial: gross,
          deductionsRial: deductions,
          retentionPercent: retPct,
          retentionAmountRial: retentionAmount,
          penaltyAmountRial: penalty,
          netPayableRial: netPayable,
          receivedAmountRial: 0,
          description: sDesc.trim(),
          journalEntryId: posted.entry.id,
          createdAt: new Date().toISOString(),
        };

        const nextRetentions = [...prev.retentions];
        if (retentionAmount > 0) {
          const ret: RetentionRecord = {
            id: makeId('ret'),
            projectId: proj.id,
            stageId: sStageId || undefined,
            statementId: st.id,
            amountRial: retentionAmount,
            collectedAmountRial: 0,
            expectedReleaseJalali: sReleaseDate ? normalizeJalaliDate(sReleaseDate) : proj.expectedEndDateJalali,
            status: 'HELD',
            createdAt: new Date().toISOString(),
          };
          nextRetentions.unshift(ret);
        }

        return {
          ...prev,
          statements: [st, ...prev.statements],
          retentions: nextRetentions,
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });

      setSNum('');
      setSGross('');
      setSDeductions('');
      setSPenalty('');
      setSDesc('');
      onNotify('صورت‌وضعیت با تفکیک دقیق سپرده حسن انجام کار ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت صورت‌وضعیت', 'error');
    }
  };

  const handleCollectRetention = (ret: RetentionRecord) => {
    const bank = state.bankAccounts.find((b) => b.id === collectBankId) ?? state.bankAccounts[0];
    if (!bank) {
      onNotify('ابتدا حداقل یک حساب بانکی تعریف کنید.', 'error');
      return;
    }
    const remaining = ret.amountRial - ret.collectedAmountRial;
    if (remaining <= 0) return;

    onUpdateState((prev) => {
      const posted = postJournalEntry(prev, {
        dateJalali: getTodayJalali(),
        kind: 'RETENTION_COLLECTION',
        description: `وصول سپرده حسن انجام کار (${prev.projects.find((p) => p.id === ret.projectId)?.name ?? ''})`,
        projectId: ret.projectId,
        stageId: ret.stageId,
        lines: [
          { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: remaining, creditRial: 0 },
          { accountCode: ACCOUNT_CODES.RETENTION_RECEIVABLE, debitRial: 0, creditRial: remaining },
        ],
      });
      return {
        ...prev,
        retentions: prev.retentions.map((r) =>
          r.id === ret.id
            ? { ...r, collectedAmountRial: r.amountRial, status: 'COLLECTED' }
            : r
        ),
        journalEntries: [posted.entry, ...prev.journalEntries],
        auditLogs: [posted.audit, ...prev.auditLogs],
        nextEntrySeq: posted.nextEntrySeq,
      };
    });
    onNotify('سپرده حسن انجام کار وصول و به حساب بانکی واریز شد.');
  };

  const handleCreatePenalty = (e: React.FormEvent) => {
    e.preventDefault();
    const proj = state.projects.find((p) => p.id === pProjectId);
    if (!proj) {
      onNotify('ابتدا پروژه را انتخاب کنید.', 'error');
      return;
    }
    try {
      const amount = parseRialInput(pAmount, unit);
      if (amount <= 0) {
        onNotify('مبلغ جریمه باید بزرگ‌تر از صفر باشد.', 'error');
        return;
      }
      onUpdateState((prev) => {
        const isEmployer = pParty === 'EMPLOYER';
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(pDate),
          kind: isEmployer ? 'PENALTY_EMPLOYER' : 'PENALTY_CONTRACTOR',
          description: `جریمه قراردادی ${isEmployer ? 'کارفرما' : 'پیمانکار'} — ${pBasis.trim() || proj.name}`,
          projectId: proj.id,
          lines: isEmployer
            ? [
                { accountCode: ACCOUNT_CODES.EMPLOYER_PENALTY_RECEIVABLE, debitRial: amount, creditRial: 0 },
                { accountCode: ACCOUNT_CODES.EMPLOYER_PENALTY_INCOME, debitRial: 0, creditRial: amount },
              ]
            : [
                { accountCode: ACCOUNT_CODES.EXP_CONTRACTOR_PENALTY, debitRial: amount, creditRial: 0 },
                { accountCode: ACCOUNT_CODES.CONTRACTOR_PENALTY_PAYABLE, debitRial: 0, creditRial: amount },
              ],
        });
        const rec: PenaltyRecord = {
          id: makeId('pen'),
          projectId: proj.id,
          party: pParty,
          dateJalali: normalizeJalaliDate(pDate),
          amountRial: amount,
          basisDescription: pBasis.trim(),
          journalEntryId: posted.entry.id,
          createdAt: new Date().toISOString(),
        };
        return {
          ...prev,
          penalties: [rec, ...prev.penalties],
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setPAmount('');
      setPBasis('');
      onNotify('جریمه قراردادی ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت جریمه', 'error');
    }
  };

  const selectedStmtProj = state.projects.find((p) => p.id === sProjectId);
  const totalHeldRetention = state.retentions.reduce((s, r) => s + (r.amountRial - r.collectedAmountRial), 0);
  const totalCollectedRetention = state.retentions.reduce((s, r) => s + r.collectedAmountRial, 0);

  return (
    <div>
      <PageHeader
        title="قراردادها، صورت‌وضعیت‌ها و سپرده"
        subtitle="ثبت قرارداد، صورت‌وضعیت کارفرما، سپرده حسن انجام کار (۱۰٪ به‌عنوان مطالبه) و جرایم دوطرفه"
      />

      <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-200/70 dark:bg-slate-800 rounded-lg w-fit mb-6">
        {(
          [
            ['contracts', 'قراردادها'],
            ['statements', 'صورت‌وضعیت‌ها'],
            ['retentions', 'سپرده حسن انجام کار'],
            ['penalties', 'جرایم قراردادی'],
          ] as Array<[TabKey, string]>
        ).map(([k, label]) => (
          <button
            key={k}
            type="button"
            onClick={() => setTab(k)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors cursor-pointer whitespace-nowrap ${
              tab === k
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-slate-100 shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === 'contracts' && (
        <div className="space-y-5">
          <SectionCard title="ثبت قرارداد جدید">
            <form onSubmit={handleCreateContract} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              <FieldLabel label="پروژه مرتبط" required>
                <select value={cProjectId} onChange={(e) => setCProjectId(e.target.value)} className={inputClass}>
                  <option value="">انتخاب پروژه…</option>
                  {state.projects.map((p) => (
                    <option key={p.id} value={p.id}>{p.name}</option>
                  ))}
                </select>
              </FieldLabel>
              <FieldLabel label="شماره قرارداد" required>
                <input type="text" value={cNum} onChange={(e) => setCNum(e.target.value)} className={inputClass} required />
              </FieldLabel>
              <FieldLabel label="موضوع و محدوده عملیات" required>
                <input type="text" value={cSubject} onChange={(e) => setCSubject(e.target.value)} className={inputClass} required />
              </FieldLabel>
              <FieldLabel label={`مبلغ قرارداد (${unit === 'IRT' ? 'تومان' : 'ریال'})`}>
                <MoneyTextField value={cAmount} onChange={setCAmount} unit={unit} />
              </FieldLabel>
              <FieldLabel label="درصد سپرده حسن انجام کار">
                <input type="number" min={0} max={100} value={cRetentionPct} onChange={(e) => setCRetentionPct(e.target.value)} className={inputClass} />
              </FieldLabel>
              <FieldLabel label="مدت قرارداد">
                <input type="text" value={cDuration} onChange={(e) => setCDuration(e.target.value)} placeholder="مثلاً ۶ ماه" className={inputClass} />
              </FieldLabel>
              <FieldLabel label="تاریخ شروع">
                <input type="text" dir="ltr" value={cStart} onChange={(e) => setCStart(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="تاریخ پایان">
                <input type="text" dir="ltr" value={cEnd} onChange={(e) => setCEnd(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="پیوست قرارداد (تصویر/PDF)">
                <label className={`${btnSecondary} w-full cursor-pointer`}>
                  <Upload className="w-4 h-4" />
                  <span className="truncate">{cAttachName || 'انتخاب فایل'}</span>
                  <input type="file" accept="image/*,.pdf" onChange={handleAttachFile} className="hidden" />
                </label>
              </FieldLabel>
              <div className="sm:col-span-2 lg:col-span-3 grid grid-cols-1 sm:grid-cols-2 gap-4">
                <FieldLabel label="شرایط پرداخت">
                  <input type="text" value={cTerms} onChange={(e) => setCTerms(e.target.value)} className={inputClass} />
                </FieldLabel>
                <FieldLabel label="شرایط جرایم (کاملاً قابل تنظیم)">
                  <input type="text" value={cPenaltyTerms} onChange={(e) => setCPenaltyTerms(e.target.value)} placeholder="بدون پیش‌فرض ثابت؛ بر اساس قرارداد" className={inputClass} />
                </FieldLabel>
              </div>
              <div className="sm:col-span-2 lg:col-span-3 flex justify-end">
                <button type="submit" className={btnPrimary}><Plus className="w-4 h-4" />ثبت قرارداد</button>
              </div>
            </form>
          </SectionCard>

          <SectionCard title="فهرست قراردادها">
            {state.contracts.length === 0 ? (
              <EmptyState title="قراردادی ثبت نشده است" description="قراردادهای کارفرما و پیمانکار را به تفکیک پروژه یا مرحله اینجا ثبت کنید." />
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {state.contracts.map((c) => {
                  const proj = state.projects.find((p) => p.id === c.projectId);
                  return (
                    <div key={c.id} className="py-3 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                      <div>
                        <div className="text-sm font-semibold">{c.subject}</div>
                        <MetaRow
                          items={[
                            `شماره ${c.contractNumber}`,
                            proj?.name,
                            c.employerName,
                            `${toPersianDigits(c.retentionPercent)}٪ سپرده`,
                            formatJalaliDisplay(c.dateJalali),
                          ]}
                        />
                        {c.attachmentDataUrl && (
                          <a
                            href={c.attachmentDataUrl}
                            download={c.attachmentName || 'contract'}
                            className="inline-block mt-1 text-xs text-[#0F3D5E] dark:text-sky-400 underline"
                          >
                            دانلود پیوست ({c.attachmentName})
                          </a>
                        )}
                      </div>
                      <div className="text-sm font-bold tabular-nums shrink-0">
                        {formatMoney(c.amountRial, unit)}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </SectionCard>
        </div>
      )}

      {tab === 'statements' && (
        <div className="space-y-5">
          <SectionCard
            title="ثبت صورت‌وضعیت کارفرما"
            subtitle="سپرده حسن انجام کار به‌عنوان «مطالبه از کارفرما» ثبت می‌شود، نه هزینه یا درآمد ازدست‌رفته."
          >
            <form onSubmit={handleCreateStatement} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              <FieldLabel label="پروژه" required>
                <select value={sProjectId} onChange={(e) => setSProjectId(e.target.value)} className={inputClass}>
                  <option value="">انتخاب…</option>
                  {state.projects.map((p) => (
                    <option key={p.id} value={p.id}>{p.name}</option>
                  ))}
                </select>
              </FieldLabel>
              <FieldLabel label="مرحله اجرایی">
                <select value={sStageId} onChange={(e) => setSStageId(e.target.value)} className={inputClass}>
                  <option value="">کل پروژه / نامشخص</option>
                  {(selectedStmtProj?.stages ?? []).map((st) => (
                    <option key={st.id} value={st.id}>{st.name}</option>
                  ))}
                </select>
              </FieldLabel>
              <FieldLabel label="شماره صورت‌وضعیت">
                <input type="text" value={sNum} onChange={(e) => setSNum(e.target.value)} placeholder="PS-101" className={inputClass} />
              </FieldLabel>
              <FieldLabel label={`مبلغ ناخالص (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required>
                <MoneyTextField value={sGross} onChange={setSGross} unit={unit} required />
              </FieldLabel>
              <FieldLabel label="درصد سپرده حسن انجام کار">
                <input type="number" min={0} max={100} value={sRetentionPct} onChange={(e) => setSRetentionPct(e.target.value)} className={inputClass} />
              </FieldLabel>
              <FieldLabel label="کسورات">
                <MoneyTextField value={sDeductions} onChange={setSDeductions} unit={unit} placeholder="۰" />
              </FieldLabel>
              <FieldLabel label="جریمه احتمالی">
                <MoneyTextField value={sPenalty} onChange={setSPenalty} unit={unit} placeholder="۰" />
              </FieldLabel>
              <FieldLabel label="تاریخ ثبت">
                <input type="text" dir="ltr" value={sDate} onChange={(e) => setSDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="تاریخ سررسید پرداخت">
                <input type="text" dir="ltr" value={sDueDate} onChange={(e) => setSDueDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="تاریخ مورد انتظار آزادسازی سپرده">
                <input type="text" dir="ltr" value={sReleaseDate} onChange={(e) => setSReleaseDate(e.target.value)} placeholder="اختیاری" className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <div className="sm:col-span-2">
                <FieldLabel label="توضیحات">
                  <input type="text" value={sDesc} onChange={(e) => setSDesc(e.target.value)} className={inputClass} />
                </FieldLabel>
              </div>
              <div className="sm:col-span-2 lg:col-span-3 flex justify-end">
                <button type="submit" className={btnPrimary}>ثبت قطعی صورت‌وضعیت</button>
              </div>
            </form>
          </SectionCard>

          <SectionCard title="صورت‌وضعیت‌های ثبت‌شده">
            {state.statements.length === 0 ? (
              <EmptyState title="صورت‌وضعیتی ثبت نشده است" description="مبلغ ناخالص، سپرده، کسورات و مانده قابل دریافت هر مرحله اینجا نمایش داده می‌شود." />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-xs">
                  <thead>
                    <tr className="border-b border-slate-200 dark:border-slate-800 text-slate-500">
                      <th className="py-2 px-2 text-right">شماره</th>
                      <th className="py-2 px-2 text-right">پروژه</th>
                      <th className="py-2 px-2 text-right">ناخالص</th>
                      <th className="py-2 px-2 text-right">سپرده</th>
                      <th className="py-2 px-2 text-right">قابل پرداخت</th>
                      <th className="py-2 px-2 text-right">سررسید</th>
                      <th className="py-2 px-2 text-right">وضعیت</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                    {state.statements.map((st) => {
                      const proj = state.projects.find((p) => p.id === st.projectId);
                      const rem = st.netPayableRial - st.receivedAmountRial;
                      return (
                        <tr key={st.id}>
                          <td className="py-2.5 px-2 font-mono-num">{st.statementNumber}</td>
                          <td className="py-2.5 px-2">{proj?.name}</td>
                          <td className="py-2.5 px-2 tabular-nums">{formatMoney(st.grossAmountRial, unit, { withUnit: false })}</td>
                          <td className="py-2.5 px-2 tabular-nums text-amber-700 dark:text-amber-400">{formatMoney(st.retentionAmountRial, unit, { withUnit: false })}</td>
                          <td className="py-2.5 px-2 tabular-nums font-semibold">{formatMoney(st.netPayableRial, unit, { withUnit: false })}</td>
                          <td className="py-2.5 px-2">{formatJalaliDisplay(st.dueDateJalali)}</td>
                          <td className="py-2.5 px-2">{rem <= 0 ? 'تسویه‌شده' : `مانده: ${formatMoney(rem, unit, { withUnit: false })}`}</td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </SectionCard>
        </div>
      )}

      {tab === 'retentions' && (
        <div className="space-y-5">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
              <div className="text-xs text-slate-500">کل سپرده باقی‌مانده نزد کارفرما</div>
              <div className="mt-1 text-lg font-bold tabular-nums text-amber-700 dark:text-amber-400">
                {formatMoney(totalHeldRetention, unit)}
              </div>
            </div>
            <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
              <div className="text-xs text-slate-500">سپرده وصول‌شده</div>
              <div className="mt-1 text-lg font-bold tabular-nums text-emerald-700 dark:text-emerald-400">
                {formatMoney(totalCollectedRetention, unit)}
              </div>
            </div>
            <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4">
              <div className="text-xs text-slate-500">حساب بانکی جهت وصول</div>
              <select
                value={collectBankId}
                onChange={(e) => setCollectBankId(e.target.value)}
                className={`${inputClass} mt-1`}
              >
                {state.bankAccounts.map((b) => (
                  <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>
                ))}
              </select>
            </div>
          </div>

          <SectionCard title="جزئیات سپرده حسن انجام کار به تفکیک پروژه و مرحله">
            {state.retentions.length === 0 ? (
              <EmptyState title="سپرده‌ای ثبت نشده است" description="هنگام ثبت صورت‌وضعیت با درصد سپرده (پیش‌فرض ۱۰٪)، مطالبات سپرده اینجا ایجاد می‌شوند." />
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {state.retentions.map((r) => {
                  const proj = state.projects.find((p) => p.id === r.projectId);
                  const stg = proj?.stages.find((s) => s.id === r.stageId);
                  const rem = r.amountRial - r.collectedAmountRial;
                  return (
                    <div key={r.id} className="py-3 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                      <div>
                        <div className="text-sm font-semibold">{proj?.name} {stg ? `— ${stg.name}` : ''}</div>
                        <MetaRow
                          items={[
                            `تاریخ آزادسازی: ${formatJalaliDisplay(r.expectedReleaseJalali)}`,
                            r.status === 'COLLECTED' ? 'وصول‌شده' : 'نزد کارفرما',
                          ]}
                        />
                      </div>
                      <div className="flex items-center gap-3">
                        <span className="text-sm font-bold tabular-nums">{formatMoney(r.amountRial, unit)}</span>
                        {rem > 0 && (
                          <button type="button" onClick={() => handleCollectRetention(r)} className={btnSecondary}>
                            ثبت وصول
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </SectionCard>
        </div>
      )}

      {tab === 'penalties' && (
        <div className="space-y-5">
          <SectionCard title="ثبت جریمه قراردادی (دوطرفه)">
            <form onSubmit={handleCreatePenalty} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <FieldLabel label="پروژه" required>
                <select value={pProjectId} onChange={(e) => setPProjectId(e.target.value)} className={inputClass}>
                  <option value="">انتخاب…</option>
                  {state.projects.map((p) => (
                    <option key={p.id} value={p.id}>{p.name}</option>
                  ))}
                </select>
              </FieldLabel>
              <FieldLabel label="طرف مشمول جریمه" required>
                <select value={pParty} onChange={(e) => setPParty(e.target.value as 'EMPLOYER' | 'CONTRACTOR')} className={inputClass}>
                  <option value="CONTRACTOR">پیمانکار (هزینه و بدهی)</option>
                  <option value="EMPLOYER">کارفرما (درآمد و مطالبه)</option>
                </select>
              </FieldLabel>
              <FieldLabel label={`مبلغ (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required>
                <MoneyTextField value={pAmount} onChange={setPAmount} unit={unit} required />
              </FieldLabel>
              <FieldLabel label="تاریخ">
                <input type="text" dir="ltr" value={pDate} onChange={(e) => setPDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <div className="sm:col-span-2 lg:col-span-3">
                <FieldLabel label="شرح و مبنای محاسبه در قرارداد">
                  <input type="text" value={pBasis} onChange={(e) => setPBasis(e.target.value)} placeholder="مثال: تأخیر طبق بند … قرارداد" className={inputClass} />
                </FieldLabel>
              </div>
              <div className="flex items-end">
                <button type="submit" className={`${btnPrimary} w-full`}>ثبت جریمه</button>
              </div>
            </form>
          </SectionCard>

          <SectionCard title="جرایم ثبت‌شده">
            {state.penalties.length === 0 ? (
              <p className="text-xs text-slate-500 py-4 text-center">جریمه‌ای ثبت نشده است.</p>
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {state.penalties.map((pen) => (
                  <div key={pen.id} className="py-2.5 flex items-center justify-between gap-2 text-sm">
                    <div>
                      <div className="font-medium">
                        {pen.party === 'EMPLOYER' ? 'جریمه کارفرما' : 'جریمه پیمانکار'} — {state.projects.find((p) => p.id === pen.projectId)?.name}
                      </div>
                      <MetaRow items={[formatJalaliDisplay(pen.dateJalali), pen.basisDescription]} />
                    </div>
                    <span className="font-bold tabular-nums">{formatMoney(pen.amountRial, unit)}</span>
                  </div>
                ))}
              </div>
            )}
          </SectionCard>
        </div>
      )}
    </div>
  );
};
