import React, { useMemo, useRef, useState } from 'react';
import { AlertTriangle, Camera, CheckCircle2, Mic, MicOff, Plus, Trash2, Upload } from 'lucide-react';
import type {
  AiReceiptDraft,
  AppState,
  JournalLine,
  ReceiptRecord,
  TransactionKind,
} from '../types/ledger';
import { ACCOUNT_CODES } from '../accounting/chartOfAccounts';
import { checkDuplicateReceipt, makeId, postJournalEntry } from '../accounting/engine';
import { getTodayJalali, normalizeJalaliDate } from '../utils/jalali';
import { formatMoney, maskCardNumber, parseRialInput, rialToTomanTrunc } from '../utils/money';
import { computeImageQuickHash } from '../utils/storage';
import {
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

interface DraftSplitRow {
  id: string;
  title: string;
  amountText: string;
  projectId: string;
  categoryId: string;
}

export const ReceiptScannerView: React.FC<{
  state: AppState;
  onUpdateState: (updater: (prev: AppState) => AppState) => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}> = ({ state, onUpdateState, onNotify }) => {
  const unit = state.settings.displayUnit;
  const [imageDataUrl, setImageDataUrl] = useState<string>('');
  const [imageHash, setImageHash] = useState<string>('');
  const [userNote, setUserNote] = useState('');
  const [voiceTranscript, setVoiceTranscript] = useState('');
  const [isRecording, setIsRecording] = useState(false);
  const [analyzing, setAnalyzing] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [draft, setDraft] = useState<AiReceiptDraft | null>(null);

  // Review editable fields
  const [revAmountText, setRevAmountText] = useState('');
  const [revDate, setRevDate] = useState(getTodayJalali());
  const [revTime, setRevTime] = useState('');
  const [revKind, setRevKind] = useState<TransactionKind>('PROJECT_EXPENSE');
  const [revBankId, setRevBankId] = useState(state.bankAccounts[0]?.id ?? '');
  const [revProjectId, setRevProjectId] = useState(state.projects[0]?.id ?? '');
  const [revCrewId, setRevCrewId] = useState(state.crews[0]?.id ?? '');
  const [revPartnerId, setRevPartnerId] = useState(state.partners[0]?.id ?? '');
  const [revCategoryId, setRevCategoryId] = useState('cat-misc');
  const [revDesc, setRevDesc] = useState('');
  const [revSourceBank, setRevSourceBank] = useState('');
  const [revDestBank, setRevDestBank] = useState('');
  const [revSourceCard, setRevSourceCard] = useState('');
  const [revDestCard, setRevDestCard] = useState('');
  const [revSourceHolder, setRevSourceHolder] = useState('');
  const [revDestHolder, setRevDestHolder] = useState('');
  const [revAccountNum, setRevAccountNum] = useState('');
  const [revIban, setRevIban] = useState('');
  const [revTxNum, setRevTxNum] = useState('');
  const [revTrackNum, setRevTrackNum] = useState('');
  const [revRefNum, setRevRefNum] = useState('');
  const [revDepositNum, setRevDepositNum] = useState('');
  const [revStatus, setRevStatus] = useState('');
  const [revBankNote, setRevBankNote] = useState('');
  const [revItems, setRevItems] = useState<DraftSplitRow[]>([]);
  const [ackDuplicate, setAckDuplicate] = useState(false);
  const [previewReceipt, setPreviewReceipt] = useState<ReceiptRecord | null>(null);

  const speechRef = useRef<{ stop: () => void } | null>(null);

  const handleImageSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 6 * 1024 * 1024) {
      onNotify('حداکثر حجم تصویر رسید ۶ مگابایت است.', 'error');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      const url = String(reader.result);
      setImageDataUrl(url);
      setImageHash(computeImageQuickHash(url));
      setErrorMsg('');
    };
    reader.readAsDataURL(file);
  };

  const toggleVoiceInput = () => {
    if (isRecording) {
      speechRef.current?.stop();
      setIsRecording(false);
      return;
    }
    const w = window as unknown as {
      SpeechRecognition?: new () => {
        lang: string;
        continuous: boolean;
        interimResults: boolean;
        onresult: (ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
        stop: () => void;
      };
      webkitSpeechRecognition?: new () => {
        lang: string;
        continuous: boolean;
        interimResults: boolean;
        onresult: (ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
        stop: () => void;
      };
    };
    const SR = w.SpeechRecognition || w.webkitSpeechRecognition;
    if (!SR) {
      onNotify('تبدیل گفتار به متن زنده در این مرورگر پشتیبانی نمی‌شود؛ می‌توانید توضیح را تایپ کنید.', 'error');
      return;
    }
    const recog = new SR();
    recog.lang = 'fa-IR';
    recog.continuous = true;
    recog.interimResults = false;
    recog.onresult = (ev) => {
      let text = '';
      for (let i = 0; i < ev.results.length; i++) {
        text += ev.results[i][0].transcript + ' ';
      }
      setVoiceTranscript(text.trim());
    };
    recog.onerror = () => {
      setIsRecording(false);
      onNotify('دسترسی میکروفون یا سرویس گفتار در دسترس نیست.', 'error');
    };
    recog.onend = () => setIsRecording(false);
    speechRef.current = recog;
    setIsRecording(true);
    recog.start();
  };

  const handleAnalyze = async () => {
    if (!imageDataUrl && !userNote.trim() && !voiceTranscript.trim()) {
      onNotify('تصویر رسید یا توضیح متنی/صوتی را وارد کنید.', 'error');
      return;
    }
    setAnalyzing(true);
    setErrorMsg('');
    setAckDuplicate(false);
    try {
      const res = await fetch('/api/scan-receipt', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          imageDataUrl: imageDataUrl || undefined,
          userNote: userNote.trim(),
          voiceTranscript: voiceTranscript.trim(),
          context: {
            projects: state.projects.map((p) => ({ id: p.id, name: p.name, stages: p.stages.map((s) => s.name) })),
            crews: state.crews.map((c) => ({ id: c.id, name: c.name, leader: c.leaderName })),
            partners: state.partners.map((p) => ({ id: p.id, name: p.name })),
            categories: state.categories.map((c) => ({ id: c.id, name: c.name })),
          },
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'خطا در تحلیل رسید');
      }
      const d = data.draft as AiReceiptDraft;
      setDraft(d);
      setRevAmountText(
        d.amountRial !== null && d.amountRial > 0
          ? String(unit === 'IRT' ? rialToTomanTrunc(d.amountRial) : d.amountRial)
          : ''
      );
      setRevDate(d.dateJalali && d.dateJalali !== 'نامشخص' ? d.dateJalali : getTodayJalali());
      setRevTime(d.timeText && d.timeText !== 'نامشخص' ? d.timeText : '');
      setRevKind(d.suggestedKind || 'PROJECT_EXPENSE');
      setRevSourceBank(d.sourceBankName || 'نامشخص');
      setRevDestBank(d.destBankName || 'نامشخص');
      setRevSourceCard(d.sourceCardNumber || 'نامشخص');
      setRevDestCard(d.destCardNumber || 'نامشخص');
      setRevSourceHolder(d.sourceHolderName || 'نامشخص');
      setRevDestHolder(d.destHolderName || 'نامشخص');
      setRevAccountNum(d.accountNumber || 'نامشخص');
      setRevIban(d.iban || 'نامشخص');
      setRevTxNum(d.transactionNumber || 'نامشخص');
      setRevTrackNum(d.trackingNumber || 'نامشخص');
      setRevRefNum(d.referenceNumber || 'نامشخص');
      setRevDepositNum(d.depositNumber || 'نامشخص');
      setRevStatus(d.bankStatus || 'نامشخص');
      setRevBankNote(d.bankNote || 'نامشخص');
      setRevDesc(d.overallNote || userNote.trim() || voiceTranscript.trim());

      const matchedProj = state.projects.find((p) => d.suggestedProjectName && p.name.includes(d.suggestedProjectName));
      if (matchedProj) setRevProjectId(matchedProj.id);

      const matchedCat = state.categories.find((c) => d.suggestedCategoryName && c.name.includes(d.suggestedCategoryName));
      if (matchedCat) setRevCategoryId(matchedCat.id);

      const matchedCrew = state.crews.find((c) => d.suggestedPartnerOrCrewName && c.name.includes(d.suggestedPartnerOrCrewName));
      if (matchedCrew) setRevCrewId(matchedCrew.id);

      if (Array.isArray(d.items) && d.items.length > 0) {
        setRevItems(
          d.items.map((it) => {
            const cat = state.categories.find((c) => it.suggestedCategoryName && c.name.includes(it.suggestedCategoryName));
            return {
              id: makeId('rit'),
              title: it.title || 'قلم هزینه',
              amountText:
                it.amountRial !== null && it.amountRial > 0
                  ? String(unit === 'IRT' ? rialToTomanTrunc(it.amountRial) : it.amountRial)
                  : '',
              projectId: matchedProj?.id ?? state.projects[0]?.id ?? '',
              categoryId: cat?.id ?? 'cat-misc',
            };
          })
        );
      } else {
        setRevItems([]);
      }
      onNotify('تحلیل هوشمند انجام شد. لطفاً تمام فیلدها را بازبینی و سپس تأیید کنید.');
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'خطا در ارتباط با سرویس هوش مصنوعی');
    } finally {
      setAnalyzing(false);
    }
  };

  const duplicateCheck = useMemo(() => {
    let amountRial = 0;
    try {
      amountRial = parseRialInput(revAmountText || '0', unit);
    } catch {
      amountRial = 0;
    }
    return checkDuplicateReceipt(state, {
      trackingNumber: revTrackNum,
      referenceNumber: revRefNum,
      transactionNumber: revTxNum,
      amountRial,
      dateJalali: revDate,
      timeText: revTime,
      imageHash,
    });
  }, [state, revTrackNum, revRefNum, revTxNum, revAmountText, revDate, revTime, imageHash, unit]);

  const handleConfirmAndPost = (e: React.FormEvent) => {
    e.preventDefault();
    if (duplicateCheck.isLikelyDuplicate && !ackDuplicate) {
      onNotify('احتمال تکراری بودن رسید وجود دارد؛ در صورت اطمینان گزینه «با علم به هشدار تکراری ثبت شود» را علامت بزنید.', 'error');
      return;
    }
    const bank = state.bankAccounts.find((b) => b.id === revBankId);
    if (!bank) {
      onNotify('لطفاً حساب بانکی مرتبط را انتخاب کنید.', 'error');
      return;
    }

    try {
      const totalRial = parseRialInput(revAmountText, unit);
      if (totalRial <= 0) {
        onNotify('مبلغ رسید نامشخص یا صفر است. هرگز مبلغ حدسی ثبت نمی‌شود؛ لطفاً مبلغ دقیق را وارد کنید.', 'error');
        return;
      }

      // If multi-item split rows are present, verify exact sum!
      const lines: Array<Omit<JournalLine, 'id'>> = [];
      if (revItems.length > 0 && (revKind === 'PROJECT_EXPENSE' || revKind === 'TOOL_PURCHASE')) {
        let sum = 0;
        for (const it of revItems) {
          const itemAmt = parseRialInput(it.amountText, unit);
          if (itemAmt <= 0) {
            onNotify(`مبلغ ردیف «${it.title}» نامعتبر است.`, 'error');
            return;
          }
          sum += itemAmt;
          const cat = state.categories.find((c) => c.id === it.categoryId);
          lines.push({
            accountCode: revKind === 'TOOL_PURCHASE' ? ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT : cat?.accountCode ?? ACCOUNT_CODES.EXP_MISC,
            debitRial: itemAmt,
            creditRial: 0,
            projectId: it.projectId || undefined,
            categoryId: it.categoryId,
            description: it.title,
          });
        }
        if (sum !== totalRial) {
          onNotify(`جمع اقلام (${formatMoney(sum, unit)}) با مبلغ کل رسید (${formatMoney(totalRial, unit)}) تطابق ندارد.`, 'error');
          return;
        }
        lines.push({ accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: totalRial });
      } else {
        const cat = state.categories.find((c) => c.id === revCategoryId);
        if (revKind === 'EMPLOYER_RECEIPT' || revKind === 'RECEIVABLE_COLLECTION') {
          lines.push(
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: totalRial, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.ACCOUNTS_RECEIVABLE, debitRial: 0, creditRial: totalRial }
          );
        } else if (revKind === 'CREW_ADVANCE') {
          lines.push(
            { accountCode: ACCOUNT_CODES.CREW_ADVANCE, crewId: revCrewId, debitRial: totalRial, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: totalRial }
          );
        } else if (revKind === 'TOOL_PURCHASE') {
          lines.push(
            { accountCode: ACCOUNT_CODES.CAPITAL_TOOLS_EQUIPMENT, debitRial: totalRial, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: totalRial }
          );
        } else if (revKind === 'PARTNER_CONTRIBUTION') {
          lines.push(
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: totalRial, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.PARTNER_CAPITAL, partnerId: revPartnerId, debitRial: 0, creditRial: totalRial }
          );
        } else if (revKind === 'PARTNER_DRAWING') {
          lines.push(
            { accountCode: ACCOUNT_CODES.PARTNER_DRAWING, partnerId: revPartnerId, debitRial: totalRial, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: totalRial }
          );
        } else {
          lines.push(
            { accountCode: cat?.accountCode ?? ACCOUNT_CODES.EXP_MISC, categoryId: revCategoryId, debitRial: totalRial, creditRial: 0 },
            { accountCode: ACCOUNT_CODES.BANK_AND_CASH, bankAccountId: bank.id, debitRial: 0, creditRial: totalRial }
          );
        }
      }

      onUpdateState((prev) => {
        const recId = makeId('rec');
        const posted = postJournalEntry(prev, {
          dateJalali: normalizeJalaliDate(revDate),
          kind: revKind,
          description: revDesc.trim() || `ثبت از رسیدخوان هوشمند — ${TRANSACTION_KIND_LABELS[revKind]}`,
          projectId: revProjectId || undefined,
          receiptId: recId,
          lines,
        });

        const rec: ReceiptRecord = {
          id: recId,
          imageDataUrl: imageDataUrl || undefined,
          imageHash: imageHash || undefined,
          sourceBankName: revSourceBank,
          destBankName: revDestBank,
          sourceCardMasked: maskCardNumber(revSourceCard, true),
          destCardMasked: maskCardNumber(revDestCard, true),
          sourceHolderName: revSourceHolder,
          destHolderName: revDestHolder,
          accountNumber: revAccountNum,
          iban: revIban,
          transactionNumber: revTxNum,
          trackingNumber: revTrackNum,
          referenceNumber: revRefNum,
          depositNumber: revDepositNum,
          amountRial: totalRial,
          dateJalali: normalizeJalaliDate(revDate),
          timeText: revTime,
          bankStatus: revStatus,
          bankNote: revBankNote,
          userNote: userNote.trim(),
          voiceTranscript: voiceTranscript.trim(),
          items: revItems.map((it) => ({
            id: it.id,
            title: it.title,
            amountRial: parseRialInput(it.amountText || '0', unit),
            projectId: it.projectId || undefined,
            categoryId: it.categoryId,
            transactionKind: revKind,
          })),
          journalEntryId: posted.entry.id,
          createdAt: new Date().toISOString(),
        };

        return {
          ...prev,
          receipts: [rec, ...prev.receipts],
          journalEntries: [posted.entry, ...prev.journalEntries],
          auditLogs: [posted.audit, ...prev.auditLogs],
          nextEntrySeq: posted.nextEntrySeq,
        };
      });

      setDraft(null);
      setImageDataUrl('');
      setImageHash('');
      setUserNote('');
      setVoiceTranscript('');
      setRevItems([]);
      onNotify('رسید و سند حسابداری دوطرفه پس از تأیید شما قطعی و ذخیره شد.');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'خطا در ثبت رسید', 'error');
    }
  };

  return (
    <div>
      <PageHeader
        title="رسیدخوان هوشمند Gemini AI"
        subtitle="ارسال تصویر رسید (قرض‌الحسنه رسالت، شتاب، بین‌بانکی) همراه با توضیح متنی یا صوتی — هیچ سندی بدون بازبینی و تأیید صریح شما ثبت نمی‌شود."
      />

      <SectionCard title="۱. بارگذاری تصویر رسید و توضیح کاربر" className="mb-6">
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <div className="space-y-3">
            <div className="flex flex-wrap gap-2">
              <label className={`${btnSecondary} cursor-pointer`}>
                <Upload className="w-4 h-4" />
                انتخاب از گالری
                <input type="file" accept="image/*" onChange={handleImageSelect} className="hidden" />
              </label>
              <label className={`${btnSecondary} cursor-pointer`}>
                <Camera className="w-4 h-4" />
                ثبت با دوربین
                <input type="file" accept="image/*" capture="environment" onChange={handleImageSelect} className="hidden" />
              </label>
              <button type="button" onClick={toggleVoiceInput} className={isRecording ? btnPrimary : btnSecondary}>
                {isRecording ? <MicOff className="w-4 h-4" /> : <Mic className="w-4 h-4" />}
                {isRecording ? 'توقف ضبط صدا' : 'توضیح صوتی فارسی'}
              </button>
            </div>
            {imageDataUrl ? (
              <div className="rounded-lg border border-slate-200 dark:border-slate-700 overflow-hidden bg-slate-100 dark:bg-slate-950 max-h-72 flex items-center justify-center">
                <img src={imageDataUrl} alt="تصویر رسید انتخاب‌شده" className="max-h-72 object-contain" referrerPolicy="no-referrer" />
              </div>
            ) : (
              <div className="rounded-lg border border-dashed border-slate-300 dark:border-slate-700 py-10 px-4 text-center text-xs text-slate-500">
                تصویر رسید بانکی یا فاکتور خرید را بارگذاری کنید (همچنین می‌توانید فقط توضیح متنی/صوتی وارد کنید).
              </div>
            )}
          </div>

          <div className="space-y-3">
            <FieldLabel label="توضیح متنی کاربر">
              <textarea
                rows={3}
                value={userNote}
                onChange={(e) => setUserNote(e.target.value)}
                placeholder="مثال: این مبلغ بابت علی‌الحساب اکیپ قالب‌بندی پروژه شماره دو پرداخت شده است."
                className={inputClass}
              />
            </FieldLabel>
            <FieldLabel label="متن تبدیل‌شده از توضیح صوتی">
              <textarea
                rows={2}
                value={voiceTranscript}
                onChange={(e) => setVoiceTranscript(e.target.value)}
                placeholder="با دکمه «توضیح صوتی فارسی» صحبت کنید یا اینجا اصلاح نمایید."
                className={inputClass}
              />
            </FieldLabel>
            {errorMsg && (
              <div className="rounded-lg border border-red-300 dark:border-red-800 bg-red-50 dark:bg-red-950/40 p-3 text-xs text-red-700 dark:text-red-300">
                {errorMsg}
              </div>
            )}
            <button
              type="button"
              onClick={handleAnalyze}
              disabled={analyzing}
              className={`${btnPrimary} w-full`}
            >
              {analyzing ? 'در حال تحلیل هوشمند رسید با Gemini…' : 'تحلیل هوشمند رسید'}
            </button>
          </div>
        </div>
      </SectionCard>

      {draft && (
        <SectionCard
          title="۲. بازبینی و تأیید نهایی کاربر"
          subtitle="موارد ناخوانا با «نامشخص» علامت‌گذاری شده‌اند. تنها پس از تأیید شما سند قطعی خواهد شد."
          className="mb-6"
        >
          {draft.warnings?.length > 0 && (
            <div className="mb-4 rounded-lg border border-amber-300 dark:border-amber-700 bg-amber-50 dark:bg-amber-950/40 p-3 text-xs text-amber-900 dark:text-amber-200 space-y-1">
              <div className="font-semibold flex items-center gap-1.5">
                <AlertTriangle className="w-4 h-4" />
                نکات نیازمند بررسی:
              </div>
              {draft.warnings.map((w, i) => <div key={i}>• {w}</div>)}
            </div>
          )}

          {duplicateCheck.isLikelyDuplicate && (
            <div className="mb-4 rounded-lg border border-red-300 dark:border-red-700 bg-red-50 dark:bg-red-950/40 p-3 text-xs text-red-900 dark:text-red-200 space-y-2">
              <div className="font-bold flex items-center gap-1.5">
                <AlertTriangle className="w-4 h-4" />
                هشدار احتمال تکراری بودن رسید!
              </div>
              <div>{duplicateCheck.reasons.join(' · ')}</div>
              <label className="flex items-center gap-2 cursor-pointer font-medium">
                <input type="checkbox" checked={ackDuplicate} onChange={(e) => setAckDuplicate(e.target.checked)} />
                بررسی کردم؛ با مسئولیت خودم ثبت شود
              </label>
            </div>
          )}

          <form onSubmit={handleConfirmAndPost} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
              <FieldLabel label={`مبلغ کل (${unit === 'IRT' ? 'تومان' : 'ریال'})`} required>
                <MoneyTextField value={revAmountText} onChange={setRevAmountText} unit={unit} required />
              </FieldLabel>
              <FieldLabel label="نوع تراکنش">
                <select value={revKind} onChange={(e) => setRevKind(e.target.value as TransactionKind)} className={inputClass}>
                  {Object.entries(TRANSACTION_KIND_LABELS).map(([k, lbl]) => (
                    <option key={k} value={k}>{lbl}</option>
                  ))}
                </select>
              </FieldLabel>
              <FieldLabel label="تاریخ شمسی">
                <input type="text" dir="ltr" value={revDate} onChange={(e) => setRevDate(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="ساعت">
                <input type="text" dir="ltr" value={revTime} onChange={(e) => setRevTime(e.target.value)} className={`${inputClass} font-mono-num text-right`} />
              </FieldLabel>
              <FieldLabel label="حساب بانکی مجموعه" required>
                <select value={revBankId} onChange={(e) => setRevBankId(e.target.value)} className={inputClass} required>
                  <option value="">انتخاب…</option>
                  {state.bankAccounts.map((b) => <option key={b.id} value={b.id}>{b.bankName} — {b.ownerName}</option>)}
                </select>
              </FieldLabel>
              <FieldLabel label="پروژه مرتبط">
                <select value={revProjectId} onChange={(e) => setRevProjectId(e.target.value)} className={inputClass}>
                  <option value="">عمومی / بدون پروژه</option>
                  {state.projects.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                </select>
              </FieldLabel>
              <FieldLabel label="دسته‌بندی">
                <select value={revCategoryId} onChange={(e) => setRevCategoryId(e.target.value)} className={inputClass}>
                  {state.categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
              </FieldLabel>
              {revKind === 'CREW_ADVANCE' && (
                <FieldLabel label="اکیپ مرتبط">
                  <select value={revCrewId} onChange={(e) => setRevCrewId(e.target.value)} className={inputClass}>
                    {state.crews.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                  </select>
                </FieldLabel>
              )}
              {(revKind === 'PARTNER_CONTRIBUTION' || revKind === 'PARTNER_DRAWING') && (
                <FieldLabel label="شریک مرتبط">
                  <select value={revPartnerId} onChange={(e) => setRevPartnerId(e.target.value)} className={inputClass}>
                    {state.partners.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                  </select>
                </FieldLabel>
              )}
            </div>

            <div className="border-t border-slate-100 dark:border-slate-800 pt-3 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 text-xs">
              <FieldLabel label="شماره پیگیری (متمایز)"><input type="text" value={revTrackNum} onChange={(e) => setRevTrackNum(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="شماره ارجاع (متمایز)"><input type="text" value={revRefNum} onChange={(e) => setRevRefNum(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="شماره تراکنش (متمایز)"><input type="text" value={revTxNum} onChange={(e) => setRevTxNum(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="شماره سپرده"><input type="text" value={revDepositNum} onChange={(e) => setRevDepositNum(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="بانک مبدأ"><input type="text" value={revSourceBank} onChange={(e) => setRevSourceBank(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="بانک مقصد"><input type="text" value={revDestBank} onChange={(e) => setRevDestBank(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="صاحب حساب مبدأ"><input type="text" value={revSourceHolder} onChange={(e) => setRevSourceHolder(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="صاحب حساب مقصد"><input type="text" value={revDestHolder} onChange={(e) => setRevDestHolder(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="کارت مبدأ"><input type="text" value={revSourceCard} onChange={(e) => setRevSourceCard(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="کارت مقصد"><input type="text" value={revDestCard} onChange={(e) => setRevDestCard(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="شماره حساب / شبا"><input type="text" value={revIban !== 'نامشخص' ? revIban : revAccountNum} onChange={(e) => setRevIban(e.target.value)} className={inputClass} /></FieldLabel>
              <FieldLabel label="وضعیت بانک"><input type="text" value={revStatus} onChange={(e) => setRevStatus(e.target.value)} className={inputClass} /></FieldLabel>
            </div>

            <div className="border-t border-slate-100 dark:border-slate-800 pt-3">
              <div className="flex items-center justify-between mb-2">
                <span className="text-xs font-semibold">تفکیک چندقلمی رسید (اختیاری — جمع اقلام باید با مبلغ کل برابر باشد)</span>
                <button
                  type="button"
                  onClick={() => setRevItems((p) => [...p, { id: makeId('rit'), title: '', amountText: '', projectId: revProjectId, categoryId: revCategoryId }])}
                  className={btnSecondary}
                >
                  <Plus className="w-3.5 h-3.5" />افزودن قلم
                </button>
              </div>
              {revItems.map((it) => (
                <div key={it.id} className="grid grid-cols-1 sm:grid-cols-4 gap-2 mb-2">
                  <input type="text" placeholder="عنوان قلم" value={it.title} onChange={(e) => setRevItems((prev) => prev.map((x) => (x.id === it.id ? { ...x, title: e.target.value } : x)))} className={inputClass} />
                  <MoneyTextField value={it.amountText} onChange={(v) => setRevItems((prev) => prev.map((x) => (x.id === it.id ? { ...x, amountText: v } : x)))} unit={unit} />
                  <select value={it.projectId} onChange={(e) => setRevItems((prev) => prev.map((x) => (x.id === it.id ? { ...x, projectId: e.target.value } : x)))} className={inputClass}>
                    <option value="">بدون پروژه</option>
                    {state.projects.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
                  </select>
                  <div className="flex gap-1">
                    <select value={it.categoryId} onChange={(e) => setRevItems((prev) => prev.map((x) => (x.id === it.id ? { ...x, categoryId: e.target.value } : x)))} className={inputClass}>
                      {state.categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                    </select>
                    <button type="button" onClick={() => setRevItems((prev) => prev.filter((x) => x.id !== it.id))} className="p-2 text-red-600 cursor-pointer"><Trash2 className="w-4 h-4" /></button>
                  </div>
                </div>
              ))}
            </div>

            <FieldLabel label="توضیحات نهایی سند">
              <input type="text" value={revDesc} onChange={(e) => setRevDesc(e.target.value)} className={inputClass} />
            </FieldLabel>

            <div className="flex items-center justify-end gap-2">
              <button type="button" onClick={() => setDraft(null)} className={btnSecondary}>انصراف</button>
              <button type="submit" className={btnPrimary}>
                <CheckCircle2 className="w-4 h-4" />
                تأیید صریح و ثبت قطعی سند
              </button>
            </div>
          </form>
        </SectionCard>
      )}

      <SectionCard title="آرشیو رسیدهای پیوست‌شده" subtitle="تصویر اصلی هر رسید به سند مالی مربوط متصل است.">
        {state.receipts.length === 0 ? (
          <p className="text-xs text-slate-500 py-4 text-center">هنوز رسیدی در سیستم ثبت نشده است.</p>
        ) : (
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {state.receipts.map((r) => (
              <div key={r.id} className="py-3 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-sm font-medium truncate">
                    {r.destHolderName && r.destHolderName !== 'نامشخص' ? `مقصد: ${r.destHolderName}` : 'رسید بانکی'}
                  </div>
                  <MetaRow items={[r.dateJalali, r.trackingNumber && `پیگیری: ${r.trackingNumber}`, r.referenceNumber && `ارجاع: ${r.referenceNumber}`]} />
                </div>
                <div className="flex items-center gap-3 shrink-0">
                  <span className="text-xs font-bold tabular-nums">{formatMoney(r.amountRial, unit)}</span>
                  {r.imageDataUrl && (
                    <button type="button" onClick={() => setPreviewReceipt(r)} className={btnSecondary}>مشاهده تصویر</button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </SectionCard>

      {previewReceipt?.imageDataUrl && (
        <div className="fixed inset-0 z-50 bg-slate-950/75 flex items-center justify-center p-4 no-print" onClick={() => setPreviewReceipt(null)}>
          <div className="bg-white dark:bg-slate-900 rounded-xl p-4 max-w-2xl w-full" onClick={(e) => e.stopPropagation()}>
            <img src={previewReceipt.imageDataUrl} alt="تصویر رسید" className="w-full max-h-[75vh] object-contain rounded-lg" referrerPolicy="no-referrer" />
            <div className="mt-3 flex justify-end">
              <button type="button" onClick={() => setPreviewReceipt(null)} className={btnSecondary}>بستن</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
