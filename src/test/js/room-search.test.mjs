import assert from 'node:assert/strict';
import { test } from 'node:test';
import { runningStep } from '../../main/resources/static/js/free-at.js';
import { checkRoom, enoughSeatsFirst, matchingTimes } from '../../main/resources/static/js/room-search.js';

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
