import { useCallback, useEffect, useState } from 'react';
import { ApiError, staffApi } from '../../lib/staffApi';
import SignIn from './SignIn';
import Bookings from './Bookings';
import MenuAdmin from './MenuAdmin';
import HoursAdmin from './HoursAdmin';
import OffersAdmin from './OffersAdmin';
import './Staff.css';

type State = { kind: 'checking' } | { kind: 'signedOut'; notice?: string } | { kind: 'signedIn' } | { kind: 'error' };

type Tab = 'bookings' | 'menu' | 'hours' | 'offers';
const TABS: [Tab, string][] = [
  ['bookings', 'Bookings'],
  ['menu', 'Menu'],
  ['hours', 'Opening hours'],
  ['offers', 'Offers'],
];

/** The staff area (requirements.md 2.4): the sign-in form, or bookings and content admin when signed in. */
export default function StaffApp() {
  const [state, setState] = useState<State>({ kind: 'checking' });
  const [tab, setTab] = useState<Tab>('bookings');

  useEffect(() => {
    staffApi
      .session()
      .then((ok) => setState(ok ? { kind: 'signedIn' } : { kind: 'signedOut' }))
      .catch(() => setState({ kind: 'error' }));
  }, []);

  // Stable: the admin screens load their data again when this function changes.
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
        <SignIn notice={state.notice} onSignedIn={() => setState({ kind: 'signedIn' })} />
      )}
      {state.kind === 'signedIn' && (
        <>
          <nav className="staff-tabs" aria-label="Staff area">
            {TABS.map(([t, label]) => (
              <button key={t} type="button" className={`staff-tab${tab === t ? ' is-current' : ''}`} aria-current={tab === t ? 'page' : undefined} onClick={() => setTab(t)}>
                {label}
              </button>
            ))}
          </nav>
          {tab === 'bookings' && <Bookings onSignedOut={signedOut} />}
          {tab === 'menu' && <MenuAdmin onSignedOut={signedOut} />}
          {tab === 'hours' && <HoursAdmin onSignedOut={signedOut} />}
          {tab === 'offers' && <OffersAdmin onSignedOut={signedOut} />}
        </>
      )}

      <footer className="staff-foot">Staff only · Raj Durbar</footer>
    </div>
  );
}
