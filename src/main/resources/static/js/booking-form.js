import { request } from './api.js';
import { byId, el } from './dom.js';

const USUAL_MINUTES = 60;
const USUAL_PEOPLE = 2;

let current; // { room, time, rules, onBooked, onRefused }

export function openBookingForm(options) {
  current = options;
  const { room, time } = options;
  const form = byId('booking-form');
  form.reset();
  showError();
  byId('booking-room').textContent = room.name;
  byId('booking-date').textContent = new Date(`${dateOf(time.startAt)}T00:00:00Z`)
    .toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' });

  const { stepMinutes } = options.rules;
  fillTimes(form.from, minutesOf(time.startAt), minutesOf(time.endAt) - stepMinutes);
  fillEndTimes(USUAL_MINUTES);
  form.people.max = room.capacity;
  setPeople(USUAL_PEOPLE);
  byId('booking').showModal();
}

export const closeBookingForm = () => byId('booking').close();

// Only ends that fit both the free time and the longest booking
function fillEndTimes(length) {
  const { time, rules } = current;
  const form = byId('booking-form');
  const start = Number(form.from.value);
  const last = Math.min(start + rules.maxMinutes, minutesOf(time.endAt));
  fillTimes(form.to, start + rules.stepMinutes, last);
  form.to.value = Math.min(start + length, last);
  form.dataset.length = form.to.value - start;
}

function fillTimes(select, first, last) {
  const options = [];
  for (let minute = first; minute <= last; minute += current.rules.stepMinutes) {
    const option = el('option', { text: clock(minute) });
    option.value = minute;
    options.push(option);
  }
  select.replaceChildren(...options);
}

function setPeople(count) {
  const people = byId('booking-form').people;
  people.value = Math.min(Math.max(count || 1, 1), current.room.capacity);
}

function showError(message) {
  byId('booking-error').hidden = !message;
  byId('booking-error').textContent = message ?? '';
}

async function book(event) {
  event.preventDefault();
  const form = byId('booking-form');
  const { room, time, onBooked, onRefused } = current;
  if (!form.purpose.value.trim()) {
    showError('Write what the booking is for.');
    form.purpose.focus();
    return;
  }

  const at = (minute) => `${dateOf(time.startAt)}T${clock(minute)}:00${offsetOf(time.startAt)}`;
  const button = form.querySelector('[type=submit]');
  // Stops a double tap from booking twice
  button.disabled = true;
  showError();
  try {
    const booking = await request('/api/bookings', {
      method: 'POST',
      body: {
        roomId: room.id,
        startAt: at(form.from.value),
        endAt: at(form.to.value),
        purpose: form.purpose.value,
        attendees: Number(form.people.value),
        bookedFor: form.bookedFor.value,
      },
    });
    closeBookingForm();
    onBooked(booking);
  } catch (error) {
    showError(error.message);
    onRefused();
  } finally {
    button.disabled = false;
  }
}

byId('booking-form').addEventListener('submit', book);
byId('booking-close').addEventListener('click', closeBookingForm);
byId('booking-form').from.addEventListener('change', (event) => fillEndTimes(Number(event.target.form.dataset.length)));
byId('booking-form').to.addEventListener('change', ({ target }) => {
  target.form.dataset.length = target.value - target.form.from.value;
});
byId('booking-form').people.addEventListener('change', ({ target }) => setPeople(Number(target.value)));
byId('fewer-people').addEventListener('click', () => setPeople(Number(byId('booking-form').people.value) - 1));
byId('more-people').addEventListener('click', () => setPeople(Number(byId('booking-form').people.value) + 1));

// "2026-12-28T09:30:00+07:00" -> "2026-12-28", 570 and "+07:00"
const dateOf = (dateTime) => dateTime.slice(0, 10);
const minutesOf = (dateTime) => Number(dateTime.slice(11, 13)) * 60 + Number(dateTime.slice(14, 16));
const offsetOf = (dateTime) => dateTime.slice(19);

function clock(minute) {
  const two = (number) => String(number).padStart(2, '0');
  return `${two(Math.floor(minute / 60))}:${two(minute % 60)}`;
}
