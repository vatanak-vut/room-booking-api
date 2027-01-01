import assert from 'node:assert/strict';
import { test } from 'node:test';
import { allowedPage, needsReason } from '../../main/resources/static/js/access.js';

const admin = { id: 1, role: 'ADMIN' };
const member = { id: 2, role: 'MEMBER' };

test('an admin can open All bookings', () => {
  assert.equal(allowedPage('#all-bookings', admin), '#all-bookings');
});

test('a member who types the address goes to Rooms', () => {
  assert.equal(allowedPage('#all-bookings', member), '#');
  // The profile did not load
  assert.equal(allowedPage('#all-bookings', undefined), '#');
});

test('everyone can open the other pages, and an unknown address opens Rooms', () => {
  assert.equal(allowedPage('#my-bookings', member), '#my-bookings');
  assert.equal(allowedPage('', member), '#');
  assert.equal(allowedPage('#nothing', admin), '#');
});

test("cancelling someone else's booking needs a reason", () => {
  assert.equal(needsReason({ bookedBy: { id: 2 } }, admin), true);
});
