// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import BookingForm from './BookingForm';

// Thursday 3 Dec 2026, 9 am UK time: today's slots run 5:30–9:30 pm.
const NOW = new Date(Date.UTC(2026, 11, 3, 9, 0));

function setup() {
  const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
  render(<BookingForm phoneDisplay="01932 348400" phoneHref="tel:01932348400" />);
  return user;
}

async function fillValid(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole('button', { name: '7:00 pm' }));
  await user.type(screen.getByLabelText('Your name'), 'Sam Patel');
  await user.type(screen.getByLabelText('Phone number'), '07700 900123');
  await user.type(screen.getByLabelText('Email'), 'sam@example.com');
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

describe('BookingForm', () => {
  it("offers today's slots with the hours note and starts at 2 guests", () => {
    setup();
    expect(screen.getByLabelText('Date')).toHaveProperty('value', '2026-12-03');
    expect(screen.getByText('Thursday: open 5:30–10:30 pm. Last table at 9:30 pm.')).toBeTruthy();
    const slots = within(screen.getByRole('group', { name: 'Time' })).getAllByRole('button');
    expect(slots.map((b) => b.textContent)).toEqual([
      '5:30 pm', '6:00 pm', '6:30 pm', '7:00 pm', '7:30 pm', '8:00 pm', '8:30 pm', '9:00 pm', '9:30 pm',
    ]);
    expect(screen.getByRole('status').textContent).toContain('2');
  });

  it('keeps guests between 1 and 8', async () => {
    const user = setup();
    const more = screen.getByRole('button', { name: 'One more guest' });
    for (let i = 0; i < 10; i++) if (!(more as HTMLButtonElement).disabled) await user.click(more);
    expect(screen.getByRole('status').textContent).toContain('8');
    expect((more as HTMLButtonElement).disabled).toBe(true);
  });

  it('asks for a time and the required fields before sending', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = setup();
    await user.click(screen.getByRole('button', { name: 'Request my booking' }));
    expect(screen.getByRole('alert').textContent).toBe('Please choose a time for your booking.');
    expect(screen.getByText('Please enter your name.')).toBeTruthy();
    expect(screen.getByText('Please enter your email address, so we can confirm your table.')).toBeTruthy();
    expect(screen.getByLabelText('Email').getAttribute('aria-invalid')).toBe('true');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('sends the API request and shows the confirmation', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response('{"id":"b1"}', { status: 201 }));
    vi.stubGlobal('fetch', fetchMock);
    const user = setup();
    await user.click(screen.getByRole('button', { name: 'One more guest' }));
    await fillValid(user);
    await user.click(screen.getByRole('button', { name: 'Request my booking' }));

    expect(fetchMock).toHaveBeenCalledOnce();
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/bookings');
    expect(JSON.parse(init.body)).toEqual({
      date: '2026-12-03',
      time: '19:00',
      partySize: 3,
      name: 'Sam Patel',
      email: 'sam@example.com',
      phone: '07700 900123',
      notes: '',
      website: '',
    });
    const success = await screen.findByRole('status');
    expect(success.textContent).toContain('Thank you, your request is in');
    expect(success.textContent).toContain('Table for 3 at 7:00 pm on Thursday 3 December.');
    expect(success.textContent).toContain("We'll email you to confirm.");
  });

  it('shows field errors returned by the API', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(JSON.stringify({ errors: { email: 'We could not send email to this address.' } }), { status: 400 }),
      ),
    );
    const user = setup();
    await fillValid(user);
    await user.click(screen.getByRole('button', { name: 'Request my booking' }));
    expect(await screen.findByText('We could not send email to this address.')).toBeTruthy();
  });

  it('shows API errors for fields the form has no place for', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(JSON.stringify({ errors: { partySize: 'We take online bookings for 1 to 8 guests.' } }), {
          status: 400,
        }),
      ),
    );
    const user = setup();
    await fillValid(user);
    await user.click(screen.getByRole('button', { name: 'Request my booking' }));
    expect((await screen.findByRole('alert')).textContent).toBe('We take online bookings for 1 to 8 guests.');
  });

  it('suggests calling when the request cannot be sent', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
    const user = setup();
    await fillValid(user);
    await user.click(screen.getByRole('button', { name: 'Request my booking' }));
    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain("couldn't send your request");
    expect(alert.textContent).toContain('01932 348400');
  });
});
