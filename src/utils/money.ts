import type { CurrencyUnit } from '../types/ledger';
import { toLatinDigits, toPersianDigits } from './jalali';

/**
 * Exact integer money helper.
 * All accounting storage and math uses integer Rials (safe integer, never float/double).
 */
export function parseRialInput(raw: string | number, unit: CurrencyUnit = 'IRR'): number {
  if (typeof raw === 'number') {
    if (!Number.isFinite(raw)) return 0;
    const rounded = Math.trunc(raw);
    return unit === 'IRT' ? rounded * 10 : rounded;
  }
  const cleaned = toLatinDigits(String(raw)).replace(/[^\d-]/g, '');
  if (!cleaned || cleaned === '-') return 0;
  const parsed = Number.parseInt(cleaned, 10);
  if (!Number.isSafeInteger(parsed)) {
    throw new Error('مبلغ واردشده خارج از محدوده عددی مجاز است.');
  }
  return unit === 'IRT' ? parsed * 10 : parsed;
}

export function assertIntegerRial(amount: number, label = 'مبلغ'): number {
  if (!Number.isSafeInteger(amount)) {
    throw new Error(`${label} باید عدد صحیح ریالی باشد.`);
  }
  return amount;
}

export function rialToTomanTrunc(rial: number): number {
  // Exact integer division (no float inaccuracy)
  const big = BigInt(Math.trunc(rial)) / 10n;
  return Number(big);
}

export function computePercentRial(amountRial: number, percent: number): number {
  // Convert percent up to 2 decimal places using integer math only
  const scaledPercent = BigInt(Math.round(percent * 100));
  const result = (BigInt(assertIntegerRial(amountRial)) * scaledPercent) / 10000n;
  return Number(result);
}

export function formatMoney(
  amountRial: number,
  unit: CurrencyUnit = 'IRR',
  options?: { withUnit?: boolean; signed?: boolean }
): string {
  const safe = Number.isFinite(amountRial) ? Math.trunc(amountRial) : 0;
  const isNeg = safe < 0;
  const absRial = Math.abs(safe);
  const value = unit === 'IRT' ? rialToTomanTrunc(absRial) : absRial;
  const formatted = value.toString().replace(/\B(?=(\d{3})+(?!\d))/g, '٬');
  const persian = toPersianDigits(formatted);
  const prefix = isNeg ? '−' : options?.signed && safe > 0 ? '+' : '';
  if (options?.withUnit === false) {
    return `${prefix}${persian}`;
  }
  return `${prefix}${persian} ${unit === 'IRT' ? 'تومان' : 'ریال'}`;
}

export function maskBankNumber(value?: string, shouldMask = true): string {
  if (!value || !value.trim()) return 'نامشخص';
  const clean = value.replace(/\s+/g, '');
  if (!shouldMask || clean.length <= 8) return toPersianDigits(clean);
  const start = clean.slice(0, 4);
  const end = clean.slice(-4);
  return toPersianDigits(`${start}••••${end}`);
}

export function maskCardNumber(value?: string, shouldMask = true): string {
  if (!value || !value.trim()) return 'نامشخص';
  const clean = toLatinDigits(value).replace(/[^\d]/g, '');
  if (!shouldMask) {
    return toPersianDigits(clean.replace(/(.{4})/g, '$1-').replace(/-$/, ''));
  }
  if (clean.length < 10) return toPersianDigits(clean);
  return toPersianDigits(`${clean.slice(0, 4)}-****-****-${clean.slice(-4)}`);
}
