import assert from 'node:assert/strict';
import { test } from 'node:test';
import { keepPlaces } from '../../main/resources/static/js/room-order.js';

const room = (id) => ({ id });

test('a room that is busy now keeps its place', () => {
  // Sorted again, the booked room 1 would come last
  assert.deepEqual(keepPlaces([room(2), room(3), room(1)], [1, 2, 3]), [room(1), room(2), room(3)]);
});

test('a new room goes last', () => {
  assert.deepEqual(keepPlaces([room(9), room(1), room(2)], [2, 1]), [room(2), room(1), room(9)]);
});
