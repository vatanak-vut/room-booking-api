import { request } from './api.js';
import { describe } from './booking-list.js';
import { byId, el, showFieldError, showNotice } from './dom.js';
import { timeRange } from './time.js';

let toCancel; // { booking, withReason }

export const cancelButton = (booking, withReason) => el('button', {
  className: 'cancel', text: 'Cancel', label: `Cancel ${describe(booking)}`, onClick: () => askToCancel(booking, withReason),
});

function askToCancel(booking, withReason = false) {
  toCancel = { booking, withReason };
  showCancelError();
  const reason = byId('cancel-reason');
  reason.value = '';
  showFieldError(reason);
  byId('cancel-reason-field').hidden = !withReason;
  byId('cancel-what').textContent = withReason ? `${describe(booking)}, booked by ${booking.bookedBy.fullName}` : describe(booking);
  byId('cancel-dialog').showModal();
}

function showCancelError(message) {
  byId('cancel-error').hidden = !message;
  byId('cancel-error').textContent = message ?? '';
}

byId('cancel-reason').addEventListener('input', ({ target }) => showFieldError(target));
byId('cancel-keep').addEventListener('click', () => byId('cancel-dialog').close());
byId('cancel-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const { booking, withReason } = toCancel;
  const field = byId('cancel-reason');
  const reason = field.value.trim();
  if (withReason && !reason) {
    showFieldError(field, 'Write a reason, so the person knows why.');
    field.focus();
    return;
  }
  const button = event.target.querySelector('[type=submit]');
  button.disabled = true;
  showCancelError();
  try {
    const body = withReason ? { version: booking.version, reason } : { version: booking.version };
    await request(`/api/bookings/${booking.id}/cancel`, { method: 'POST', body });
    byId('cancel-dialog').close();
    showNotice(`Cancelled: ${booking.room.name}, ${timeRange(booking)}`);
  } catch (error) {
    showCancelError(error.message);
  } finally {
    button.disabled = false;
    document.dispatchEvent(new CustomEvent('bookings-changed'));
  }
});
