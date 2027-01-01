import assert from 'node:assert/strict';
import { test } from 'node:test';
import { timeStillFree } from '../../main/resources/static/js/taken-time.js';

const at = (time) => `2026-12-28T${time}:00+07:00`;
const free = (start, end) => ({ startAt: at(start), endAt: at(end) });

const TWO_PM = 14 * 60;
const shown = free('13:00', '17:00'); // what the form offered before

test('keeps the start when only the end was taken', () => {
  const result = timeStillFree([free('13:00', '14:30'), free('15:30', '17:00')], shown, TWO_PM);
  assert.deepEqual(result, { time: free('13:00', '14:30'), keepsStart: true });
});

test('offers later times, with no start, when the start was taken', () => {
  const result = timeStillFree([free('13:00', '14:00'), free('15:30', '17:00')], shown, TWO_PM);
  assert.deepEqual(result, { time: free('15:30', '17:00'), keepsStart: false });
});

test('offers earlier times, with no start, when nothing later is free', () => {
  const result = timeStillFree([free('13:00', '14:00')], shown, TWO_PM);
  assert.deepEqual(result, { time: free('13:00', '14:00'), keepsStart: false });
});

test('offers nothing when the whole free time was taken', () => {
  // Free time outside what the form offered does not count
  const result = timeStillFree([free('08:00', '12:00')], shown, TWO_PM);
  assert.deepEqual(result, { time: null, keepsStart: false });
});
