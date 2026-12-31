// Puts the opening hours into a page (layouts/Base.astro runs this on each
// page). The page is built with the built-in hours; this replaces them with
// the API hours. All text goes in with textContent: staff type the notes.
//
// Elements it fills (each is optional):
//   [data-hours-list]     one <p> for each row of the week ("Mon–Thu 5:30–10:30 pm")
//   tr[data-day] > td     one weekday's hours (find-us table)
//   [data-last-orders]    minutes of last orders before closing
//   [data-special-list]   the special days that come next; hidden if there are none
//   [data-today-hours]    today's hours (phone menu)
// On a closed day (weekly or special) it hides each [data-order-online] link
// and shows [data-closed-today], with the staff's note in [data-closed-note].

import { formatDate, londonNow } from './booking';
import { hoursOn, minutes, rangeText, specialOn, weekRows, type Hours, type Special } from './hours';

/** "Thursday 25 December: closed (Christmas Day)" */
export function specialText(s: Special): string {
  const note = s.note?.trim() ? ` (${s.note.trim()})` : '';
  const hours =
    s.closed || !s.opens || !s.closes ? 'closed' : rangeText({ open: minutes(s.opens), close: minutes(s.closes) });
  return `${formatDate(s.date)}: ${hours}${note}`;
}

export function applyHours(doc: Document, hours: Hours, now: Date = new Date()): void {
  const make = (tag: string, text: string) => {
    const el = doc.createElement(tag);
    el.textContent = text;
    return el;
  };
  const rows = weekRows(hours.week);

  doc.querySelectorAll('[data-hours-list]').forEach((list) => {
    list.replaceChildren(...rows.map((r) => make('p', `${r.days} ${r.hours}`)));
  });

  doc.querySelectorAll<HTMLTableRowElement>('tr[data-day]').forEach((tr) => {
    const day = hours.week[Number(tr.dataset.day)];
    const cell = tr.querySelector('td');
    if (cell) cell.textContent = day ? rangeText(day) : 'Closed';
  });

  doc.querySelectorAll('[data-last-orders]').forEach((el) => {
    el.textContent = String(hours.lastOrdersMins);
  });

  const today = londonNow(now).date;
  const coming = hours.special.filter((s) => s.date >= today);
  doc.querySelectorAll<HTMLElement>('[data-special-list]').forEach((box) => {
    const list = box.querySelector('ul');
    if (!list) return;
    list.replaceChildren(...coming.map((s) => make('li', specialText(s))));
    box.hidden = coming.length === 0;
  });

  const todayHours = hoursOn(hours, today);
  const special = specialOn(hours, today);
  const note = special?.note?.trim() ? ` (${special.note.trim()})` : '';
  doc.querySelectorAll('[data-today-hours]').forEach((el) => {
    el.textContent = todayHours ? rangeText(todayHours) : `Closed today${note}`;
  });

  const closed = todayHours === null;
  doc.querySelectorAll<HTMLElement>('[data-order-online]').forEach((el) => {
    el.hidden = closed;
  });
  doc.querySelectorAll<HTMLElement>('[data-closed-today]').forEach((el) => {
    el.hidden = !closed;
  });
  doc.querySelectorAll('[data-closed-note]').forEach((el) => {
    el.textContent = note;
  });
}
