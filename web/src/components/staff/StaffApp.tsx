import { useEffect, useState } from 'react';
import { ApiError, staffApi } from '../../lib/staffApi';
import SignIn from './SignIn';
import Bookings from './Bookings';
import './Staff.css';

type State = { kind: 'checking' } | { kind: 'signedOut'; notice?: string } | { kind: 'signedIn' } | { kind: 'error' };

/** The staff area (requirements.md 2.4): the sign-in form, or the bookings when signed in. */
export default function StaffApp() {
  const [state, setState] = useState<State>({ kind: 'checking' });

  useEffect(() => {
    staffApi
      .session()
      .then((ok) => setState(ok ? { kind: 'signedIn' } : { kind: 'signedOut' }))
      .catch(() => setState({ kind: 'error' }));
  }, []);

  async function signOut() {
    try {
      await staffApi.signOut();
    } catch {
      // The session ends on the server anyway after the idle timeout.
    }
    setState({ kind: 'signedOut', notice: 'You are signed out.' });
  }

  return (
    <div className="staff">
      <header className="staff-top">
        <div className="staff-top__brand">
          <span className="staff-logo">
            Raj <em>Durbar</em>
          </span>
          <span className="staff-tag">Staff · Bookings</span>
        </div>
        {state.kind === 'signedIn' && (
          <button type="button" className="staff-link" onClick={signOut}>
            Sign out
          </button>
        )}
      </header>

      {state.kind === 'checking' && <p className="staff-wait">Loading…</p>}
      {state.kind === 'error' && (
        <p className="staff-wait" role="alert">
          We can't reach the bookings system. Check the internet, then reload the page.
        </p>
      )}
      {state.kind === 'signedOut' && (
        <SignIn notice={state.notice} onSignedIn={() => setState({ kind: 'signedIn' })} />
      )}
      {state.kind === 'signedIn' && (
        <Bookings
          onSignedOut={(e: ApiError) => setState({ kind: 'signedOut', notice: e.message })}
        />
      )}

      <footer className="staff-foot">Staff only · Raj Durbar</footer>
    </div>
  );
}
