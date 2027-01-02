# BookingPolicy Test Cases

**Now = Tuesday 22 December 2026, 09:00 (Asia/Phnom_Penh)** for every test.
Settings (A4): Mon–Sat, **08:00–17:00**, 15-minute steps, **max 2 hours**, max 30 days ahead (counted by calendar date).

Cases marked ✏️ were changed when closing moved from 17:30 to 17:00 and the max length from 4h to 2h.
Cases marked 🔁 were changed when the step moved from 30 to 15 minutes.

## Written by the user (1–14)

### Allowed
| # | Booking | Why it's an edge |
|---|---------|------------------|
| 1 ✏️ ✅ | Mon 28 Dec 16:00–17:00, 5 people, 10 seats | ends exactly at closing |
| 2 ✅ | Tue 29 Dec 16:00–16:30, 5 people, 5 seats | room exactly full |
| 3 ✏️ ✅ | Mon 28 Dec 15:00–17:00, 5 people, 10 seats | exactly 2 hours |
| 4 ✅ | Mon 28 Dec 08:00–09:00, 5 people, 10 seats | starts exactly at opening |
| 5 ✅ | Thu 21 Jan 2027 10:00–11:00, 5 people, 10 seats | exactly 30 days ahead |

### Refused
| # | Booking | Reason | Error code |
|---|---------|--------|------------|
| 6 ✏️ ✅ | Mon 28 Dec 16:00–17:00, 5 people, **4 seats** | not enough seats | `OVER_CAPACITY` |
| 7 ✏️ ✅ | Wed 23 Dec 16:30–17:30 | ends 30 min after closing | `OUTSIDE_OFFICE_HOURS` |
| 8 ✅ | Thu 24 Dec 07:30–08:30 | before opening | `OUTSIDE_OFFICE_HOURS` |
| 9 ✅ | Sun 27 Dec 10:00–11:00 | Sunday | `OUTSIDE_OFFICE_HOURS` |
| 10 ✅ | Mon 28 Dec 10:10–11:00 | not a 15-minute step | `INVALID_TIME_STEP` |
| 11 ✏️ ✅ | Mon 28 Dec 10:00–12:30 | 2.5 hours | `BOOKING_TOO_LONG` |
| 12 ✅ | Mon 21 Dec 10:00–11:00 | in the past | `BOOKING_IN_PAST` |
| 13 ✅ | Fri 22 Jan 2027 10:00–11:00 | 31 days ahead | `BOOKING_TOO_FAR_AHEAD` |
| 14 ✅ | Mon 28 Dec 11:00–10:00 | end before start | `INVALID_TIME_RANGE` |

✅ = test written and passing.

## Extra edge cases (15–26)
| # | Booking | Expected | What it proves |
|---|---------|----------|----------------|
| 15 ✅ | Sat 26 Dec 10:00–11:00 | allowed | Saturday is a working day (A4) |
| 16 ✅ | Tue 22 Dec 10:00–11:00 | allowed | later today is fine |
| 17 ✅ | Tue 22 Dec 09:00–10:00 | allowed | starting exactly "now" is not the past (A32) |
| 18 ✅ | Tue 22 Dec 08:30–09:30 | `BOOKING_IN_PAST` | that step is over |
| 19 🔁 ✅ | Mon 28 Dec 10:00–10:50 | `INVALID_TIME_STEP` | the **end** time must be on a step too |
| 20 ✅ | Mon 28 Dec 11:00–11:00 | `INVALID_TIME_RANGE` | zero length |
| 21 ✏️ ✅ | Thu 21 Jan 2027 16:30–17:00 | allowed | day 30 counts by date, not by 30 × 24 hours |
| 22 ✅ | Mon 28 Dec 16:00 → Tue 29 Dec 09:00 | `OUTSIDE_OFFICE_HOURS` | a booking can't cross days |
| 23 ✅ | 2026-12-28T02:00Z → 03:00Z | allowed | = 09:00–10:00 in Phnom Penh (A15) |
| 24 ✅ | Mon 28 Dec 10:00:30–11:00 | `INVALID_TIME_STEP` | seconds must be 0 |
| 25 ✅ | Mon 28 Dec 10:00–10:15 | allowed | a short scrum, the shortest booking |
| 26 ✅ | Mon 28 Dec 10:15–10:45 | allowed | :15 and :45 are steps too |

## The running step (A32)
| # | Now (Tue 22 Dec) | Booking | Expected |
|---|---|---|---|
| H1 ✅ | 11:35 | 11:30–12:30 | allowed |
| H2 ✅ | 12:00 | 11:30–12:30 | `BOOKING_IN_PAST` |
| H3 ✅ | 11:35 | 11:00–12:00 | `BOOKING_IN_PAST` |
| H8 ✅ | 11:50 | 11:45–12:00 | allowed |
| H9 ✅ | 11:50 | 11:30–12:30 | `BOOKING_IN_PAST` |

**Not a BookingPolicy test:** 0 or negative attendees. That's the input's *shape*, so the DTO
checks it with `@Positive` (A28).

## Public holidays (A79)
The setting has one holiday: Thu 7 Jan 2027, Victory over Genocide Day.

| # | Booking | Expected |
|---|---|---|
| P1 ✅ | Thu 7 Jan 10:00–11:00 | `OUTSIDE_OFFICE_HOURS`, and the message names the holiday |
| P2 ✅ | Fri 8 Jan 10:00–11:00 | allowed |

## List range: `checkListRange(from, to)` (A51)
Used by `GET /api/bookings`, not by booking. `to` not after `from` → `INVALID_TIME_RANGE`;
then over `booking.max-list-days` (31) → `DATE_RANGE_TOO_LARGE`.

| # | from → to | Expected |
|---|---|---|
| L8 ✅ | 1 Dec 00:00 → +31 days | allowed |
| L8 ✅ | 1 Dec 00:00 → +31 days 30 min | `DATE_RANGE_TOO_LARGE` |
| L9 ✅ | 1 Dec 00:00 → 1 Dec 00:00 | `INVALID_TIME_RANGE` |
| L9 ✅ | 1 Dec 00:00 → 30 Nov 23:00 | `INVALID_TIME_RANGE` |

## Check order (A31)
When a booking breaks several rules, the policy stops at the **first** one, in this order:

1. `INVALID_TIME_RANGE`: end must be after start
2. `INVALID_TIME_STEP`: start and end on :00, :15, :30 or :45, seconds = 0
3. `BOOKING_IN_PAST`: start ≥ the 15-minute step that is running now (A32)
4. `BOOKING_TOO_FAR_AHEAD`: start date ≤ today + 30 days
5. `OUTSIDE_OFFICE_HOURS`: not a public holiday (A79), open day, same day, start ≥ 08:00, end ≤ 17:00
6. `BOOKING_TOO_LONG`: at most 2 hours
7. `OVER_CAPACITY`: attendees ≤ seats

Why a fixed order? Each test then expects exactly one code, and the most basic mistakes
are reported first.

**Example of why the order matters:** Mon 28 Dec 13:00–17:30 breaks *two* rules
(after closing, and 4.5 hours long). With this order it returns `OUTSIDE_OFFICE_HOURS`,
because rule 5 runs before rule 6. That's why test cases 6 and 11 were changed to break
only the one rule they are testing.
