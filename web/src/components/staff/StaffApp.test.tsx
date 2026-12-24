// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import StaffApp from './StaffApp';
import type { Booking } from '../../lib/staffApi';

// Thursday 3 Dec 2026, 9 am UK time.
const NOW = new Date(Date.UTC(2026, 11, 3, 9, 0));

function booking(over: Partial<Booking>): Booking {
  return {
    id: crypto.randomUUID(),
    date: '2026-12-03',
    time: '19:00',
    partySize: 2,
    status: 'CONFIRMED',
    name: 'Sam Patel',
    email: 'sam@example.com',
    phone: '07700 900123',
    notes: null,
    table: null,
    source: 'WEB',
    createdAt: '2026-12-01T10:00:00Z',
    anonymised: false,
    ...over,
  };
}

type Call = { method: string; url: string; body?: unknown };

/** A fake API: answers from the handler, records each call. */
function fakeApi(handler: (c: Call) => { status: number; body?: unknown }) {
  const calls: Call[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const call = { method: init?.method ?? 'GET', url, body: init?.body ? JSON.parse(init.body as string) : undefined };
      calls.push(call);
      const { status, body } = handler(call);
      return new Response(body === undefined ? null : JSON.stringify(body), {
        status,
        headers: { 'Content-Type': 'application/json' },
      });
    }),
  );
  return calls;
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(NOW);
  HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
    this.open = true;
  };
  HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
    this.open = false;
  };
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('StaffApp', () => {
  it('shows the sign-in form, and the bookings after a good password', async () => {
    let signedIn = false;
    const calls = fakeApi((c) => {
      if (c.url === '/api/staff/session') return signedIn ? { status: 200, body: { role: 'STAFF' } } : { status: 401 };
      if (c.url === '/api/staff/login') {
        if ((c.body as { password: string }).password === 'right one') {
          signedIn = true;
          return { status: 204 };
        }
        return { status: 401, body: { detail: "That password isn't right." } };
      }
      if (c.url === '/api/staff/bookings') return { status: 200, body: { bookings: [booking({})] } };
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);

    await user.type(await screen.findByLabelText('Password'), 'wrong');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect((await screen.findByRole('alert')).textContent).toBe("That password isn't right.");

    await user.clear(screen.getByLabelText('Password'));
    await user.type(screen.getByLabelText('Password'), 'right one');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Thursday 3 December' })).toBeTruthy();
    expect(await screen.findByText('Sam Patel')).toBeTruthy();
    expect(calls.filter((c) => c.url === '/api/staff/login')).toHaveLength(2);
  });

  it('lists waiting requests and confirms one with a note for the guest', async () => {
    const request = booking({ status: 'PENDING', name: 'Asha Gurung', date: '2026-12-05', partySize: 7 });
    const calls = fakeApi((c) => {
      if (c.url === '/api/staff/session') return { status: 200, body: { role: 'STAFF' } };
      if (c.url === '/api/staff/bookings') return { status: 200, body: { bookings: [request] } };
      if (c.url === `/api/staff/bookings/${request.id}:confirm`)
        return { status: 200, body: { booking: { ...request, status: 'CONFIRMED' } } };
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);

    const requests = await screen.findByRole('region', { name: /Requests waiting for you/ });
    expect(within(requests).getByText('Asha Gurung')).toBeTruthy();
    expect(within(requests).getByText('Large table')).toBeTruthy();

    await user.click(within(requests).getByRole('button', { name: 'Confirm' }));
    await user.type(screen.getByLabelText('Note for the guest (optional)'), 'Window table for you.');
    await user.click(screen.getByRole('button', { name: 'Confirm and email guest' }));

    expect(await screen.findByText('Asha Gurung: confirmed. We emailed the guest.')).toBeTruthy();
    expect(screen.queryByRole('region', { name: /Requests waiting for you/ })).toBeNull();
    expect(calls.find((c) => c.url.endsWith(':confirm'))?.body).toEqual({ message: 'Window table for you.' });
  });

  it('adds a phone booking and shows the field errors from the API', async () => {
    let tries = 0;
    const calls = fakeApi((c) => {
      if (c.url === '/api/staff/session') return { status: 200, body: { role: 'STAFF' } };
      if (c.url === '/api/staff/bookings' && c.method === 'GET') return { status: 200, body: { bookings: [] } };
      if (c.url === '/api/staff/bookings' && c.method === 'POST') {
        tries++;
        return tries === 1
          ? { status: 400, body: { detail: 'Please check the highlighted fields.', errors: { time: 'Please choose a time.' } } }
          : { status: 201, body: { booking: booking({ name: 'Walk In', email: null, source: 'STAFF', time: '18:30' }) } };
      }
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);

    await user.click(await screen.findByRole('button', { name: '+ Add a booking' }));
    await user.type(screen.getByLabelText('Name'), 'Walk In');
    await user.type(screen.getByLabelText('Phone'), '07700 900999');
    await user.click(screen.getByRole('button', { name: 'Save booking' }));
    expect(await screen.findByText('Please choose a time.')).toBeTruthy();

    await user.type(screen.getByLabelText('Time'), '18:30');
    await user.click(screen.getByRole('button', { name: 'Save booking' }));
    expect(await screen.findByText('Walk In: added.')).toBeTruthy();
    expect(calls.filter((c) => c.method === 'POST').at(-1)?.body).toMatchObject({
      date: '2026-12-03',
      time: '18:30',
      partySize: 2,
      name: 'Walk In',
      phone: '07700 900999',
    });
  });

  it('goes back to the sign-in form when the session ends', async () => {
    fakeApi((c) => {
      if (c.url === '/api/staff/session') return { status: 200, body: { role: 'STAFF' } };
      return { status: 401 };
    });
    render(<StaffApp />);
    expect(await screen.findByText('You were signed out. Please sign in again.')).toBeTruthy();
    expect(screen.getByLabelText('Password')).toBeTruthy();
  });
});
