// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import StaffApp from './StaffApp';
import type { Day, MenuSection } from '../../lib/contentApi';

// Thursday 3 Dec 2026, 9 am UK time.
const NOW = new Date(Date.UTC(2026, 11, 3, 9, 0));

type Call = { method: string; url: string; body?: unknown };

function fakeApi(handler: (c: Call) => { status: number; body?: unknown }) {
  const calls: Call[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const call = { method: init?.method ?? 'GET', url, body: init?.body ? JSON.parse(init.body as string) : undefined };
      calls.push(call);
      if (url === '/api/staff/session') return new Response(JSON.stringify({ role: 'ADMIN' }), { status: 200 });
      if (url.startsWith('/api/staff/bookings')) return new Response(JSON.stringify({ bookings: [] }), { status: 200 });
      const { status, body } = handler(call);
      return new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
    }),
  );
  return calls;
}

const MENU: MenuSection[] = [
  {
    id: 's1',
    slug: 'starters',
    name: 'Starters',
    shortLabel: 'Starters',
    blurb: null,
    prices: null,
    items: [
      { id: 'i1', sectionId: 's1', name: 'Samosa', description: 'Two pieces.', price: '4.50', spice: null, chefsPick: false, allergens: 'Gluten', visible: true },
      { id: 'i2', sectionId: 's1', name: 'Pakora', description: null, price: '4.25', spice: 'MEDIUM', chefsPick: true, allergens: 'Ask staff about allergens', visible: true },
    ],
  },
];

const WEEK: Day[] = [0, 1, 2, 3, 4, 5, 6].map((d) => ({ dayOfWeek: d, open: true, opens: '17:30', closes: '22:30', lastOrdersMins: 30 }));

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

describe('content admin', () => {
  it('hides a dish and moves another up', async () => {
    let menu = structuredClone(MENU);
    const calls = fakeApi((c) => {
      if (c.url === '/api/staff/menu-sections' && c.method === 'GET') return { status: 200, body: { menuSections: menu } };
      if (c.url === '/api/staff/menu-items/i1' && c.method === 'PATCH') {
        menu[0].items[0] = { ...menu[0].items[0], visible: false };
        return { status: 200, body: { menuItem: menu[0].items[0] } };
      }
      if (c.url === '/api/staff/menu-items:reorder') {
        menu[0].items.reverse();
        return { status: 200, body: { menuSection: menu[0] } };
      }
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);
    await user.click(await screen.findByRole('button', { name: 'Menu' }));

    const samosa = await screen.findByRole('article', { name: 'Samosa' });
    await user.click(within(samosa).getByRole('button', { name: 'Hide' }));
    expect(await screen.findByText('Samosa: hidden from the menu.')).toBeTruthy();
    expect(within(screen.getByRole('article', { name: 'Samosa' })).getByText('Hidden')).toBeTruthy();

    await user.click(screen.getByRole('button', { name: 'Move Pakora up' }));
    expect(await screen.findByText('Pakora: moved up.')).toBeTruthy();
    expect(calls.find((c) => c.url === '/api/staff/menu-items:reorder')?.body).toEqual({ sectionId: 's1', ids: ['i2', 'i1'] });
  });

  it('adds a dish and shows the price error from the API', async () => {
    let tries = 0;
    const calls = fakeApi((c) => {
      if (c.url === '/api/staff/menu-sections' && c.method === 'GET') return { status: 200, body: { menuSections: MENU } };
      if (c.url === '/api/staff/menu-items' && c.method === 'POST') {
        tries++;
        return tries === 1
          ? { status: 400, body: { detail: 'Please check the highlighted fields.', errors: { price: 'Please write the price like 12.50, or leave it empty.' } } }
          : { status: 201, body: { menuItem: { ...MENU[0].items[0], id: 'i3', name: 'Momo' } } };
      }
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);
    await user.click(await screen.findByRole('button', { name: 'Menu' }));
    await user.click(await screen.findByRole('button', { name: '+ Add a dish' }));
    await user.type(screen.getByLabelText('Name'), 'Momo');
    await user.type(screen.getByLabelText('Price in £ (optional)'), 'six');
    await user.click(screen.getByRole('button', { name: 'Add dish' }));
    expect(await screen.findByText('Please write the price like 12.50, or leave it empty.')).toBeTruthy();

    await user.clear(screen.getByLabelText('Price in £ (optional)'));
    await user.type(screen.getByLabelText('Price in £ (optional)'), '6.95');
    await user.selectOptions(screen.getByLabelText('Spice'), 'HOT');
    await user.click(screen.getByRole('button', { name: 'Add dish' }));
    expect(await screen.findByText('Momo: added.')).toBeTruthy();
    expect(calls.filter((c) => c.method === 'POST').at(-1)?.body).toMatchObject({ sectionId: 's1', name: 'Momo', price: '6.95', spice: 'HOT', visible: true });
  });

  it('closes a special day and warns about the bookings on it', async () => {
    const calls = fakeApi((c) => {
      if (c.url === '/api/staff/opening-hours') return { status: 200, body: { days: WEEK } };
      if (c.url === '/api/staff/special-hours' && c.method === 'GET') return { status: 200, body: { specialHours: [] } };
      if (c.url === '/api/staff/special-hours/2026-12-25' && c.method === 'PUT')
        return { status: 200, body: { specialHours: { date: '2026-12-25', closed: true, opens: null, closes: null, note: 'Christmas Day' }, bookingsOutsideHours: 2 } };
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);
    await user.click(await screen.findByRole('button', { name: 'Opening hours' }));
    await user.click(await screen.findByRole('button', { name: '+ Add a special day' }));
    await user.type(screen.getByLabelText('Day'), '2026-12-25');
    await user.type(screen.getByLabelText('Note (optional)'), 'Christmas Day');
    await user.click(screen.getByRole('button', { name: 'Save' }));

    expect(await screen.findByText(/2 bookings are on Friday 25 December outside these hours/)).toBeTruthy();
    expect(calls.find((c) => c.method === 'PUT')?.body).toEqual({ closed: true, note: 'Christmas Day' });
  });

  it('saves the weekly hours with Monday closed', async () => {
    const calls = fakeApi((c) => {
      if (c.url === '/api/staff/opening-hours' && c.method === 'GET') return { status: 200, body: { days: WEEK } };
      if (c.url === '/api/staff/opening-hours' && c.method === 'PUT') return { status: 200, body: { days: (c.body as { days: Day[] }).days } };
      if (c.url === '/api/staff/special-hours') return { status: 200, body: { specialHours: [] } };
      return { status: 404 };
    });
    const user = userEvent.setup();
    render(<StaffApp />);
    await user.click(await screen.findByRole('button', { name: 'Opening hours' }));
    await user.click(await screen.findByRole('checkbox', { name: 'Open on Monday' }));
    await user.click(screen.getByRole('button', { name: 'Save weekly hours' }));

    expect(await screen.findByText('Weekly hours saved. Bookings use the new hours from now on.')).toBeTruthy();
    const sent = (calls.find((c) => c.method === 'PUT')?.body as { days: Day[] }).days;
    expect(sent.find((d) => d.dayOfWeek === 1)?.open).toBe(false);
    expect(sent).toHaveLength(7);
  });
});
