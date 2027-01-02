import { isLoggedIn, request, requestOnce } from './api.js';
import { openBookingForm } from './booking-form.js';
import { describe } from './booking-list.js';
import { byId, el, showNotice } from './dom.js';
import { freeTimesWith } from './edit-times.js';
import { clockTime, dateOf, timeRange } from './time.js';

let latestEdit = 0;

// "bookedBy" is the owner's name, when it's someone else's booking (A75)
export const editButton = (booking, options) => el('button', {
  className: 'edit', text: 'Edit', label: `Edit ${describe(booking)}`, onClick: () => edit(booking, options),
});

const reload = () => document.dispatchEvent(new CustomEvent('bookings-changed'));

// Opens the booking form with the saved details (A70)
async function edit(booking, { viewId, bookedBy }) {
  const thisEdit = ++latestEdit;
  try {
    const [schedule, rules, me] = await Promise.all([
      request(`/api/schedule?date=${dateOf(booking.startAt)}`),
      requestOnce('/api/booking-rules'),
      requestOnce('/api/auth/me').catch(() => null),
    ]);
    // The person tapped another button or left the page
    if (thisEdit !== latestEdit || byId(viewId).hidden) return;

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
      room, time, rules, booking, bookedBy, me,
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
