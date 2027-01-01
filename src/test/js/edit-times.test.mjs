import assert from 'node:assert/strict';
import { test } from 'node:test';
import { bookedFrom } from '../../main/resources/static/js/edit-times.js';

const at = (time) => `2026-12-28T${time}:00+07:00`;
const range = (start, end) => ({ startAt: at(start), endAt: at(end) });
const booking = (id, start, end) => ({ id, ...range(start, end) });

const MINE = 1;
const OTHER = 2;
const TWO_PM = 14 * 60;

test('gives the start of the booking that is in the way', () => {
  const room = { bookings: [booking(MINE, '14:00', '14:15'), booking(OTHER, '14:15', '15:00')] };
  const result = bookedFrom(room, { bookingId: MINE, free: range('14:00', '14:15'), start: TWO_PM, maxMinutes: 120 });
  assert.equal(result, '14:15');
});

test('gives nothing when only closing time is in the way', () => {
  const room = { bookings: [booking(MINE, '16:00', '16:30')] };
  const result = bookedFrom(room, { bookingId: MINE, free: range('14:00', '17:00'), start: 16 * 60, maxMinutes: 120 });
  assert.equal(result, null);
});

test('gives nothing when the longest booking ends before the next one starts', () => {
  const room = { bookings: [booking(MINE, '14:00', '14:15'), booking(OTHER, '16:30', '17:00')] };
  const result = bookedFrom(room, { bookingId: MINE, free: range('14:00', '16:30'), start: TWO_PM, maxMinutes: 120 });
  assert.equal(result, null);
});

test('never counts my own booking', () => {
  const room = { bookings: [booking(MINE, '14:30', '15:00')] };
  const result = bookedFrom(room, { bookingId: MINE, free: range('14:00', '14:30'), start: TWO_PM, maxMinutes: 120 });
  assert.equal(result, null);
});
