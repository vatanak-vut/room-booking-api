import assert from 'node:assert/strict';
import { test } from 'node:test';
import { nextFreeTime, timeChoices } from '../../main/resources/static/js/free-at.js';

const TODAY = '2027-01-04';
const at = (time) => `${TODAY}T${time}:00+07:00`;
const now = (time) => Date.parse(at(time));
const free = (start, end) => ({ startAt: at(start), endAt: at(end) });
const day = (...rooms) => ({
  date: TODAY, officeHours: { open: '08:00', close: '10:00' }, rooms: rooms.map((freeTimes) => ({ freeTimes })),
});
const times = (...args) => timeChoices(...args).map(({ time }) => time);

test('only times with at least one free room are listed', () => {
  const schedule = day([free('08:00', '08:30')], [free('08:15', '08:45'), free('09:30', '10:00')]);
  assert.deepEqual(times(schedule, 15, now('07:00')), ['08:00', '08:15', '08:30', '09:30', '09:45']);
});

test('past times are not listed', () => {
  assert.deepEqual(times(day([free('09:00', '10:00')]), 15, now('09:20')), ['09:30', '09:45']);
});

test('a picked time stays listed after someone takes it, until it has passed', () => {
  const schedule = day([free('09:30', '10:00')]);
  assert.deepEqual(times(schedule, 15, now('08:20'), '09:00'), ['09:00', '09:30', '09:45']);
  assert.deepEqual(times(schedule, 15, now('09:05'), '09:00'), ['09:30', '09:45']);
});

test('nothing free now gives the next free time', () => {
  const schedule = day([free('09:30', '10:00')], [free('09:15', '10:00')]);
  assert.equal(nextFreeTime(schedule, now('08:20')), '09:15');
  assert.equal(nextFreeTime(day([free('08:00', '10:00')]), now('07:30')), '08:00');
});

test('a length gives the next free time that is long enough, if there is one', () => {
  const schedule = day([free('08:45', '09:00'), free('09:15', '10:00')]);
  assert.equal(nextFreeTime(schedule, now('08:20'), 30), '09:15');
  assert.equal(nextFreeTime(schedule, now('08:20'), 120), '08:45');
});

test('there is no next free time when a room is free now, or when nothing is left', () => {
  assert.equal(nextFreeTime(day([free('08:15', '09:00')], [free('09:00', '10:00')]), now('08:20')), null);
  assert.equal(nextFreeTime(day([]), now('08:20')), null);
});
