import React, { useState } from 'react';
import { Download, Lock, Moon, Sun, Upload } from 'lucide-react';
import type { AppState, CurrencyUnit } from '../types/ledger';
import { formatJalaliDisplay, getTodayJalali, toPersianDigits } from '../utils/jalali';
import { downloadJsonFile, sha256Hex } from '../utils/storage';
import { makeId } from '../accounting/engine';
import {
  ConfirmModal,
  FieldLabel,
  MetaRow,
  PageHeader,
  SectionCard,
  btnDanger,
  btnPrimary,
  btnSecondary,
  inputClass,
} from './ui/Primitives';

export const SettingsView: React.FC<{
  state: AppState;
  initialTab?: 'settings' | 'backup' | 'about';
  onUpdateState: (updater: (prev: AppState) => AppState) => void;
  onReplaceState: (next: AppState) => void;
  onNotify: (msg: string, tone?: 'success' | 'error') => void;
}> = ({ state, initialTab = 'settings', onUpdateState, onReplaceState, onNotify }) => {
  const [tab, setTab] = useState<'settings' | 'backup' | 'about'>(initialTab);
  const [pinInput, setPinInput] = useState('');
  const [pendingRestore, setPendingRestore] = useState<AppState | null>(null);

  const handleSetPin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (pinInput.length < 4) {
      onNotify('رمز عبور باید حداقل ۴ رقم یا کاراکتر باشد.', 'error');
      return;
    }
    const hash = await sha256Hex(pinInput);
    onUpdateState((prev) => ({
      ...prev,
      settings: { ...prev.settings, pinEnabled: true, pinHash: hash },
    }));
    setPinInput('');
    onNotify('قفل برنامه فعال شد.');
  };

  const handleDisablePin = () => {
    onUpdateState((prev) => ({
      ...prev,
      settings: { ...prev.settings, pinEnabled: false, pinHash: undefined },
    }));
    onNotify('قفل برنامه غیرفعال شد.');
  };

  const handleDownloadBackup = () => {
    const dateJalali = getTodayJalali();
    const fileName = `CivilLedger_Backup_${dateJalali.replace(/\//g, '-')}.json`;
    downloadJsonFile(state, fileName);
    onUpdateState((prev) => ({
      ...prev,
      backupHistory: [
        {
          id: makeId('bak'),
          createdAt: new Date().toISOString(),
          dateJalali,
          entryCount: prev.journalEntries.length,
          projectCount: prev.projects.length,
          fileName,
        },
        ...prev.backupHistory,
      ],
    }));
    onNotify('نسخه پشتیبان با موفقیت دانلود شد.');
  };

  const handleImportFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result)) as AppState;
        if (!parsed || !Array.isArray(parsed.journalEntries) || !Array.isArray(parsed.projects)) {
          throw new Error('ساختار فایل پشتیبان معتبر نیست.');
        }
        setPendingRestore(parsed);
      } catch (err) {
        onNotify(err instanceof Error ? err.message : 'فایل پشتیبان نامعتبر است.', 'error');
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  return (
    <div>
      <PageHeader
        title="تنظیمات، پشتیبان‌گیری و درباره برنامه"
        subtitle="واحد نمایش پول، امنیت و قفل برنامه، بکاپ کامل و اطلاعات توسعه‌دهنده"
      />

      <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-200/70 dark:bg-slate-800 rounded-lg w-fit mb-6">
        {(
          [
            ['settings', 'تنظیمات'],
            ['backup', 'پشتیبان‌گیری و بازیابی'],
            ['about', 'درباره برنامه (About)'],
          ] as const
        ).map(([k, lbl]) => (
          <button
            key={k}
            type="button"
            onClick={() => setTab(k)}
            className={`px-3 py-1.5 text-xs font-medium rounded-md cursor-pointer ${
              tab === k ? 'bg-white dark:bg-slate-900 shadow-sm text-slate-900 dark:text-slate-100' : 'text-slate-600 dark:text-slate-400'
            }`}
          >
            {lbl}
          </button>
        ))}
      </div>

      {tab === 'settings' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <SectionCard title="تنظیمات نمایش و حسابداری">
            <div className="space-y-4">
              <FieldLabel label="نام مجموعه پیمانکاری">
                <input
                  type="text"
                  value={state.settings.organizationName}
                  onChange={(e) =>
                    onUpdateState((prev) => ({
                      ...prev,
                      settings: { ...prev.settings, organizationName: e.target.value },
                    }))
                  }
                  className={inputClass}
                />
              </FieldLabel>
              <FieldLabel label="واحد نمایش مبالغ" hint="ذخیره‌سازی همیشه عدد صحیح ریال است">
                <select
                  value={state.settings.displayUnit}
                  onChange={(e) =>
                    onUpdateState((prev) => ({
                      ...prev,
                      settings: { ...prev.settings, displayUnit: e.target.value as CurrencyUnit },
                    }))
                  }
                  className={inputClass}
                >
                  <option value="IRT">تومان (نمایش جایگزین)</option>
                  <option value="IRR">ریال (واحد پایه)</option>
                </select>
              </FieldLabel>
              <FieldLabel label="درصد پیش‌فرض سپرده حسن انجام کار">
                <input
                  type="number"
                  min={0}
                  max={100}
                  value={state.settings.defaultRetentionPercent}
                  onChange={(e) =>
                    onUpdateState((prev) => ({
                      ...prev,
                      settings: {
                        ...prev.settings,
                        defaultRetentionPercent: Math.max(0, Math.min(100, Number(e.target.value) || 0)),
                      },
                    }))
                  }
                  className={inputClass}
                />
              </FieldLabel>
              <div className="flex items-center justify-between pt-2 border-t border-slate-100 dark:border-slate-800">
                <span className="text-sm">ماسک شماره حساب و کارت در نمایش عمومی</span>
                <input
                  type="checkbox"
                  checked={state.settings.maskBankNumbers}
                  onChange={(e) =>
                    onUpdateState((prev) => ({
                      ...prev,
                      settings: { ...prev.settings, maskBankNumbers: e.target.checked },
                    }))
                  }
                  className="w-4 h-4 cursor-pointer"
                />
              </div>
              <div className="flex items-center justify-between pt-2 border-t border-slate-100 dark:border-slate-800">
                <span className="text-sm">پوسته نمایش</span>
                <button
                  type="button"
                  onClick={() =>
                    onUpdateState((prev) => ({
                      ...prev,
                      settings: { ...prev.settings, theme: prev.settings.theme === 'dark' ? 'light' : 'dark' },
                    }))
                  }
                  className={btnSecondary}
                >
                  {state.settings.theme === 'dark' ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
                  {state.settings.theme === 'dark' ? 'حالت روشن' : 'حالت تیره'}
                </button>
              </div>
            </div>
          </SectionCard>

          <SectionCard title="قفل امنیتی برنامه">
            {state.settings.pinEnabled ? (
              <div className="space-y-3">
                <p className="text-sm text-emerald-700 dark:text-emerald-400 flex items-center gap-2">
                  <Lock className="w-4 h-4" />
                  قفل رمز عبور برنامه فعال است.
                </p>
                <button type="button" onClick={handleDisablePin} className={btnDanger}>
                  غیرفعال‌سازی قفل برنامه
                </button>
              </div>
            ) : (
              <form onSubmit={handleSetPin} className="space-y-3">
                <FieldLabel label="تعریف رمز عبور (حداقل ۴ کاراکتر)">
                  <input
                    type="password"
                    dir="ltr"
                    value={pinInput}
                    onChange={(e) => setPinInput(e.target.value)}
                    placeholder="••••"
                    className={`${inputClass} font-mono-num text-right`}
                    required
                  />
                </FieldLabel>
                <button type="submit" className={btnPrimary}>
                  <Lock className="w-4 h-4" />
                  فعال‌سازی قفل برنامه
                </button>
              </form>
            )}
          </SectionCard>
        </div>
      )}

      {tab === 'backup' && (
        <div className="space-y-5">
          <SectionCard
            title="پشتیبان‌گیری و بازیابی اطلاعات"
            subtitle="تمامی پروژه‌ها، اسناد حسابداری دوطرفه، شرکا، اکیپ‌ها و تصاویر رسید پیوست‌شده در فایل قابل انتقال ذخیره می‌شوند."
          >
            <div className="flex flex-wrap gap-3">
              <button type="button" onClick={handleDownloadBackup} className={btnPrimary}>
                <Download className="w-4 h-4" />
                دریافت نسخه پشتیبان (JSON)
              </button>
              <label className={`${btnSecondary} cursor-pointer`}>
                <Upload className="w-4 h-4" />
                بازیابی از فایل پشتیبان
                <input type="file" accept=".json,application/json" onChange={handleImportFile} className="hidden" />
              </label>
            </div>
          </SectionCard>

          <SectionCard title="تاریخچه پشتیبان‌گیری‌ها">
            {state.backupHistory.length === 0 ? (
              <p className="text-xs text-slate-500 py-4">هنوز نسخه پشتیبانی در این دستگاه تهیه نشده است.</p>
            ) : (
              <div className="divide-y divide-slate-100 dark:divide-slate-800 text-xs">
                {state.backupHistory.map((b) => (
                  <div key={b.id} className="py-2.5 flex items-center justify-between gap-2">
                    <div>
                      <div className="font-mono-num font-medium">{b.fileName}</div>
                      <MetaRow items={[formatJalaliDisplay(b.dateJalali), `${toPersianDigits(b.projectCount)} پروژه`, `${toPersianDigits(b.entryCount)} سند`]} />
                    </div>
                  </div>
                ))}
              </div>
            )}
          </SectionCard>
        </div>
      )}

      {tab === 'about' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <SectionCard title="درباره CivilLedger AI">
            <div className="space-y-4 text-sm text-slate-700 dark:text-slate-300 leading-relaxed">
              <p>
                <strong>CivilLedger AI</strong> یک سیستم جامع حسابداری دوطرفه، مدیریت مالی، قراردادها، اکیپ‌های اجرایی و رسیدخوان هوشمند ویژه پیمانکاری اجرای سازه‌های ساختمانی است.
              </p>

              <div className="rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950/60 p-4 space-y-1.5">
                <div className="text-xs text-slate-500">توسعه‌دهنده (Developer)</div>
                <div className="text-lg font-bold text-[#0F3D5E] dark:text-sky-400 font-mono-num text-right">
                  Omidsa596
                </div>
                <div className="text-xs text-slate-500">
                  طراحی و توسعه برای مدیریت دقیق و آفلاین حسابداری پروژه‌های عمرانی
                </div>
              </div>

              <dl className="grid grid-cols-2 gap-3 pt-2 border-t border-slate-100 dark:border-slate-800 text-xs">
                <div>
                  <dt className="text-slate-500">حداقل نسخه اندروید پروژه بومی</dt>
                  <dd className="font-semibold mt-0.5">Android 10 (API 29)</dd>
                </div>
                <div>
                  <dt className="text-slate-500">معماری ذخیره مالی</dt>
                  <dd className="font-semibold mt-0.5">عدد صحیح ریال (Double-Entry)</dd>
                </div>
                <div>
                  <dt className="text-slate-500">تقویم و زبان</dt>
                  <dd className="font-semibold mt-0.5">شمسی / فارسی RTL کامل</dd>
                </div>
                <div>
                  <dt className="text-slate-500">اتوماسیون انتشار APK</dt>
                  <dd className="font-semibold mt-0.5 font-mono-num text-right">.github/workflows/build-release-apk.yml</dd>
                </div>
              </dl>
            </div>
          </SectionCard>

          <SectionCard title="سورس پروژه بومی اندروید و وضعیت پیاده‌سازی">
            <div className="space-y-2.5 text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
              <p>
                علاوه بر این نسخه تعاملی زنده، سورس کامل پروژه بومی اندروید (Kotlin + Jetpack Compose + Room + Material 3) با <span className="font-mono-num">minSdk = 29</span> در پوشه <span className="font-mono-num">/android</span> و فایل GitHub Actions workflow در مسیر <span className="font-mono-num">.github/workflows/build-release-apk.yml</span> و راهنمای فارسی کامل ساخت Keystore و Release در <span className="font-mono-num">README.md</span> قرار داده شده‌اند.
              </p>
              <ul className="space-y-1 pt-2 border-t border-slate-100 dark:border-slate-800">
                <li>• هسته حسابداری دوطرفه تراز و غیرقابل حذف فیزیکی: پیاده‌سازی و تست‌شده</li>
                <li>• پروژه‌ها، مراحل، قراردادها، صورت‌وضعیت و سپرده ۱۰٪: پیاده‌سازی‌شده</li>
                <li>• اکیپ‌های متری، علی‌الحساب بدون دوباره‌شماری و روزمزد: پیاده‌سازی‌شده</li>
                <li>• حساب شرکا، سرمایه ابزار و انتقال بین‌بانکی خنثی: پیاده‌سازی‌شده</li>
                <li>• رسیدخوان هوشمند Gemini AI با توضیح صوتی و هشدار تکرار: فعال (نیازمند اتصال سرور)</li>
                <li>• خروجی واقعی Excel (XLSX) و چاپ A4 راست‌چین PDF: فعال</li>
                <li>• ساخت APK و تست روی دستگاه Android 10 واقعی: نیازمند اجرا در GitHub Actions یا Android Studio</li>
              </ul>
              <div className="pt-3 border-t border-slate-100 dark:border-slate-800">
                <a
                  href="/api/download-github-zip"
                  download="CivilLedger-AI-GitHub.zip"
                  className={btnPrimary}
                >
                  <Download className="w-4 h-4" />
                  دانلود فایل ZIP پروژه برای GitHub
                </a>
              </div>
            </div>
          </SectionCard>
        </div>
      )}

      <ConfirmModal
        open={Boolean(pendingRestore)}
        title="هشدار بازیابی اطلاعات"
        message="بازیابی نسخه پشتیبان تمامی اطلاعات فعلی این دستگاه را جایگزین خواهد کرد. آیا پیش از ادامه از اطلاعات فعلی پشتیبان گرفته‌اید؟"
        confirmLabel="تأیید و بازیابی"
        danger
        onCancel={() => setPendingRestore(null)}
        onConfirm={() => {
          if (!pendingRestore) return;
          onReplaceState(pendingRestore);
          setPendingRestore(null);
          onNotify('بازیابی نسخه پشتیبان با موفقیت انجام شد.');
        }}
      />
    </div>
  );
};
