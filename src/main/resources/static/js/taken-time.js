import { contains } from './room-search.js';
import { clockTime, minutes } from './time.js';

// What the form can still offer after someone else was faster (A67)
export function timeStillFree(freeTimes, shown, start) {
  const left = freeTimes.filter((free) => free.startAt < shown.endAt && free.endAt > shown.startAt);
  const later = left.find((free) => minutes(clockTime(free.endAt)) > start);
  const time = later ?? left.at(-1) ?? null;
  return { time, keepsStart: time !== null && contains(time, start) };
}
