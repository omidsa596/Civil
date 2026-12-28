import React, { useState } from 'react';
import { Plus } from 'lucide-react';
import type { AppState, Crew, DailyWorker } from '../types/ledger';
import { ACCOUNT_CODES } from '../accounting/chartOfAccounts';
import { computeCrewSummary, makeId, postJournalEntry } from '../accounting/engine';
import { formatJalaliDisplay, getTodayJalali, normalizeJalaliDate, toPersianDigits } from '../utils/jalali';
import { formatMoney, parseRialInput } from '../utils/money';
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

export const CrewsView: React.FC<{
  state: AppState;
  initialTab?: 'crews' | 'daily';
  onUpdateState: (updater: (prev: AppState) => AppState) => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}> = ({ state, initialTab = 'crews', onUpdateState, onNotify }) => {
  const unit = state.settings.displayUnit;
  const [tab, setTab] = useState<'crews' | 'daily'>(initialTab);

  // Crew form
  const [crewName, setCrewName] = useState('');
  const [leaderName, setLeaderName] = useState('');
  const [crewPhone, setCrewPhone] = useState('');
  const [crewProjId, setCrewProjId] = useState(state.projects[0]?.id ?? '');
  const [opType, setOpType] = useState('قالب‌بندی و بتن‌ریزی');
  const [rateText, setRateText] = useState('');
  const [contractText, setContractText] = useState('');
  const [settlementNote, setSettlementNote] = useState('');

  // Crew Work / Advance / Settlement
  const [opCrewId, setOpCrewId] = useState(state.crews[0]?.id ?? '');
  const [opMode, setOpMode] = useState<'WORK' | 'ADVANCE' | 'SETTLE'>('ADVANCE');
  const [opDate, setOpDate] = useState(getTodayJalali());
  const [opQty, setOpQty] = useState('');
  const [opRate, setOpRate] = useState('');
  const [opDeduction, setOpDeduction] = useState('');
  const [opAmount, setOpAmount] = useState('');
  const [opOffsetAdv, setOpOffsetAdv] = useState('');
  const [opBankId, setOpBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [opDesc, setOpDesc] = useState('');

  // Daily worker form
  const [wName, setWName] = useState('');
  const [wPhone, setWPhone] = useState('');
  const [wDefaultRate, setWDefaultRate] = useState('');

  // Daily wage entry
  const [dwWorkerId, setDwWorkerId] = useState(state.dailyWorkers[0]?.id ?? '');
  const [dwProjId, setDwProjId] = useState(state.projects[0]?.id ?? '');
  const [dwUnitType, setDwUnitType] = useState<'DAY' | 'HOUR'>('DAY');
  const [dwUnits, setDwUnits] = useState('1');
  const [dwRate, setDwRate] = useState('');
  const [dwPayNow, setDwPayNow] = useState(true);
  const [dwBankId, setDwBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [dwDate, setDwDate] = useState(getTodayJalali());
  const [dwDesc, setDwDesc] = useState('');

  const handleAddCrew = (e: React.FormEvent) => {
    e.preventDefault();
    if (!crewName.trim() || !leaderName.trim() || !crewProjId) {
      onNotify('نام اکیپ، نام سرگروه و پروژه مسئول الزامی هستند.', 'error');
      return;
    }
    try {
      const c: Crew = {
        id: makeId('crew'),
        name: crewName.trim(),
        leaderName: leaderName.trim(),
        phone: crewPhone.trim(),
        projectId: crewProjId,
        operationType: opType.trim(),
        contractAmountRial: parseRialInput(contractText || '0', unit),
        ratePerMeterRial: parseRialInput(rateText || '0', unit),
        settlementMethodNote: settlementNote.trim(),
        active: true,
        createdAt: new Date().toISOString(),
      };
      onUpdateState((prev) => ({ ...prev, crews: [c, ...prev.crews] }));
      setCrewName('');
      setLeaderName('');
      setCrewPhone('');
      setOpCrewId(c.id);
      onNotify('اکیپ جدید ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت اکیپ', 'error');
    }
  };

  const handleCrewOperation = (e: React.FormEvent) => {
    e.preventDefault();
    const crew = state.crews.find((c) => c.id === opCrewId);
    if (!crew) {
      onNotify('لطفاً اکیپ را انتخاب کنید.', 'error');
      return;
    }
    try {
      const dateJalali = normalizeJalaliDate(opDate);

      if (opMode === 'WORK') {
        const qty = Number(opQty) || 0;
        const rateRial = parseRialInput(opRate || String(unit === 'IRT' ? crew.ratePerMeterRial / 10 : crew.ratePerMeterRial), unit);
        const gross = Math.round(qty * rateRial);
        const ded = parseRialInput(opDeduction || '0', unit);
        const net = gross - ded;
        if (qty <= 0 || net <= 0) {
          onNotify('مقدار کارکرد و نرخ متری معتبر وارد کنید.', 'error');
          return;
        }
        onUpdateState((prev) => {
          const posted = postJournalEntry(prev, {
            dateJalali,
            kind: 'CREW_PAYMENT',
            description: `کارکرد متری ${crew.name} (${toPersianDigits(qty)} متر) — ${opDesc.trim() || crew.operationType}`,
            projectId: crew.projectId,
            lines: [
              { accountCode: ACCOUNT_CODES.EXP_CREW_LABOR, crewId: crew.id, debitRial: net, creditRial: 0 },
              { accountCode: ACCOUNT_CODES.CREW_PAYABLE, crewId: crew.id, debitRial: 0, creditRial: net },
            ],
          });
          return {
            ...prev,
            crewWorkRecords: [
              {
                id: makeId('cw'),
                crewId: crew.id,
                projectId: crew.projectId,
                dateJalali,
                description: opDesc.trim() || crew.operationType,
                quantityMeter: qty,
                rateRial,
                grossAmountRial: gross,
                deductionRial: ded,
                netAmountRial: net,
                journalEntryId: posted.entry.id,
                createdAt: new Date().toISOString(),
              },
              ...prev.crewWorkRecords,
            ],
            journalEntries: [posted.entry, ...prev.journalEntries],
            auditLogs: [posted.audit, ...prev.auditLogs],
            nextEntrySeq: posted.nextEntrySeq,
          };
        });
        setOpQty('');
        setOpDeduction('');
        setOpDesc('');
        onNotify('کارکرد متری اکیپ در هزینه پروژه و بدهی اکیپ ثبت شد (بدون دوباره‌شماری علی‌الحساب).');
        return;
      }

      if (opMode === 'ADVANCE') {
        const bank = state.bankAccounts.find((b) => b.id === opBankId);
        const amt = parseRialInput(opAmount, unit);
        if (!bank || amt <= 0) {
          onNotify('حساب بانکی و مبلغ علی‌الحساب الزامی است.', 'error');
          return;
        }
        onUpdateState((prev) => {
          const posted = postJournalEntry(prev, {
            dateJalali,
            kind: 'CREW_ADVANCE',
            description: `پرداخت علی‌الحساب به سرگروه ${crew.name} (${crew.leaderName})${opDesc ? ` — ${opDesc}` : ''}`,
            projectId: crew.projectId,
            lines: [
              { accountCode: ACCOUNT_CODES.CREW_ADVANCE, crewId: crew.id, debitRial: amt, creditRial: 0 },
              { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: amt },
            ],
          });
          return {
            ...prev,
            crewAdvances: [
              {
                id: makeId('adv'),
                crewId: crew.id,
                projectId: crew.projectId,
                bankAccountId: bank.id,
                dateJalali,
                amountRial: amt,
                settledAmountRial: 0,
                description: opDesc.trim(),
                journalEntryId: posted.entry.id,
                createdAt: new Date().toISOString(),
              },
              ...prev.crewAdvances,
            ],
            journalEntries: [posted.entry, ...prev.journalEntries],
            auditLogs: [posted.audit, ...prev.auditLogs],
            nextEntrySeq: posted.nextEntrySeq,
          };
        });
        setOpAmount('');
        setOpDesc('');
        onNotify('علی‌الحساب اکیپ به‌عنوان پیش‌پرداخت (دارایی) ثبت شد و هنگام تسویه کسر خواهد شد.');
        return;
      }

      // SETTLE mode: reduce payable using offsetAdvance + cash from bank
      const offsetAdv = parseRialInput(opOffsetAdv || '0', unit);
      const cashAmt = parseRialInput(opAmount || '0', unit);
      const totalSettle = offsetAdv + cashAmt;
      const bank = state.bankAccounts.find((b) => b.id === opBankId);
      if (totalSettle <= 0 || (cashAmt > 0 && !bank)) {
        onNotify('مبلغ تهاتر علی‌الحساب یا پرداخت نقدی را صحیح وارد کنید.', 'error');
        return;
      }
      onUpdateState((prev) => {
        const lines = [
          { accountCode: ACCOUNT_CODES.CREW_PAYABLE, crewId: crew.id, debitRial: totalSettle, creditRial: 0 },
          ...(offsetAdv > 0
            ? [{ accountCode: ACCOUNT_CODES.CREW_ADVANCE, crewId: crew.id, debitRial: 0, creditRial: offsetAdv }]
            : []),
          ...(cashAmt > 0 && bank
            ? [{ accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: cashAmt }]
            : []),
        ];
        const posted = postJournalEntry(prev, {
          dateJalali,
          kind: 'CREW_PAYMENT',
          description: `تسویه دستمزد ${crew.name}${offsetAdv > 0 ? ' (با کسر علی‌الحساب)' : ''}${opDesc ? ` — ${opDesc}` : ''}`,
          projectId: crew.projectId,
          lines,
        });
        return {
          ...prev,
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setOpOffsetAdv('');
      setOpAmount('');
      setOpDesc('');
      onNotify('تسویه اکیپ و کسر پیش‌پرداخت بدون دوباره‌شماری ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت عملیات اکیپ', 'error');
    }
  };

  const handleAddWorker = (e: React.FormEvent) => {
    e.preventDefault();
    if (!wName.trim()) {
      onNotify('نام کارگر روزمزد الزامی است.', 'error');
      return;
    }
    try {
      const worker: DailyWorker = {
        id: makeId('wrk'),
        name: wName.trim(),
        phone: wPhone.trim(),
        defaultDailyRateRial: parseRialInput(wDefaultRate || '0', unit),
        active: true,
      };
      onUpdateState((prev) => ({ ...prev, dailyWorkers: [worker, ...prev.dailyWorkers] }));
      setDwWorkerId(worker.id);
      setWName('');
      setWPhone('');
      setWDefaultRate('');
      onNotify('کارگر روزمزد ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا', 'error');
    }
  };

  const handleAddDailyWage = (e: React.FormEvent) => {
    e.preventDefault();
    const worker = state.dailyWorkers.find((w) => w.id === dwWorkerId);
    const proj = state.projects.find((p) => p.id === dwProjId);
    if (!worker || !proj) {
      onNotify('کارگر و پروژه را انتخاب کنید.', 'error');
      return;
    }
    try {
      const units = Number(dwUnits) || 0;
      const rate = parseRialInput(dwRate || '0', unit);
      const total = Math.round(units * rate);
      if (total <= 0) {
        onNotify('تعداد و نرخ دستمزد باید مثبت باشند.', 'error');
        return;
      }
      const bank = state.bankAccounts.find((b) => b.id === dwBankId);
      if (dwPayNow && !bank) {
        onNotify('برای پرداخت نقدی، حساب بانکی را انتخاب کنید.', 'error');
        return;
      }

      onUpdateState((prev) => {
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(dwDate),
          kind: 'DAILY_WORKER_PAYMENT',
          description: `دستمزد روزمزد ${worker.name} (${toPersianDigits(units)} ${dwUnitType === 'DAY' ? 'روز' : 'ساعت'}) — ${proj.name}`,
          projectId: proj.id,
          lines: [
            { accountCode: ACCOUNT_CODES.EXP_DAILY_LABOR, workerId: worker.id, categoryId: 'cat-daily-wage', debitRial: total, creditRial: 0 },
            dwPayNow && bank
              ? { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: total }
              : { accountCode: ACCOUNT_CODES.DAILY_WORKER_PAYABLE, workerId: worker.id, debitRial: 0, creditRial: total },
          ],
        });
        return {
          ...prev,
          dailyWages: [
            {
              id: makeId('dw'),
              workerId: worker.id,
              projectId: proj.id,
              dateJalali: normalizeJalaliDate(dwDate),
              unitType: dwUnitType,
              units,
              rateRial: rate,
              totalAmountRial: total,
              paidAmountRial: dwPayNow ? total : 0,
              description: dwDesc.trim(),
              journalEntryId: posted.entry.id,
              paymentJournalEntryIds: dwPayNow ? [posted.entry.id] : [],
              createdAt: new Date().toISOString(),
            },
            ...prev.dailyWages,
          ],
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });
      setDwDesc('');
      onNotify('دستمزد کارگر روزمزد جدا از اکیپ‌های متری ثبت شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت دستمزد', 'error');
    }
  };

  return (
    <div>
      <PageHeader
        title="اکیپ‌های اجرایی و کارگران روزمزد"
        subtitle="مدیریت قرارداد متری اکیپ‌ها، علی‌الحساب‌ها بدون دوباره‌شماری و تفکیک کامل کارگران روزمزد"
      />

      <div className="flex items-center gap-1 p-1 bg-slate-200/70 dark:bg-slate-800 rounded-lg w-fit mb-6">
        <button
          type="button"
          onClick={() => setTab('crews')}
          className={`px-3 py-1.5 text-xs font-medium rounded-md cursor-pointer ${
            tab === 'crews' ? 'bg-white dark:bg-slate-900 shadow-sm text-slate-900 dark:text-slate-100' : 'text-slate-600 dark:text-slate-400'
          }`}
        >
          اکیپ‌های متری
        </button>
        <button
          type="button"
          onClick={() => setTab('daily')}
          className={`px-3 py-1.5 text-xs font-medium rounded-md cursor-pointer ${
            tab === 'daily' ? 'bg-white dark:bg-slate-900 shadow-sm text-slate-900 dark:text-slate-100' : 'text-slate-600 dark:text-slate-400'
          }`}
        >
          کارگران روزمزد
        </button>
      </div>

      {tab === 'crews' ? (
        <div className="space-y-5">
          {state.crews.length > 0 && (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              {state.crews.map((c) => {
                const cs = computeCrewSummary(state, c.id);
                const proj = state.projects.find((p) => p.id === c.projectId);
                return (
                  <SectionCard
                    key={c.id}
                    title={c.name}
                    subtitle={`سرگروه: ${c.leaderName} · ${proj?.name ?? '—'} · ${c.operationType}`}
                  >
                    <div className="grid grid-cols-2 sm:grid-cols-3 gap-3 text-xs">
                      <div>
                        <span className="text-slate-500 block">مجموع کارکرد</span>
                        <span className="font-bold tabular-nums">{formatMoney(cs.totalWorkRial, unit, { withUnit: false })}</span>
                      </div>
                      <div>
                        <span className="text-slate-500 block">مجموع علی‌الحساب داده‌شده</span>
                        <span className="font-bold tabular-nums text-amber-700 dark:text-amber-400">
                          {formatMoney(cs.totalAdvancesGivenRial, unit, { withUnit: false })}
                        </span>
                      </div>
                      <div>
                        <span className="text-slate-500 block">پرداخت نقدی</span>
                        <span className="font-bold tabular-nums">{formatMoney(cs.totalDirectPaidRial, unit, { withUnit: false })}</span>
                      </div>
                      <div>
                        <span className="text-slate-500 block">مانده بدهی به اکیپ</span>
                        <span className="font-bold tabular-nums text-red-700 dark:text-red-400">
                          {formatMoney(cs.remainingDebtToCrewRial, unit)}
                        </span>
                      </div>
                      <div>
                        <span className="text-slate-500 block">مانده پیش‌پرداخت نزد اکیپ</span>
                        <span className="font-bold tabular-nums text-emerald-700 dark:text-emerald-400">
                          {formatMoney(cs.outstandingAdvanceRial, unit)}
                        </span>
                      </div>
                    </div>
                  </SectionCard>
                );
              })}
            </div>
          )}

          {state.crews.length > 0 && (
            <SectionCard title="ثبت علی‌الحساب / کارکرد متری / تسویه اکیپ">
              <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800 rounded-lg w-fit mb-4">
                {(
                  [
                    ['ADVANCE', 'پرداخت علی‌الحساب'],
                    ['WORK', 'ثبت کارکرد متری'],
                    ['SETTLE', 'تسویه و کسر علی‌الحساب'],
                  ] as const
                ).map(([k, lbl]) => (
                  <button
                    key={k}
                    type="button"
                    onClick={() => setOpMode(k)}
                    className={`px-3 py-1.5 text-xs font-medium rounded-md cursor-pointer ${
                      opMode === k ? 'bg-white dark:bg-slate-900 shadow-sm text-slate-900 dark:text-slate-100' : 'text-slate-600 dark:text-slate-400'
                    }`}
                  >
                    {lbl}
                  </button>
                ))}
              </div>
              <form onSubmit={handleCrewOperation} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
                <FieldLabel label="اکیپ" required>
                  <select value={opCrewId} onChange={(e) => setOpCrewId(e.target.value)} className={inputClass}>
                    {state.crews.map((c) => (
                      <option key={c.id} value={c.id}>{c.name} ({c.leaderName})</option>
                    ))}
                  </select>
                </FieldLabel>
                <FieldLabel label="تاریخ شمسی">
                  <input type="text" dir="ltr" value={opDate} onChange={(e) => setOpDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
                </FieldLabel>

                {opMode === 'WORK' && (
                  <>
                    <FieldLabel label="مقدار کارکرد (متر)" required>
                      <input type="number" step="0.01" value={opQty} onChange={(e) => setOpQty(e.target.value)} className={inputClass} required />
                    </FieldLabel>
                    <FieldLabel label={`نرخ متری (${unit === 'IRT' ? 'تومان' : 'ریال'})`}>
                      <MoneyTextField value={opRate} onChange={setOpRate} unit={unit} placeholder="پیش‌فرض اکیپ" />
                    </FieldLabel>
                    <FieldLabel label="کسورات">
                      <MoneyTextField value={opDeduction} onChange={setOpDeduction} unit={unit} placeholder="۰" />
                    </FieldLabel>
                  </>
                )}

                {opMode === 'ADVANCE' && (
                  <>
                    <FieldLabel label="حساب بانکی پرداخت‌کننده" required>
                      <select value={opBankId} onChange={(e) => setOpBankId(e.target.value)} className={inputClass}>
                        <option value="">انتخاب…</option>
                        {state.bankAccounts.map((b) => (
                          <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>
                        ))}
                      </select>
                    </FieldLabel>
                    <FieldLabel label={`مبلغ علی‌الحساب (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required>
                      <MoneyTextField value={opAmount} onChange={setOpAmount} unit={unit} required />
                    </FieldLabel>
                  </>
                )}

                {opMode === 'SETTLE' && (
                  <>
                    <FieldLabel label="مبلغ تهاتر از علی‌الحساب قبلی">
                      <MoneyTextField value={opOffsetAdv} onChange={setOpOffsetAdv} unit={unit} placeholder="۰" />
                    </FieldLabel>
                    <FieldLabel label="مبلغ پرداخت نقدی جدید">
                      <MoneyTextField value={opAmount} onChange={setOpAmount} unit={unit} placeholder="۰" />
                    </FieldLabel>
                    <FieldLabel label="حساب بانکی (در صورت پرداخت نقدی)">
                      <select value={opBankId} onChange={(e) => setOpBankId(e.target.value)} className={inputClass}>
                        <option value="">انتخاب…</option>
                        {state.bankAccounts.map((b) => (
                          <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>
                        ))}
                      </select>
                    </FieldLabel>
                  </>
                )}

                <FieldLabel label="توضیحات">
                  <input type="text" value={opDesc} onChange={(e) => setOpDesc(e.target.value)} className={inputClass} />
                </FieldLabel>
                <div className="sm:col-span-2 lg:col-span-3 flex justify-end">
                  <button type="submit" className={btnPrimary}>ثبت قطعی</button>
                </div>
              </form>
            </SectionCard>
          )}

          <SectionCard title="تعریف اکیپ جدید">
            <form onSubmit={handleAddCrew} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              <FieldLabel label="نام اکیپ" required>
                <input type="text" value={crewName} onChange={(e) => setCrewName(e.target.value)} className={inputClass} required />
              </FieldLabel>
              <FieldLabel label="نام سرگروه" required>
                <input type="text" value={leaderName} onChange={(e) => setLeaderName(e.target.value)} className={inputClass} required />
              </FieldLabel>
              <FieldLabel label="شماره تماس">
                <input type="text" dir="ltr" value={crewPhone} onChange={(e) => setCrewPhone(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="پروژه مسئول" required>
                <select value={crewProjId} onChange={(e) => setCrewProjId(e.target.value)} className={inputClass} required>
                  <option value="">انتخاب پروژه…</option>
                  {state.projects.map((p) => (
                    <option key={p.id} value={p.id}>{p.name}</option>
                  ))}
                </select>
              </FieldLabel>
              <FieldLabel label="نوع عملیات">
                <input type="text" value={opType} onChange={(e) => setOpType(e.target.value)} className={inputClass} />
              </FieldLabel>
              <FieldLabel label={`نرخ متری (${unit === 'IRT' ? 'تومان' : 'ریال'})`}>
                <MoneyTextField value={rateText} onChange={setRateText} unit={unit} />
              </FieldLabel>
              <FieldLabel label="مبلغ قرارداد اکیپ">
                <MoneyTextField value={contractText} onChange={setContractText} unit={unit} />
              </FieldLabel>
              <div className="sm:col-span-2">
                <FieldLabel label="یادداشت روش تسویه (قابل تنظیم)">
                  <input type="text" value={settlementNote} onChange={(e) => setSettlementNote(e.target.value)} className={inputClass} />
                </FieldLabel>
              </div>
              <div className="sm:col-span-2 lg:col-span-3 flex justify-end">
                <button type="submit" className={btnSecondary}><Plus className="w-4 h-4" />افزودن اکیپ</button>
              </div>
            </form>
          </SectionCard>
        </div>
      ) : (
        <div className="space-y-5">
          <SectionCard title="تعریف کارگر روزمزد">
            <form onSubmit={handleAddWorker} className="grid grid-cols-1 sm:grid-cols-4 gap-4">
              <FieldLabel label="نام کارگر" required>
                <input type="text" value={wName} onChange={(e) => setWName(e.target.value)} className={inputClass} required />
              </FieldLabel>
              <FieldLabel label="تلفن">
                <input type="text" dir="ltr" value={wPhone} onChange={(e) => setWPhone(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="نرخ روزانه پیش‌فرض">
                <MoneyTextField value={wDefaultRate} onChange={setWDefaultRate} unit={unit} />
              </FieldLabel>
              <div className="flex items-end">
                <button type="submit" className={`${btnSecondary} w-full`}><Plus className="w-4 h-4" />ثبت کارگر</button>
              </div>
            </form>
          </SectionCard>

          <SectionCard title="ثبت کارکرد و دستمزد روزمزد (مستقل از اکیپ‌ها)">
            {state.dailyWorkers.length === 0 ? (
              <EmptyState title="کارگری ثبت نشده است" description="ابتدا یک کارگر روزمزد از فرم بالا تعریف کنید." />
            ) : (
              <form onSubmit={handleAddDailyWage} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                <FieldLabel label="کارگر" required>
                  <select value={dwWorkerId} onChange={(e) => setDwWorkerId(e.target.value)} className={inputClass}>
                    {state.dailyWorkers.map((w) => (
                      <option key={w.id} value={w.id}>{w.name}</option>
                    ))}
                  </select>
                </FieldLabel>
                <FieldLabel label="پروژه" required>
                  <select value={dwProjId} onChange={(e) => setDwProjId(e.target.value)} className={inputClass}>
                    <option value="">انتخاب…</option>
                    {state.projects.map((p) => (
                      <option key={p.id} value={p.id}>{p.name}</option>
                    ))}
                  </select>
                </FieldLabel>
                <FieldLabel label="تاریخ کار">
                  <input type="text" dir="ltr" value={dwDate} onChange={(e) => setDwDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
                </FieldLabel>
                <FieldLabel label="واحد کارکرد">
                  <select value={dwUnitType} onChange={(e) => setDwUnitType(e.target.value as 'DAY' | 'HOUR')} className={inputClass}>
                    <option value="DAY">روز</option>
                    <option value="HOUR">ساعت</option>
                  </select>
                </FieldLabel>
                <FieldLabel label="تعداد روز / ساعت" required>
                  <input type="number" step="0.5" min="0.5" value={dwUnits} onChange={(e) => setDwUnits(e.target.value)} className={inputClass} required />
                </FieldLabel>
                <FieldLabel label="نرخ واحد" required>
                  <MoneyTextField value={dwRate} onChange={setDwRate} unit={unit} required />
                </FieldLabel>
                <FieldLabel label="وضعیت پرداخت">
                  <label className="flex items-center gap-2 text-xs min-h-[42px] cursor-pointer">
                    <input type="checkbox" checked={dwPayNow} onChange={(e) => setDwPayNow(e.target.checked)} />
                    پرداخت نقدی همین الان
                  </label>
                </FieldLabel>
                {dwPayNow && (
                  <FieldLabel label="حساب بانکی">
                    <select value={dwBankId} onChange={(e) => setDwBankId(e.target.value)} className={inputClass}>
                      {state.bankAccounts.map((b) => (
                        <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>
                      ))}
                    </select>
                  </FieldLabel>
                )}
                <div className="sm:col-span-2 lg:col-span-3">
                  <FieldLabel label="توضیحات">
                    <input type="text" value={dwDesc} onChange={(e) => setDwDesc(e.target.value)} className={inputClass} />
                  </FieldLabel>
                </div>
                <div className="flex items-end">
                  <button type="submit" className={`${btnPrimary} w-full`}>ثبت دستمزد</button>
                </div>
              </form>
            )}
          </SectionCard>

          {state.dailyWages.length > 0 && (
            <SectionCard title="سوابق دستمزد کارگران روزمزد">
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {state.dailyWages.map((dw) => {
                  const w = state.dailyWorkers.find((x) => x.id === dw.workerId);
                  const p = state.projects.find((x) => x.id === dw.projectId);
                  return (
                    <div key={dw.id} className="py-2.5 flex items-center justify-between gap-2 text-sm">
                      <div>
                        <div className="font-medium">{w?.name} — {p?.name}</div>
                        <MetaRow items={[formatJalaliDisplay(dw.dateJalali), `${dw.units} ${dw.unitType === 'DAY' ? 'روز' : 'ساعت'}`, dw.paidAmountRial >= dw.totalAmountRial ? 'پرداخت‌شده' : 'بدهکار']} />
                      </div>
                      <span className="font-bold tabular-nums">{formatMoney(dw.totalAmountRial, unit)}</span>
                    </div>
                  );
                })}
              </div>
            </SectionCard>
          )}
        </div>
      )}
    </div>
  );
};
