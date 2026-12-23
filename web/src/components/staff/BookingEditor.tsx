import { useId, useState, type FormEvent, type ReactNode } from 'react';
import { ApiError, GENERIC, staffApi, type Booking, type BookingInput, type FieldErrors } from '../../lib/staffApi';
import Modal from './Modal';

type Props = {
  editor: { mode: 'add'; date: string } | { mode: 'edit'; booking: Booking };
  today: string;
  onClose: () => void;
  onSaved: (b: Booking, added: boolean) => void;
  onFailed: (e: ApiError) => void;
};

type Form = { date: string; time: string; partySize: string; name: string; phone: string; email: string; notes: string; table: string };

const FIELDS: (keyof Form)[] = ['date', 'time', 'partySize', 'name', 'phone', 'email', 'notes', 'table'];

/** Add a phone or walk-in booking (saved as confirmed), or edit one. The API checks the rules. */
export default function BookingEditor({ editor, today, onClose, onSaved, onFailed }: Props) {
  const id = useId();
  const adding = editor.mode === 'add';
  const start: Form = adding
    ? { date: editor.date, time: '', partySize: '2', name: '', phone: '', email: '', notes: '', table: '' }
    : {
        date: editor.booking.date,
        time: editor.booking.time,
        partySize: String(editor.booking.partySize),
        name: editor.booking.name ?? '',
        phone: editor.booking.phone ?? '',
        email: editor.booking.email ?? '',
        notes: editor.booking.notes ?? '',
        table: editor.booking.table ?? '',
      };
  const [form, setForm] = useState<Form>(start);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  const set = (field: keyof Form) => (e: { target: { value: string } }) => setForm({ ...form, [field]: e.target.value });

  /** On add, every field. On edit, only the changed fields: the API keeps the rest. */
  function body(): BookingInput {
    const out: BookingInput = {};
    for (const f of FIELDS) {
      if (!adding && form[f] === start[f]) continue;
      if (f === 'partySize') out.partySize = Number(form.partySize);
      else out[f] = form[f].trim();
    }
    return out;
  }

  async function save(e: FormEvent) {
    e.preventDefault();
    const input = body();
    if (!adding && Object.keys(input).length === 0) {
      onClose();
      return;
    }
    setBusy(true);
    setErrors({});
    setFormError('');
    try {
      const saved = adding ? await staffApi.add(input) : await staffApi.update(editor.booking.id, input);
      onSaved(saved, adding);
    } catch (err) {
      const apiErr = err instanceof ApiError ? err : new ApiError(0, GENERIC);
      setErrors(apiErr.fieldErrors);
      // An error for a key with no input (for example "status") shows above the buttons.
      const unshown = Object.entries(apiErr.fieldErrors)
        .filter(([k]) => !(FIELDS as string[]).includes(k))
        .map(([, v]) => v);
      if (unshown.length || !Object.keys(apiErr.fieldErrors).length) setFormError(unshown.join(' ') || apiErr.message);
      onFailed(apiErr);
      setBusy(false);
    }
  }

  const changesWhen =
    !adding &&
    editor.booking.email &&
    (form.date !== start.date || form.time !== start.time || form.partySize !== start.partySize);

  const field = (f: keyof Form, label: string, input: ReactNode, hint?: string) => (
    <div className={`staff-field staff-field--${f}`}>
      <label htmlFor={`${id}-${f}`} className="staff-label">
        {label}
      </label>
      {input}
      {hint && !errors[f] && <p className="staff-muted">{hint}</p>}
      {errors[f] && (
        <p id={`${id}-${f}-err`} className="staff-error" role="alert">
          {errors[f]}
        </p>
      )}
    </div>
  );
  const a11y = (f: keyof Form) => ({
    id: `${id}-${f}`,
    'aria-invalid': errors[f] ? true : undefined,
    'aria-describedby': errors[f] ? `${id}-${f}-err` : undefined,
  });

  return (
    <Modal title={adding ? 'Add a booking' : 'Edit booking'} onClose={onClose} wide>
      <form onSubmit={save} noValidate className="staff-form">
        {adding && <p className="staff-muted">For phone and walk-in bookings. They are saved as confirmed. If you add an email address, we email the guest the confirmation.</p>}
        <div className="staff-row">
          {field('date', 'Day', <input type="date" min={today} value={form.date} onChange={set('date')} {...a11y('date')} />)}
          {field('time', 'Time', <input type="time" step={900} value={form.time} onChange={set('time')} {...a11y('time')} />)}
          {field('partySize', 'Guests', <input type="number" inputMode="numeric" min={1} max={50} value={form.partySize} onChange={set('partySize')} {...a11y('partySize')} />)}
        </div>
        <div className="staff-row">
          {field('name', 'Name', <input type="text" autoComplete="off" value={form.name} onChange={set('name')} {...a11y('name')} />)}
          {field('phone', 'Phone', <input type="tel" autoComplete="off" value={form.phone} onChange={set('phone')} {...a11y('phone')} />)}
        </div>
        <div className="staff-row">
          {field('email', 'Email (optional)', <input type="email" autoComplete="off" value={form.email} onChange={set('email')} {...a11y('email')} />)}
          {field('table', 'Table (optional)', <input type="text" placeholder="For example: 4 or 10 + 11" value={form.table} onChange={set('table')} {...a11y('table')} />)}
        </div>
        {field('notes', 'Notes (optional)', <textarea rows={3} placeholder="Allergies, high chair, birthday…" value={form.notes} onChange={set('notes')} {...a11y('notes')} />)}
        {changesWhen && <p className="staff-notice">We email the guest the new day, time or number of guests.</p>}
        {formError && (
          <p className="staff-error" role="alert">
            {formError}
          </p>
        )}
        <div className="staff-actions">
          <button type="submit" className="staff-btn staff-btn--primary" disabled={busy}>
            {busy ? 'Saving…' : adding ? 'Save booking' : 'Save changes'}
          </button>
          <button type="button" className="staff-btn staff-btn--outline" onClick={onClose}>
            Cancel
          </button>
        </div>
      </form>
    </Modal>
  );
}
