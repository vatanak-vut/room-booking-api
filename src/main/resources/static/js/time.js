// The API sends Phnom Penh time: "2026-12-28T09:30:00+07:00"
export const dateOf = (dateTime) => dateTime.slice(0, 10);
export const clockTime = (dateTime) => dateTime.slice(11, 16);
export const offsetOf = (dateTime) => dateTime.slice(19);
export const timeRange = ({ startAt, endAt }) => rangeText(clockTime(startAt), clockTime(endAt));

// "14:00" -> "2:00 PM". Only for showing: the code and the API use "14:00" (A80)
export function timeText(time) {
  const [hour, minute] = time.split(':');
  return `${hour % 12 || 12}:${minute} ${hour < 12 ? 'AM' : 'PM'}`;
}

// ("14:00", "15:00") -> "2:00–3:00 PM"
export function rangeText(from, to) {
  const [start, end] = [timeText(from), timeText(to)];
  return start.slice(-2) === end.slice(-2) ? `${start.slice(0, -3)}–${end}` : `${start}–${end}`;
}

// "09:30" -> 570
export function minutes(time) {
  const [hour, minute] = time.split(':').map(Number);
  return hour * 60 + minute;
}

// 570 -> "09:30"
export function clock(minute) {
  const two = (number) => String(number).padStart(2, '0');
  return `${two(Math.floor(minute / 60))}:${two(minute % 60)}`;
}

// Work in UTC, so the phone's own time zone can't move the date
export const formatDate = (date, format = { weekday: 'long', day: 'numeric', month: 'long' }) =>
  new Date(`${date}T00:00:00Z`).toLocaleDateString('en-GB', { ...format, timeZone: 'UTC' });

export function addDays(date, days) {
  const result = new Date(`${date}T00:00:00Z`);
  result.setUTCDate(result.getUTCDate() + days);
  return result.toISOString().slice(0, 10);
}
