import { Suspense, lazy, useCallback, useEffect, useState } from 'react';
import { ApiError, staffApi, type Role } from '../../lib/staffApi';
import SignIn from './SignIn';
import Bookings from './Bookings';
import './Staff.css';

// The extra tabs for the other login are in a separate file, which the browser
// gets only after that login signs in. The name of the file says nothing.
// If the file does not load (no connection, or a new release removed it),
// show a message, not an empty page.
const Workspace = lazy(() =>
  import('./Workspace').catch(() => ({
    default: () => (
      <p className="staff-wait" role="alert">
        We can't load this page. Check the internet, then reload the page.
      </p>
    ),
  })),
);

type State =
  | { kind: 'checking' }
  | { kind: 'signedOut'; notice?: string }
  | { kind: 'signedIn'; role: Role }
  | { kind: 'error' };

/**
 * The staff area (requirements.md 2.4): the sign-in form, then the bookings.
 * Nothing in this file names a second login: the sign-in page must not show
 * that one exists.
 */
export default function StaffApp() {
  const [state, setState] = useState<State>({ kind: 'checking' });

  const check = useCallback(() => {
    staffApi
      .session()
      .then((role) => setState(role ? { kind: 'signedIn', role } : { kind: 'signedOut' }))
      .catch(() => setState({ kind: 'error' }));
  }, []);

  useEffect(check, [check]);

  // Stable: the screens load their data again when this function changes.
  const signedOut = useCallback((e: ApiError) => setState({ kind: 'signedOut', notice: e.message }), []);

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
          <span className="staff-tag">Staff</span>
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
        <SignIn
          notice={state.notice}
          onSignedIn={() => {
            setState({ kind: 'checking' });
            check();
          }}
        />
      )}
      {state.kind === 'signedIn' && state.role === 'STAFF' && <Bookings onSignedOut={signedOut} />}
      {/* Not "=== the other role": that name must not be in this file. Workspace
          shows its tabs only for that exact role, and Bookings for any other. */}
      {state.kind === 'signedIn' && state.role !== 'STAFF' && (
        <Suspense fallback={<p className="staff-wait">Loading…</p>}>
          <Workspace role={state.role} onSignedOut={signedOut} />
        </Suspense>
      )}

      <footer className="staff-foot">Staff only · Raj Durbar</footer>
    </div>
  );
}
