import { el } from './dom.js';
import { dateOf, formatDate, timeRange } from './time.js';

// One card for each day; the bookings are already sorted by start time
export function dayCards(bookings, renderBooking) {
  const days = new Map();
  for (const booking of bookings) {
    const date = dateOf(booking.startAt);
    days.set(date, [...(days.get(date) ?? []), booking]);
  }
  return [...days].map(([date, items]) => el('section', { className: 'my-day' },
    el('h3', { text: formatDate(date) }),
    el('ul', {}, ...items.map(renderBooking))));
}

export const describe = (booking) => `${booking.room.name}, ${formatDate(dateOf(booking.startAt))}, ${timeRange(booking)}`;
