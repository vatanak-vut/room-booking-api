import assert from 'node:assert/strict';
import { test } from 'node:test';
import { bookedTimes } from '../../main/resources/static/js/booked-times.js';

const at = (time) => `2026-12-28T${time}:00+07:00`;
const booking = (id, start, end) => ({ id, startAt: at(start), endAt: at(end) });
const idsAt = (now, bookings, bookingId) =>
  bookedTimes({ bookings }, { bookingId, now: Date.parse(at(now)) }).map(({ id }) => id);

test('gives the bookings in time order', () => {
  const bookings = [booking(1, '14:00', '15:00'), booking(2, '09:00', '10:00')];
  assert.deepEqual(idsAt('08:00', bookings), [2, 1]);
});

test('leaves out bookings that have ended, and keeps one that is running', () => {
  const bookings = [booking(1, '08:00', '09:00'), booking(2, '09:00', '10:00'), booking(3, '10:00', '11:00')];
  // At 10:00 exactly, booking 2 has ended
  assert.deepEqual(idsAt('10:00', bookings), [3]);
  assert.deepEqual(idsAt('09:30', bookings), [2, 3]);
});

test('leaves out the booking that is being edited', () => {
  const bookings = [booking(1, '09:00', '10:00'), booking(2, '14:00', '15:00')];
  assert.deepEqual(idsAt('08:00', bookings, 1), [2]);
});

test('gives an empty list when the room has no bookings', () => {
  assert.deepEqual(idsAt('08:00', []), []);
});
