import { useCallback, useEffect, useId, useState, type FormEvent } from 'react';
import { ApiError, call, ukDayTime } from '../../lib/staffApi';
import { useNotice } from './useNotice';

type Props = { onSignedOut: (e: ApiError) => void };

type PasswordState = { set: boolean; changedAt: string | null };
type Activity = { at: string; by: string; action: string; bookingId: string | null; summary: string };

const MIN_LENGTH = 12;

/** "24 Dec, 18:02", UK time. */
function when(iso: string): string {
  return ukDayTime(iso).join(', ');
}

/**
 * Admin settings (requirements.md 2.4): the Staff password, and the history of
 * which login made each change. The Admin password is not here: only the
 * script changes it (api/scripts/set-staff-password.sh).
 */
export default function Settings({ onSignedOut }: Props) {
  const id = useId();
  const [state, setState] = useState<PasswordState | null>(null);
  const [activity, setActivity] = useState<Activity[] | null>(null);
  const [password, setPassword] = useState('');
  const [again, setAgain] = useState('');
  const [show, setShow] = useState(false);
  const [fieldError, setFieldError] = useState('');
  const [busy, setBusy] = useState(false);
  const { notice, error, say, fail } = useNotice(onSignedOut);

  // Two separate loads: if one fails, the other section still shows.
  const loadActivity = useCallback(async () => {
    try {
      setActivity((await call<{ activity: Activity[] }>('GET', '/api/staff/activity?limit=100')).activity);
    } catch (e) {
      fail(e);
    }
  }, [fail]);

  useEffect(() => {
    call<PasswordState>('GET', '/api/staff/staff-password').then(setState, fail);
    loadActivity();
  }, [fail, loadActivity]);

  async function save(e: FormEvent) {
    e.preventDefault();
    setFieldError('');
    if (password.length < MIN_LENGTH) {
      setFieldError(`Use at least ${MIN_LENGTH} characters, for example three or four random words.`);
      return;
    }
    if (password !== again) {
      setFieldError('The two passwords are different.');
      return;
    }
    setBusy(true);
    try {
      setState(await call<PasswordState>('PUT', '/api/staff/staff-password', { password }));
      setPassword('');
      setAgain('');
      say('Staff password changed. Everyone with the Staff login must sign in again with the new password.');
      loadActivity();
    } catch (err) {
      if (err instanceof ApiError && err.status === 400) setFieldError(err.fieldErrors.password ?? err.message);
      else fail(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="staff-main">
      <div className="staff-admin-head">
        <div>
          <h1>Settings</h1>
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

      <section className="staff-panel" aria-labelledby={`${id}-pw-title`}>
        <h2 id={`${id}-pw-title`}>Staff password</h2>
        <p className="staff-muted">
          {state === null
            ? 'Loading…'
            : state.set
              ? `Staff sign in with this password on the tablet.${state.changedAt ? ` Last changed ${when(state.changedAt)}.` : ''}`
              : 'No Staff password yet. Until you set one, only you can sign in.'}
        </p>
        <p className="staff-muted">Change it when a staff member leaves. Everyone with the Staff login is then signed out.</p>
        <form onSubmit={save} noValidate className="staff-form staff-form--narrow">
          <label htmlFor={`${id}-pw`} className="staff-label">
            New Staff password
          </label>
          <div className="staff-pw">
            <input id={`${id}-pw`} type={show ? 'text' : 'password'} autoComplete="new-password" value={password}
              onChange={(e) => setPassword(e.target.value)} aria-invalid={fieldError ? true : undefined}
              aria-describedby={fieldError ? `${id}-err` : undefined} />
            <button type="button" className="staff-btn staff-btn--outline" onClick={() => setShow(!show)} aria-pressed={show}>
              {show ? 'Hide' : 'Show'}
            </button>
          </div>
          <label htmlFor={`${id}-again`} className="staff-label">
            Same again
          </label>
          <input id={`${id}-again`} type={show ? 'text' : 'password'} autoComplete="new-password" value={again}
            onChange={(e) => setAgain(e.target.value)} />
          <p className="staff-muted">At least {MIN_LENGTH} characters. Three or four random words are good. It must be different from your own password.</p>
          {fieldError && (
            <p id={`${id}-err`} className="staff-error" role="alert">
              {fieldError}
            </p>
          )}
          <div className="staff-actions">
            <button type="submit" className="staff-btn staff-btn--primary" disabled={busy}>
              {busy ? 'Saving…' : state?.set ? 'Change Staff password' : 'Set Staff password'}
            </button>
          </div>
        </form>
      </section>

      <section className="staff-panel" aria-labelledby={`${id}-log-title`}>
        <h2 id={`${id}-log-title`}>History</h2>
        <p className="staff-muted">The last 100 changes, newest first, with the login that made each one.</p>
        {activity === null ? (
          <p className="staff-wait">Loading…</p>
        ) : activity.length === 0 ? (
          <p className="staff-empty">No changes yet.</p>
        ) : (
          <table className="staff-hours staff-history">
            <thead>
              <tr>
                <th scope="col">When</th>
                <th scope="col">By</th>
                <th scope="col">What</th>
              </tr>
            </thead>
            <tbody>
              {activity.map((a, i) => (
                <tr key={`${a.at}-${i}`}>
                  <td>{when(a.at)}</td>
                  <td>{a.by}</td>
                  <td>{a.summary}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </main>
  );
}
