import { useState } from 'react';
import type { ApiError, Role } from '../../lib/staffApi';
import Bookings from './Bookings';
import MenuAdmin from './MenuAdmin';
import HoursAdmin from './HoursAdmin';
import OffersAdmin from './OffersAdmin';
import Settings from './Settings';

/**
 * The tabs of the Admin login (requirements.md 2.4). StaffApp loads this file
 * only after an Admin sign-in, so the Staff login and the sign-in page never
 * get it. The API checks the role too: this file is not the protection.
 */
type Tab = 'bookings' | 'menu' | 'hours' | 'offers' | 'settings';
const TABS: [Tab, string][] = [
  ['bookings', 'Bookings'],
  ['menu', 'Menu'],
  ['hours', 'Opening hours'],
  ['offers', 'Offers'],
  ['settings', 'Settings'],
];

export default function Workspace({ role, onSignedOut }: { role: Role; onSignedOut: (e: ApiError) => void }) {
  const [tab, setTab] = useState<Tab>('bookings');
  // Fail closed: only the exact Admin role gets the tabs; any other role gets bookings only.
  if (role !== 'ADMIN') return <Bookings onSignedOut={onSignedOut} />;
  return (
    <>
      <nav className="staff-tabs" aria-label="Staff area">
        {TABS.map(([t, label]) => (
          <button key={t} type="button" className={`staff-tab${tab === t ? ' is-current' : ''}`} aria-current={tab === t ? 'page' : undefined} onClick={() => setTab(t)}>
            {label}
          </button>
        ))}
      </nav>
      {tab === 'bookings' && <Bookings onSignedOut={onSignedOut} />}
      {tab === 'menu' && <MenuAdmin onSignedOut={onSignedOut} />}
      {tab === 'hours' && <HoursAdmin onSignedOut={onSignedOut} />}
      {tab === 'offers' && <OffersAdmin onSignedOut={onSignedOut} />}
      {tab === 'settings' && <Settings onSignedOut={onSignedOut} />}
    </>
  );
}
