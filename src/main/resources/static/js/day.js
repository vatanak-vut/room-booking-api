import { isMine } from './access.js';
import { request, requestOnce } from './api.js';
import { forgetPeople, openBookingForm } from './booking-form.js';
import { byId, el, showNotice } from './dom.js';
import { nextFreeTime, runningStep, timeChoices } from './free-at.js';
import { otherLengths, quickLengths } from './lengths.js';
import { nextOpenDate } from './office.js';
import { keepPlaces, sortRooms } from './room-order.js';
import { bookingTime, checkRoom, enoughSeatsFirst, matchingTimes, nextFit } from './room-search.js';
import { roomStatus } from './room-status.js';
import { bookerText, bookLabel, durationText, plural, shortDuration } from './text.js';
import { addDays, clock, clockTime, formatDate, minutes, offsetOf, rangeText, timeRange, timeText } from './time.js';
import { makeBookable, percent } from './timeline.js';

const DAY_CONTROLS = ['previous-day', 'pick-day', 'next-day']; // off until the first schedule is here
const FEW_ROOMS = 3; // at most this many rooms that don't fit start unfolded (A73)

let today; // the server's date, so a phone with a wrong date can't change it
let shown;
let latest; // the schedule on the screen
let roomInfo;
let rules;
let me; // empty if the profile could not load; then no booking says "You"
let latestLoad = 0;
let shownLoad = 0; // the load that is on the screen
let updatedAt;
let roomOrder = []; // room ids, top to bottom
let bookingFrom; // where the focus was when the form opened
let pickedTime = ''; // "14:00", or empty for "Now" and "Any time"
let pickedLength = null; // minutes, or null for "Any length"
let pickedPeople = null;
let fittingRooms = new Map(); // room id -> is it in the group that fits (A73)
let othersOpen; // empty until someone taps the folded line
let isDragging = false; // on a room's bar (A61)
let renderAfterDrag = false;
const openedRooms = new Set(); // rooms whose earlier bookings are open, so a refresh doesn't close them
const openedOthers = new Set(); // the same for "Other times" in a search

// No date means today
export async function showDay(date, { keepOrder = false } = {}) {
  const load = ++latestLoad;
  if (date && date !== shown) {
    // Move the date at once, so quick taps count and old rooms don't look like the new day
    shown = date;
    renderDate(date);
    setLoading(true);
    byId('refresh-problem').hidden = true;
  } else if (!byId('room-list').hasChildNodes()) {
    setLoading(true);
  }
  const answers = await Promise.all([
    request(date ? `/api/schedule?date=${date}` : '/api/schedule'),
    requestOnce('/api/rooms?size=100'),
    requestOnce('/api/booking-rules'),
    requestOnce('/api/auth/me').catch(() => null),
  ]).catch((error) => {
    // A newer load already worked, so this error no longer matters
    if (load > shownLoad) throw error;
  });
  // A slow older answer must not replace a newer one
  if (!answers || load !== latestLoad) return;

  const [schedule, rooms, bookingRules, profile] = answers;
  shownLoad = load;
  updatedAt = new Date();
  byId('refresh-problem').hidden = true;
  today = schedule.today;
  shown = schedule.date;
  roomInfo = rooms;
  rules = bookingRules;
  me = profile;
  latest = schedule;
  render(keepOrder);
}

// Shows grey placeholders instead of the rooms (A68)
function setLoading(isLoading) {
  byId('room-list').classList.toggle('is-loading', isLoading);
  if (isLoading) showSearchResult('');
  byId('loading').textContent = isLoading ? 'Loading rooms…' : '';
}

// After a failed refresh: true if the rooms we already have can stay (A66)
export function keepOldRooms() {
  setLoading(false);
  // Yesterday's rooms must not look like today's
  if (latest?.date !== shown || updatedAt?.toDateString() !== new Date().toDateString()) {
    byId('refresh-problem').hidden = true;
    return false;
  }
  render(true);
  byId('last-updated').textContent = `Can’t refresh. Last updated ${timeText(updatedAt.toTimeString().slice(0, 5))}`;
  byId('refresh-problem').hidden = false;
  return true;
}

// Rooms must not move while someone is about to tap one
function inOrder({ date, rooms }, choice, keepOrder) {
  const at = choice?.at ?? (date === today ? Date.now() : null);
  const sorted = at === null ? [...rooms] : sortRooms(rooms, at);
  if (keepOrder) return keepPlaces(sorted, roomOrder);
  roomOrder = sorted.map((room) => room.id);
  return sorted;
}

export const showNextDay = () => showDay(addDays(shown, 1));
export const showPreviousDay = () => showDay(addDays(shown, -1));
export const refresh = (options) => showDay(shown === today ? undefined : shown, options);

export function forgetDay() {
  shownLoad = ++latestLoad;
  today = shown = latest = updatedAt = bookingFrom = me = undefined;
  byId('refresh-problem').hidden = true;
  pickedTime = '';
  pickedLength = pickedPeople = null;
  othersOpen = undefined;
  isDragging = renderAfterDrag = false;
  fittingRooms.clear();
  openedRooms.clear();
  openedOthers.clear();
  showSearchResult('');
  byId('search-bar').hidden = byId('clear-search').hidden = true;
  byId('go-today').hidden = true;
  for (const id of DAY_CONTROLS) byId(id).disabled = true;
  byId('room-list').replaceChildren();
  byId('room-list').classList.add('is-loading');
  // The next login starts on today
  byId('day-name').textContent = 'Today';
  byId('day-date').textContent = '';
  byId('day-note').hidden = true;
}

function render(keepOrder) {
  // New rooms would replace the bar under the mouse
  if (isDragging) {
    renderAfterDrag = true;
    return;
  }
  const place = focusPlace();
  const { choice, search } = renderSearch(latest);
  const schedule = { ...latest, search, rooms: inOrder(latest, choice, keepOrder) };
  showSearchResult('');
  setLoading(false);
  renderDate(schedule.date);
  const hours = schedule.officeHours;

  if (!hours) {
    const holiday = rules.holidays.find(({ date }) => date === schedule.date);
    const title = holiday ? `Closed: ${holiday.name}` : `Closed on ${formatDate(schedule.date, { weekday: 'long' })}`;
    byId('room-list').replaceChildren(
      message(title, 'Choose another day to see free rooms.', nextOpenDayButton()));
  } else if (schedule.rooms.length === 0) {
    byId('room-list').replaceChildren(message('No rooms yet', 'An admin needs to add the rooms first.'));
  } else {
    schedule.isOver = isOver(schedule);
    const note = schedule.isOver
      && message('No more bookings today', `Booking for today ended at ${timeText(hours.close)}.`, nextOpenDayButton());
    const rooms = search ? renderGroups(schedule, keepOrder) : schedule.rooms.map((room) => renderRoom(room, schedule));
    byId('room-list').replaceChildren(...[note, ...rooms].filter(Boolean));
  }
  if (place) focusOn(place);
}

function setDragging(isOn) {
  isDragging = isOn;
  if (isOn || !renderAfterDrag) return;
  renderAfterDrag = false;
  render(true);
}

// Rooms that fit come first, the others are folded into one line (A73)
function renderGroups(schedule, keepOrder) {
  const results = new Map(schedule.rooms.map((room) => {
    const result = checkRoom(room, schedule.search);
    return [room.id, result.fits ? result : { ...result, next: nextFit(room, schedule.search) }];
  }));
  // A refresh must not move a room to the other group under someone's finger
  const old = keepOrder ? fittingRooms : new Map();
  fittingRooms = new Map([...results].map(([id, { fits }]) => [id, old.get(id) ?? fits]));

  const show = (room) => renderRoom(room, schedule, results.get(room.id));
  const fitting = schedule.rooms.filter(({ id }) => fittingRooms.get(id));
  const others = enoughSeatsFirst(schedule.rooms.filter(({ id }) => !fittingRooms.get(id)), schedule.search.people);
  const count = [...results.values()].filter(({ fits }) => fits).length;
  showSearchResult(count > 0
    ? `${plural(count, 'room')} ${count === 1 ? 'fits' : 'fit'}`
    : `No room fits. Try another time${byId('people-field').hidden ? ' or a shorter length' : ', a shorter length or fewer people'}.`);
  return [...fitting.map(show), others.length > 0 && renderOthers(others.map(show), fitting.length === 0)];
}

function renderOthers(rooms, isOpen) {
  const summary = el('summary', { text: `${plural(rooms.length, 'room')} ${rooms.length === 1 ? 'doesn’t' : 'don’t'} fit` });
  const details = el('details', {}, summary, ...rooms);
  details.id = 'other-rooms';
  // A few rooms are quick to read, and each one says why it doesn't fit
  details.open = othersOpen ?? (isOpen || rooms.length <= FEW_ROOMS);
  // The click comes before the line opens or closes
  summary.addEventListener('click', () => { othersOpen = !details.open; });
  return details;
}

function showSearchResult(text) {
  // Setting the same text again could make a screen reader repeat it
  if (byId('search-result').textContent !== text) byId('search-result').textContent = text;
}

// New buttons replace the old ones, so remember what had the focus, not the button itself (A66)
function focusPlace() {
  const active = document.activeElement;
  if (!byId('room-list').contains(active)) return null;
  if (active.parentElement.id === 'other-rooms') return { isOthers: true };
  return { roomId: active.closest('.room')?.dataset.id, isFoldLine: active.tagName === 'SUMMARY', ...active.dataset };
}

function focusOn({ roomId, isFoldLine, isOthers, startAt, endAt }) {
  const others = byId('other-rooms');
  const room = [...byId('room-list').querySelectorAll('.room')].find(({ dataset }) => dataset.id === roomId);
  const buttons = [...(room?.querySelectorAll('.free-time') ?? [])];
  // A free time that is running now gets a later start, so its end counts too
  const same = isFoldLine
    ? room?.querySelector('summary')
    : buttons.find(({ dataset }) => dataset.startAt === startAt) ?? buttons.find(({ dataset }) => dataset.endAt === endAt);
  // A room inside the folded line can't have the focus
  const isFolded = isOthers || (room && others && !others.open && others.contains(room));
  // A time picked on the bar can have its button inside a folded line
  const button = same?.closest('details:not([open])') && !isFoldLine ? null : same;
  const target = isFolded ? others?.querySelector('summary') : room ? button ?? room.querySelector('h3') : byId('room-list').querySelector('.message button');
  target?.focus({ preventScroll: true });
}

// The browser can't go back to the tapped button if a refresh replaced it
byId('booking').addEventListener('close', () => {
  if (bookingFrom && !byId('room-list').contains(document.activeElement)) focusOn(bookingFrom);
});

// "choice" is the picked { time, at }; "search" is empty when nothing was chosen (A73)
function renderSearch(schedule) {
  const isToday = schedule.date === today;
  const choices = timeChoices(schedule, rules.stepMinutes, Date.now(), pickedTime);
  const next = isToday ? nextFreeTime(schedule, Date.now(), pickedLength) : null;
  const first = next ? `Next: ${timeText(next)}` : isToday ? 'Now' : 'Any time';
  const labels = [first, ...choices.map(({ time }) => timeText(time))];
  fillChoices(byId('free-at'), labels, ['', ...choices.map(({ time }) => time)]);
  // A time that has passed today becomes "Now", but still counts on other days
  const choice = choices.find(({ time }) => time === pickedTime);
  byId('free-at').value = choice?.time ?? '';

  renderLengths();

  // With the same seats everywhere, the number changes nothing (A73)
  byId('people-field').hidden = new Set(schedule.rooms.map(({ capacity }) => capacity)).size < 2;
  if (byId('people-field').hidden) pickedPeople = null;
  const counts = steps(1, Math.max(0, ...schedule.rooms.map(({ capacity }) => capacity)), 1);
  // The biggest room may be gone since the number was chosen
  if (!counts.includes(pickedPeople)) pickedPeople = null;
  fillChoices(byId('search-people'), ['Any', ...counts], ['', ...counts]);
  byId('search-people').value = pickedPeople ?? '';

  byId('search-bar').hidden = choices.length === 0;
  const isSearching = choices.length > 0 && Boolean(choice || pickedLength || pickedPeople);
  byId('clear-search').hidden = !isSearching;
  if (!isSearching) return { choice };
  const isNow = !choice && isToday && !next;
  const from = isNow ? runningStep(schedule, rules.stepMinutes, Date.now()) : choice?.time ?? next;
  return { choice, search: { from, isNow, length: pickedLength, people: pickedPeople } };
}

// The buttons stay the same ones, so a refresh doesn't take the focus away
function renderLengths() {
  const buttons = byId('search-lengths');
  if (!buttons.hasChildNodes()) {
    buttons.append(...quickLengths(rules, rules.maxMinutes).map(({ minutes: length }) => {
      const button = el('button', { text: shortDuration(length), label: durationText(length), onClick: () => pickLength(length) });
      button.type = 'button';
      button.dataset.length = length;
      return button;
    }));
  }
  for (const button of buttons.children) button.setAttribute('aria-pressed', Number(button.dataset.length) === pickedLength);

  const others = otherLengths(rules);
  const select = byId('search-other-length');
  select.hidden = others.length === 0;
  fillChoices(select, ['Other', ...others.map(shortDuration)], ['', ...others]);
  select.value = others.includes(pickedLength) ? pickedLength : '';
  select.classList.toggle('is-chosen', select.value !== '');
}

// A second tap on the same length means any length again
function pickLength(length) {
  pickedLength = length === pickedLength ? null : length;
  searchAgain();
}

const steps = (first, last, step) =>
  Array.from({ length: Math.floor((last - first) / step) + 1 }, (_, index) => first + index * step);

function fillChoices(select, labels, values) {
  // New options would close the list while someone is picking from it
  if (labels.join() === [...select.options].map((option) => option.text).join()) return;
  select.replaceChildren(...labels.map((text, index) => {
    const option = el('option', { text });
    option.value = values[index];
    return option;
  }));
}

function searchAgain(keepOrder) {
  othersOpen = undefined;
  openedOthers.clear();
  // While another day is loading, the old rooms must not come back
  if (latest?.date === shown) render(keepOrder);
}

function clearSearch({ keepOrder = false } = {}) {
  pickedTime = '';
  pickedLength = pickedPeople = null;
  forgetPeople();
  searchAgain(keepOrder);
}

byId('clear-search').addEventListener('click', () => {
  clearSearch();
  // The button is hidden now, so it can't keep the focus
  byId('free-at').focus();
});
byId('free-at').addEventListener('change', ({ target }) => {
  pickedTime = target.value;
  searchAgain();
});
byId('search-other-length').addEventListener('change', ({ target }) => pickLength(Number(target.value) || null));
byId('search-people').addEventListener('change', ({ target }) => {
  pickedPeople = Number(target.value) || null;
  forgetPeople();
  searchAgain();
});

const openDay = (date) => document.dispatchEvent(new CustomEvent('day-picked', { detail: date }));
const lastDay = () => addDays(today, rules.maxDaysAhead);
const hasEnded = (booking) => Date.parse(booking.endAt) <= Date.now();

// Until closing time, every room has a free time or a booking that is still running
const isOver = ({ date, rooms }) => date === today
  && rooms.every((room) => room.freeTimes.length === 0 && room.bookings.every(hasEnded));

function nextOpenDayButton() {
  const date = latest.nextOpenDay;
  return date && el('button', { className: 'primary', text: `See ${formatDate(date)}`, onClick: () => openDay(date) });
}

byId('go-today').addEventListener('click', () => openDay(today));

const dayPicker = byId('pick-day');
dayPicker.addEventListener('change', () => {
  // Some phones offer "Clear", and older ones ignore max
  if (!dayPicker.value) dayPicker.value = shown ?? '';
  else openDay(dayPicker.value > lastDay() ? lastDay() : dayPicker.value);
});
// On a computer, only the small calendar icon would open it
dayPicker.addEventListener('click', openCalendar);
dayPicker.addEventListener('keydown', (event) => {
  if (event.key === 'Tab') return;
  // The input is invisible, so nobody could see what they type
  event.preventDefault();
  if (event.key === 'Enter' || event.key === ' ') openCalendar();
});

function openCalendar() {
  try {
    dayPicker.showPicker();
  } catch {
    // Older phones open it themselves
  }
}

function renderDate(date) {
  const weekday = formatDate(date, { weekday: 'long' });
  const dayAndMonth = formatDate(date, { day: 'numeric', month: 'long' });
  const special = date === today ? 'Today' : today && date === addDays(today, 1) ? 'Tomorrow' : null;
  byId('day-name').textContent = special ?? weekday;
  byId('day-date').textContent = special ? `${weekday} ${dayAndMonth}` : dayAndMonth;
  byId('day-note').hidden = true;
  // Opened from Home or Calendar, and the first schedule is not here yet
  if (!today) return;
  byId('go-today').hidden = date === today;
  // "Tomorrow" already says enough
  byId('day-note').hidden = special !== null || date !== nextOpenDate(today, rules);
  for (const id of DAY_CONTROLS) byId(id).disabled = false;
  byId('next-day').disabled = date >= lastDay();
  dayPicker.max = lastDay();
  dayPicker.value = date;
}

// Every full hour of the office day, in minutes
function fullHours({ open, close }) {
  const first = Math.ceil(minutes(open) / 60) * 60;
  return steps(first, minutes(close), 60);
}

function renderHours(hours) {
  return el('div', { className: 'hours' }, ...fullHours(hours).map((minute) => {
    const label = el('span', { text: timeText(clock(minute)).replace(':00', '') });
    label.style.left = percent(minute, hours);
    return label;
  }));
}

function renderRoom(room, schedule, result) {
  const info = roomInfo.content.find((r) => r.id === room.id);
  const seats = plural(room.capacity, 'seat');
  const status = schedule.isOver ? null : roomStatus(room, schedule, { result, today, now: Date.now() });
  const times = [
    ...room.freeTimes.map((time) => ({ ...time, free: true })),
    ...room.bookings,
  ].sort((a, b) => a.startAt.localeCompare(b.startAt));
  const matching = result?.fits && matchingTimes(room, schedule.search).map(({ startAt }) => startAt);
  // On a past day every booking has ended, so there they stay open
  const isFolded = matching
    ? (time) => !(time.free && matching.includes(time.startAt))
    : (time) => schedule.date === today && !time.free && hasEnded(time);
  const show = (time) => renderTime(time, room, schedule.search);
  const rows = times.filter((time) => !isFolded(time)).map(show);
  const folded = times.filter(isFolded).map(show);
  const fold = folded.length > 0 && (matching
    ? renderFold('Other times', folded, room, openedOthers)
    : renderFold(plural(folded.length, 'earlier booking'), folded, room, openedRooms));
  const list = rows.length > 0 && el('ul', { className: 'times' }, ...rows);

  const name = el('h3', { text: room.name });
  name.tabIndex = -1;
  const section = el('section', { className: 'room' },
    el('div', { className: 'room-head' },
      name,
      status && el('span', { className: status.free ? 'status is-free' : 'status', text: status.text })),
    el('p', { className: 'room-info', text: info?.location ? `${seats}, ${info.location}` : seats }),
    renderTimeline(room, times, schedule),
    // Matching times come before the others, but earlier bookings come before what is left
    ...(matching ? [list, fold] : [fold, list]));
  section.dataset.id = room.id;
  return section;
}

// "opened" keeps the ids of the rooms where this line is open
function renderFold(text, rows, room, opened) {
  const details = el('details', { className: 'folded-times' },
    el('summary', { text }),
    el('ul', { className: 'times' }, ...rows));
  details.open = opened.has(room.id);
  details.addEventListener('toggle', () => (details.open ? opened.add(room.id) : opened.delete(room.id)));
  return details;
}

// Readers and the keyboard use the list below the bar, so the bar is hidden from them
function renderTimeline(room, times, schedule) {
  const strip = renderStrip(times, schedule);
  makeBookable(strip, {
    freeTimes: room.freeTimes,
    hours: schedule.officeHours,
    rules,
    onDrag: setDragging,
    onPick: ({ time, start, length }) => startBooking(room, time, clock(start), schedule.search, length),
  });
  return el('div', { className: 'timeline', hiddenFromReaders: true }, renderHours(schedule.officeHours), strip);
}

function renderStrip(times, schedule) {
  const strip = el('div', { className: 'strip' });
  for (const time of times) {
    const part = el('span', { className: time.free ? 'is-free' : 'is-booked' });
    part.style.left = percent(minutes(clockTime(time.startAt)), schedule.officeHours);
    part.style.right = `calc(100% - ${percent(minutes(clockTime(time.endAt)), schedule.officeHours)})`;
    strip.append(part);
  }
  for (const minute of fullHours(schedule.officeHours)) {
    const line = el('span', { className: 'hour-line' });
    line.style.left = percent(minute, schedule.officeHours);
    strip.append(line);
  }
  const now = nowInMinutes(times, schedule.date);
  if (now !== null) {
    const marker = el('span', { className: 'is-now' });
    marker.style.left = percent(now, schedule.officeHours);
    strip.append(marker);
  }
  return strip;
}

function renderTime(time, room, search) {
  const range = timeRange(time);
  if (time.free) {
    const { from, to } = bookingTime(time, search);
    const chosen = to ? rangeText(from, to) : from && timeText(from);
    const button = el('button', { className: 'free-time', onClick: () => startBooking(room, time, from, search) },
      el('span', { text: range }), el('span', { text: 'Free' }),
      el('span', { className: 'book', text: chosen ? `Book ${chosen}` : 'Book' }));
    button.setAttribute('aria-label', bookLabel(room.name, range, chosen));
    Object.assign(button.dataset, { startAt: time.startAt, endAt: time.endAt });
    return el('li', {}, button);
  }
  const mine = isMine(time, me);
  return el('li', { className: mine && 'is-mine' },
    el('span', { text: range }),
    el('span', { className: 'what', text: time.purpose }, el('span', { className: 'who', text: bookerText(time) })),
    mine && el('span', { className: 'you', text: 'You' }));
}

function startBooking(room, time, from, search, length = search?.length) {
  const reload = (options) => document.dispatchEvent(new CustomEvent('bookings-changed', { detail: options }));
  bookingFrom = { roomId: String(room.id), startAt: time.startAt, endAt: time.endAt };
  openBookingForm({
    room, time, from, rules, me,
    length,
    people: search?.people,
    onRefused: () => reload(),
    onSeeOthers: searchSameTime,
    onBooked: (booking) => {
      showNotice(`Booked: ${room.name}, ${timeRange(booking)}`, 'is-free');
      // Otherwise the page could say "No room fits" right after a booking (A73)
      clearSearch({ keepOrder: true });
      focusOn({ roomId: String(room.id) });
      // Without the search, the room can be at another height
      document.activeElement.closest('.room')?.scrollIntoView({ block: 'nearest' });
      reload({ keepOrder: true });
    },
  });
}

// Nothing is left in this room, so look for the same time in the others (A67)
function searchSameTime({ start, length }) {
  bookingFrom = undefined;
  pickedTime = clock(start);
  pickedLength = length;
  searchAgain();
  scrollTo(0, 0);
  byId('free-at').focus({ preventScroll: true });
}

function nowInMinutes(times, date) {
  if (date !== today || times.length === 0) return null;
  const midnight = Date.parse(`${date}T00:00:00${offsetOf(times[0].startAt)}`);
  return (Date.now() - midnight) / 60000;
}

const message = (title, text, button) =>
  el('div', { className: 'message' }, el('h3', { text: title }), el('p', { text }), button);
