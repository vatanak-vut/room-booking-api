import { clock, clockTime, minutes, offsetOf, rangeText, timeText } from './time.js';

// What people ask first: can I use this room right now, or at the time I picked? (A64)
export function roomStatus(room, { date, officeHours, search }, { result, today, now }) {
  if (result && !result.fits) {
    return { text: result.next ? `${result.reason} · Next free ${timeText(result.next)}` : result.reason };
  }
  if (search?.length) {
    return { text: `Free ${rangeText(result.from, clock(minutes(result.from) + search.length))}`, free: true };
  }
  if (search && !search.isNow) {
    return { text: search.from ? `Free at ${timeText(search.from)}` : `Free from ${timeText(result.from)}`, free: true };
  }
  if (date !== today) return null;
  let busyUntil = null;
  for (const booking of room.bookings) {
    const start = busyUntil ? Date.parse(busyUntil) : now;
    if (Date.parse(booking.startAt) <= start && Date.parse(booking.endAt) > start) busyUntil = booking.endAt;
  }
  if (busyUntil) return { text: `Busy until ${timeText(clockTime(busyUntil))}` };

  const next = room.freeTimes[0];
  if (!next) return { text: 'Nothing free today' };

  const open = Date.parse(`${date}T${officeHours.open}:00${offsetOf(next.startAt)}`);
  const bookedBeforeNext = room.bookings.some((b) => Date.parse(b.endAt) > now && b.startAt < next.startAt);
  return now >= open && !bookedBeforeNext
    ? { text: `Free until ${timeText(clockTime(next.endAt))}`, free: true }
    : { text: `Free from ${timeText(clockTime(next.startAt))}`, free: true };
}
