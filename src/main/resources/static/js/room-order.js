// Which rooms come first in the day view (A64)
export const FREE = 0;
export const FREE_LATER = 1;
export const NOTHING_FREE = 2;

// "at" is a moment in milliseconds, like Date.now()
export function roomGroup(room, at) {
  const isFree = room.freeTimes.some((time) => Date.parse(time.startAt) <= at && at < Date.parse(time.endAt));
  if (isFree) return FREE;

  const isFreeLater = room.freeTimes.some((time) => Date.parse(time.startAt) > at);
  return isFreeLater ? FREE_LATER : NOTHING_FREE;
}

// The server sends rooms by name, and sort() keeps that order for ties
export function sortRooms(rooms, at) {
  return [...rooms].sort((a, b) => {
    const group = roomGroup(a, at);
    const difference = group - roomGroup(b, at);
    if (difference !== 0 || group !== FREE_LATER) return difference;
    return nextStart(a, at) - nextStart(b, at);
  });
}

const nextStart = (room, at) => Math.min(...room.freeTimes.map((time) => Date.parse(time.startAt)).filter((start) => start > at));
