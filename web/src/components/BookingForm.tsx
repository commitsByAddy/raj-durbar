import { useEffect, useId, useMemo, useRef, useState, type FormEvent } from 'react';
import {
  MAX_GUESTS,
  MIN_GUESTS,
  clampGuests,
  formatDate,
  formatTime,
  hoursNote,
  londonNow,
  slotsFor,
  toApiTime,
  validate,
  type BookingRequest,
  type FieldErrors,
} from '../lib/booking';
import { builtInHours, loadHours, type Hours } from '../lib/hours';
import './BookingForm.css';

type Props = {
  phoneDisplay: string;
  phoneHref: string;
};

type Sent = { partySize: number; time: number; date: string };

/** Today if there's still a bookable slot, otherwise the next day that has one. */
function firstBookableDate(hours: Hours = builtInHours): string {
  const today = londonNow().date;
  const [y, m, d] = today.split('-').map(Number);
  for (let i = 0; i < 14; i++) {
    const iso = new Date(Date.UTC(y, m - 1, d + i)).toISOString().slice(0, 10);
    if (slotsFor(iso, new Date(), hours).length) return iso;
  }
  return today;
}

const FIELD_ORDER: (keyof FieldErrors)[] = ['date', 'time', 'name', 'phone', 'email', 'notes'];

export default function BookingForm({ phoneDisplay, phoneHref }: Props) {
  const id = useId();
  const [hours, setHours] = useState<Hours>(builtInHours);
  const [date, setDate] = useState(() => firstBookableDate());
  const [partySize, setPartySize] = useState(2);
  const [time, setTime] = useState<number | null>(null);
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [notes, setNotes] = useState('');
  const [website, setWebsite] = useState(''); // honeypot
  const [errors, setErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState('');
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState<Sent | null>(null);
  const formRef = useRef<HTMLFormElement>(null);
  const successRef = useRef<HTMLDivElement>(null);

  const today = londonNow().date;
  const slots = useMemo(() => slotsFor(date, new Date(), hours), [date, hours]);

  // The hours from the API (special days included). If they close the first
  // date, move to the next date that has tables. Do not move a date that the
  // guest chose: the hours note tells them that the day is closed.
  const dateChosen = useRef(false);
  useEffect(() => {
    let live = true;
    loadHours().then((h) => {
      if (!live) return;
      setHours(h);
      if (!dateChosen.current) setDate((d) => (slotsFor(d, new Date(), h).length ? d : firstBookableDate(h)));
    });
    return () => {
      live = false;
    };
  }, []);

  // A new date can make the chosen time invalid (e.g. later than today's last slot).
  useEffect(() => {
    if (time !== null && !slots.includes(time)) setTime(null);
  }, [slots, time]);

  useEffect(() => {
    if (sent) successRef.current?.focus();
  }, [sent]);

  const fid = (field: string) => `${id}-${field}`;
  const describedBy = (field: keyof FieldErrors, help?: string) =>
    [help, errors[field] ? fid(`${field}-error`) : null].filter(Boolean).join(' ') || undefined;

  function focusFirstError(found: FieldErrors) {
    const first = FIELD_ORDER.find((f) => found[f]);
    if (!first || !formRef.current) return;
    const target =
      first === 'time'
        ? formRef.current.querySelector<HTMLElement>('[data-slot]') ?? formRef.current.querySelector<HTMLElement>('[data-date]')
        : formRef.current.querySelector<HTMLElement>(`[data-field="${first}"]`);
    target?.focus();
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setFormError('');
    const found = validate({ date, time, partySize, name, email, phone, notes, website }, new Date(), hours);
    setErrors(found);
    if (Object.keys(found).length) {
      focusFirstError(found);
      return;
    }
    const body: BookingRequest = {
      date,
      time: toApiTime(time!),
      partySize,
      name: name.trim(),
      email: email.trim(),
      phone: phone.trim(),
      notes: notes.trim(),
      website,
    };
    setSending(true);
    try {
      const res = await fetch('/api/bookings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify(body),
      });
      if (res.ok) {
        setSent({ partySize, time: time!, date });
        return;
      }
      const data = await res.json().catch(() => null);
      if (res.status === 400 && data?.errors) {
        const all = data.errors as Record<string, string>;
        const shown = Object.fromEntries(
          Object.entries(all).filter(([field]) => (FIELD_ORDER as string[]).includes(field)),
        ) as FieldErrors;
        setErrors(shown);
        // Errors for fields the form doesn't show (e.g. partySize) go at the top, so nothing is silent.
        const other = Object.entries(all).find(([field]) => !(FIELD_ORDER as string[]).includes(field));
        if (other) setFormError(other[1]);
        focusFirstError(shown);
      } else if (res.status === 429) {
        setFormError(`Too many requests from this device. Please call us on ${phoneDisplay} to book.`);
      } else {
        setFormError(
          data?.detail ?? `Sorry, we couldn't send your request. Please try again, or call us on ${phoneDisplay}.`,
        );
      }
    } catch {
      setFormError(`Sorry, we couldn't send your request. Please try again, or call us on ${phoneDisplay}.`);
    } finally {
      setSending(false);
    }
  }

  function reset() {
    setSent(null);
    setPartySize(2);
    setTime(null);
    setNotes('');
    setErrors({});
    setFormError('');
  }

  if (sent) {
    return (
      <div className="booking-success" role="status" tabIndex={-1} ref={successRef}>
        <h2>Thank you, your request is in</h2>
        <p className="booking-success__summary">
          Table for <strong>{sent.partySize}</strong> at <strong>{formatTime(sent.time)}</strong> on{' '}
          <strong>{formatDate(sent.date)}</strong>.
        </p>
        <p>
          We'll email you to confirm. If you need to change anything, just ring us on{' '}
          <a href={phoneHref}>
            <strong>{phoneDisplay}</strong>
          </a>
          .
        </p>
        <div className="booking-success__actions">
          <button type="button" className="btn btn--outline" onClick={reset}>
            Make another booking
          </button>
          <a className="btn btn--primary hide-phone-inline" href="/">
            Back to home
          </a>
        </div>
      </div>
    );
  }

  return (
    <form ref={formRef} className="booking-form" aria-label="Booking form" noValidate onSubmit={onSubmit}>
      <div className="booking-form__row">
        <div className="field">
          <label htmlFor={fid('date')}>Date</label>
          <input
            id={fid('date')}
            data-date
            data-field="date"
            type="date"
            required
            min={today}
            value={date}
            onChange={(e) => {
              dateChosen.current = true;
              setDate(e.target.value);
            }}
            aria-invalid={errors.date ? true : undefined}
            aria-describedby={describedBy('date')}
          />
          {errors.date && (
            <p className="field__error" id={fid('date-error')}>
              {errors.date}
            </p>
          )}
        </div>

        <div className="field">
          <span className="field__label" id={fid('guests-label')}>
            Number of guests
          </span>
          <div className="stepper" role="group" aria-labelledby={fid('guests-label')} aria-describedby={fid('guests-help')}>
            <button
              type="button"
              aria-label="One fewer guest"
              disabled={partySize <= MIN_GUESTS}
              onClick={() => setPartySize((n) => clampGuests(n - 1))}
            >
              −
            </button>
            <output className="stepper__count" aria-live="polite">
              {partySize}
              <span className="sr-only">{partySize === 1 ? ' guest' : ' guests'}</span>
            </output>
            <button
              type="button"
              aria-label="One more guest"
              disabled={partySize >= MAX_GUESTS}
              onClick={() => setPartySize((n) => clampGuests(n + 1))}
            >
              +
            </button>
          </div>
          <p className="field__help" id={fid('guests-help')}>
            9 or more? Please call us on <a href={phoneHref}>{phoneDisplay}</a>.
          </p>
        </div>
      </div>

      <fieldset className="field slots" aria-describedby={describedBy('time', fid('time-help'))}>
        <legend>Time</legend>
        <p className="field__help" id={fid('time-help')}>
          {hoursNote(date, hours)}
        </p>
        {slots.length ? (
          <div className="slots__grid">
            {slots.map((s) => (
              <button
                key={s}
                type="button"
                data-slot
                className="slot"
                aria-pressed={time === s}
                onClick={() => {
                  setTime(s);
                  setErrors((e) => ({ ...e, time: undefined }));
                }}
              >
                {formatTime(s)}
              </button>
            ))}
          </div>
        ) : (
          <p className="field__notice">
            There are no more tables to book online for this day. Please choose another day, or call us on{' '}
            <a href={phoneHref}>{phoneDisplay}</a>.
          </p>
        )}
        {errors.time && (
          <p className="field__error" id={fid('time-error')} role="alert">
            {errors.time}
          </p>
        )}
      </fieldset>

      <div className="booking-form__row">
        <div className="field">
          <label htmlFor={fid('name')}>Your name</label>
          <input
            id={fid('name')}
            data-field="name"
            type="text"
            autoComplete="name"
            required
            maxLength={100}
            value={name}
            onChange={(e) => setName(e.target.value)}
            aria-invalid={errors.name ? true : undefined}
            aria-describedby={describedBy('name')}
          />
          {errors.name && (
            <p className="field__error" id={fid('name-error')}>
              {errors.name}
            </p>
          )}
        </div>
        <div className="field">
          <label htmlFor={fid('phone')}>Phone number</label>
          <input
            id={fid('phone')}
            data-field="phone"
            type="tel"
            autoComplete="tel"
            inputMode="tel"
            required
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            aria-invalid={errors.phone ? true : undefined}
            aria-describedby={describedBy('phone', fid('phone-help'))}
          />
          <p className="field__help" id={fid('phone-help')}>
            In case we need to reach you about your table.
          </p>
          {errors.phone && (
            <p className="field__error" id={fid('phone-error')}>
              {errors.phone}
            </p>
          )}
        </div>
      </div>

      <div className="field">
        <label htmlFor={fid('email')}>Email</label>
        <input
          id={fid('email')}
          data-field="email"
          type="email"
          autoComplete="email"
          inputMode="email"
          required
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          aria-invalid={errors.email ? true : undefined}
          aria-describedby={describedBy('email', fid('email-help'))}
        />
        <p className="field__help" id={fid('email-help')}>
          We'll send your confirmation here.
        </p>
        {errors.email && (
          <p className="field__error" id={fid('email-error')}>
            {errors.email}
          </p>
        )}
      </div>

      <div className="field">
        <label htmlFor={fid('notes')}>
          Anything we should know? <span className="field__optional">(optional)</span>
        </label>
        <textarea
          id={fid('notes')}
          data-field="notes"
          rows={3}
          maxLength={500}
          placeholder="For example: wheelchair access, a high chair, a birthday, allergies"
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          aria-invalid={errors.notes ? true : undefined}
          aria-describedby={describedBy('notes')}
        />
        {errors.notes && (
          <p className="field__error" id={fid('notes-error')}>
            {errors.notes}
          </p>
        )}
      </div>

      {/* Honeypot: hidden from people and screen readers; bots tend to fill it. */}
      <div className="honeypot" aria-hidden="true">
        <label htmlFor={fid('website')}>Website</label>
        <input
          id={fid('website')}
          type="text"
          name="website"
          tabIndex={-1}
          autoComplete="off"
          value={website}
          onChange={(e) => setWebsite(e.target.value)}
        />
      </div>

      {formError && (
        <p className="field__error booking-form__error" role="alert">
          {formError}
        </p>
      )}

      <p className="field__help">
        We use your details only to manage this booking and delete them 12 months after your visit. See our{' '}
        <a href="/privacy">privacy notice</a>.
      </p>

      <button type="submit" className="btn btn--primary booking-form__submit" disabled={sending}>
        {sending ? 'Sending…' : 'Request my booking'}
      </button>
    </form>
  );
}
