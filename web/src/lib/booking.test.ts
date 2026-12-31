import { describe, expect, it } from 'vitest';
import { formatDate, formatTime, hoursNote, londonNow, slotsFor, toApiTime, validate, weekdayOf } from './booking';
import { builtInHours, type Hours } from './hours';

// Thursday 3 Dec 2026 (GMT, so UK time = UTC). Thu hours: 5:30–10:30 pm.
const thuAt = (hh: number, mm = 0) => new Date(Date.UTC(2026, 11, 3, hh, mm));

describe('dates and times', () => {
  it('knows the weekday of a date', () => {
    expect(weekdayOf('2026-12-03')).toBe(4);
    expect(weekdayOf('2026-12-06')).toBe(0);
  });

  it('uses UK time, including summer time', () => {
    // 23:30 UTC on 30 June is 00:30 on 1 July in London (BST).
    expect(londonNow(new Date(Date.UTC(2026, 5, 30, 23, 30)))).toEqual({ date: '2026-07-01', minutes: 30 });
    expect(londonNow(thuAt(18, 15))).toEqual({ date: '2026-12-03', minutes: 18 * 60 + 15 });
  });

  it('formats times and dates like the design', () => {
    expect(formatTime(17 * 60 + 30)).toBe('5:30 pm');
    expect(formatTime(21 * 60)).toBe('9:00 pm');
    expect(toApiTime(17 * 60 + 30)).toBe('17:30');
    expect(formatDate('2026-12-05')).toBe('Saturday 5 December');
  });

  it('writes the hours note', () => {
    expect(hoursNote('2026-12-07')).toBe('Monday: open 5:30–10:30 pm. Last table at 9:30 pm.');
    expect(hoursNote('2026-12-05')).toBe('Saturday: open 5–11 pm. Last table at 10:00 pm.');
    expect(hoursNote('2026-12-06')).toBe('Sunday: open 5–10 pm. Last table at 9:00 pm.');
  });
});

describe('special days', () => {
  const hours: Hours = {
    ...builtInHours,
    special: [
      { date: '2026-12-25', closed: true, opens: null, closes: null, note: 'Christmas Day' },
      { date: '2026-12-24', closed: false, opens: '17:00', closes: '21:00', note: null },
    ],
  };

  it('has no slots on a closed day, and says why', () => {
    expect(slotsFor('2026-12-25', thuAt(9), hours)).toEqual([]);
    expect(hoursNote('2026-12-25', hours)).toBe('Friday 25 December: closed (Christmas Day).');
  });

  it('uses the special hours of a day', () => {
    expect(slotsFor('2026-12-24', thuAt(9), hours).map(formatTime)).toEqual([
      '5:00 pm',
      '5:30 pm',
      '6:00 pm',
      '6:30 pm',
      '7:00 pm',
      '7:30 pm',
      '8:00 pm',
    ]);
    expect(hoursNote('2026-12-24', hours)).toBe('Thursday 24 December: special hours 5–9 pm. Last table at 8:00 pm.');
  });

  it('does not accept a booking on a closed day', () => {
    const form = { date: '2026-12-25', time: 19 * 60, partySize: 2, name: 'Sam', email: 'a@b.co', phone: '07700 900123', notes: '', website: '' };
    expect(validate(form, thuAt(9), hours).date).toBeDefined();
  });
});

describe('slotsFor', () => {
  const morning = thuAt(9);

  it('runs every 30 minutes from opening to an hour before closing', () => {
    // Monday 5:30–10:30 pm → 5:30 … 9:30 pm
    expect(slotsFor('2026-12-07', morning).map(formatTime)).toEqual([
      '5:30 pm', '6:00 pm', '6:30 pm', '7:00 pm', '7:30 pm', '8:00 pm', '8:30 pm', '9:00 pm', '9:30 pm',
    ]);
    // Saturday 5–11 pm → 5:00 … 10:00 pm
    const sat = slotsFor('2026-12-05', morning);
    expect(formatTime(sat[0])).toBe('5:00 pm');
    expect(formatTime(sat.at(-1)!)).toBe('10:00 pm');
  });

  it('needs at least an hour of notice today', () => {
    // 6:10 pm now → earliest 7:10 pm → first slot 7:30 pm
    expect(formatTime(slotsFor('2026-12-03', thuAt(18, 10))[0])).toBe('7:30 pm');
    // exactly an hour before a slot is allowed
    expect(formatTime(slotsFor('2026-12-03', thuAt(18, 0))[0])).toBe('7:00 pm');
  });

  it('has nothing left late today, or for past days', () => {
    expect(slotsFor('2026-12-03', thuAt(20, 31))).toEqual([]);
    expect(slotsFor('2026-12-02', morning)).toEqual([]);
  });
});

describe('validate', () => {
  const now = thuAt(9);
  const good = {
    date: '2026-12-05',
    time: 19 * 60,
    partySize: 2,
    name: 'Sam',
    email: 'sam@example.com',
    phone: '07700 900123',
    notes: '',
    website: '',
  };

  it('accepts a complete request', () => {
    expect(validate(good, now)).toEqual({});
  });

  it('requires a time, name, email and phone', () => {
    const errors = validate({ ...good, time: null, name: ' ', email: '', phone: '' }, now);
    expect(Object.keys(errors).sort()).toEqual(['email', 'name', 'phone', 'time']);
  });

  it('rejects a bad email and phone', () => {
    const errors = validate({ ...good, email: 'sam@', phone: '123' }, now);
    expect(errors.email).toBeDefined();
    expect(errors.phone).toBeDefined();
  });

  it('rejects a time that is not a bookable slot', () => {
    expect(validate({ ...good, time: 23 * 60 }, now).time).toBeDefined();
  });
});
