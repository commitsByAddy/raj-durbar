// @vitest-environment jsdom
import { describe, expect, it } from 'vitest';
import { builtInHours, fromApi, hoursOn, rangeText, weekRows, type ApiDay, type Hours } from './hours';
import { applyHours } from './hoursPage';

const api: ApiDay[] = [
  { dayOfWeek: 0, opens: '17:00', closes: '22:00', lastOrdersMins: 45 },
  { dayOfWeek: 2, opens: '17:30', closes: '22:30', lastOrdersMins: 45 },
  { dayOfWeek: 3, opens: '17:30', closes: '22:30', lastOrdersMins: 45 },
  { dayOfWeek: 4, opens: '17:30', closes: '22:30', lastOrdersMins: 45 },
  { dayOfWeek: 5, opens: '11:30', closes: '23:00', lastOrdersMins: 45 },
  { dayOfWeek: 6, opens: '17:00', closes: '23:00', lastOrdersMins: 45 },
];

describe('hours', () => {
  it('writes ranges like the design', () => {
    expect(rangeText({ open: 17 * 60 + 30, close: 22 * 60 + 30 })).toBe('5:30–10:30 pm');
    expect(rangeText({ open: 17 * 60, close: 23 * 60 })).toBe('5–11 pm');
    expect(rangeText({ open: 11 * 60 + 30, close: 22 * 60 })).toBe('11:30 am–10 pm');
  });

  it('groups the built-in week, Monday first', () => {
    expect(weekRows(builtInHours.week).map((r) => `${r.days} ${r.hours}`)).toEqual([
      'Mon–Thu 5:30–10:30 pm',
      'Fri & Sat 5–11 pm',
      'Sun 5–10 pm',
    ]);
  });

  it('reads the API week; a missing weekday is closed', () => {
    const hours = fromApi(api, []);
    expect(hours.lastOrders).toBe('45');
    expect(fromApi([...api.slice(1), { ...api[0], lastOrdersMins: 30 }], []).lastOrders).toBe('30–45');
    expect(hoursOn(hours, '2026-12-07')).toBeNull(); // Monday
    expect(weekRows(hours.week).map((r) => `${r.days} ${r.hours}`)).toEqual([
      'Mon Closed',
      'Tue–Thu 5:30–10:30 pm',
      'Fri 11:30 am–11 pm',
      'Sat 5–11 pm',
      'Sun 5–10 pm',
    ]);
  });

  it('keeps the built-in week when the API gives no week', () => {
    expect(fromApi(null, null).week).toBe(builtInHours.week);
    expect(fromApi([], null).week).toBe(builtInHours.week);
  });
});

describe('applyHours', () => {
  // Christmas Day 2026, 10 am UK time.
  const xmas = new Date(Date.UTC(2026, 11, 25, 10));
  const closedXmas: Hours = {
    ...builtInHours,
    special: [
      { date: '2026-12-24', closed: false, opens: '17:00', closes: '21:00', note: null },
      { date: '2026-12-25', closed: true, opens: null, closes: null, note: 'Christmas Day' },
      { date: '2026-12-31', closed: false, opens: '17:00', closes: '23:00', note: "New Year's Eve" },
    ],
  };

  function page(): Document {
    document.body.innerHTML = `
      <a href="https://order.example" data-order-online>Order online</a>
      <p data-closed-today hidden>We're closed today<span data-closed-note></span>.</p>
      <p data-today-hours><a href="/find-us">See opening hours</a></p>
      <p data-every-evening>Open every evening</p>
      <div data-hours-list><p>old</p></div>
      <table><tbody>
        <tr data-day="1"><th>Monday</th><td>old</td></tr>
        <tr data-day="5"><th>Friday</th><td>old</td></tr>
      </tbody></table>
      <span data-last-orders>30</span>
      <div data-special-list hidden><ul></ul></div>`;
    return document;
  }

  it('hides "Order online" and shows the closed note on a closed day', () => {
    const doc = page();
    applyHours(doc, closedXmas, xmas);
    expect(doc.querySelector<HTMLElement>('[data-order-online]')!.hidden).toBe(true);
    expect(doc.querySelector<HTMLElement>('[data-closed-today]')!.hidden).toBe(false);
    expect(doc.querySelector('[data-closed-today]')!.textContent).toBe("We're closed today (Christmas Day).");
    expect(doc.querySelector('[data-today-hours]')!.textContent).toBe('Closed today (Christmas Day)');
    // Today's row in the week table shows the special day, the other rows the normal week.
    expect(doc.querySelector('tr[data-day="5"] td')!.textContent).toBe('Closed (Christmas Day)');
    expect(doc.querySelector('tr[data-day="1"] td')!.textContent).toBe('5:30–10:30 pm');
    expect(doc.querySelector<HTMLElement>('[data-every-evening]')!.hidden).toBe(false);
  });

  it('lists the special days from today on, and nothing from the past', () => {
    const doc = page();
    applyHours(doc, closedXmas, xmas);
    const box = doc.querySelector<HTMLElement>('[data-special-list]')!;
    expect(box.hidden).toBe(false);
    expect([...box.querySelectorAll('li')].map((li) => li.textContent)).toEqual([
      'Friday 25 December: closed (Christmas Day)',
      "Thursday 31 December: 5–11 pm (New Year's Eve)",
    ]);
  });

  it('shows the week and today on an open day', () => {
    const doc = page();
    const hours = fromApi(api, []);
    applyHours(doc, hours, new Date(Date.UTC(2026, 11, 26, 10))); // Saturday
    expect(doc.querySelector<HTMLElement>('[data-order-online]')!.hidden).toBe(false);
    expect(doc.querySelector<HTMLElement>('[data-closed-today]')!.hidden).toBe(true);
    expect(doc.querySelector('[data-today-hours]')!.textContent).toBe('5–11 pm');
    expect(doc.querySelector('[data-hours-list]')!.children).toHaveLength(5);
    expect(doc.querySelector('tr[data-day="1"] td')!.textContent).toBe('Closed');
    expect(doc.querySelector('[data-last-orders]')!.textContent).toBe('45');
    expect(doc.querySelector<HTMLElement>('[data-special-list]')!.hidden).toBe(true);
    expect(doc.querySelector<HTMLElement>('[data-every-evening]')!.hidden).toBe(true); // Monday is closed
  });
});
