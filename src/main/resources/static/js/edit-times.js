import { clockTime, minutes } from './time.js';

// The room's free times, with the booking's own time counted as free (A70)
export function freeTimesWith(room, bookingId) {
  const own = room.bookings.find(({ id }) => id === bookingId);
  if (!own) return room.freeTimes;

  const before = room.freeTimes.find((free) => free.endAt === own.startAt);
  const after = room.freeTimes.find((free) => free.startAt === own.endAt);
  const joined = { startAt: (before ?? own).startAt, endAt: (after ?? own).endAt };
  return [...room.freeTimes.filter((free) => free !== before && free !== after), joined]
    .sort((a, b) => a.startAt.localeCompare(b.startAt));
}

// Start of the booking that stops this one from being longer, or null (A70)
export function bookedFrom(room, { bookingId, free, start, maxMinutes }) {
  const freeUntil = clockTime(free.endAt);
  if (start + maxMinutes <= minutes(freeUntil)) return null;

  const next = room.bookings.find(({ id, startAt }) => id !== bookingId && startAt === free.endAt);
  return next ? freeUntil : null;
}
