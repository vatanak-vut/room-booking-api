import { clock, clockTime, dateOf, minutes, offsetOf } from './time.js';

// The step after now, or null if Cancel still works or no time would be free (A19)
export function earlyEnd({ startAt, endAt }, stepMinutes, now) {
  const stepsDone = Math.floor((now - Date.parse(startAt)) / (stepMinutes * 60_000));
  if (stepsDone < 1) return null;

  const end = minutes(clockTime(startAt)) + (stepsDone + 1) * stepMinutes;
  if (end >= minutes(clockTime(endAt))) return null;
  return `${dateOf(startAt)}T${clock(end)}:00${offsetOf(startAt)}`;
}
