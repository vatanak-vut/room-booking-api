import assert from 'node:assert/strict';
import { test } from 'node:test';
import { otherLengths, quickLengths } from '../../main/resources/static/js/lengths.js';

const RULES = { stepMinutes: 15, maxMinutes: 120 };
const all = (lengths) => lengths.map(({ minutes }) => minutes);
const fitting = (lengths) => all(lengths.filter(({ fits }) => fits));

test('every quick length fits when there are 2 hours left', () => {
  assert.deepEqual(fitting(quickLengths(RULES, 120)), [15, 30, 60, 120]);
});

test('a length that is too long stays in the list, but does not fit', () => {
  const lengths = quickLengths(RULES, 30);
  assert.deepEqual(all(lengths), [15, 30, 60, 120]);
  assert.deepEqual(fitting(lengths), [15, 30]);
});

test('never offers a length that the rules refuse', () => {
  assert.deepEqual(all(quickLengths({ stepMinutes: 15, maxMinutes: 60 }, 120)), [15, 30, 60]);
  assert.deepEqual(all(quickLengths({ stepMinutes: 30, maxMinutes: 120 }, 120)), [30, 60, 120]);
});

test('"Other" has only the lengths without a button, up to the longest booking', () => {
  assert.deepEqual(otherLengths(RULES), [45, 75, 90, 105]);
  assert.deepEqual(otherLengths({ stepMinutes: 30, maxMinutes: 60 }), []);
});
