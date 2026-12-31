import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { formatDate, londonNow } from '../../lib/booking';

/** "19:30" → 1170 */
function toMinutes(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
}
import {
  ApiError,
  GENERIC,
  STATUS_LABEL,
  addDays,
  byTime,
  isActive,
  lastChangeText,
  matches,
  shortDay,
  staffApi,
  type Booking,
  type Status,
} from '../../lib/staffApi';
import BookingEditor from './BookingEditor';
import DecisionDialog from './DecisionDialog';
import Modal from './Modal';

type Props = { onSignedOut: (e: ApiError) => void };

type Filter = 'active' | 'all' | Status;

const FILTERS: [Filter, string][] = [
  ['active', 'Booked'],
  ['PENDING', 'Waiting'],
  ['CONFIRMED', 'Confirmed'],
  ['CANCELLED', 'Cancelled'],
  ['DECLINED', 'Declined'],
  ['NO_SHOW', 'No-show'],
  ['all', 'All'],
];

/** New requests show without a reload (requirements.md 2.3). */
const REFRESH_MS = 30_000;

type Editor = { mode: 'add'; date: string } | { mode: 'edit'; booking: Booking };
type Decision = { booking: Booking; kind: 'confirm' | 'decline' };
type StatusChange = { booking: Booking; to: 'CANCELLED' | 'NO_SHOW' | 'CONFIRMED' };

export default function Bookings({ onSignedOut }: Props) {
  const today = londonNow().date;
  const [day, setDay] = useState(today);
  const [upcoming, setUpcoming] = useState<Booking[] | null>(null);
  const [past, setPast] = useState<Booking[] | null>(null);
  // A past day that did not load: its message, and a counter to try again.
  const [pastError, setPastError] = useState('');
  const [pastTry, setPastTry] = useState(0);
  const [filter, setFilter] = useState<Filter>('active');
  const [search, setSearch] = useState('');
  const [error, setError] = useState('');
  const [flash, setFlash] = useState('');
  const [editor, setEditor] = useState<Editor | null>(null);
  const [decision, setDecision] = useState<Decision | null>(null);
  const [change, setChange] = useState<StatusChange | null>(null);
  const [busy, setBusy] = useState(false);
  const seenPending = useRef<Set<string> | null>(null);
  // Goes up on each local change. A load that started before the change is out of date.
  const version = useRef(0);
  const flashTimer = useRef<number | undefined>(undefined);
  const [fresh, setFresh] = useState<Set<string>>(new Set());

  const fail = useCallback(
    (e: unknown) => {
      if (e instanceof ApiError && e.status === 401) {
        onSignedOut(e);
        return;
      }
      setError(e instanceof ApiError ? e.message : GENERIC);
    },
    [onSignedOut],
  );

  const load = useCallback(async () => {
    const v = version.current;
    try {
      const list = await staffApi.upcoming();
      if (v !== version.current) return;
      setUpcoming(list);
      setError('');
      // Mark requests that came in since the last load as new.
      const pendingIds = list.filter((b) => b.status === 'PENDING').map((b) => b.id);
      if (seenPending.current) {
        const added = pendingIds.filter((id) => !seenPending.current!.has(id));
        if (added.length) setFresh((old) => new Set([...old, ...added]));
      }
      seenPending.current = new Set(pendingIds);
    } catch (e) {
      fail(e);
    }
  }, [fail]);

  useEffect(() => {
    load();
    const timer = window.setInterval(load, REFRESH_MS);
    return () => window.clearInterval(timer);
  }, [load]);

  // A past day is not in the "from today on" list.
  useEffect(() => {
    // Do not show the list of the previous day under the new date.
    setPast(null);
    setPastError('');
    if (day >= today) return;
    let stale = false;
    staffApi
      .day(day)
      .then((list) => !stale && setPast(list))
      .catch((e) => {
        if (stale) return;
        if (e instanceof ApiError && e.status === 401) fail(e);
        else setPastError(e instanceof ApiError ? e.message : GENERIC);
      });
    return () => {
      stale = true;
    };
  }, [day, today, fail, pastTry]);

  const pending = useMemo(() => (upcoming ?? []).filter((b) => b.status === 'PENDING'), [upcoming]);

  // The tab title shows waiting requests, so they are seen from another tab too.
  useEffect(() => {
    document.title = pending.length ? `(${pending.length}) Bookings · Raj Durbar` : 'Bookings · Raj Durbar';
  }, [pending.length]);

  const dayList = useMemo(
    () => (day < today ? (past ?? []) : (upcoming ?? []).filter((b) => b.date === day)),
    [day, today, past, upcoming],
  );
  const shown = dayList.filter(
    (b) => (filter === 'all' || (filter === 'active' ? isActive(b) : b.status === filter)) && matches(b, search),
  );
  const booked = dayList.filter(isActive);
  const guests = booked.reduce((n, b) => n + b.partySize, 0);

  const countFor = (date: string) => (upcoming ?? []).filter((b) => b.date === date && isActive(b)).length;
  const days = Array.from({ length: 7 }, (_, i) => addDays(today, i));

  /** Puts a changed booking into the lists without a full reload. */
  function replace(updated: Booking, note: string) {
    const swap = (list: Booking[] | null) => {
      if (!list) return list;
      const rest = list.filter((b) => b.id !== updated.id);
      return [...rest, updated].sort((a, b) => (a.date + a.time).localeCompare(b.date + b.time));
    };
    setUpcoming((list) => (updated.date >= today ? swap(list) : list?.filter((b) => b.id !== updated.id) ?? null));
    // The past list holds one day only.
    setPast((list) => (updated.date === day ? swap(list) : (list?.filter((b) => b.id !== updated.id) ?? null)));
    version.current++;
    setFresh((old) => {
      const next = new Set(old);
      next.delete(updated.id);
      return next;
    });
    setFlash(note);
    window.clearTimeout(flashTimer.current);
    flashTimer.current = window.setTimeout(() => setFlash(''), 6000);
  }

  async function applyChange() {
    if (!change) return;
    setBusy(true);
    try {
      const b = await staffApi.update(change.booking.id, { status: change.to });
      const who = b.name ?? 'Booking';
      replace(b, change.to === 'CANCELLED' ? `${who}: cancelled.` : change.to === 'NO_SHOW' ? `${who}: marked as no-show.` : `${who}: back to confirmed.`);
      setChange(null);
    } catch (e) {
      setChange(null);
      // Load first: a good load clears the error, and this error must stay.
      await load();
      fail(e);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="staff-main">
      <div className="staff-bar">
        <nav className="staff-days" aria-label="Day">
          {days.map((d, i) => (
            <button
              key={d}
              type="button"
              className={`staff-day${d === day ? ' is-current' : ''}`}
              aria-pressed={d === day}
              onClick={() => setDay(d)}
            >
              <strong>{i === 0 ? 'Today' : i === 1 ? 'Tomorrow' : shortDay(d).split(' ')[0]}</strong>
              <span>{shortDay(d).split(' ').slice(1).join(' ')}</span>
              <span>{upcoming ? `${countFor(d)} booked` : '…'}</span>
            </button>
          ))}
          <label className="staff-day staff-day--pick">
            <span>Other day</span>
            <input type="date" value={days.includes(day) ? '' : day} onChange={(e) => e.target.value && setDay(e.target.value)} />
          </label>
        </nav>
        <button type="button" className="staff-btn staff-btn--accent" onClick={() => setEditor({ mode: 'add', date: day < today ? today : day })}>
          + Add a booking
        </button>
      </div>

      {error && (
        <p className="staff-error staff-banner" role="alert">
          {error}
        </p>
      )}
      <p className="staff-flash" role="status">
        {flash}
      </p>

      {pending.length > 0 && (
        <section className="staff-requests" aria-labelledby="requests-title">
          <h2 id="requests-title">
            Requests waiting for you <span className="staff-count">{pending.length}</span>
          </h2>
          <p className="staff-muted">Confirm or decline each request. The guest gets an email.</p>
          {pending.map((b) => (
            <Card
              key={b.id}
              booking={b}
              showDay
              isNew={fresh.has(b.id)}
              onEdit={() => setEditor({ mode: 'edit', booking: b })}
              onDecide={(kind) => setDecision({ booking: b, kind })}
              onChange={(to) => setChange({ booking: b, to })}
            />
          ))}
        </section>
      )}

      <section aria-labelledby="day-title">
        <div className="staff-dayhead">
          <h2 id="day-title">{formatDate(day)}</h2>
          {day === today && <span className="staff-badge">Today</span>}
        </div>
        <div className="staff-stats">
          <div>
            <span>Bookings</span>
            <strong>{booked.length}</strong>
          </div>
          <div>
            <span>Guests expected</span>
            <strong>{guests}</strong>
          </div>
          <div className={booked.some((b) => b.status === 'PENDING') ? 'is-alert' : ''}>
            <span>Waiting for you</span>
            <strong>{booked.filter((b) => b.status === 'PENDING').length}</strong>
          </div>
        </div>

        <div className="staff-tools">
          <div className="staff-filters" role="group" aria-label="Show">
            {FILTERS.map(([f, label]) => (
              <button key={f} type="button" className={`staff-chip${filter === f ? ' is-current' : ''}`} aria-pressed={filter === f} onClick={() => setFilter(f)}>
                {label}
              </button>
            ))}
          </div>
          <label className="staff-search">
            <span>Find a booking</span>
            <input type="search" placeholder="Name or phone number" value={search} onChange={(e) => setSearch(e.target.value)} />
          </label>
        </div>

        {pastError ? (
          <div className="staff-empty" role="alert">
            <p className="staff-error">{pastError}</p>
            <button type="button" className="staff-btn staff-btn--outline" onClick={() => setPastTry((n) => n + 1)}>
              Try again
            </button>
          </div>
        ) : upcoming === null || (day < today && past === null) ? (
          <p className="staff-wait">Loading bookings…</p>
        ) : shown.length === 0 ? (
          <p className="staff-empty">{dayList.length === 0 ? 'No bookings on this day.' : 'No bookings match.'}</p>
        ) : (
          byTime(shown).map(([time, list]) => (
            <div key={time} className="staff-slot">
              <h3>
                {time}{' '}
                <span>
                  {list.length} {list.length === 1 ? 'booking' : 'bookings'} · {list.reduce((n, b) => n + b.partySize, 0)} guests
                </span>
              </h3>
              {list.map((b) => (
                <Card
                  key={b.id}
                  booking={b}
                  isNew={fresh.has(b.id)}
                  onEdit={() => setEditor({ mode: 'edit', booking: b })}
                  onDecide={(kind) => setDecision({ booking: b, kind })}
                  onChange={(to) => setChange({ booking: b, to })}
                />
              ))}
            </div>
          ))
        )}
      </section>

      {editor && (
        <BookingEditor
          editor={editor}
          today={today}
          onClose={() => setEditor(null)}
          onSaved={(b, added) => {
            setEditor(null);
            // The API emails a new booking only if it has an address and its time is still to come.
            const now = londonNow();
            const toCome = b.date > now.date || (b.date === now.date && toMinutes(b.time) > now.minutes);
            replace(b, `${b.name ?? 'Booking'}: ${added ? 'added' : 'saved'}.${added && b.email && toCome ? ' We emailed the guest.' : ''}`);
            if (added) setDay(b.date);
          }}
          onFailed={(e) => {
            if (e.status === 401) onSignedOut(e);
            if (e.status === 409) load();
          }}
        />
      )}
      {decision && (
        <DecisionDialog
          decision={decision}
          onClose={() => setDecision(null)}
          onDone={(b) => {
            setDecision(null);
            replace(
              b,
              `${b.name ?? 'Booking'}: ${b.status === 'CONFIRMED' ? 'confirmed' : 'declined'}. ${b.email ? 'We emailed the guest.' : 'There is no email address. Phone the guest.'}`,
            );
          }}
          onFailed={(e) => {
            setDecision(null);
            // Load first: a good load clears the error, and this error must stay.
            load().then(() => fail(e));
          }}
        />
      )}
      {change && (
        <Modal title={change.to === 'CANCELLED' ? 'Cancel this booking?' : change.to === 'NO_SHOW' ? 'Mark as no-show?' : 'Undo no-show?'} onClose={() => setChange(null)}>
          <p>
            {change.booking.name}, {change.booking.partySize} guests, {shortDay(change.booking.date)} at {change.booking.time}.
          </p>
          {change.to === 'CANCELLED' && <p className="staff-muted">The guest does not get an email. Tell them if they don't know.</p>}
          <div className="staff-actions">
            <button type="button" className="staff-btn staff-btn--primary" disabled={busy} onClick={applyChange}>
              {change.to === 'CANCELLED' ? 'Cancel booking' : change.to === 'NO_SHOW' ? 'Mark no-show' : 'Back to confirmed'}
            </button>
            <button type="button" className="staff-btn staff-btn--outline" onClick={() => setChange(null)}>
              Keep it
            </button>
          </div>
        </Modal>
      )}
    </main>
  );
}

type CardProps = {
  booking: Booking;
  showDay?: boolean;
  isNew?: boolean;
  onEdit: () => void;
  onDecide: (kind: 'confirm' | 'decline') => void;
  onChange: (to: 'CANCELLED' | 'NO_SHOW' | 'CONFIRMED') => void;
};

function Card({ booking: b, showDay, isNew, onEdit, onDecide, onChange }: CardProps) {
  const who = b.name ?? 'Guest details removed';
  return (
    <article className={`staff-booking is-${b.status.toLowerCase()}`} aria-label={`${who}, ${b.partySize} guests at ${b.time}`}>
      <div className="staff-booking__info">
        <p className="staff-booking__who">
          {showDay && (
            <span className="staff-when">
              {shortDay(b.date)} · {b.time}
            </span>
          )}
          <strong>{who}</strong> <span className="staff-guests">{b.partySize} guests</span>
          {isNew && <span className="staff-new">New</span>}
          <span className={`staff-status staff-status--${b.status.toLowerCase()}`}>{STATUS_LABEL[b.status]}</span>
        </p>
        <p className="staff-booking__meta">
          {b.table && <span>Table {b.table}</span>}
          {b.phone && <a href={`tel:${b.phone.replace(/\s/g, '')}`}>{b.phone}</a>}
          {b.email && <span>{b.email}</span>}
          <span>{b.source === 'WEB' ? 'Booked online' : 'Booked by staff'}</span>
          {b.partySize >= 7 && <span className="staff-flag">Large table</span>}
        </p>
        {b.notes && <p className="staff-notes">{b.notes}</p>}
        {b.lastChange && <p className="staff-changed">{lastChangeText(b.lastChange)}</p>}
      </div>
      {!b.anonymised && (
        <div className="staff-booking__actions">
          {b.status === 'PENDING' && (
            <>
              <button type="button" className="staff-btn staff-btn--primary" onClick={() => onDecide('confirm')}>
                Confirm
              </button>
              <button type="button" className="staff-btn staff-btn--outline" onClick={() => onDecide('decline')}>
                Decline
              </button>
            </>
          )}
          {(b.status === 'PENDING' || b.status === 'CONFIRMED') && (
            <button type="button" className="staff-btn staff-btn--outline" onClick={onEdit}>
              Edit
            </button>
          )}
          {b.status === 'CONFIRMED' && (
            <>
              <button type="button" className="staff-btn staff-btn--ghost" onClick={() => onChange('NO_SHOW')}>
                No-show
              </button>
              <button type="button" className="staff-btn staff-btn--ghost" onClick={() => onChange('CANCELLED')}>
                Cancel
              </button>
            </>
          )}
          {b.status === 'NO_SHOW' && (
            <button type="button" className="staff-btn staff-btn--ghost" onClick={() => onChange('CONFIRMED')}>
              Undo no-show
            </button>
          )}
        </div>
      )}
    </article>
  );
}
