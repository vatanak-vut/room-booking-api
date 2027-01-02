import { addDays, minutes } from './time.js';

const WEEKDAYS = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];

// The office's time, also when the phone is set to another country
export function zoneTime(now, zone) {
  const text = new Date(now).toLocaleTimeString('en-GB', { timeZone: zone, hourCycle: 'h23' });
  return { time: text.slice(0, 5), seconds: text.slice(6, 8) };
}

export function nextDays(today, { openDays, holidays }, count = 7) {
  return Array.from({ length: count }, (_, index) => {
    const date = addDays(today, index);
    const holiday = holidays.find((day) => day.date === date)?.name;
    const weekday = WEEKDAYS[new Date(`${date}T00:00:00Z`).getUTCDay()];
    return { date, isOpen: !holiday && openDays.includes(weekday), ...(holiday && { holiday }) };
  });
}

// The first open day after today, or undefined if it is too far ahead to book (A65)
export const nextOpenDate = (today, rules) =>
  nextDays(today, rules, rules.maxDaysAhead + 1).slice(1).find(({ isOpen }) => isOpen)?.date;

export const isRunning = (booking, now) => Date.parse(booking.startAt) <= now && now < Date.parse(booking.endAt);

export const nextBooking = (bookings, now) => bookings.find((booking) => now < Date.parse(booking.endAt));

export function officeLabel(now, { rules, isOpen, bookings }) {
  if (bookings.some((booking) => isRunning(booking, now))) return 'In a meeting';
  const minute = minutes(zoneTime(now, rules.zone).time);
  const { open, close } = rules.officeHours;
  return isOpen && minutes(open) <= minute && minute < minutes(close) ? 'Open now' : 'Closed now';
}

// 0 at opening time, 1 at closing time
export function dayProgress(now, { zone, officeHours }) {
  const open = minutes(officeHours.open);
  const passed = (minutes(zoneTime(now, zone).time) - open) / (minutes(officeHours.close) - open);
  return Math.min(Math.max(passed, 0), 1);
}
