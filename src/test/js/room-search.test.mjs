import assert from 'node:assert/strict';
import { test } from 'node:test';
import { runningStep } from '../../main/resources/static/js/free-at.js';
import { bookingTime, checkRoom, enoughSeatsFirst, matchingTimes, nextFit } from '../../main/resources/static/js/room-search.js';

const at = (time) => `2026-12-28T${time}:00+07:00`;
const free = (start, end) => ({ startAt: at(start), endAt: at(end) });
const room = (capacity, ...freeTimes) => ({ capacity, freeTimes });
const search = (choices) => ({ from: null, isNow: false, length: null, people: null, ...choices });

const fitsFrom = (from) => ({ fits: true, from });
const refused = (reason) => ({ fits: false, reason });

test('fits when the seats and the whole time are free', () => {
  const result = checkRoom(room(8, free('14:00', '17:00')), search({ from: '14:00', length: 90, people: 6 }));
  assert.deepEqual(result, fitsFrom('14:00'));
});

test('fits when the free time ends exactly at the end', () => {
  const result = checkRoom(room(8, free('13:00', '15:30')), search({ from: '14:00', length: 90 }));
  assert.deepEqual(result, fitsFrom('14:00'));
});

test('does not fit when the free time ends too early', () => {
  const result = checkRoom(room(8, free('13:00', '15:00')), search({ from: '14:00', length: 90 }));
  assert.deepEqual(result, refused('Free only until 3:00 PM'));
});

test('does not fit when the room is booked at the start', () => {
  // Free until 14:00 means booked from 14:00
  const result = checkRoom(room(8, free('08:00', '14:00'), free('15:00', '17:00')), search({ from: '14:00' }));
  assert.deepEqual(result, refused('Busy at 2:00 PM'));
});

test('needs enough seats', () => {
  const sixPeople = search({ from: '14:00', people: 6 });
  assert.deepEqual(checkRoom(room(4, free('14:00', '17:00')), sixPeople), refused('Only 4 seats'));
  assert.deepEqual(checkRoom(room(6, free('14:00', '17:00')), sixPeople), fitsFrom('14:00'));
});

test('gives the seats reason first', () => {
  const result = checkRoom(room(4), search({ from: '14:00', people: 6 }));
  assert.deepEqual(result, refused('Only 4 seats'));
});

test('"Now" starts at the half hour that is running', () => {
  const day = { date: '2026-12-28', officeHours: { open: '08:00', close: '17:00' }, rooms: [room(8, free('11:30', '12:30'))] };
  assert.equal(runningStep(day, 30, Date.parse(at('11:35'))), '11:30');
  assert.equal(runningStep(day, 30, Date.parse(at('07:40'))), '08:00');
  const now = search({ from: '11:30', isNow: true, length: 60 });
  assert.deepEqual(checkRoom(room(8, free('11:30', '12:30')), now), fitsFrom('11:30'));
  assert.deepEqual(checkRoom(room(8, free('13:00', '17:00')), now), refused('Not free now'));
});

test('"Any time" uses the first free time that is long enough', () => {
  const result = checkRoom(room(8, free('08:00', '09:00'), free('10:00', '12:00')), search({ length: 120 }));
  assert.deepEqual(result, fitsFrom('10:00'));
});

test('does not add up free times with a booking between them', () => {
  const result = checkRoom(room(8, free('08:00', '09:00'), free('10:00', '11:00')), search({ length: 120 }));
  assert.deepEqual(result, refused('Not free for 2 hours'));
});

test('"Any time" with any length needs one free time', () => {
  assert.deepEqual(checkRoom(room(8, free('08:00', '09:00')), search()), fitsFrom('08:00'));
  assert.deepEqual(checkRoom(room(8), search()), refused('Nothing free'));
});

test('a picked time matches only the free time around it', () => {
  const day = room(8, free('08:00', '09:00'), free('13:00', '15:00'), free('16:00', '17:00'));
  assert.deepEqual(matchingTimes(day, search({ from: '14:00', length: 15 })), [free('13:00', '15:00')]);
});

test('"Any time" matches every free time that is long enough', () => {
  const day = room(8, free('08:00', '08:45'), free('10:00', '11:00'), free('13:00', '17:00'));
  assert.deepEqual(matchingTimes(day, search({ length: 60 })), [free('10:00', '11:00'), free('13:00', '17:00')]);
});

test('"Now" matches only the free time that is running', () => {
  const day = room(8, free('10:00', '11:00'), free('13:00', '17:00'));
  assert.deepEqual(matchingTimes(day, search({ from: '10:00', isNow: true, people: 4 })), [free('10:00', '11:00')]);
});

test('rooms with enough seats come first, even when they are busy', () => {
  const small = room(8, free('08:00', '17:00'));
  const big = room(20);
  assert.deepEqual(enoughSeatsFirst([small, big], 20), [big, small]);
});

test('the order stays when no number of people is chosen', () => {
  const rooms = [room(2), room(20), room(8)];
  assert.deepEqual(enoughSeatsFirst(rooms, null), rooms);
});

test('rooms in the same group keep their order', () => {
  const result = enoughSeatsFirst([room(4), room(12), room(2), room(10)], 10);
  assert.deepEqual(result.map(({ capacity }) => capacity), [12, 10, 4, 2]);
});

test('a busy room gives its next free time that is long enough', () => {
  const day = room(8, free('08:00', '09:00'), free('10:00', '10:30'), free('11:00', '17:00'));
  assert.equal(nextFit(day, search({ from: '09:30', length: 60 })), '11:00');
  assert.equal(nextFit(day, search({ from: '09:30' })), '10:00');
});

test('a free time that ends too early is not the next one', () => {
  const day = room(8, free('14:00', '15:00'), free('16:00', '17:00'));
  assert.equal(nextFit(day, search({ from: '14:30', length: 60 })), '16:00');
});

test('there is no next free time later that day, or with too few seats', () => {
  assert.equal(nextFit(room(8, free('08:00', '09:00'), free('16:30', '17:00')), search({ from: '09:30', length: 60 })), null);
  assert.equal(nextFit(room(4, free('10:00', '17:00')), search({ from: '09:30', people: 6 })), null);
});

test('with a length, the Book button has the whole time', () => {
  const chosen = search({ from: '09:30', length: 60 });
  assert.deepEqual(bookingTime(free('08:00', '12:00'), chosen), { from: '09:30', to: '10:30' });
  assert.deepEqual(bookingTime(free('13:00', '17:00'), chosen), { from: '13:00', to: '14:00' });
});

test('without a length, the Book button has only the chosen start', () => {
  assert.deepEqual(bookingTime(free('08:00', '12:00'), search({ from: '09:30' })), { from: '09:30' });
  assert.deepEqual(bookingTime(free('13:00', '17:00'), search({ from: '09:30' })), {});
  assert.deepEqual(bookingTime(free('13:00', '17:00'), undefined), {});
});

test('a free time that is too short has no whole time on its button', () => {
  const chosen = search({ from: '14:30', length: 60 });
  assert.deepEqual(bookingTime(free('14:00', '15:00'), chosen), { from: '14:30' });
  assert.deepEqual(bookingTime(free('16:30', '17:00'), chosen), {});
});
