// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import StaffApp from './StaffApp';

const NOW = new Date(Date.UTC(2026, 11, 3, 9, 0));

type Call = { method: string; url: string; body?: unknown };

function fakeApi(role: 'ADMIN' | 'STAFF', handler: (c: Call) => { status: number; body?: unknown } = () => ({ status: 404 })) {
  const calls: Call[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const call = { method: init?.method ?? 'GET', url, body: init?.body ? JSON.parse(init.body as string) : undefined };
      calls.push(call);
      const reply =
        url === '/api/staff/session'
          ? { status: 200, body: { role } }
          : url.startsWith('/api/staff/bookings')
            ? { status: 200, body: { bookings: [] } }
            : handler(call);
      return new Response(reply.body === undefined ? null : JSON.stringify(reply.body), {
        status: reply.status,
        headers: { 'Content-Type': 'application/json' },
      });
    }),
  );
  return calls;
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(NOW);
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('two logins', () => {
  it('shows Staff the bookings only, with no tabs and no word about another login', async () => {
    fakeApi('STAFF');
    render(<StaffApp />);
    expect(await screen.findByRole('heading', { name: 'Thursday 3 December' })).toBeTruthy();
    expect(screen.queryByRole('navigation', { name: 'Staff area' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Menu' })).toBeNull();
    expect(document.body.textContent).not.toMatch(/admin/i);
  });

  it('shows the Admin all tabs, and sets the Staff password typed twice', async () => {
    const calls = fakeApi('ADMIN', (c) => {
      if (c.url === '/api/staff/staff-password' && c.method === 'GET') return { status: 200, body: { set: false, changedAt: null } };
      if (c.url === '/api/staff/staff-password' && c.method === 'PUT')
        return { status: 200, body: { set: true, changedAt: '2026-12-03T09:00:00Z' } };
      if (c.url.startsWith('/api/staff/activity'))
        return { status: 200, body: { activity: [{ at: '2026-12-03T09:00:00Z', by: 'Admin', action: 'STAFF_PASSWORD', bookingId: null, summary: 'Staff password changed' }] } };
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);

    for (const tab of ['Bookings', 'Menu', 'Opening hours', 'Offers', 'Settings']) {
      expect(await screen.findByRole('button', { name: tab })).toBeTruthy();
    }
    await user.click(screen.getByRole('button', { name: 'Settings' }));
    expect(await screen.findByText('No Staff password yet. Until you set one, only you can sign in.')).toBeTruthy();

    await user.type(screen.getByLabelText('New Staff password'), 'four random tablet words');
    await user.type(screen.getByLabelText('Same again'), 'four random tablet wordz');
    await user.click(screen.getByRole('button', { name: 'Set Staff password' }));
    expect(await screen.findByText('The two passwords are different.')).toBeTruthy();
    expect(calls.some((c) => c.method === 'PUT')).toBe(false);

    await user.clear(screen.getByLabelText('Same again'));
    await user.type(screen.getByLabelText('Same again'), 'four random tablet words');
    await user.click(screen.getByRole('button', { name: 'Set Staff password' }));
    expect(await screen.findByText('Staff password changed. Everyone with the Staff login must sign in again with the new password.')).toBeTruthy();
    expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({ password: 'four random tablet words' });
    expect(await screen.findByText('Staff password changed')).toBeTruthy();
  });
});
