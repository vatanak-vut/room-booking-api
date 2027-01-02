import { isActive } from './access.js';
import { addDays, dateOf } from './time.js';

// "2027-01" -> its weeks, Monday first, filled up with days of the months around it
export function weeksOf(month) {
  const first = `${month}-01`;
  const weekday = new Date(`${first}T00:00:00Z`).getUTCDay(); // Sunday is 0
  let day = addDays(first, -((weekday + 6) % 7));
  const weeks = [];
  do {
    const monday = day;
    weeks.push(Array.from({ length: 7 }, (_, index) => addDays(monday, index)));
    day = addDays(monday, 7);
  } while (day.startsWith(month));
  return weeks;
}

// ("2027-12", 1) -> "2028-01"
export function moveMonth(month, step) {
  const date = new Date(`${month}-01T00:00:00Z`);
  date.setUTCMonth(date.getUTCMonth() + step);
  return date.toISOString().slice(0, 7);
}

export function bookingsByDay(bookings) {
  const days = new Map();
  const sorted = bookings.filter(isActive).sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt));
  for (const booking of sorted) {
    const date = dateOf(booking.startAt);
    days.set(date, [...(days.get(date) ?? []), booking]);
  }
  return days;
}
