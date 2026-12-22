import { useId, useState, type FormEvent } from 'react';
import { ApiError, staffApi } from '../../lib/staffApi';

type Props = { notice?: string; onSignedIn: () => void };

/** The shared staff password (requirements.md 2.4). */
export default function SignIn({ notice, onSignedIn }: Props) {
  const id = useId();
  const [password, setPassword] = useState('');
  const [show, setShow] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (!password) {
      setError('Please enter the staff password.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await staffApi.signIn(password);
      setPassword('');
      onSignedIn();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="staff-signin">
      <form className="staff-card" onSubmit={submit} noValidate aria-labelledby={`${id}-title`}>
        <h1 id={`${id}-title`}>Sign in to bookings</h1>
        <p className="staff-muted">Use the staff password. You stay signed in until you are away for 12 hours.</p>
        {notice && (
          <p className="staff-notice" role="status">
            {notice}
          </p>
        )}
        <label htmlFor={`${id}-pw`} className="staff-label">
          Password
        </label>
        <div className="staff-pw">
          <input
            id={`${id}-pw`}
            type={show ? 'text' : 'password'}
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            aria-invalid={error ? true : undefined}
            aria-describedby={error ? `${id}-err` : undefined}
          />
          <button type="button" className="staff-btn staff-btn--outline" onClick={() => setShow(!show)} aria-pressed={show}>
            {show ? 'Hide' : 'Show'}
          </button>
        </div>
        {error && (
          <p id={`${id}-err`} className="staff-error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" className="staff-btn staff-btn--primary staff-btn--block" disabled={busy}>
          {busy ? 'Signing in…' : 'Sign in'}
        </button>
        <p className="staff-muted">Forgotten the password? Ask the manager.</p>
      </form>
    </main>
  );
}
