import { request } from './api.js';
import { byId, el, showFieldError } from './dom.js';
import { bookedFrom, freeTimesWith } from './edit-times.js';
import { durationText, plural } from './text.js';
import { clock, clockTime, dateOf, formatDate, minutes, offsetOf, timeRange } from './time.js';

const USUAL_MINUTES = 60;
const USUAL_PEOPLE = 2;

let current; // { room, time, from, length, people, rules, booking (when editing), onBooked, onRefused }; time is null when nothing is left
let wantedPeople; // empty until someone changes it, so a room with 1 seat can start at 1
let draft; // a new booking's text, kept while an edit uses the form (A70)
let sending = false;

export function openBookingForm(options) {
  fillText(options.booking);
  current = { ...options };
  const { room, time, from, booking } = options;
  showError();
  showPurposeError();
  byId('booking-room').textContent = room.name;
  byId('booking-date').textContent = formatDate(dateOf(time.startAt));
  byId('edit-hint').hidden = !booking;
  byId('booking-form').querySelector('[type=submit]').textContent = booking ? 'Save' : 'Book';
  const length = booking ? minutesOf(booking.endAt) - minutesOf(booking.startAt) : options.length ?? USUAL_MINUTES;
  showTimes(from ? minutes(from) : minutesOf(time.startAt), length);
  showPeople();
  byId('booking').showModal();
}

function fillText(booking) {
  const form = byId('booking-form');
  if (booking) {
    draft ??= { purpose: form.purpose.value, bookedFor: form.bookedFor.value, attendees: wantedPeople };
  }
  const text = booking ?? draft;
  if (text) {
    form.purpose.value = text.purpose;
    form.bookedFor.value = text.bookedFor ?? '';
    wantedPeople = text.attendees;
  }
  if (!booking) draft = undefined;
}

// Typed text stays until a booking succeeds or the user logs out (A66)
export function forgetBookingForm() {
  byId('booking-form').reset();
  wantedPeople = draft = undefined;
}

// A new number in the search replaces the one typed before (A73)
export function forgetPeople() {
  wantedPeople = undefined;
  if (draft) draft.attendees = undefined;
}

const closeBookingForm = () => byId('booking').close();

function showTimes(from, length) {
  const { room, time, rules } = current;
  const form = byId('booking-form');
  form.from.disabled = form.to.disabled = !time;
  updateBookButton();
  showLongerHint();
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
  showLongerHint();
}

// Says why an edit can't be longer (A70)
function showLongerHint() {
  const { room, time, booking, rules } = current;
  const start = Number(byId('booking-form').from.value);
  const next = booking && time
    && bookedFrom(room, { bookingId: booking.id, free: time, start, maxMinutes: rules.maxMinutes });
  byId('longer-hint').hidden = !next;
  byId('longer-hint').textContent = next
    ? `Booked from ${next}. For a longer time, book another room, then cancel this one.` : '';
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
  byId('booking-form').people.value = wantedPeople ?? current.people ?? Math.min(USUAL_PEOPLE, current.room.capacity);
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

function showError(message) {
  byId('booking-error').hidden = !message;
  byId('booking-error').textContent = message ?? '';
}

async function book(event) {
  event.preventDefault();
  const form = byId('booking-form');
  const opened = current;
  const { room, time, booking, onBooked, onRefused } = opened;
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
    const saved = await request(booking ? `/api/bookings/${booking.id}` : '/api/bookings', {
      method: booking ? 'PUT' : 'POST',
      body: {
        roomId: room.id,
        startAt: at(form.from.value),
        endAt: at(form.to.value),
        purpose: form.purpose.value,
        attendees: Number(form.people.value),
        bookedFor: form.bookedFor.value,
        version: booking?.version,
      },
    });
    closeBookingForm();
    // After an edit, a new booking's text is still waiting in the draft
    if (!booking) forgetBookingForm();
    onBooked(saved);
  } catch (error) {
    onRefused();
    // The form may be open for another room by now
    if (opened !== current) return;
    showError(error.message);
    if (error.code === 'ROOM_ALREADY_BOOKED') await moveToFreeTime(opened);
  } finally {
    sending = false;
    updateBookButton();
  }
}

// Someone else was faster: offer only what is still free (A67)
async function moveToFreeTime(opened) {
  const { room, time, booking } = opened;
  const form = byId('booking-form');
  // Without new times, the server's message and the old times stay
  const schedule = await request(`/api/schedule?date=${dateOf(time.startAt)}`).catch(() => null);
  if (!schedule || opened !== current) return;

  const from = Number(form.from.value);
  const length = form.to.value - from;
  const day = schedule.rooms.find(({ id }) => id === room.id);
  const freeTimes = day ? freeTimesWith(day, booking?.id) : [];
  const left = freeTimes.filter((free) => free.startAt < time.endAt && free.endAt > time.startAt);
  const later = left.find((free) => minutesOf(free.endAt) > from);
  opened.time = later ?? left.at(-1) ?? null;
  opened.room = day ?? room; // the new booking is in this list

  if (!opened.time) {
    showTimes();
    showError('This time was just taken. Choose another time or room.');
    return;
  }
  const start = minutesOf(opened.time.startAt);
  // In an earlier free time, stay as close as possible to the chosen start
  showTimes(Math.max(start, later ? from : minutesOf(opened.time.endAt) - length), length);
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
