import assert from 'node:assert/strict';
import { test } from 'node:test';
import { earlyEnd } from '../../main/resources/static/js/end-early.js';

const at = (time) => `2026-12-28T${time}:00+07:00`;
const booking = { startAt: at('09:00'), endAt: at('11:00') };
const endAt = (now) => earlyEnd(booking, 15, Date.parse(at(now)));

test('ends at the next step', () => {
  assert.equal(endAt('10:20'), at('10:30'));
});

test('exactly on a step, takes the one after', () => {
  // The server would already count 10:30 as past
  assert.equal(endAt('10:30'), at('10:45'));
});

test('offers nothing in the last step, because no time would be free', () => {
  assert.equal(endAt('10:45'), null);
  assert.equal(endAt('10:50'), null);
});

test('offers nothing before the start or in the first step, when Cancel is there', () => {
  assert.equal(endAt('08:00'), null);
  assert.equal(endAt('09:14'), null);
  assert.equal(endAt('09:15'), at('09:30'));
});
