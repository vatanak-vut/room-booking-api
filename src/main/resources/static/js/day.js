import { request, requestOnce } from './api.js';
import { openBookingForm } from './booking-form.js';
import { byId, el, showNotice } from './dom.js';
import { timeChoices } from './free-at.js';
import { FREE, includes, roomGroup, sortRooms } from './room-order.js';
import { clockTime, formatDate, minutes, offsetOf, timeRange } from './time.js';

let today; // the server's date, so a phone with a wrong date can't change it
let shown;
let latest; // the schedule on the screen
let roomInfo;
let rules;
let latestLoad = 0;
let roomOrder = []; // room ids, top to bottom
let pickedTime = ''; // "14:00", or empty for "Now" and "Any time"

// No date means today
export async function showDay(date, { keepOrder = false } = {}) {
  const load = ++latestLoad;
  if (date && date !== shown) {
    // Move the date at once, so quick taps count and old rooms don't look like the new day
    shown = date;
    renderDate(date);
    byId('rooms').classList.add('is-loading');
  }
  const [schedule, rooms, bookingRules] = await Promise.all([
    request(date ? `/api/schedule?date=${date}` : '/api/schedule'),
    requestOnce('/api/rooms?size=100'),
    requestOnce('/api/booking-rules'),
  ]);
  // A slow older answer must not replace a newer one
  if (load !== latestLoad) return;

  if (!date) today = schedule.date;
  shown = schedule.date;
  roomInfo = rooms;
  rules = bookingRules;
  latest = schedule;
  render(keepOrder);
}

// Rooms must not move while someone is about to tap one
function inOrder({ date, rooms }, choice, keepOrder) {
  const at = choice?.at ?? (date === today ? Date.now() : null);
  const sorted = at === null ? [...rooms] : sortRooms(rooms, at);
  if (keepOrder) {
    const place = ({ id }) => (roomOrder.includes(id) ? roomOrder.indexOf(id) : roomOrder.length);
    return sorted.sort((a, b) => place(a) - place(b));
  }
  roomOrder = sorted.map((room) => room.id);
  return sorted;
}

export const showNextDay = () => showDay(addDays(shown, 1));
export const showPreviousDay = () => showDay(addDays(shown, -1));
export const refresh = (options) => showDay(shown === today ? undefined : shown, options);

export function forgetDay() {
  latestLoad++;
  today = shown = latest = undefined;
  pickedTime = '';
  byId('free-at-bar').hidden = true;
  byId('rooms').replaceChildren();
}

function render(keepOrder) {
  const choice = renderFreeAt(latest);
  const schedule = { ...latest, choice, rooms: inOrder(latest, choice, keepOrder) };
  byId('rooms').classList.remove('is-loading');
  renderDate(schedule.date);
  const hours = schedule.officeHours;
  renderHours(hours);

  if (!hours) {
    const weekday = formatDate(schedule.date, { weekday: 'long' });
    byId('rooms').replaceChildren(message(`Closed on ${weekday}`, 'Choose another day to see free rooms.'));
  } else if (schedule.rooms.length === 0) {
    byId('rooms').replaceChildren(message('No rooms yet', 'An admin needs to add the rooms first.'));
  } else {
    byId('rooms').replaceChildren(...schedule.rooms.map((room) => renderRoom(room, schedule)));
  }
}

// Returns the picked { time, at }, or undefined for "Now" and "Any time"
function renderFreeAt(schedule) {
  const choices = timeChoices(schedule, rules.stepMinutes, Date.now());
  const labels = [schedule.date === today ? 'Now' : 'Any time', ...choices.map(({ time }) => time)];
  const select = byId('free-at');
  // New options would close the list while someone is picking from it
  if (labels.join() !== [...select.options].map((option) => option.text).join()) {
    select.replaceChildren(...labels.map((text) => el('option', { text })));
    select.options[0].value = '';
  }
  // A time that has passed today becomes "Now", but still counts on other days
  const choice = choices.find(({ time }) => time === pickedTime);
  select.value = choice?.time ?? '';
  byId('free-at-bar').hidden = choices.length === 0;
  return choice;
}

byId('free-at').addEventListener('change', ({ target }) => {
  pickedTime = target.value;
  // While another day is loading, the old rooms must not come back
  if (latest?.date === shown) render();
});

function renderDate(date) {
  const weekday = formatDate(date, { weekday: 'long' });
  const dayAndMonth = formatDate(date, { day: 'numeric', month: 'long' });
  const special = date === today ? 'Today' : date === addDays(today, 1) ? 'Tomorrow' : null;
  byId('day-name').textContent = special ?? weekday;
  byId('day-date').textContent = special ? `${weekday} ${dayAndMonth}` : dayAndMonth;
}

function renderHours(hours) {
  const labels = [];
  if (hours) {
    for (let minute = Math.ceil(minutes(hours.open) / 60) * 60; minute <= minutes(hours.close); minute += 60) {
      const label = el('span', { text: String(minute / 60) });
      label.style.left = percent(minute, hours);
      labels.push(label);
    }
  }
  byId('hours').replaceChildren(...labels);
}

function renderRoom(room, schedule) {
  const info = roomInfo.content.find((r) => r.id === room.id);
  const seats = `${room.capacity} ${room.capacity === 1 ? 'seat' : 'seats'}`;
  const status = roomStatus(room, schedule);
  const times = [
    ...room.freeTimes.map((time) => ({ ...time, free: true })),
    ...room.bookings,
  ].sort((a, b) => a.startAt.localeCompare(b.startAt));

  return el('section', { className: 'room' },
    el('div', { className: 'room-head' },
      el('h3', { text: room.name }),
      status && el('span', { className: status.free ? 'status is-free' : 'status', text: status.text })),
    el('p', { className: 'room-info', text: info?.location ? `${seats}, ${info.location}` : seats }),
    renderStrip(times, schedule),
    el('ul', { className: 'times' }, ...times.map((time) => renderTime(time, room, schedule.choice))));
}

function renderStrip(times, schedule) {
  const strip = el('div', { className: 'strip', hiddenFromReaders: true });
  for (const time of times) {
    const part = el('span', { className: time.free ? 'is-free' : 'is-booked' });
    part.style.left = percent(minutes(clockTime(time.startAt)), schedule.officeHours);
    part.style.right = `calc(100% - ${percent(minutes(clockTime(time.endAt)), schedule.officeHours)})`;
    strip.append(part);
  }
  const now = nowInMinutes(times, schedule.date);
  if (now !== null) {
    const marker = el('span', { className: 'is-now' });
    marker.style.left = percent(now, schedule.officeHours);
    strip.append(marker);
  }
  return strip;
}

function renderTime(time, room, choice) {
  const range = timeRange(time);
  if (time.free) {
    const from = choice && includes(time, choice.at) ? choice.time : undefined;
    return el('li', {}, el('button', { className: 'free-time', onClick: () => startBooking(room, time, from) },
      el('span', { text: range }), el('span', { text: 'Free' }),
      el('span', { className: 'book', text: from ? `Book ${from}` : 'Book' })));
  }
  const who = time.bookedFor ? `${time.bookedBy.fullName}, for ${time.bookedFor}` : time.bookedBy.fullName;
  return el('li', {},
    el('span', { text: range }),
    el('span', { className: 'what', text: time.purpose }, el('span', { className: 'who', text: who })));
}

function startBooking(room, time, from) {
  const reload = () => document.dispatchEvent(new CustomEvent('bookings-changed'));
  openBookingForm({
    room, time, from, rules,
    onRefused: reload,
    onBooked: (booking) => {
      showNotice(`Booked: ${room.name}, ${timeRange(booking)}`);
      reload();
    },
  });
}

// What people ask first: can I use this room right now, or at the time I picked?
function roomStatus(room, schedule) {
  const { choice } = schedule;
  if (choice) {
    return roomGroup(room, choice.at) === FREE
      ? { text: `Free at ${choice.time}`, free: true }
      : { text: `Busy at ${choice.time}` };
  }
  if (schedule.date !== today) {
    const nothingToShow = room.freeTimes.length === 0 && room.bookings.length === 0;
    return nothingToShow && schedule.date > today ? { text: 'Too far ahead to book' } : null;
  }
  const now = Date.now();
  let busyUntil = null;
  for (const booking of room.bookings) {
    const start = busyUntil ? Date.parse(busyUntil) : now;
    if (Date.parse(booking.startAt) <= start && Date.parse(booking.endAt) > start) busyUntil = booking.endAt;
  }
  if (busyUntil) return { text: `Busy until ${clockTime(busyUntil)}` };

  const next = room.freeTimes[0];
  if (!next) return { text: 'Nothing free today' };

  const open = Date.parse(schedule.date + 'T' + schedule.officeHours.open + ':00' + offsetOf(next.startAt));
  const bookedBeforeNext = room.bookings.some((b) => Date.parse(b.endAt) > now && b.startAt < next.startAt);
  return now >= open && !bookedBeforeNext
    ? { text: 'Free now', free: true }
    : { text: `Free from ${clockTime(next.startAt)}`, free: true };
}

function nowInMinutes(times, date) {
  if (date !== today || times.length === 0) return null;
  const midnight = Date.parse(`${date}T00:00:00${offsetOf(times[0].startAt)}`);
  return (Date.now() - midnight) / 60000;
}

const message = (title, text) => el('div', { className: 'message' }, el('h3', { text: title }), el('p', { text }));

function percent(minute, hours) {
  const open = minutes(hours.open);
  return `${((minute - open) / (minutes(hours.close) - open)) * 100}%`;
}

function addDays(date, days) {
  const result = new Date(`${date}T00:00:00Z`);
  result.setUTCDate(result.getUTCDate() + days);
  return result.toISOString().slice(0, 10);
}
