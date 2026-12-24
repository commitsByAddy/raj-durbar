// Calls to the staff API (api/.../StaffBookingController and StaffAuthController).
// The site and the API have the same origin. The session cookie is HttpOnly,
// Secure and SameSite=Strict, so the browser sends it, and scripts cannot read it.

export type Status = 'PENDING' | 'CONFIRMED' | 'DECLINED' | 'CANCELLED' | 'NO_SHOW';

/** The login of the session. The sign-in page never shows these names. */
export type Role = 'ADMIN' | 'STAFF';

/** The last staff change of a booking. {@code by} is null for a Staff session. */
export type LastChange = { by: string | null; action: string; at: string };

/** A booking as the API gives it to the staff screen. Guest fields are null when anonymised. */
export type Booking = {
  id: string;
  date: string; // YYYY-MM-DD
  time: string; // HH:mm
  partySize: number;
  status: Status;
  name: string | null;
  email: string | null;
  phone: string | null;
  notes: string | null;
  table: string | null;
  source: 'WEB' | 'STAFF';
  createdAt: string;
  anonymised: boolean;
  lastChange?: LastChange | null;
};

/** Body of POST (all fields) and PATCH (only the changed fields). "" clears email, notes or table. */
export type BookingInput = Partial<{
  date: string;
  time: string;
  partySize: number;
  name: string;
  email: string;
  phone: string;
  notes: string;
  table: string;
  status: 'CANCELLED' | 'NO_SHOW' | 'CONFIRMED';
}>;

export type FieldErrors = Partial<Record<string, string>>;

/** A failed call. {@code status} 401 means that the session ended. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly fieldErrors: FieldErrors = {},
  ) {
    super(message);
  }
}

export const GENERIC = 'Something went wrong. Please try again.';

/** One call to the staff API. Throws ApiError with a message for staff. */
export async function call<T>(method: string, path: string, body?: unknown): Promise<T> {
  let res: Response;
  try {
    res = await fetch(path, {
      method,
      headers: body === undefined ? { Accept: 'application/json' } : { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'same-origin',
      cache: 'no-store',
    });
  } catch {
    throw new ApiError(0, 'No connection. Please check the internet and try again.');
  }
  if (res.ok) {
    return (res.status === 204 ? undefined : await res.json()) as T;
  }
  // Errors are RFC 9457 problem details. CloudFront can answer 404 with the
  // site's HTML page, so do not trust the body to be JSON.
  let problem: { detail?: string; errors?: FieldErrors } = {};
  try {
    problem = await res.json();
  } catch {
    // Not JSON: use the generic message.
  }
  const message =
    res.status === 401 && path !== '/api/staff/login'
      ? 'You were signed out. Please sign in again.'
      : res.status === 404
        ? (problem.detail ?? "We couldn't find that. Please refresh.")
        : (problem.detail ?? GENERIC);
  throw new ApiError(res.status, message, problem.errors ?? {});
}

export const staffApi = {
  /** The role of this session, or null if signed out. */
  async session(): Promise<Role | null> {
    try {
      return (await call<{ role: Role }>('GET', '/api/staff/session')).role;
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) return null;
      throw e;
    }
  },
  signIn: (password: string) => call<void>('POST', '/api/staff/login', { password }),
  signOut: () => call<void>('POST', '/api/staff/logout'),

  /** Every booking from today on. */
  upcoming: async () => (await call<{ bookings: Booking[] }>('GET', '/api/staff/bookings')).bookings,
  /** The bookings of one day, also a past day. */
  day: async (date: string) =>
    (await call<{ bookings: Booking[] }>('GET', `/api/staff/bookings?date=${encodeURIComponent(date)}`)).bookings,

  add: async (input: BookingInput) => (await call<{ booking: Booking }>('POST', '/api/staff/bookings', input)).booking,
  update: async (id: string, input: BookingInput) =>
    (await call<{ booking: Booking }>('PATCH', `/api/staff/bookings/${id}`, input)).booking,
  confirm: async (id: string, message: string) =>
    (await call<{ booking: Booking }>('POST', `/api/staff/bookings/${id}:confirm`, { message: message || null })).booking,
  decline: async (id: string, message: string) =>
    (await call<{ booking: Booking }>('POST', `/api/staff/bookings/${id}:decline`, { message: message || null })).booking,
};

/** Bookings that still take a table. */
export function isActive(b: Booking): boolean {
  return b.status === 'PENDING' || b.status === 'CONFIRMED';
}

export const STATUS_LABEL: Record<Status, string> = {
  PENDING: 'Waiting for you',
  CONFIRMED: 'Confirmed',
  DECLINED: 'Declined',
  CANCELLED: 'Cancelled',
  NO_SHOW: 'No-show',
};

/** "2026-12-24" → "Thu 24 Dec" */
export function shortDay(isoDate: string): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d)).toLocaleDateString('en-GB', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    timeZone: 'UTC',
  });
}

/** "2026-12-24" plus n days. */
export function addDays(isoDate: string, n: number): string {
  const [y, m, d] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d + n)).toISOString().slice(0, 10);
}

/** Groups bookings by time, in time order. The API gives them sorted already. */
export function byTime(bookings: Booking[]): [string, Booking[]][] {
  const groups = new Map<string, Booking[]>();
  for (const b of bookings) {
    const list = groups.get(b.time) ?? [];
    list.push(b);
    groups.set(b.time, list);
  }
  return [...groups.entries()].sort(([a], [b]) => a.localeCompare(b));
}

/** Name or phone contains the search text. Spaces in phone numbers do not count. */
export function matches(b: Booking, search: string): boolean {
  const q = search.trim().toLowerCase();
  if (!q) return true;
  const digits = q.replace(/\s/g, '');
  return (b.name ?? '').toLowerCase().includes(q) || (digits !== '' && (b.phone ?? '').replace(/\s/g, '').includes(digits));
}

const ACTION_LABEL: Record<string, string> = {
  ADDED: 'Added',
  CONFIRMED: 'Confirmed',
  DECLINED: 'Declined',
  CANCELLED: 'Cancelled',
  NO_SHOW: 'Marked no-show',
  EDITED: 'Edited',
};

/** An instant as ["24 Dec", "18:02"], UK time. */
export function ukDayTime(iso: string): [string, string] {
  const d = new Date(iso);
  return [
    d.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', timeZone: 'Europe/London' }),
    d.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit', timeZone: 'Europe/London' }),
  ];
}

/** "Confirmed by Staff, 24 Dec 18:02" (Admin) or "Confirmed 24 Dec 18:02" (Staff). UK time. */
export function lastChangeText(c: LastChange): string {
  const [day, time] = ukDayTime(c.at);
  const what = ACTION_LABEL[c.action] ?? 'Changed';
  return c.by ? `${what} by ${c.by}, ${day} ${time}` : `${what} ${day} ${time}`;
}
