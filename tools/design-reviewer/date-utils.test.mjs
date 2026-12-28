import test from 'node:test';
import assert from 'node:assert/strict';

import { daysInMonth, formatLocalIsoDate, parseIsoDate, shiftIsoDate } from './ui/date-utils.js';

test('formatLocalIsoDate formats local calendar date as YYYY-MM-DD without UTC drift', () => {
  const localLateNight = new Date(2026, 9, 14, 23, 55, 0);
  assert.equal(formatLocalIsoDate(localLateNight), '2026-10-14');

  const janFirst = new Date(2026, 0, 1, 0, 5, 0);
  assert.equal(formatLocalIsoDate(janFirst), '2026-01-01');
});

test('parseIsoDate validates real calendar dates and daysInMonth handles leap years', () => {
  assert.deepEqual(parseIsoDate('2024-02-29'), { year: 2024, month: 2, day: 29 });
  assert.equal(parseIsoDate('2025-02-29'), null);
  assert.equal(parseIsoDate('2026-04-31'), null);
  assert.equal(parseIsoDate('not-a-date'), null);
  assert.equal(daysInMonth(2024, 2), 29);
  assert.equal(daysInMonth(2026, 2), 28);
});

test('shiftIsoDate shifts days, weeks, and months accurately across month/year/leap boundaries', () => {
  assert.equal(shiftIsoDate('2026-10-14', { days: 1 }), '2026-10-15');
  assert.equal(shiftIsoDate('2026-10-14', { days: -1 }), '2026-10-13');
  assert.equal(shiftIsoDate('2026-10-14', { days: 7 }), '2026-10-21');
  assert.equal(shiftIsoDate('2026-10-14', { days: -7 }), '2026-10-07');

  // Year boundary
  assert.equal(shiftIsoDate('2026-12-31', { days: 1 }), '2027-01-01');
  assert.equal(shiftIsoDate('2026-01-01', { days: -1 }), '2025-12-31');
  assert.equal(shiftIsoDate('2026-01-15', { months: -1 }), '2025-12-15');
  assert.equal(shiftIsoDate('2025-12-15', { months: 1 }), '2026-01-15');

  // Month-end clamping & leap years
  assert.equal(shiftIsoDate('2026-03-31', { months: -1 }), '2026-02-28');
  assert.equal(shiftIsoDate('2024-03-31', { months: -1 }), '2024-02-29');
  assert.equal(shiftIsoDate('2026-01-31', { months: 1 }), '2026-02-28');
  assert.equal(shiftIsoDate('2024-02-29', { months: 12 }), '2025-02-28');
});
