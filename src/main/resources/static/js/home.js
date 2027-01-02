import { request, requestOnce } from './api.js';
import { byId, el } from './dom.js';
import { bookingsByDay } from './month.js';
import { dayProgress, isRunning, nextBooking, nextDays, officeLabel, zoneTime } from './office.js';
import { contains } from './room-search.js';
import { plural } from './text.js';
import { clockTime, dateOf, formatDate, minutes, rangeText, timeRange, timeText } from './time.js';

const SHORT_DATE = { weekday: 'short', day: 'numeric', month: 'short' };

let latestLoad = 0;
let latest; // what the server sent
let ticking;

export async function showHome() {
  const load = ++latestLoad;
  const [schedule, rules, me, upcoming, past] = await Promise.all([
    request('/api/schedule'),
    requestOnce('/api/booking-rules'),
    requestOnce('/api/auth/me'),
    request('/api/bookings/mine?upcoming=true&size=100'),
    request('/api/bookings/mine?upcoming=false&size=100'), // earlier today
  ]);
  if (load !== latestLoad) return;
  const bookings = bookingsByDay([...upcoming.content, ...past.content]);
  latest = { schedule, rules, me, bookings, days: nextDays(schedule.today, rules) };
  render();
  clearInterval(ticking);
  ticking = setInterval(tick, 1000);
}

export function forgetHome() {
  latestLoad++;
  latest = undefined;
  clearInterval(ticking);
  byId('home').replaceChildren();
}

function render() {
  const focused = document.activeElement?.dataset.key;
  byId('home').replaceChildren(renderTop(), el('div', { className: 'home-cards' }, renderToday(), renderWeek()));
  tick();
  // The one-minute refresh must not lose the keyboard focus
  if (focused) document.querySelector(`[data-key="${focused}"]`)?.focus({ preventScroll: true });
}

// Only changes the text, because a new clock every second would be slow
function tick() {
  if (byId('home-view').hidden || !byId('clock-time')) {
    clearInterval(ticking);
    return;
  }
  const now = Date.now();
  const { rules, schedule, days, bookings } = latest;
  const { time, seconds } = zoneTime(now, rules.zone);
  const [shown, half] = timeText(time).split(' ');
  byId('clock-time').textContent = shown;
  byId('clock-seconds').textContent = seconds;
  byId('clock-half').textContent = half;
  const label = officeLabel(now, { rules, isOpen: days[0].isOpen, bookings: bookings.get(schedule.today) ?? [] });
  byId('office-label').textContent = label;
  byId('office-label').classList.toggle('is-closed', label === 'Closed now');
  if (byId('day-bar')) byId('day-bar').style.width = `${dayProgress(now, rules) * 100}%`;
}

function withId(id, node) {
  node.id = id;
  return node;
}

function withKey(key, node) {
  node.dataset.key = key;
  return node;
}

function link(href, options, ...children) {
  const node = el('a', options, ...children);
  node.href = href;
  return node;
}

const hoursText = ({ open, close }) => rangeText(open, close);
const dayText = ({ isOpen, holiday }) => (isOpen ? hoursText(latest.rules.officeHours) : holiday ?? 'Day off');

function renderTop() {
  const { rules, me, schedule, days } = latest;
  const { open, close } = rules.officeHours;
  const date = `${formatDate(schedule.today, { weekday: 'long' })}, ${formatDate(schedule.today, { day: 'numeric', month: 'long', year: 'numeric' })}`;
  return el('section', { className: 'home-top' }, el('div', { className: 'home-inner' },
    el('div', { className: 'home-hello' },
      el('div', { className: 'hello' },
        el('h1', { text: `Hello, ${me.fullName}` }),
        withId('office-label', el('span', { className: 'office-label' }))),
      el('p', { className: 'clock' },
        withId('clock-time', el('span')),
        el('span', { className: 'clock-side' },
          withId('clock-seconds', el('span', { hiddenFromReaders: true })),
          withId('clock-half', el('span')))),
      el('p', { className: 'home-date', text: date }),
      el('p', { className: 'home-place', text: `${dayText(days[0])} · ${rules.location}` })),
    renderNow(),
    days[0].isOpen && el('div', { className: 'home-bar', hiddenFromReaders: true },
      el('div', { className: 'bar' }, withId('day-bar', el('span'))),
      el('span', { text: timeText(open) }), el('span', { text: timeText(close) }))));
}

// The answer to "can I get a room right now?" (A30)
function renderNow() {
  const now = Date.now();
  const all = [...latest.bookings.values()].flat().sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt));
  const next = nextBooking(all, now);
  return el('div', { className: 'home-now' },
    el('p', { className: 'rooms-now', text: roomsNow(now) }),
    // Always today, because Rooms remembers the last day looked at
    withKey('book', el('button', {
      className: 'primary',
      text: 'Book a room',
      onClick: () => document.dispatchEvent(new CustomEvent('calendar-day', { detail: latest.schedule.today })),
    })),
    next && el('p', { className: 'next-booking', text: bookingNow(next, now) }));
}

function roomsNow(now) {
  const { schedule, rules, days } = latest;
  const minute = minutes(zoneTime(now, rules.zone).time);
  const { open, close } = rules.officeHours;
  if (days[0].isOpen && minute < minutes(open)) return `Rooms open at ${timeText(open)}`;
  if (!days[0].isOpen || minute >= minutes(close)) {
    return schedule.nextOpenDay ? `Rooms open again on ${formatDate(schedule.nextOpenDay)}` : 'Rooms are closed now';
  }
  const free = schedule.rooms.filter((room) => room.freeTimes.some((time) => contains(time, minute))).length;
  if (free === 0) return 'No room is free now';
  return `${plural(free, 'room')} ${free === 1 ? 'is' : 'are'} free now`;
}

function bookingNow(booking, now) {
  if (isRunning(booking, now)) return `Now: ${booking.room.name}, until ${timeText(clockTime(booking.endAt))}`;
  const date = dateOf(booking.startAt);
  const day = date === latest.schedule.today ? '' : `${formatDate(date, SHORT_DATE)}, `;
  return `Next: ${day}${timeText(clockTime(booking.startAt))}, ${booking.room.name}`;
}

function renderToday() {
  const bookings = latest.bookings.get(latest.schedule.today) ?? [];
  const now = Date.now();
  const rows = bookings.map((booking) => el('li', {},
    withKey(`booking-${booking.id}`, link('#my-bookings', { className: now < Date.parse(booking.endAt) ? 'home-row' : 'home-row is-over' },
      el('span', {}, el('strong', { text: booking.room.name }), el('span', { className: 'row-more', text: booking.purpose })),
      el('span', { className: 'row-time', text: timeRange(booking) })))));
  return el('section', { className: 'my-day' },
    el('h2', { text: 'Today' }),
    rows.length > 0 ? el('ul', {}, ...rows) : el('p', { className: 'home-empty', text: 'No bookings today.' }));
}

function renderWeek() {
  const rows = latest.days.map((day, index) => {
    const count = latest.bookings.get(day.date)?.length ?? 0;
    const kind = day.holiday ? 'row-time holiday-name' : day.isOpen ? 'row-time' : 'row-time is-off';
    return el('li', {}, withKey(day.date, el('button', {
      className: index === 0 ? 'home-row is-today' : 'home-row',
      onClick: () => document.dispatchEvent(new CustomEvent('calendar-day', { detail: day.date })),
    },
    el('span', {}, el('span', { text: formatDate(day.date, SHORT_DATE) }),
      count > 0 && el('span', { className: 'row-more', text: plural(count, 'booking') })),
    el('span', { className: kind, text: dayText(day) }))));
  });
  return el('section', { className: 'my-day' }, el('h2', { text: 'Next 7 days' }), el('ul', {}, ...rows));
}
