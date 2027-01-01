import { isLoggedIn, request, requestOnce } from './api.js';
import { openBookingForm } from './booking-form.js';
import { byId, el, showNotice } from './dom.js';
import { freeTimesWith } from './edit-times.js';
import { earlyEnd } from './end-early.js';
import { clockTime, dateOf, formatDate, timeRange } from './time.js';

let latestLoad = 0;
let latestEdit = 0;
let toCancel;
let toEnd; // { booking, stepMinutes }

export async function showMyBookings() {
  const load = ++latestLoad;
  const [page, rules, me] = await Promise.all([
    request('/api/bookings/mine?upcoming=true&size=100'),
    requestOnce('/api/booking-rules'),
    requestOnce('/api/auth/me'),
  ]);
  if (load === latestLoad) render(page.content, rules, me);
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

function render(bookings, rules, me) {
  if (bookings.length === 0) {
    byId('my-list').replaceChildren(el('div', { className: 'message' },
      el('h3', { text: 'No bookings yet' }),
      el('p', { text: 'Open Rooms and tap a free time to book a room.' })));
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
    el('ul', {}, ...items.map((booking) => renderBooking(booking, rules, me))))));
}

function renderBooking(booking, rules, me) {
  const canEnd = isActive(booking) && earlyEnd(booking, rules.stepMinutes, Date.now());
  const purpose = booking.bookedFor ? `${booking.purpose}, for ${booking.bookedFor}` : booking.purpose;
  return el('li', { className: isActive(booking) ? 'my-booking' : 'my-booking is-cancelled' },
    el('div', {},
      el('p', { className: 'when', text: `${timeRange(booking)}  ${booking.room.name}` }),
      el('p', { className: 'why', text: purpose })),
    canEdit(booking) && el('button', {
      className: 'edit', text: 'Edit', label: `Edit ${describe(booking)}`, onClick: () => edit(booking),
    }),
    canEnd && el('button', {
      className: 'edit', text: 'End now', label: `End now: ${describe(booking)}`, onClick: () => askToEnd(booking, rules),
    }),
    canCancel(booking, rules, me) && el('button', {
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
    const [schedule, rules] = await Promise.all([
      request(`/api/schedule?date=${dateOf(booking.startAt)}`),
      requestOnce('/api/booking-rules'),
    ]);
    // The person tapped another button or left the page
    if (thisEdit !== latestEdit || byId('my-view').hidden) return;

    // Not the saved room list: it misses rooms added after the page opened
    const room = schedule.rooms.find(({ id }) => id === booking.room.id);
    const time = room?.bookings.some(({ id }) => id === booking.id)
      && freeTimesWith(room, booking.id).find((free) => free.startAt <= booking.startAt && free.endAt >= booking.endAt);
    if (!time) {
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

function askToEnd(booking, { stepMinutes }) {
  toEnd = { booking, stepMinutes };
  const end = earlyEnd(booking, stepMinutes, Date.now());
  // The last step began after the list was drawn
  if (!end) {
    reload();
    return;
  }
  showEndError();
  byId('end-what').textContent = describe(booking);
  byId('end-when').textContent = `It will end at ${clockTime(end)}. After that, others can book the room.`;
  byId('end-dialog').showModal();
}

function showEndError(message) {
  byId('end-error').hidden = !message;
  byId('end-error').textContent = message ?? '';
}

byId('end-keep').addEventListener('click', () => byId('end-dialog').close());
byId('end-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const { booking, stepMinutes } = toEnd;
  // Worked out again, because the question may have been open for a while
  const endAt = earlyEnd(booking, stepMinutes, Date.now());
  if (!endAt) {
    byId('end-dialog').close();
    reload();
    return;
  }
  const button = event.target.querySelector('[type=submit]');
  button.disabled = true;
  showEndError();
  try {
    const { room, startAt, purpose, attendees, bookedFor, version } = booking;
    const body = { roomId: room.id, startAt, endAt, purpose, attendees, bookedFor, version };
    await request(`/api/bookings/${booking.id}`, { method: 'PUT', body });
    byId('end-dialog').close();
    showNotice(`${room.name} now ends at ${clockTime(endAt)}`);
  } catch (error) {
    showEndError(error.message);
  } finally {
    button.disabled = false;
    reload();
  }
});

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
