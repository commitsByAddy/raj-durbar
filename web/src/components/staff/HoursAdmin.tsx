import { useCallback, useEffect, useId, useState, type FormEvent } from 'react';
import { formatDate, londonNow } from '../../lib/booking';
import { ApiError, type FieldErrors } from '../../lib/staffApi';
import { DAY_NAMES, contentApi, type Day, type Special } from '../../lib/contentApi';
import { Actions, Field, save } from './MenuAdmin';
import Modal from './Modal';
import { useNotice } from './useNotice';

type Props = { onSignedOut: (e: ApiError) => void };

/** Order on screen: Monday first, as people say the week. */
const WEEK_ORDER = [1, 2, 3, 4, 5, 6, 0];

/**
 * Staff edit the weekly opening hours and the special days, for example
 * Christmas Day closed (requirements.md 2.4). Bookings follow the hours at once.
 */
export default function HoursAdmin({ onSignedOut }: Props) {
  const [week, setWeek] = useState<Day[] | null>(null);
  const [saved, setSaved] = useState<Day[] | null>(null);
  const [specials, setSpecials] = useState<Special[] | null>(null);
  const [weekErrors, setWeekErrors] = useState<FieldErrors>({});
  const [busy, setBusy] = useState(false);
  const [special, setSpecial] = useState<Special | 'new' | null>(null);
  const [removing, setRemoving] = useState<Special | null>(null);
  const [warning, setWarning] = useState('');
  // Messages about special days show in their panel.
  const { notice, error, say, fail } = useNotice(onSignedOut);
  // Messages about special days show in their panel, and go away like the others.
  const panel = useNotice(onSignedOut);

  const load = useCallback(async () => {
    try {
      const [w, s] = await Promise.all([contentApi.week(), contentApi.specials()]);
      setWeek(w);
      setSaved(w);
      setSpecials(s);
    } catch (e) {
      fail(e);
    }
  }, [fail]);

  useEffect(() => {
    load();
  }, [load]);

  const setDay = (d: number, change: Partial<Day>) =>
    setWeek((w) => w?.map((x) => (x.dayOfWeek === d ? { ...x, ...change } : x)) ?? null);

  async function saveWeek() {
    if (!week) return;
    setBusy(true);
    setWeekErrors({});
    try {
      const stored = await contentApi.saveWeek(week);
      setWeek(stored);
      setSaved(stored);
      say('Weekly hours saved. Bookings use the new hours from now on.');
    } catch (e) {
      if (e instanceof ApiError && Object.keys(e.fieldErrors).length) setWeekErrors(e.fieldErrors);
      else fail(e);
    } finally {
      setBusy(false);
    }
  }

  const changed = JSON.stringify(week) !== JSON.stringify(saved);

  return (
    <main className="staff-main">
      <div className="staff-admin-head">
        <div>
          <h1>Opening hours</h1>
          <p className="staff-muted">Online and staff bookings follow these hours at once.</p>
        </div>
      </div>
      {error && (
        <p className="staff-error staff-banner" role="alert">
          {error}
        </p>
      )}
      <p className="staff-flash" role="status">
        {notice}
      </p>

      <section aria-labelledby="week-title" className="staff-panel">
        <h2 id="week-title">Every week</h2>
        {week === null ? (
          error ? (
        <p className="staff-empty">
          <button type="button" className="staff-btn staff-btn--outline" onClick={() => load()}>
            Try again
          </button>
        </p>
      ) : (
        <p className="staff-wait">Loading…</p>
      )
        ) : (
          <>
            <table className="staff-hours">
              <thead>
                <tr>
                  <th scope="col">Day</th>
                  <th scope="col">Open</th>
                  <th scope="col">Opens</th>
                  <th scope="col">Closes</th>
                  <th scope="col">Last orders (minutes before closing)</th>
                </tr>
              </thead>
              <tbody>
                {WEEK_ORDER.map((d) => {
                  const day = week.find((x) => x.dayOfWeek === d)!;
                  const err = weekErrors[`days.${d}`];
                  return (
                    <tr key={d} className={day.open ? '' : 'is-closed'}>
                      <th scope="row">{DAY_NAMES[d]}</th>
                      <td>
                        <input
                          type="checkbox"
                          aria-label={`Open on ${DAY_NAMES[d]}`}
                          checked={day.open}
                          onChange={(e) =>
                            setDay(d, e.target.checked
                              ? { open: true, opens: day.opens ?? '17:30', closes: day.closes ?? '22:30', lastOrdersMins: day.lastOrdersMins ?? 30 }
                              : { open: false })
                          }
                        />
                      </td>
                      {day.open ? (
                        <>
                          <td>
                            <input type="time" aria-label={`${DAY_NAMES[d]} opens`} value={day.opens ?? ''} onChange={(e) => setDay(d, { opens: e.target.value })} />
                          </td>
                          <td>
                            <input type="time" aria-label={`${DAY_NAMES[d]} closes`} value={day.closes ?? ''} onChange={(e) => setDay(d, { closes: e.target.value })} />
                            {err && <p className="staff-error">{err}</p>}
                          </td>
                          <td>
                            <input
                              type="number"
                              min={0}
                              max={120}
                              step={5}
                              aria-label={`${DAY_NAMES[d]} last orders, minutes before closing`}
                              value={day.lastOrdersMins ?? ''}
                              // Empty is not 0: the API uses 30 minutes when the value is missing.
                              onChange={(e) => setDay(d, { lastOrdersMins: e.target.value === '' ? null : Number(e.target.value) })}
                            />
                          </td>
                        </>
                      ) : (
                        <td colSpan={3} className="staff-muted">
                          Closed
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
            {weekErrors.days && <p className="staff-error">{weekErrors.days}</p>}
            <div className="staff-actions">
              <button type="button" className="staff-btn staff-btn--primary" disabled={busy || !changed} onClick={saveWeek}>
                {busy ? 'Saving…' : 'Save weekly hours'}
              </button>
              {changed && (
                <button type="button" className="staff-btn staff-btn--outline" onClick={() => { setWeek(saved); setWeekErrors({}); }}>
                  Undo changes
                </button>
              )}
            </div>
          </>
        )}
      </section>

      <section aria-labelledby="special-title" className="staff-panel">
        <div className="staff-admin-head">
          <div>
            <h2 id="special-title">Special days</h2>
            <p className="staff-muted">Days with other hours than usual, for example Christmas Day closed. These come before the weekly hours.</p>
          </div>
          <button type="button" className="staff-btn staff-btn--accent" onClick={() => setSpecial('new')}>
            + Add a special day
          </button>
        </div>
        {/* Here, not at the top of the page: staff look at this panel when they save a special day. */}
        <p className="staff-flash" role="status">
          {panel.notice}
        </p>
        {panel.error && (
          <p className="staff-error" role="alert">
            {panel.error}
          </p>
        )}
        {warning && (
          <p className="staff-notice staff-notice--alert" role="alert">
            {warning}{' '}
            <button type="button" className="staff-link staff-link--dark" onClick={() => setWarning('')}>
              OK
            </button>
          </p>
        )}
        {specials === null ? (
          error ? (
        <p className="staff-empty">
          <button type="button" className="staff-btn staff-btn--outline" onClick={() => load()}>
            Try again
          </button>
        </p>
      ) : (
        <p className="staff-wait">Loading…</p>
      )
        ) : specials.length === 0 ? (
          <p className="staff-empty">No special days. The weekly hours apply every day.</p>
        ) : (
          specials.map((s) => (
            <article key={s.date} className="staff-dish" aria-label={formatDate(s.date)}>
              <div className="staff-dish__info">
                <p className="staff-booking__who">
                  <strong>{formatDate(s.date)}</strong>
                  {s.closed ? <span className="staff-status staff-status--pending">Closed</span> : <span className="staff-guests">{s.opens} – {s.closes}</span>}
                </p>
                {s.note && <p className="staff-muted">{s.note}</p>}
              </div>
              <div className="staff-booking__actions">
                <button type="button" className="staff-btn staff-btn--outline" onClick={() => setSpecial(s)}>
                  Edit
                </button>
                <button type="button" className="staff-btn staff-btn--ghost" onClick={() => setRemoving(s)}>
                  Remove
                </button>
              </div>
            </article>
          ))
        )}
      </section>

      {special && (
        <SpecialEditor
          special={special === 'new' ? null : special}
          taken={(specials ?? []).map((s) => s.date)}
          onClose={() => setSpecial(null)}
          onSaved={async (s, outside) => {
            setSpecial(null);
            panel.say(`${formatDate(s.date)}: ${s.closed ? 'closed' : `open ${s.opens} – ${s.closes}`}.`);
            setWarning('');
            if (outside > 0) {
              setWarning(
                `${outside} ${outside === 1 ? 'booking is' : 'bookings are'} on ${formatDate(s.date)} outside these hours. ` +
                  'The bookings stay, and the guests do not get an email. Phone the guests, then cancel or move the bookings on the Bookings tab.',
              );
            }
            await load();
          }}
          onSignedOut={onSignedOut}
        />
      )}
      {removing && (
        <Modal title="Remove this special day?" onClose={() => setRemoving(null)}>
          <p>
            <strong>{formatDate(removing.date)}</strong>: the usual {DAY_NAMES[new Date(`${removing.date}T12:00:00Z`).getUTCDay()]} hours apply again.
          </p>
          <div className="staff-actions">
            <button
              type="button"
              className="staff-btn staff-btn--primary"
              onClick={async () => {
                const r = removing;
                setRemoving(null);
                try {
                  await contentApi.deleteSpecial(r.date);
                  panel.say(`${formatDate(r.date)}: usual hours again.`);
                } catch (e) {
                  panel.fail(e);
                }
                await load();
              }}
            >
              Remove
            </button>
            <button type="button" className="staff-btn staff-btn--outline" onClick={() => setRemoving(null)}>
              Keep it
            </button>
          </div>
        </Modal>
      )}
    </main>
  );
}

function SpecialEditor({ special, taken, onClose, onSaved, onSignedOut }: {
  special: Special | null;
  /** The dates that have special hours now. */
  taken: string[];
  onClose: () => void;
  onSaved: (s: Special, bookingsOutsideHours: number) => void;
  onSignedOut: (e: ApiError) => void;
}) {
  const id = useId();
  const today = londonNow().date;
  const [form, setForm] = useState({
    date: special?.date ?? '',
    closed: special?.closed ?? true,
    opens: special?.opens ?? '17:00',
    closes: special?.closes ?? '22:00',
    note: special?.note ?? '',
  });
  const [errors, setErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!form.date) {
      setErrors({ date: 'Please choose a day.' });
      return;
    }
    if (form.date !== special?.date && taken.includes(form.date)) {
      // A PUT to that date replaces its special hours. Do not remove them by mistake.
      setErrors({ date: 'This day has special hours already. Edit that day in the list.' });
      return;
    }
    setBusy(true);
    const r = await save(
      async () => {
        const put = await contentApi.putSpecial(
          form.date,
          form.closed ? { closed: true, note: form.note } : { closed: false, opens: form.opens, closes: form.closes, note: form.note },
        );
        if (special && special.date !== form.date) {
          // The date is the key: a new date is a new special day, so remove the old one.
          // A 404 means that the old day is gone already, which is the result we want.
          await contentApi.deleteSpecial(special.date).catch((err) => {
            if (!(err instanceof ApiError && err.status === 404)) throw err;
          });
        }
        return put;
      },
      setErrors,
      setFormError,
      onSignedOut,
    );
    setBusy(false);
    if (r) onSaved(r.specialHours, r.bookingsOutsideHours);
  }

  return (
    <Modal title={special ? 'Edit special day' : 'Add a special day'} onClose={onClose}>
      <form onSubmit={submit} noValidate className="staff-form">
        <Field id={`${id}-date`} label="Day" error={errors.date}>
          <input id={`${id}-date`} type="date" min={today} value={form.date} onChange={(e) => setForm({ ...form, date: e.target.value })} />
        </Field>
        <div className="staff-checks" role="radiogroup" aria-label="Hours on this day">
          <label>
            <input type="radio" name={`${id}-kind`} checked={form.closed} onChange={() => setForm({ ...form, closed: true })} /> Closed all day
          </label>
          <label>
            <input type="radio" name={`${id}-kind`} checked={!form.closed} onChange={() => setForm({ ...form, closed: false })} /> Open, with other hours
          </label>
        </div>
        {!form.closed && (
          <div className="staff-row">
            <Field id={`${id}-opens`} label="Opens" error={errors.opens}>
              <input id={`${id}-opens`} type="time" value={form.opens} onChange={(e) => setForm({ ...form, opens: e.target.value })} />
            </Field>
            <Field id={`${id}-closes`} label="Closes" error={errors.closes}>
              <input id={`${id}-closes`} type="time" value={form.closes} onChange={(e) => setForm({ ...form, closes: e.target.value })} />
            </Field>
          </div>
        )}
        <Field id={`${id}-note`} label="Note (optional)" error={errors.note} hint="For example: Christmas Day. The website can show it.">
          <input id={`${id}-note`} value={form.note} onChange={(e) => setForm({ ...form, note: e.target.value })} />
        </Field>
        <Actions busy={busy} formError={formError} saveLabel="Save" onCancel={onClose} />
      </form>
    </Modal>
  );
}
