const PERSIAN_DIGITS = ['۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹'];
const ARABIC_DIGITS = ['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'];

export function toPersianDigits(value: string | number): string {
  return String(value).replace(/\d/g, (d) => PERSIAN_DIGITS[Number(d)]);
}

export function toLatinDigits(value: string): string {
  let out = String(value);
  for (let i = 0; i < 10; i++) {
    out = out.replaceAll(PERSIAN_DIGITS[i], String(i));
    out = out.replaceAll(ARABIC_DIGITS[i], String(i));
  }
  return out;
}

export function gregorianToJalali(gy: number, gm: number, gd: number): [number, number, number] {
  const gdm = [0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334];
  let gy2 = gm > 2 ? gy + 1 : gy;
  let days =
    355666 +
    365 * gy +
    Math.floor((gy2 + 3) / 4) -
    Math.floor((gy2 + 99) / 100) +
    Math.floor((gy2 + 399) / 400) +
    gd +
    gdm[gm - 1];
  let jy = -1595 + 33 * Math.floor(days / 12053);
  days %= 12053;
  jy += 4 * Math.floor(days / 1461);
  days %= 1461;
  if (days > 365) {
    jy += Math.floor((days - 1) / 365);
    days = (days - 1) % 365;
  }
  const jm = days < 186 ? 1 + Math.floor(days / 31) : 7 + Math.floor((days - 186) / 30);
  const jd = 1 + (days < 186 ? days % 31 : (days - 186) % 30);
  return [jy, jm, jd];
}

export function pad2(n: number): string {
  return String(n).padStart(2, '0');
}

export function getTodayJalali(): string {
  const now = new Date();
  const [jy, jm, jd] = gregorianToJalali(now.getFullYear(), now.getMonth() + 1, now.getDate());
  return `${jy}/${pad2(jm)}/${pad2(jd)}`;
}

export function getNowTimeText(): string {
  const now = new Date();
  return `${pad2(now.getHours())}:${pad2(now.getMinutes())}`;
}

export function formatJalaliDisplay(jalali?: string): string {
  if (!jalali || jalali === 'نامشخص') return 'نامشخص';
  return toPersianDigits(jalali);
}

export function normalizeJalaliDate(input?: string): string {
  if (!input) return getTodayJalali();
  const latin = toLatinDigits(input).trim().replace(/-/g, '/');
  const match = latin.match(/^(\d{4})\/(\d{1,2})\/(\d{1,2})$/);
  if (!match) return getTodayJalali();
  return `${match[1]}/${pad2(Number(match[2]))}/${pad2(Number(match[3]))}`;
}

export function isDateInRange(dateJalali: string, fromJalali?: string, toJalali?: string): boolean {
  const d = normalizeJalaliDate(dateJalali);
  if (fromJalali && fromJalali.trim()) {
    const f = toLatinDigits(fromJalali).trim().replace(/-/g, '/');
    if (d < f) return false;
  }
  if (toJalali && toJalali.trim()) {
    const t = toLatinDigits(toJalali).trim().replace(/-/g, '/');
    if (d > t) return false;
  }
  return true;
}

export function getCurrentJalaliYear(): number {
  const now = new Date();
  return gregorianToJalali(now.getFullYear(), now.getMonth() + 1, now.getDate())[0];
}
