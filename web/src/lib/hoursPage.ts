// Puts the opening hours into a page (layouts/Base.astro runs this on each
// page). The page is built with the built-in hours; this replaces them with
// the API hours. All text goes in with textContent: staff type the notes.
//
// Elements it fills (each is optional):
//   [data-hours-list]     one <p> for each row of the week ("Mon–Thu 5:30–10:30 pm")
//   [data-every-evening]  "Open every evening"; hidden if a weekday is closed
//   tr[data-day] > td     one weekday's hours (find-us table). Today's row
//                         shows today's special hours, if there are any.
//   [data-last-orders]    minutes of last orders before closing
//   [data-special-list]   the special days that come next; hidden if there are none
//   [data-today-hours]    today's hours (phone menu)
// On a closed day (weekly or special) it hides each [data-order-online] link
// and shows [data-closed-today], with the staff's note in [data-closed-note].
// Run it again after a script adds [data-order-online] links (OfferBar.astro).

import { formatDate, londonNow } from './booking';
import { hoursOn, noteText, rangeText, specialOn, weekdayOf, weekRows, type Hours, type Special } from './hours';

/** "Thursday 25 December: closed (Christmas Day)" */
export function specialText(s: Special, hours: Hours): string {
  const day = hoursOn({ ...hours, special: [s] }, s.date);
  return `${formatDate(s.date)}: ${day ? rangeText(day) : 'closed'}${noteText(s)}`;
}

export function applyHours(doc: Document, hours: Hours, now: Date = new Date()): void {
  const make = (tag: string, text: string) => {
    const el = doc.createElement(tag);
    el.textContent = text;
    return el;
  };
  const rows = weekRows(hours.week);
  const today = londonNow(now).date;
  const todayHours = hoursOn(hours, today);
  const special = specialOn(hours, today);
  const note = noteText(special);

  doc.querySelectorAll('[data-hours-list]').forEach((list) => {
    list.replaceChildren(...rows.map((r) => make('p', `${r.days} ${r.hours}`)));
  });

  doc.querySelectorAll<HTMLElement>('[data-every-evening]').forEach((el) => {
    el.hidden = [0, 1, 2, 3, 4, 5, 6].some((n) => !hours.week[n]);
  });

  doc.querySelectorAll<HTMLTableRowElement>('tr[data-day]').forEach((tr) => {
    const n = Number(tr.dataset.day);
    const cell = tr.querySelector('td');
    if (!cell) return;
    const day = special && n === weekdayOf(today) ? todayHours : hours.week[n];
    cell.textContent = (day ? rangeText(day) : 'Closed') + (n === weekdayOf(today) ? note : '');
  });

  doc.querySelectorAll('[data-last-orders]').forEach((el) => {
    el.textContent = hours.lastOrders;
  });

  const coming = hours.special.filter((s) => s.date >= today);
  doc.querySelectorAll<HTMLElement>('[data-special-list]').forEach((box) => {
    const list = box.querySelector('ul');
    if (!list) return;
    list.replaceChildren(...coming.map((s) => make('li', specialText(s, hours))));
    box.hidden = coming.length === 0;
  });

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
