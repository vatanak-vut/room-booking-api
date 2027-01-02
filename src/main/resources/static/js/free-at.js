import { contains, isLongEnough } from './room-search.js';
import { clock, clockTime, minutes, offsetOf } from './time.js';

// The times someone can pick in "Free at" (A64): every step after "now" when a room is free
export function timeChoices({ date, officeHours, rooms }, stepMinutes, now, picked) {
  const freeTimes = rooms.flatMap((room) => room.freeTimes);
  if (freeTimes.length === 0) return [];

  const choices = [];
  for (let minute = minutes(officeHours.open); minute + stepMinutes <= minutes(officeHours.close); minute += stepMinutes) {
    const time = clock(minute);
    const at = Date.parse(`${date}T${time}:00${offsetOf(freeTimes[0].startAt)}`);
    // A picked time that was just taken stays, so the choice never changes by itself
    const isListed = time === picked || freeTimes.some((free) => contains(free, minute));
    if (at > now && isListed) choices.push({ time, at });
  }
  return choices;
}

// For today: when the first room is free, or null if one is free now or nothing is left (A64)
export function nextFreeTime({ rooms }, now, length = 0) {
  const freeTimes = rooms.flatMap((room) => room.freeTimes).sort((a, b) => a.startAt.localeCompare(b.startAt));
  if (freeTimes.length === 0 || Date.parse(freeTimes[0].startAt) <= now) return null;
  const next = freeTimes.find((free) => isLongEnough(free, length)) ?? freeTimes[0];
  return clockTime(next.startAt);
}

// "Now" starts at the step that is running, but never before opening (A32)
export function runningStep({ date, officeHours, rooms }, stepMinutes, now) {
  const offset = offsetOf(rooms.flatMap((room) => room.freeTimes)[0].startAt);
  const open = minutes(officeHours.open);
  const sinceOpen = (now - Date.parse(`${date}T${officeHours.open}:00${offset}`)) / 60_000;
  return clock(open + Math.max(0, Math.floor(sinceOpen / stepMinutes) * stepMinutes));
}
