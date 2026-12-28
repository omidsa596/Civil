import React from 'react';
import type { CurrencyUnit, TransactionKind } from '../../types/ledger';
import { toPersianDigits } from '../../utils/jalali';

export const TRANSACTION_KIND_LABELS: Record<TransactionKind, string> = {
  EMPLOYER_RECEIPT: 'دریافت از کارفرما',
  CREW_PAYMENT: 'پرداخت / کارکرد اکیپ',
  CREW_ADVANCE: 'علی‌الحساب اکیپ',
  DAILY_WORKER_PAYMENT: 'دستمزد روزمزد',
  PROJECT_EXPENSE: 'هزینه پروژه',
  TOOL_PURCHASE: 'خرید ابزار (سرمایه)',
  PARTNER_CONTRIBUTION: 'آورده شریک',
  PARTNER_EXPENSE_PAYMENT: 'پرداخت هزینه توسط شریک',
  PARTNER_DRAWING: 'برداشت شخصی شریک',
  PARTNER_EXECUTIVE_WAGE: 'دستمزد اجرایی شریک',
  BANK_TRANSFER: 'انتقال بین حساب‌های بانکی',
  DEBT_PAYMENT: 'پرداخت بدهی',
  RECEIVABLE_COLLECTION: 'ثبت صورت‌وضعیت / طلب',
  RETENTION_COLLECTION: 'وصول سپرده حسن انجام کار',
  PENALTY_CONTRACTOR: 'جریمه پیمانکار',
  PENALTY_EMPLOYER: 'جریمه کارفرما',
  REVERSAL_ENTRY: 'سند برگشتی',
  ADJUSTMENT: 'سند اصلاحی',
};

export const PageHeader: React.FC<{
  title: string;
  subtitle?: string;
  actions?: React.ReactNode;
}> = ({ title, subtitle, actions }) => (
  <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between border-b border-slate-200 dark:border-slate-800 pb-4 mb-6">
    <div className="min-w-0">
      <h1 className="text-xl sm:text-2xl font-bold tracking-tight text-slate-900 dark:text-slate-100">
        {title}
      </h1>
      {subtitle && (
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-400">{subtitle}</p>
      )}
    </div>
    {actions && (
      <div className="flex flex-wrap items-center gap-2 shrink-0">{actions}</div>
    )}
  </div>
);

export const SectionCard: React.FC<{
  title?: string;
  subtitle?: string;
  headerRight?: React.ReactNode;
  children: React.ReactNode;
  className?: string;
}> = ({ title, subtitle, headerRight, children, className = '' }) => (
  <section
    className={`bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl p-4 sm:p-5 ${className}`}
  >
    {(title || headerRight) && (
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between mb-4">
        <div className="min-w-0">
          {title && (
            <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
              {title}
            </h2>
          )}
          {subtitle && (
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">{subtitle}</p>
          )}
        </div>
        {headerRight && <div className="flex items-center gap-2 shrink-0">{headerRight}</div>}
      </div>
    )}
    {children}
  </section>
);

export const FieldLabel: React.FC<{
  label: string;
  required?: boolean;
  hint?: string;
  children: React.ReactNode;
}> = ({ label, required, hint, children }) => (
  <label className="block space-y-1.5">
    <span className="flex items-center justify-between text-xs font-medium text-slate-700 dark:text-slate-300">
      <span>
        {label}
        {required && <span className="text-red-600 mr-0.5">*</span>}
      </span>
      {hint && <span className="text-[11px] font-normal text-slate-400">{hint}</span>}
    </span>
    {children}
  </label>
);

export const inputClass =
  'w-full rounded-lg border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-950 px-3 py-2 text-sm text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-[#0F3D5E]/30 focus:border-[#0F3D5E] dark:focus:border-sky-500 transition-colors min-h-[42px]';

export const btnPrimary =
  'inline-flex items-center justify-center gap-1.5 rounded-lg bg-[#0F3D5E] hover:bg-[#0b2f49] dark:bg-sky-600 dark:hover:bg-sky-500 text-white px-4 py-2 text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed min-h-[40px]';

export const btnSecondary =
  'inline-flex items-center justify-center gap-1.5 rounded-lg border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 hover:bg-slate-50 dark:hover:bg-slate-800 text-slate-800 dark:text-slate-200 px-3.5 py-2 text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer disabled:opacity-50 min-h-[40px]';

export const btnDanger =
  'inline-flex items-center justify-center gap-1.5 rounded-lg border border-red-300 dark:border-red-800 bg-red-50 dark:bg-red-950/40 hover:bg-red-100 dark:hover:bg-red-900/50 text-red-700 dark:text-red-300 px-3.5 py-2 text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer min-h-[40px]';

export const MoneyTextField: React.FC<{
  value: string;
  onChange: (v: string) => void;
  unit: CurrencyUnit;
  placeholder?: string;
  required?: boolean;
}> = ({ value, onChange, unit, placeholder = 'مثلاً ۱۲٬۵۰۰٬۰۰۰', required }) => (
  <div className="relative">
    <input
      type="text"
      inputMode="numeric"
      dir="ltr"
      required={required}
      value={value}
      onChange={(e) => {
        const raw = e.target.value.replace(/[^\d۰-۹٠-٩,٬]/g, '');
        onChange(raw);
      }}
      placeholder={placeholder}
      className={`${inputClass} font-mono-num pl-16 text-right`}
    />
    <span className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-xs text-slate-500 dark:text-slate-400">
      {unit === 'IRT' ? 'تومان' : 'ریال'}
    </span>
  </div>
);

export const EmptyState: React.FC<{
  title: string;
  description: string;
  action?: React.ReactNode;
}> = ({ title, description, action }) => (
  <div className="flex flex-col items-center justify-center text-center py-12 px-4 border border-dashed border-slate-300 dark:border-slate-700 rounded-xl bg-slate-50/50 dark:bg-slate-900/40">
    <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">{title}</h3>
    <p className="mt-1.5 text-xs text-slate-500 dark:text-slate-400 max-w-md leading-relaxed">
      {description}
    </p>
    {action && <div className="mt-4 flex flex-wrap justify-center gap-2">{action}</div>}
  </div>
);

export const ConfirmModal: React.FC<{
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}> = ({
  open,
  title,
  message,
  confirmLabel = 'تأیید',
  cancelLabel = 'انصراف',
  danger = false,
  onConfirm,
  onCancel,
}) => {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 backdrop-blur-[2px] p-4 no-print">
      <div className="w-full max-w-md rounded-xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-5 shadow-xl">
        <h3 className="text-base font-bold text-slate-900 dark:text-slate-100">{title}</h3>
        <p className="mt-2 text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
          {message}
        </p>
        <div className="mt-5 flex items-center justify-end gap-2">
          <button type="button" onClick={onCancel} className={btnSecondary}>
            {cancelLabel}
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className={danger ? btnDanger : btnPrimary}
          >
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
};

export const MetaRow: React.FC<{ items: Array<string | number | undefined | null> }> = ({
  items,
}) => {
  const valid = items.filter((i) => i !== undefined && i !== null && String(i).trim() !== '');
  if (valid.length === 0) return null;
  return (
    <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-slate-500 dark:text-slate-400">
      {valid.map((item, idx) => (
        <React.Fragment key={idx}>
          {idx > 0 && <span aria-hidden="true">·</span>}
          <span>{toPersianDigits(String(item))}</span>
        </React.Fragment>
      ))}
    </div>
  );
};
