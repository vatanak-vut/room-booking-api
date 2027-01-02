import assert from 'node:assert/strict';
import { test } from 'node:test';
import { dayProgress, nextBooking, nextDays, nextOpenDate, officeLabel, zoneTime } from '../../main/resources/static/js/office.js';

const rules = {
  zone: 'Asia/Phnom_Penh',
  openDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'],
  officeHours: { open: '08:00', close: '17:00' },
  holidays: [
    { date: '2027-01-07', name: 'Victory over Genocide Day' },
    { date: '2027-11-14', name: 'Water Festival' },
  ],
};
const at = (time, date = '2027-01-04') => Date.parse(`${date}T${time}:00+07:00`);
const booking = (from, to) => ({ startAt: `2027-01-04T${from}:00+07:00`, endAt: `2027-01-04T${to}:00+07:00`, status: 'APPROVED' });

test('the clock shows Cambodia time, wherever the phone is', () => {
  assert.deepEqual(zoneTime(Date.parse('2027-01-02T04:21:49Z'), 'Asia/Phnom_Penh'), { time: '11:21', seconds: '49' });
  assert.deepEqual(zoneTime(Date.parse('2027-01-01T17:05:00Z'), 'Asia/Phnom_Penh'), { time: '00:05', seconds: '00' });
});

test('the next 7 days start today and continue into the next month', () => {
  const dates = nextDays('2027-01-29', rules).map(({ date }) => date);
  assert.equal(dates.length, 7);
  assert.equal(dates[0], '2027-01-29');
  assert.equal(dates[6], '2027-02-04');
});

test('Sunday is a day off, and a holiday shows its name, even on a Sunday', () => {
  const week = nextDays('2027-01-02', rules);
  assert.deepEqual(week[0], { date: '2027-01-02', isOpen: true });
  assert.deepEqual(week[1], { date: '2027-01-03', isOpen: false });
  assert.deepEqual(week[5], { date: '2027-01-07', isOpen: false, holiday: 'Victory over Genocide Day' });
  assert.equal(nextDays('2027-11-14', rules)[0].holiday, 'Water Festival');
});

test('the label says if the office is open, or if I am in a meeting', () => {
  const label = (time, { date = '2027-01-04', bookings = [] } = {}) =>
    officeLabel(at(time, date), { rules, isOpen: nextDays(date, rules)[0].isOpen, bookings });
  assert.equal(label('07:59'), 'Closed now');
  assert.equal(label('08:00'), 'Open now');
  assert.equal(label('16:59'), 'Open now');
  assert.equal(label('17:00'), 'Closed now');
  assert.equal(label('10:00', { date: '2027-01-03' }), 'Closed now');
  const bookings = [booking('10:00', '11:00')];
  assert.equal(label('09:59', { bookings }), 'Open now');
  assert.equal(label('10:00', { bookings }), 'In a meeting');
  assert.equal(label('11:00', { bookings }), 'Open now');
});

test('the bar fills from opening to closing time', () => {
  assert.equal(dayProgress(at('07:00'), rules), 0);
  assert.equal(dayProgress(at('12:30'), rules), 0.5);
  assert.equal(dayProgress(at('18:00'), rules), 1);
});

test('the next booking is the first one that has not ended', () => {
  const [first, second] = [booking('09:00', '10:00'), booking('14:00', '15:00')];
  assert.equal(nextBooking([first, second], at('09:30')), first);
  assert.equal(nextBooking([first, second], at('10:00')), second);
  assert.equal(nextBooking([first, second], at('15:00')), undefined);
});

test('the next open day skips Sunday and holidays', () => {
  const withDays = { ...rules, maxDaysAhead: 30 };
  assert.equal(nextOpenDate('2027-01-02', withDays), '2027-01-04');
  const holidays = [{ date: '2027-01-04', name: 'Holiday' }];
  assert.equal(nextOpenDate('2027-01-02', { ...withDays, holidays }), '2027-01-05');
});

test('there is no next open day after the last bookable day', () => {
  assert.equal(nextOpenDate('2027-01-02', { ...rules, maxDaysAhead: 1 }), undefined);
});
