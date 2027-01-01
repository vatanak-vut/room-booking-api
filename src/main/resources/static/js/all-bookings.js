import { canEdit, needsReason } from './access.js';
import { request, requestOnce } from './api.js';
import { dayCards } from './booking-list.js';
import { cancelButton } from './cancel-booking.js';
import { byId, el } from './dom.js';
import { editButton } from './edit-booking.js';
import { bookerText } from './text.js';
import { timeRange } from './time.js';

const DAY_MS = 24 * 60 * 60_000;
let latestLoad = 0;

export async function showAllBookings() {
  const load = ++latestLoad;
  const [rules, me] = await Promise.all([requestOnce('/api/booking-rules'), requestOnce('/api/auth/me')]);
  const bookings = await loadAll(rules.maxDaysAhead);
  if (load === latestLoad) render(bookings, me, rules.maxDaysAhead);
}

export function forgetAllBookings() {
  latestLoad++;
  byId('all-list').replaceChildren();
}

// One more day, because the last bookable day counts until closing time
async function loadAll(daysAhead) {
  const now = Date.now();
  const from = new Date(now).toISOString();
  const to = new Date(now + (daysAhead + 1) * DAY_MS).toISOString();
  const bookings = [];
  let pages = 1;
  for (let page = 0; page < pages; page++) {
    const answer = await request(`/api/bookings?from=${from}&to=${to}&size=100&page=${page}`);
    bookings.push(...answer.content);
    pages = answer.totalPages;
  }
  return bookings;
}

function render(bookings, me, daysAhead) {
  if (bookings.length === 0) {
    byId('all-list').replaceChildren(el('div', { className: 'message' },
      el('h3', { text: 'No bookings' }),
      el('p', { text: `Nobody has booked a room for the next ${daysAhead} days.` })));
    return;
  }
  byId('all-list').replaceChildren(...dayCards(bookings, (booking) => renderBooking(booking, me)));
}

function renderBooking(booking, me) {
  const isOthers = needsReason(booking, me);
  return el('li', { className: 'my-booking' },
    el('div', {},
      el('p', { className: 'when', text: `${timeRange(booking)}  ${booking.room.name}` }),
      el('p', { className: 'why', text: booking.purpose }),
      el('p', { className: 'why', text: bookerText(booking) })),
    canEdit(booking, Date.now())
      && editButton(booking, { viewId: 'all-view', bookedBy: isOthers ? booking.bookedBy.fullName : undefined }),
    cancelButton(booking, isOthers));
}
