import assert from 'node:assert/strict';
import { test } from 'node:test';
import { timeRange, timeText } from '../../main/resources/static/js/time.js';

const range = (from, to) => timeRange({ startAt: `2027-01-04T${from}:00+07:00`, endAt: `2027-01-04T${to}:00+07:00` });

test('times show as AM and PM, also around midnight and noon', () => {
  assert.equal(timeText('00:05'), '12:05 AM');
  assert.equal(timeText('08:00'), '8:00 AM');
  assert.equal(timeText('12:00'), '12:00 PM');
  assert.equal(timeText('17:00'), '5:00 PM');
});

test('a range in the same half of the day says AM or PM once', () => {
  assert.equal(range('14:00', '15:00'), '2:00–3:00 PM');
  assert.equal(range('08:15', '09:00'), '8:15–9:00 AM');
  assert.equal(range('11:00', '12:00'), '11:00 AM–12:00 PM');
});
