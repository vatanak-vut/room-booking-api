import { isLoggedIn, request, requestOnce } from './api.js';
import { openBookingForm } from './booking-form.js';
import { byId, el, showNotice } from './dom.js';
import { freeTimesWith } from './edit-times.js';
import { clockTime, dateOf, formatDate, timeRange } from './time.js';

let latestLoad = 0;
let latestEdit = 0;
let toCancel;

export async function showMyBookings() {
  const load = ++latestLoad;
  const [page, rules, me] = await Promise.all([
    request('/api/bookings/mine?upcoming=true&size=100'),
    requestOnce('/api/booking-rules'),
    requestOnce('/api/auth/me'),
  ]);
  if (load === latestLoad) render(page.content, (booking) => canCancel(booking, rules, me));
}

export function forgetMyBookings() {
  latestLoad++;
  byId('my-list').replaceChildren();
}

// Only hides a button that would fail; the server decides (A19)
function canCancel(booking, rules, me) {
  const firstStepEnd = Date.parse(booking.startAt) + rules.stepMinutes * 60_000;
  return isActive(booking) && (Date.now() < firstStepEnd || me.role === 'ADMIN');
}

// Only before the start; after that, the server refuses (A19)
function canEdit(booking) {
  if (!isActive(booking)) return false;
  return Date.now() < Date.parse(booking.startAt);
}

const isActive = (booking) => booking.status === 'APPROVED' || booking.status === 'PENDING';

function render(bookings, cancellable) {
  if (bookings.length === 0) {
    byId('my-list').replaceChildren(el('div', { className: 'message' },
      el('h3', { text: 'No bookings yet' }),
      el('p', { text: 'Go back and tap a free time to book a room.' })));
    return;
  }
  // Already sorted by start time, so each day's bookings are together
  const days = new Map();
  for (const booking of bookings) {
    const date = dateOf(booking.startAt);
    days.set(date, [...(days.get(date) ?? []), booking]);
  }
  byId('my-list').replaceChildren(...[...days].map(([date, items]) => el('section', { className: 'my-day' },
    el('h3', { text: formatDate(date) }),
    el('ul', {}, ...items.map((booking) => renderBooking(booking, cancellable(booking)))))));
}

function renderBooking(booking, cancellable) {
  const purpose = booking.bookedFor ? `${booking.purpose}, for ${booking.bookedFor}` : booking.purpose;
  return el('li', { className: isActive(booking) ? 'my-booking' : 'my-booking is-cancelled' },
    el('div', {},
      el('p', { className: 'when', text: `${timeRange(booking)}  ${booking.room.name}` }),
      el('p', { className: 'why', text: purpose })),
    canEdit(booking) && el('button', {
      className: 'edit', text: 'Edit', label: `Edit ${describe(booking)}`, onClick: () => edit(booking),
    }),
    cancellable && el('button', {
      className: 'cancel', text: 'Cancel', label: `Cancel ${describe(booking)}`, onClick: () => askToCancel(booking),
    }),
    !isActive(booking) && el('span', { text: 'Cancelled' }));
}

const describe = (booking) => `${booking.room.name}, ${formatDate(dateOf(booking.startAt))}, ${timeRange(booking)}`;
const reload = () => document.dispatchEvent(new CustomEvent('bookings-changed'));

// Opens the booking form with the saved details (A70)
async function edit(booking) {
  const thisEdit = ++latestEdit;
  try {
    const [schedule, rooms, rules] = await Promise.all([
      request(`/api/schedule?date=${dateOf(booking.startAt)}`),
      requestOnce('/api/rooms?size=100'),
      requestOnce('/api/booking-rules'),
    ]);
    // The person tapped another button or left the page
    if (thisEdit !== latestEdit || byId('my-view').hidden) return;

    const room = rooms.content.find(({ id }) => id === booking.room.id);
    const day = schedule.rooms.find(({ id }) => id === booking.room.id);
    const time = day?.bookings.some(({ id }) => id === booking.id)
      && freeTimesWith(day, booking.id).find((free) => free.startAt <= booking.startAt && free.endAt >= booking.endAt);
    if (!room || !time) {
      showNotice('This booking was just changed. Check the list and try again.');
      reload();
      return;
    }
    openBookingForm({
      room, time, rules, booking,
      from: clockTime(booking.startAt),
      onRefused: reload,
      onBooked: (saved) => {
        showNotice(`Saved: ${saved.room.name}, ${timeRange(saved)}`);
        reload();
      },
    });
  } catch (error) {
    if (isLoggedIn()) showNotice(error.message);
  }
}

function askToCancel(booking) {
  toCancel = booking;
  showCancelError();
  byId('cancel-what').textContent = describe(booking);
  byId('cancel-dialog').showModal();
}

function showCancelError(message) {
  byId('cancel-error').hidden = !message;
  byId('cancel-error').textContent = message ?? '';
}

byId('cancel-keep').addEventListener('click', () => byId('cancel-dialog').close());
byId('cancel-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const button = event.target.querySelector('[type=submit]');
  button.disabled = true;
  showCancelError();
  try {
    await request(`/api/bookings/${toCancel.id}/cancel`, { method: 'POST', body: { version: toCancel.version } });
    byId('cancel-dialog').close();
    showNotice(`Cancelled: ${toCancel.room.name}, ${timeRange(toCancel)}`);
  } catch (error) {
    showCancelError(error.message);
  } finally {
    button.disabled = false;
    reload();
  }
});
