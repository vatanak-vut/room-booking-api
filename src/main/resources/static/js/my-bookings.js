import { canEdit, isActive } from './access.js';
import { request, requestOnce } from './api.js';
import { dayCards, describe } from './booking-list.js';
import { cancelButton } from './cancel-booking.js';
import { byId, el, showNotice } from './dom.js';
import { editButton } from './edit-booking.js';
import { earlyEnd } from './end-early.js';
import { clockTime, timeRange, timeText } from './time.js';

let latestLoad = 0;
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

function render(bookings, rules, me) {
  if (bookings.length === 0) {
    byId('my-list').replaceChildren(el('div', { className: 'message' },
      el('h3', { text: 'No bookings yet' }),
      el('p', { text: 'Open Rooms and tap a free time to book a room.' })));
    return;
  }
  byId('my-list').replaceChildren(...dayCards(bookings, (booking) => renderBooking(booking, rules, me)));
}

function renderBooking(booking, rules, me) {
  const canEnd = isActive(booking) && earlyEnd(booking, rules.stepMinutes, Date.now());
  const purpose = booking.bookedFor ? `${booking.purpose}, for ${booking.bookedFor}` : booking.purpose;
  return el('li', { className: isActive(booking) ? 'my-booking' : 'my-booking is-cancelled' },
    el('div', {},
      el('p', { className: 'when', text: `${timeRange(booking)}  ${booking.room.name}` }),
      el('p', { className: 'why', text: purpose })),
    canEdit(booking, Date.now()) && editButton(booking, { viewId: 'my-view' }),
    canEnd && el('button', {
      className: 'edit', text: 'End now', label: `End now: ${describe(booking)}`, onClick: () => askToEnd(booking, rules),
    }),
    canCancel(booking, rules, me) && cancelButton(booking),
    !isActive(booking) && el('span', { text: 'Cancelled' }));
}

const reload = () => document.dispatchEvent(new CustomEvent('bookings-changed'));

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
  byId('end-when').textContent = `It will end at ${timeText(clockTime(end))}. After that, others can book the room.`;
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
    showNotice(`${room.name} now ends at ${timeText(clockTime(endAt))}`);
  } catch (error) {
    showEndError(error.message);
  } finally {
    button.disabled = false;
    reload();
  }
});
