import { request, requestOnce } from './api.js';
import { byId, el } from './dom.js';
import { bookingsByDay, moveMonth, weeksOf } from './month.js';
import { plural } from './text.js';
import { addDays, clockTime, formatDate, timeRange, timeText } from './time.js';

const WEEKDAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
const MAX_TIMES = 2; // more would make one week much taller than the others

let latestLoad = 0;
let latest; // what the server sent
let month; // "2027-01"; stays when someone comes back from Rooms

export async function showCalendar() {
  const load = ++latestLoad;
  const [{ today }, rules, upcoming, past] = await Promise.all([
    request('/api/schedule'), // the server's date, because a phone's date can be wrong
    requestOnce('/api/booking-rules'),
    request('/api/bookings/mine?upcoming=true&size=100'),
    request('/api/bookings/mine?upcoming=false&size=100'),
  ]);
  if (load !== latestLoad) return;
  latest = {
    today,
    lastDay: addDays(today, rules.maxDaysAhead),
    holidays: new Map(rules.holidays.map(({ date, name }) => [date, name])),
    bookings: bookingsByDay([...upcoming.content, ...past.content]),
  };
  month ??= today.slice(0, 7);
  render();
}

export function forgetCalendar() {
  latestLoad++;
  latest = month = undefined;
  byId('calendar-days').replaceChildren();
  byId('month-name').textContent = '';
  byId('previous-month').disabled = byId('next-month').disabled = true;
}

function render() {
  const focused = document.activeElement?.dataset.date;
  byId('previous-month').disabled = byId('next-month').disabled = false;
  byId('month-name').textContent = formatDate(`${month}-01`, { month: 'long', year: 'numeric' });

  const weeks = weeksOf(month);
  const year = month.slice(0, 4);
  const hasHolidays = [...latest.holidays.keys()].some((date) => date.startsWith(year));
  const isMissing = !hasHolidays && month >= latest.today.slice(0, 7);
  byId('calendar-days').replaceChildren(...[
    el('div', { className: 'month' }, el('table', {},
      el('thead', {}, el('tr', {}, ...WEEKDAYS.map((text) => el('th', { text })))),
      el('tbody', {}, ...weeks.map((week) => el('tr', {}, ...week.map(renderDay)))))),
    isMissing && el('p', { className: 'month-note', text: `Holidays for ${year} are not in the app yet.` }),
    renderList(weeks.flat().filter(isInMonth)),
  ].filter(Boolean));
  // The one-minute refresh must not lose the keyboard focus
  if (focused) document.querySelector(`[data-date="${focused}"]`)?.focus();
}

const isInMonth = (date) => date.startsWith(month);

function renderDay(date) {
  const holiday = latest.holidays.get(date);
  const bookings = latest.bookings.get(date) ?? [];
  const more = bookings.length - MAX_TIMES;
  const isToday = date === latest.today;
  // Later days can't be booked yet, so there is nothing to open
  const canOpen = date <= latest.lastDay;
  const day = el(canOpen ? 'button' : 'div', {
    className: `month-day ${holiday ? 'is-holiday' : ''}`,
    onClick: canOpen && (() => document.dispatchEvent(new CustomEvent('calendar-day', { detail: date }))),
  },
  el('span', { className: isToday ? 'day-number is-today' : 'day-number', text: String(Number(date.slice(8))) }),
  holiday && el('span', { className: 'day-text holiday-name', text: holiday }),
  ...bookings.slice(0, MAX_TIMES).map((booking) => el('span', { className: 'day-text', text: timeText(clockTime(booking.startAt)) })),
  more > 0 && el('span', { className: 'day-text', text: `+${more} more` }),
  bookings.length > 0 && el('span', { className: 'day-dot', hiddenFromReaders: true }));
  if (canOpen) {
    day.type = 'button';
    day.dataset.date = date;
    day.setAttribute('aria-label', [formatDate(date), holiday, bookings.length > 0
      && `${plural(bookings.length, 'booking')} of mine`].filter(Boolean).join(', '));
  }
  if (isToday) day.setAttribute('aria-current', 'date');
  return el('td', { className: isInMonth(date) ? '' : 'is-outside' }, day);
}

// On a phone, the names and times don't fit inside the days
function renderList(dates) {
  const rows = dates.filter((date) => latest.holidays.has(date) || latest.bookings.has(date)).map((date) => el('li', {},
    el('p', { className: 'list-date', text: formatDate(date, { weekday: 'short', day: 'numeric', month: 'short' }) }),
    el('div', {},
      latest.holidays.has(date) && el('p', { className: 'holiday-name', text: latest.holidays.get(date) }),
      ...(latest.bookings.get(date) ?? []).map((booking) => el('p', { text: `${timeRange(booking)}  ${booking.room.name}` })))));
  return el('section', { className: 'my-day month-list' },
    el('h3', { text: 'Holidays and my bookings' }),
    rows.length > 0 ? el('ul', {}, ...rows) : el('p', { text: 'Nothing this month.' }));
}

function move(step) {
  month = moveMonth(month, step);
  render();
}

byId('previous-month').addEventListener('click', () => move(-1));
byId('next-month').addEventListener('click', () => move(1));
