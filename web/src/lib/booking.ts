// Booking rules from requirements 2.2. The API enforces the same rules
// server-side; this copy only shapes what the form offers.
import { hoursByDay, type DayHours } from '../data/site';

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

export function hoursFor(isoDate: string): DayHours | undefined {
  return hoursByDay[weekdayOf(isoDate)];
}

/**
 * Bookable start times (minutes after midnight) for a date: every 30 minutes
 * from opening, last one an hour before closing, and at least an hour from
 * now if the date is today. Past dates get none.
 */
export function slotsFor(isoDate: string, now: Date = new Date()): number[] {
  const hours = hoursFor(isoDate);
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

/** "Monday: open 5:30–10:30 pm. Last table at 9:30 pm." */
export function hoursNote(isoDate: string): string {
  const hours = hoursFor(isoDate);
  if (!hours) return '';
  const short = (min: number) => formatTime(min).replace(':00', '').replace(/ [ap]m$/, '');
  const last = hours.close - LAST_TABLE_BEFORE_CLOSE_MIN;
  return `${WEEKDAYS[weekdayOf(isoDate)]}: open ${short(hours.open)}–${short(hours.close)} pm. Last table at ${formatTime(last)}.`;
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
export function validate(form: Omit<BookingRequest, 'time'> & { time: number | null }, now: Date = new Date()): FieldErrors {
  const errors: FieldErrors = {};
  if (!form.date || slotsFor(form.date, now).length === 0) {
    errors.date = 'Please choose a day we have tables for.';
  }
  if (form.time === null) errors.time = 'Please choose a time for your booking.';
  else if (form.date && !slotsFor(form.date, now).includes(form.time)) {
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
