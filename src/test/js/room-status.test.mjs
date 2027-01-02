import assert from 'node:assert/strict';
import { test } from 'node:test';
import { roomStatus } from '../../main/resources/static/js/room-status.js';

const TODAY = '2027-01-04';
const moment = (time) => `${TODAY}T${time}:00+07:00`;
const time = (start, end) => ({ startAt: moment(start), endAt: moment(end) });
const schedule = { date: TODAY, officeHours: { open: '08:00', close: '17:00' } };

const statusAt = (now, { freeTimes = [], bookings = [] }, today = TODAY) =>
  roomStatus({ freeTimes, bookings }, schedule, { today, now: Date.parse(moment(now)) });

test('a free room says when the next booking starts', () => {
  const room = { freeTimes: [time('12:45', '13:00'), time('16:00', '17:00')], bookings: [time('13:00', '16:00')] };
  assert.deepEqual(statusAt('12:52', room), { text: 'Free until 1:00 PM', free: true });
});

test('a room with no more bookings is free until closing time', () => {
  assert.deepEqual(statusAt('12:52', { freeTimes: [time('12:45', '17:00')] }), { text: 'Free until 5:00 PM', free: true });
});

test('a busy room says when it is free again, also after two bookings in a row', () => {
  const one = { freeTimes: [time('14:15', '17:00')], bookings: [time('12:30', '14:15')] };
  assert.deepEqual(statusAt('12:52', one), { text: 'Busy until 2:15 PM' });
  const two = { freeTimes: [time('15:00', '17:00')], bookings: [time('12:30', '14:15'), time('14:15', '15:00')] };
  assert.deepEqual(statusAt('12:52', two), { text: 'Busy until 3:00 PM' });
});

test('before opening time, a room is free from opening time', () => {
  assert.deepEqual(statusAt('07:30', { freeTimes: [time('08:00', '17:00')] }), { text: 'Free from 8:00 AM', free: true });
});

test('a room with no free time left says so', () => {
  assert.deepEqual(statusAt('12:52', { bookings: [time('13:00', '17:00')] }), { text: 'Nothing free today' });
});

test('another day has no status without a search', () => {
  assert.equal(statusAt('12:52', { freeTimes: [time('08:00', '17:00')] }, '2027-01-03'), null);
});

test('a room that does not fit gives the reason and its next free time', () => {
  const statusOf = (result) => roomStatus({ freeTimes: [], bookings: [] }, schedule, { result, today: TODAY, now: 0 });
  assert.deepEqual(statusOf({ fits: false, reason: 'Busy at 9:30 AM', next: '10:30' }), { text: 'Busy at 9:30 AM · Next free 10:30 AM' });
  assert.deepEqual(statusOf({ fits: false, reason: 'Only 4 seats', next: null }), { text: 'Only 4 seats' });
});
