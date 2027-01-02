import { durationText, plural } from './text.js';
import { clock, clockTime, minutes, timeText } from './time.js';

const refused = (reason) => ({ fits: false, reason });
const startOf = (free) => minutes(clockTime(free.startAt));
const endOf = (free) => minutes(clockTime(free.endAt));

// The start itself is free, but the end already belongs to the next booking
export const contains = (free, minute) => startOf(free) <= minute && minute < endOf(free);

export const isLongEnough = (free, length) => endOf(free) - startOf(free) >= (length ?? 0);

// search: { from: "14:00" or null for any time, isNow, length in minutes or null, people or null }
// Returns { fits: true, from: "14:00" } or { fits: false, reason: "Only 4 seats" } (A73)
export function checkRoom(room, { from, isNow, length, people }) {
  if (people && room.capacity < people) return refused(`Only ${plural(room.capacity, 'seat')}`);

  if (!from) {
    const longEnough = room.freeTimes.find((free) => isLongEnough(free, length));
    if (longEnough) return { fits: true, from: clockTime(longEnough.startAt) };
    return refused(length ? `Not free for ${durationText(length)}` : 'Nothing free');
  }

  const start = minutes(from);
  const free = room.freeTimes.find((time) => contains(time, start));
  if (!free) return refused(isNow ? 'Not free now' : `Busy at ${timeText(from)}`);
  if (start + (length ?? 0) > endOf(free)) return refused(`Free only until ${timeText(clockTime(free.endAt))}`);
  return { fits: true, from };
}

// For a room that doesn't fit: the next time it does, or null (A73)
export function nextFit(room, { from, length, people }) {
  if (people && room.capacity < people) return null;
  const earliest = from ? minutes(from) : 0;
  const startIn = (free) => Math.max(startOf(free), earliest);
  const next = room.freeTimes.find((free) => startIn(free) < endOf(free) && startIn(free) + (length ?? 0) <= endOf(free));
  return next ? clock(startIn(next)) : null;
}

// What the Book button of a free time offers: { from, to }, only { from }, or {} (A73)
export function bookingTime(free, search) {
  const isChosen = Boolean(search?.from) && contains(free, minutes(search.from));
  const start = isChosen ? minutes(search.from) : startOf(free);
  if (search?.length && start + search.length <= endOf(free)) return { from: clock(start), to: clock(start + search.length) };
  return isChosen ? { from: search.from } : {};
}

// The free times that answer the search, in a room that fits (A73)
export function matchingTimes(room, { from, length }) {
  return room.freeTimes.filter((free) =>
    (from ? contains(free, minutes(from)) : isLongEnough(free, length)));
}

// Another time can help in a room with enough seats, but not in a small one (A73)
export function enoughSeatsFirst(rooms, people) {
  const tooSmall = ({ capacity }) => Number(capacity < (people ?? 0));
  return [...rooms].sort((a, b) => tooSmall(a) - tooSmall(b));
}
