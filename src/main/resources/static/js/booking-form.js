import { request } from './api.js';
import { byId, el } from './dom.js';
import { durationText, plural } from './text.js';
import { clock, clockTime, dateOf, formatDate, minutes, offsetOf, timeRange } from './time.js';

const USUAL_MINUTES = 60;
const USUAL_PEOPLE = 2;

let current; // { room, time, from, rules, onBooked, onRefused }; time is null when nothing is left
let wantedPeople; // empty until someone changes it, so a room with 1 seat can start at 1
let sending = false;

export function openBookingForm(options) {
  current = { ...options };
  const { room, time, from } = options;
  showError();
  showPurposeError();
  byId('booking-room').textContent = room.name;
  byId('booking-date').textContent = formatDate(dateOf(time.startAt));
  showTimes(from ? minutes(from) : minutesOf(time.startAt), USUAL_MINUTES);
  showPeople();
  byId('booking').showModal();
}

// Typed text stays until a booking succeeds or the user logs out (A66)
export function forgetBookingForm() {
  byId('booking-form').reset();
  wantedPeople = undefined;
}

const closeBookingForm = () => byId('booking').close();

function showTimes(from, length) {
  const { room, time, rules } = current;
  const form = byId('booking-form');
  form.from.disabled = form.to.disabled = !time;
  updateBookButton();
  byId('booking-limits').textContent = [
    time && `Free ${timeRange(time)}`,
    plural(room.capacity, 'seat'),
    `up to ${durationText(rules.maxMinutes)}`,
  ].filter(Boolean).join(' · ');
  if (!time) return;

  fillTimes(form.from, minutesOf(time.startAt), minutesOf(time.endAt) - rules.stepMinutes);
  form.from.value = from;
  fillEndTimes(length);
}

// Off while sending, so a double tap can't book twice
function updateBookButton() {
  byId('booking-form').querySelector('[type=submit]').disabled = sending || !current.time;
}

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
  wantedPeople = Math.max(Math.trunc(count) || 1, 1);
  showPeople();
}

function showPeople() {
  byId('booking-form').people.value = wantedPeople ?? Math.min(USUAL_PEOPLE, current.room.capacity);
  checkPeople();
}

// The number stays, so people notice that they need a bigger room (A67)
function checkPeople() {
  const { capacity } = current.room;
  const { people } = byId('booking-form');
  const fits = Number(people.value) <= capacity;
  showFieldError(people, fits ? '' : `This room has ${plural(capacity, 'seat')}`);
  return fits;
}

function showPurposeError(message) {
  showFieldError(byId('booking-form').purpose, message);
}

function showFieldError(field, message) {
  const error = byId(`${field.id}-error`);
  error.hidden = !message;
  error.textContent = message ?? '';
  field.setAttribute('aria-invalid', Boolean(message));
}

function showError(message) {
  byId('booking-error').hidden = !message;
  byId('booking-error').textContent = message ?? '';
}

async function book(event) {
  event.preventDefault();
  const form = byId('booking-form');
  const booking = current;
  const { room, time, onBooked, onRefused } = booking;
  const peopleFit = checkPeople();
  if (!form.purpose.value.trim()) {
    showPurposeError('Write what the booking is for.');
    form.purpose.focus();
    return;
  }
  if (!peopleFit) {
    form.people.focus();
    return;
  }

  const at = (minute) => `${dateOf(time.startAt)}T${clock(minute)}:00${offsetOf(time.startAt)}`;
  sending = true;
  updateBookButton();
  showError();
  try {
    const saved = await request('/api/bookings', {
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
    onBooked(saved);
  } catch (error) {
    onRefused();
    // The form may be open for another room by now
    if (booking !== current) return;
    showError(error.message);
    if (error.code === 'ROOM_ALREADY_BOOKED') await moveToFreeTime(booking);
  } finally {
    sending = false;
    updateBookButton();
  }
}

// Someone else was faster: offer only what is still free (A67)
async function moveToFreeTime(booking) {
  const { room, time } = booking;
  const form = byId('booking-form');
  // Without new times, the server's message and the old times stay
  const schedule = await request(`/api/schedule?date=${dateOf(time.startAt)}`).catch(() => null);
  if (!schedule || booking !== current) return;

  const from = Number(form.from.value);
  const length = form.to.value - from;
  const freeTimes = schedule.rooms.find(({ id }) => id === room.id)?.freeTimes ?? [];
  const left = freeTimes.filter((free) => free.startAt < time.endAt && free.endAt > time.startAt);
  const later = left.find((free) => minutesOf(free.endAt) > from);
  booking.time = later ?? left.at(-1) ?? null;

  if (!booking.time) {
    showTimes();
    showError('This time was just taken. Choose another time or room.');
    return;
  }
  const start = minutesOf(booking.time.startAt);
  // In an earlier free time, stay as close as possible to the chosen start
  showTimes(Math.max(start, later ? from : minutesOf(booking.time.endAt) - length), length);
  showError(`This time was just taken. ${clock(form.from.value)}–${clock(form.to.value)} is still free.`);
}

byId('booking-form').addEventListener('submit', book);
byId('booking-close').addEventListener('click', closeBookingForm);
byId('booking-form').from.addEventListener('change', (event) => fillEndTimes(Number(event.target.form.dataset.length)));
byId('booking-form').to.addEventListener('change', ({ target }) => {
  target.form.dataset.length = target.value - target.form.from.value;
});
byId('booking-form').people.addEventListener('change', ({ target }) => setPeople(Number(target.value)));
byId('booking-form').people.addEventListener('input', checkPeople);
byId('booking-form').purpose.addEventListener('input', () => showPurposeError());
byId('fewer-people').addEventListener('click', () => setPeople(Number(byId('booking-form').people.value) - 1));
byId('more-people').addEventListener('click', () => setPeople(Number(byId('booking-form').people.value) + 1));

const minutesOf = (dateTime) => minutes(clockTime(dateTime));
