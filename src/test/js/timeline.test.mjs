import assert from 'node:assert/strict';
import { test } from 'node:test';
import { minuteAt, pickTime } from '../../main/resources/static/js/timeline.js';
import { minutes } from '../../main/resources/static/js/time.js';

const at = (time) => `2027-01-04T${time}:00+07:00`;
const morning = { startAt: at('08:00'), endAt: at('11:00') };
const afternoon = { startAt: at('13:00'), endAt: at('17:00') };
const RULES = { stepMinutes: 15, maxMinutes: 120 };

// Booked from 11:00 to 13:00
const pick = (from, to = from) => pickTime([morning, afternoon], minutes(from), minutes(to), RULES);

test('a place on the bar is a time of the office day', () => {
  const hours = { open: '08:00', close: '17:00' };
  assert.equal(minuteAt(0, hours), minutes('08:00'));
  assert.equal(minuteAt(0.5, hours), minutes('12:30'));
  assert.equal(minuteAt(1, hours), minutes('17:00'));
});

test('a click starts at the step it is in, with no length', () => {
  assert.deepEqual(pick('10:00'), { time: morning, start: minutes('10:00') });
  assert.deepEqual(pick('10:14'), { time: morning, start: minutes('10:00') });
});

test('a click on a booked time gives nothing', () => {
  assert.equal(pick('11:00'), null);
  assert.equal(pick('12:10'), null);
});

test('a click just before a booking still gives a start that can be booked', () => {
  assert.deepEqual(pick('10:59'), { time: morning, start: minutes('10:45') });
});

test('a drag gives the start and the length, in both directions', () => {
  const tenToEleven = { time: morning, start: minutes('10:00'), length: 60 };
  assert.deepEqual(pick('10:02', '10:58'), tenToEleven);
  assert.deepEqual(pick('10:58', '10:02'), tenToEleven);
});

test('a drag inside one step books that step', () => {
  assert.deepEqual(pick('10:01', '10:13'), { time: morning, start: minutes('10:00'), length: 15 });
  assert.deepEqual(pick('10:08', '10:17'), { time: morning, start: minutes('10:00'), length: 15 });
});

test('a drag stops at the next booking, and at the one before', () => {
  assert.deepEqual(pick('10:00', '12:00'), { time: morning, start: minutes('10:00'), length: 60 });
  assert.deepEqual(pick('14:00', '09:00'), { time: afternoon, start: minutes('13:00'), length: 60 });
});

test('a drag stops at the longest booking, counted from where it began', () => {
  assert.deepEqual(pick('13:00', '16:30'), { time: afternoon, start: minutes('13:00'), length: 120 });
  assert.deepEqual(pick('17:00', '13:00'), null);
  assert.deepEqual(pick('16:58', '13:00'), { time: afternoon, start: minutes('15:00'), length: 120 });
});

test('a very small drag counts as a click', () => {
  assert.deepEqual(pick('10:03', '10:08'), { time: morning, start: minutes('10:00') });
});
