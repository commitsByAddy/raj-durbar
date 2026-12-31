// Opening hours: the weekly hours and the special hours (for example "Closed
// on Christmas Day"). The API is the source of truth (HLD 2.1). The hours in
// data/site.ts are built into each page, and stay if the API is down.

import { hoursByDay, lastOrdersMins, type DayHours } from '../data/site';

/** A weekday that is not in the week is closed. Day 0 = Sunday. */
export type Week = Partial<Record<number, DayHours>>;

/** A special day, as GET /api/public/special-hours gives it. */
export type Special = {
  date: string; // YYYY-MM-DD
  closed: boolean;
  opens: string | null; // HH:mm
  closes: string | null;
  note: string | null;
};

/** {@code lastOrders}: minutes before closing, for example "30", or "30–45" if the days are not the same. */
export type Hours = { week: Week; special: Special[]; lastOrders: string };

/** A day as GET /api/public/hours gives it. Closed weekdays are not in the list. */
export type ApiDay = { dayOfWeek: number; opens: string; closes: string; lastOrdersMins: number };

export const builtInHours: Hours = { week: hoursByDay, special: [], lastOrders: String(lastOrdersMins) };

const DAY_SHORT = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

/** "17:30" → 1050 */
export function minutes(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
}

/**
 * The API's answers as {@link Hours}. A missing answer keeps the built-in part.
 * An empty week also keeps the built-in week: "closed every day" is much more
 * probably a fault than a fact. To close for a holiday, staff use special hours.
 */
export function fromApi(days: ApiDay[] | null, special: Special[] | null): Hours {
  if (!days?.length) return { ...builtInHours, special: special ?? [] };
  const week: Week = {};
  for (const d of days) week[d.dayOfWeek] = { open: minutes(d.opens), close: minutes(d.closes) };
  const lo = Math.min(...days.map((d) => d.lastOrdersMins));
  const hi = Math.max(...days.map((d) => d.lastOrdersMins));
  return { week, special: special ?? [], lastOrders: lo === hi ? String(lo) : `${lo}–${hi}` };
}

/** Weekday (0 = Sunday) of a YYYY-MM-DD date. Calendar maths only, no time zone. */
export function weekdayOf(isoDate: string): number {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d)).getUTCDay();
}

export function specialOn(hours: Hours, isoDate: string): Special | undefined {
  return hours.special.find((s) => s.date === isoDate);
}

/** The staff's note for a special day, as " (Christmas Day)". Empty if there is no note. */
export function noteText(special: Special | undefined): string {
  const note = special?.note?.trim();
  return note ? ` (${note})` : '';
}

/** The hours of one date: its special hours if it has them, otherwise its weekday's. Null when closed. */
export function hoursOn(hours: Hours, isoDate: string): DayHours | null {
  const special = specialOn(hours, isoDate);
  if (special) {
    return special.closed || !special.opens || !special.closes
      ? null
      : { open: minutes(special.opens), close: minutes(special.closes) };
  }
  return hours.week[weekdayOf(isoDate)] ?? null;
}

/** 1050 → "5:30", 1020 → "5" (no am/pm). */
function clock(min: number): string {
  const h = ((Math.floor(min / 60) + 11) % 12) + 1;
  const m = min % 60;
  return m ? `${h}:${String(m).padStart(2, '0')}` : String(h);
}

const half = (min: number) => (min < 12 * 60 ? 'am' : 'pm');

/** { 1050, 1350 } → "5:30–10:30 pm"; { 690, 1320 } → "11:30 am–10 pm". */
export function rangeText(d: DayHours): string {
  return half(d.open) === half(d.close)
    ? `${clock(d.open)}–${clock(d.close)} ${half(d.close)}`
    : `${clock(d.open)} ${half(d.open)}–${clock(d.close)} ${half(d.close)}`;
}

export type HoursRow = { days: string; hours: string; dayNumbers: number[] };

/**
 * The week as short rows, Monday first: days next to each other with the same
 * hours go in one row. For example "Mon–Thu 5:30–10:30 pm", "Fri & Sat 5–11 pm".
 */
export function weekRows(week: Week): HoursRow[] {
  const order = [1, 2, 3, 4, 5, 6, 0];
  const text = (n: number) => (week[n] ? rangeText(week[n]!) : 'Closed');
  const rows: HoursRow[] = [];
  for (const n of order) {
    const last = rows[rows.length - 1];
    if (last && last.hours === text(n)) last.dayNumbers.push(n);
    else rows.push({ days: '', hours: text(n), dayNumbers: [n] });
  }
  for (const r of rows) {
    const first = DAY_SHORT[r.dayNumbers[0]];
    const end = DAY_SHORT[r.dayNumbers[r.dayNumbers.length - 1]];
    r.days = r.dayNumbers.length === 1 ? first : r.dayNumbers.length === 2 ? `${first} & ${end}` : `${first}–${end}`;
  }
  return rows;
}

async function getJson<T>(url: string): Promise<T | null> {
  try {
    const res = await fetch(url, { headers: { Accept: 'application/json' } });
    return res.ok ? ((await res.json()) as T) : null;
  } catch {
    return null;
  }
}

let loading: Promise<Hours> | null = null;

/** The hours from the API, asked for once per page. If the API cannot be reached, the built-in hours. */
export function loadHours(): Promise<Hours> {
  loading ??= Promise.all([
    getJson<ApiDay[]>('/api/public/hours'),
    getJson<{ specialHours: Special[] }>('/api/public/special-hours'),
  ]).then(([days, special]) => fromApi(Array.isArray(days) ? days : null, special?.specialHours ?? null));
  return loading;
}
