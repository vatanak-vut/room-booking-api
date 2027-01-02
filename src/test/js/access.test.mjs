import assert from 'node:assert/strict';
import { test } from 'node:test';
import { allowedPage, canEdit, isMine, needsReason } from '../../main/resources/static/js/access.js';

const admin = { id: 1, role: 'ADMIN' };
const member = { id: 2, role: 'MEMBER' };

test('an admin can open All bookings', () => {
  assert.equal(allowedPage('#all-bookings', admin), '#all-bookings');
});

test('a member who types the address goes to Home', () => {
  assert.equal(allowedPage('#all-bookings', member), '#');
  // The profile did not load
  assert.equal(allowedPage('#all-bookings', undefined), '#');
});

test('everyone can open the other pages, and an unknown address opens Home', () => {
  assert.equal(allowedPage('#my-bookings', member), '#my-bookings');
  assert.equal(allowedPage('', member), '#');
  assert.equal(allowedPage('#nothing', admin), '#');
});

test('only an admin can open Users', () => {
  assert.equal(allowedPage('#users', admin), '#users');
  assert.equal(allowedPage('#users', member), '#');
  assert.equal(allowedPage('#users', undefined), '#');
});

test('members and admins can open Profile', () => {
  assert.equal(allowedPage('#profile', member), '#profile');
  assert.equal(allowedPage('#profile', admin), '#profile');
});

test('members and admins can open Home and Rooms', () => {
  for (const me of [member, admin, undefined]) {
    assert.equal(allowedPage('', me), '#');
    assert.equal(allowedPage('#rooms', me), '#rooms');
  }
});

test('members and admins can open Calendar', () => {
  assert.equal(allowedPage('#calendar', member), '#calendar');
  assert.equal(allowedPage('#calendar', admin), '#calendar');
});

test("cancelling someone else's booking needs a reason", () => {
  assert.equal(needsReason({ bookedBy: { id: 2 } }, admin), true);
});

const at = (time) => `2026-12-28T${time}:00+07:00`;
const canEditAt = (now, status = 'APPROVED') =>
  canEdit({ status, startAt: at('09:00'), endAt: at('10:00') }, Date.parse(at(now)));

test('a booking that has not started can be edited', () => {
  assert.equal(canEditAt('08:59'), true);
});

test('a booking that starts now or is running can not be edited', () => {
  assert.equal(canEditAt('09:00'), false);
  assert.equal(canEditAt('09:30'), false);
});

test('a cancelled booking can not be edited', () => {
  assert.equal(canEditAt('08:00', 'CANCELLED'), false);
});

test('a booking is mine only when my account made it', () => {
  assert.equal(isMine({ bookedBy: { id: 1 } }, { id: 1 }), true);
  assert.equal(isMine({ bookedBy: { id: 2 } }, { id: 1 }), false);
});

test('no booking is mine while my profile is not loaded', () => {
  assert.equal(isMine({ bookedBy: { id: 1 } }, null), false);
});
