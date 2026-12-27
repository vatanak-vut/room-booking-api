import { clock, minutes, offsetOf } from './time.js';

// The times someone can pick in "Free at" (A64): every step of the day that starts after "now"
export function timeChoices({ date, officeHours, rooms }, stepMinutes, now) {
  const anyFreeTime = rooms.flatMap((room) => room.freeTimes)[0];
  if (!anyFreeTime) return [];

  const choices = [];
  for (let minute = minutes(officeHours.open); minute + stepMinutes <= minutes(officeHours.close); minute += stepMinutes) {
    const time = clock(minute);
    const at = Date.parse(`${date}T${time}:00${offsetOf(anyFreeTime.startAt)}`);
    if (at > now) choices.push({ time, at });
  }
  return choices;
}
