import { el } from './dom.js';
import { contains } from './room-search.js';
import { clock, clockTime, minutes, rangeText, timeText } from './time.js';

// 0 is the left end of the bar, 1 is the right end
export const minuteAt = (place, { open, close }) => minutes(open) + place * (minutes(close) - minutes(open));

// Where a time is on the bar, for CSS
export const percent = (minute, { open, close }) =>
  `${((minute - minutes(open)) / (minutes(close) - minutes(open))) * 100}%`;

const between = (value, min, max) => Math.min(Math.max(value, min), max);

// What the mouse points at, in minutes: a click gives a start, a drag also gives a length (A61)
export function pickTime(freeTimes, from, to, { stepMinutes, maxMinutes }) {
  const time = freeTimes.find((free) => contains(free, from));
  if (!time) return null;
  const stepOf = (minute) => Math.floor(minute / stepMinutes) * stepMinutes;
  if (Math.abs(to - from) < stepMinutes / 2) return { time, start: stepOf(from) };

  const [first, last] = [minutes(clockTime(time.startAt)), minutes(clockTime(time.endAt))];
  const nearestStep = (minute) => between(Math.round(minute / stepMinutes) * stepMinutes, first, last);
  const began = nearestStep(from);
  const ended = between(nearestStep(to), began - maxMinutes, began + maxMinutes);
  // Both ends are nearest to the same line, so take the step where the drag is
  if (began === ended) return { time, start: stepOf(Math.max(Math.min(from, to), first)), length: stepMinutes };
  return { time, start: Math.min(began, ended), length: Math.abs(ended - began) };
}

// A mouse can click or drag; a finger can only tap, because dragging scrolls the page
export function makeBookable(strip, { freeTimes, hours, rules, onDrag, onPick }) {
  const mark = el('span', { className: 'is-picked' });
  const tip = el('span', { className: 'picked-time' });
  let from = null; // where the drag began
  let isTouch = false;

  const minuteOf = ({ clientX }) => {
    const { left, width } = strip.getBoundingClientRect();
    // A click on the 10 AM line often lands just left of it, so 2 pixels count as the line
    return minuteAt(between(clientX - left + 2, 0, width - 1) / width, hours);
  };
  const pickAt = (event) => pickTime(freeTimes, from ?? minuteOf(event), minuteOf(event), rules);

  function show(picked) {
    mark.remove();
    tip.remove();
    if (!picked) return;
    const { start, length } = picked;
    const end = start + (length ?? rules.stepMinutes);
    mark.style.left = percent(start, hours);
    mark.style.right = `calc(100% - ${percent(end, hours)})`;
    tip.textContent = length ? rangeText(clock(start), clock(end)) : timeText(clock(start));
    strip.append(mark);
    strip.after(tip);
    // In the middle of the chosen time, but never outside the bar
    const middle = mark.offsetLeft + mark.offsetWidth / 2;
    const half = tip.offsetWidth / 2;
    tip.style.left = `${between(middle, half, strip.offsetWidth - half)}px`;
  }

  function stop() {
    show(null);
    if (from === null) return;
    from = null;
    onDrag(false);
  }

  strip.addEventListener('pointerdown', (event) => {
    isTouch = event.pointerType === 'touch';
    if (isTouch || event.button !== 0 || !pickAt(event)) return;
    from = minuteOf(event);
    strip.setPointerCapture(event.pointerId);
    onDrag(true);
  });
  strip.addEventListener('pointermove', (event) => event.pointerType !== 'touch' && show(pickAt(event)));
  strip.addEventListener('pointerleave', () => from === null && show(null));
  strip.addEventListener('pointerup', (event) => {
    if (from === null) return;
    const picked = pickAt(event);
    stop();
    onPick(picked);
  });
  strip.addEventListener('pointercancel', stop);
  strip.addEventListener('click', (event) => {
    const picked = isTouch && pickAt(event);
    if (picked) onPick(picked);
  });
}
