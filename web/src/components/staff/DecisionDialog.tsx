import { useId, useState } from 'react';
import { ApiError, shortDay, staffApi, type Booking } from '../../lib/staffApi';
import Modal from './Modal';

type Props = {
  decision: { booking: Booking; kind: 'confirm' | 'decline' };
  onClose: () => void;
  onDone: (b: Booking) => void;
  onFailed: (e: ApiError) => void;
};

const MAX_MESSAGE = 500;

/** Confirm or decline a request. The guest gets an email, with the optional message in it. */
export default function DecisionDialog({ decision: { booking: b, kind }, onClose, onDone, onFailed }: Props) {
  const id = useId();
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const confirm = kind === 'confirm';

  async function send() {
    if (message.trim().length > MAX_MESSAGE) {
      setError(`Please keep the message under ${MAX_MESSAGE} characters.`);
      return;
    }
    setBusy(true);
    try {
      const done = confirm ? await staffApi.confirm(b.id, message.trim()) : await staffApi.decline(b.id, message.trim());
      onDone(done);
    } catch (e) {
      if (e instanceof ApiError && e.status === 400) {
        setError(e.fieldErrors.message ?? e.message);
        setBusy(false);
        return;
      }
      onFailed(e instanceof ApiError ? e : new ApiError(0, 'Something went wrong. Please try again.'));
    }
  }

  return (
    <Modal title={confirm ? 'Confirm this booking' : 'Decline this request'} onClose={onClose}>
      <p>
        <strong>{b.name}</strong>, {b.partySize} guests, {shortDay(b.date)} at {b.time}.
      </p>
      <p className="staff-muted">
        {b.email
          ? `We email ${b.email} to say that the table is ${confirm ? 'booked' : 'not available'}.`
          : 'This booking has no email address. Phone the guest.'}
      </p>
      <label htmlFor={`${id}-msg`} className="staff-label">
        Note for the guest (optional)
      </label>
      <textarea
        id={`${id}-msg`}
        rows={3}
        value={message}
        maxLength={MAX_MESSAGE + 50}
        placeholder={confirm ? 'For example: We have put you at the window table.' : 'For example: We are fully booked at 7 pm. We have a table at 8:30 pm.'}
        onChange={(e) => setMessage(e.target.value)}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-err` : undefined}
      />
      {error && (
        <p id={`${id}-err`} className="staff-error" role="alert">
          {error}
        </p>
      )}
      <div className="staff-actions">
        <button type="button" className="staff-btn staff-btn--primary" disabled={busy} onClick={send}>
          {busy ? 'Sending…' : confirm ? 'Confirm and email guest' : 'Decline and email guest'}
        </button>
        <button type="button" className="staff-btn staff-btn--outline" onClick={onClose}>
          Back
        </button>
      </div>
    </Modal>
  );
}
