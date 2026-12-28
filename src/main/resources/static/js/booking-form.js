import { request } from './api.js';
import { byId, el } from './dom.js';
import { clock, clockTime, dateOf, formatDate, minutes, offsetOf } from './time.js';

const USUAL_MINUTES = 60;
const USUAL_PEOPLE = 2;

let current; // { room, time, from, rules, onBooked, onRefused }
let wantedPeople = USUAL_PEOPLE; // kept apart, so a small room doesn't change it for the next room

export function openBookingForm(options) {
  current = options;
  const { room, time, from } = options;
  const form = byId('booking-form');
  showError();
  byId('booking-room').textContent = room.name;
  byId('booking-date').textContent = formatDate(dateOf(time.startAt));

  const { stepMinutes } = options.rules;
  fillTimes(form.from, minutesOf(time.startAt), minutesOf(time.endAt) - stepMinutes);
  if (from) form.from.value = minutes(from);
  fillEndTimes(USUAL_MINUTES);
  form.people.max = room.capacity;
  showPeople();
  byId('booking').showModal();
}

// Typed text stays until a booking succeeds or the user logs out (A66)
export function forgetBookingForm() {
  byId('booking-form').reset();
  wantedPeople = USUAL_PEOPLE;
}

const closeBookingForm = () => byId('booking').close();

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
  wantedPeople = Math.min(Math.max(count || 1, 1), current.room.capacity);
  showPeople();
}

function showPeople() {
  byId('booking-form').people.value = Math.min(wantedPeople, current.room.capacity);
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
    forgetBookingForm();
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

const minutesOf = (dateTime) => minutes(clockTime(dateTime));
