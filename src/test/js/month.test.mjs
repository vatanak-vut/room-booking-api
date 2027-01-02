import assert from 'node:assert/strict';
import { test } from 'node:test';
import { bookingsByDay, moveMonth, weeksOf } from '../../main/resources/static/js/month.js';

const booking = (id, start, status = 'APPROVED') => ({ id, startAt: `${start}:00+07:00`, status });

test('January 2027 starts with Mon 28 Dec and ends with Sun 31 Jan', () => {
  const weeks = weeksOf('2027-01');
  assert.equal(weeks.length, 5);
  assert.ok(weeks.every((week) => week.length === 7));
  assert.equal(weeks[0][0], '2026-12-28');
  assert.equal(weeks[4][6], '2027-01-31');
});

test('a month that starts on a Saturday needs six weeks', () => {
  const weeks = weeksOf('2027-05');
  assert.equal(weeks.length, 6);
  assert.equal(weeks[0][5], '2027-05-01');
  assert.equal(weeks[5][0], '2027-05-31');
});

test('February 2028 has 29 days', () => {
  const days = weeksOf('2028-02').flat().filter((date) => date.startsWith('2028-02'));
  assert.equal(days.length, 29);
});

test('after December comes January of the next year, and the other way round', () => {
  assert.equal(moveMonth('2027-12', 1), '2028-01');
  assert.equal(moveMonth('2027-01', -1), '2026-12');
});

test('bookings are on their day, in time order, without cancelled ones', () => {
  const days = bookingsByDay([
    booking(1, '2027-01-08T14:00'),
    booking(2, '2027-01-08T09:00'),
    booking(3, '2027-01-08T10:00', 'CANCELLED'),
    booking(4, '2027-01-06T08:00'),
  ]);
  assert.deepEqual(days.get('2027-01-08').map(({ id }) => id), [2, 1]);
  assert.deepEqual(days.get('2027-01-06').map(({ id }) => id), [4]);
  assert.equal(days.size, 2);
});
