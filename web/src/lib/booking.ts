// Booking rules from requirements 2.2. The API enforces the same rules
// server-side; this copy only shapes what the form offers.
import type { DayHours } from '../data/site';
import { builtInHours, hoursOn, rangeText, specialOn, type Hours } from './hours';

export const MIN_NOTICE_MIN = 60;
export const SLOT_STEP_MIN = 30;
/** Last table is this long before closing. */
export const LAST_TABLE_BEFORE_CLOSE_MIN = 60;
export const MIN_GUESTS = 1;
export const MAX_GUESTS = 8;

const TZ = 'Europe/London';
const WEEKDAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

/** Today's date (YYYY-MM-DD) and minutes after midnight, in UK time. */
export function londonNow(now: Date = new Date()): { date: string; minutes: number } {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-GB', {
      timeZone: TZ,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    })
      .formatToParts(now)
      .map((p) => [p.type, p.value]),
  );
  return {
    date: `${parts.year}-${parts.month}-${parts.day}`,
    minutes: Number(parts.hour) * 60 + Number(parts.minute),
  };
}

/** Weekday (0 = Sunday) of a YYYY-MM-DD date. Calendar maths only, no time zone. */
export function weekdayOf(isoDate: string): number {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d)).getUTCDay();
}

export function hoursFor(isoDate: string, hours: Hours = builtInHours): DayHours | null {
  return hoursOn(hours, isoDate);
}

/**
 * Bookable start times (minutes after midnight) for a date: every 30 minutes
 * from opening, last one an hour before closing, and at least an hour from
 * now if the date is today. Past dates and closed days get none.
 */
export function slotsFor(isoDate: string, now: Date = new Date(), week: Hours = builtInHours): number[] {
  const hours = hoursFor(isoDate, week);
  if (!hours) return [];
  const today = londonNow(now);
  if (isoDate < today.date) return [];
  const earliest = isoDate === today.date ? today.minutes + MIN_NOTICE_MIN : 0;
  const slots: number[] = [];
  for (let t = hours.open; t <= hours.close - LAST_TABLE_BEFORE_CLOSE_MIN; t += SLOT_STEP_MIN) {
    if (t >= earliest) slots.push(t);
  }
  return slots;
}

/** 1050 → "5:30 pm", 1020 → "5 pm" style used across the design ("5:30 pm"). */
export function formatTime(minutes: number): string {
  const h24 = Math.floor(minutes / 60);
  const m = minutes % 60;
  const h12 = ((h24 + 11) % 12) + 1;
  const suffix = h24 < 12 ? 'am' : 'pm';
  return `${h12}:${String(m).padStart(2, '0')} ${suffix}`;
}

/** 1050 → "17:30", the format the API takes. */
export function toApiTime(minutes: number): string {
  return `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
}

/**
 * "Monday: open 5:30–10:30 pm. Last table at 9:30 pm." On a special day, the
 * date and the staff's note: "Thursday 25 December: closed (Christmas Day)."
 */
export function hoursNote(isoDate: string, week: Hours = builtInHours): string {
  const special = specialOn(week, isoDate);
  const hours = hoursFor(isoDate, week);
  const note = special?.note?.trim() ? ` (${special.note.trim()})` : '';
  const day = special ? formatDate(isoDate) : WEEKDAYS[weekdayOf(isoDate)];
  if (!hours) return `${day}: closed${note}.`;
  const last = hours.close - LAST_TABLE_BEFORE_CLOSE_MIN;
  return `${day}: ${special ? 'special hours' : 'open'} ${rangeText(hours)}${note}. Last table at ${formatTime(last)}.`;
}

/** "Friday 5 December" */
export function formatDate(isoDate: string): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Intl.DateTimeFormat('en-GB', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }).format(
    new Date(Date.UTC(y, m - 1, d)),
  );
}

export function clampGuests(n: number): number {
  return Math.min(MAX_GUESTS, Math.max(MIN_GUESTS, n));
}

/** Request body for POST /api/bookings. */
export type BookingRequest = {
  date: string; // YYYY-MM-DD
  time: string; // HH:mm, 24-hour, UK time
  partySize: number; // 1–8
  name: string;
  email: string;
  phone: string;
  notes: string; // may be empty
  /** Honeypot: hidden from people, must arrive empty. */
  website: string;
};

export type FieldErrors = Partial<Record<'date' | 'time' | 'name' | 'email' | 'phone' | 'notes', string>>;

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Client-side checks; messages are written for the guest. */
export function validate(
  form: Omit<BookingRequest, 'time'> & { time: number | null },
  now: Date = new Date(),
  hours: Hours = builtInHours,
): FieldErrors {
  const errors: FieldErrors = {};
  if (!form.date || slotsFor(form.date, now, hours).length === 0) {
    errors.date = 'Please choose a day we have tables for.';
  }
  if (form.time === null) errors.time = 'Please choose a time for your booking.';
  else if (form.date && !slotsFor(form.date, now, hours).includes(form.time)) {
    errors.time = 'That time is no longer available. Please choose another.';
  }
  if (!form.name.trim()) errors.name = 'Please enter your name.';
  else if (form.name.trim().length > 100) errors.name = 'Please keep your name under 100 characters.';
  if (!form.email.trim()) errors.email = 'Please enter your email address, so we can confirm your table.';
  else if (!EMAIL_RE.test(form.email.trim())) errors.email = 'Please check your email address, for example name@example.com.';
  const digits = form.phone.replace(/\D/g, '');
  if (!form.phone.trim()) errors.phone = 'Please enter your phone number.';
  else if (!/^[\d\s()+-]+$/.test(form.phone) || digits.length < 10 || digits.length > 13) {
    errors.phone = 'Please check your phone number, for example 07700 900123.';
  }
  if (form.notes.length > 500) errors.notes = 'Please keep this under 500 characters.';
  return errors;
}
