# Roadmap — Room Booking

Goal: a real-world room booking product that is **better than booking through the
Telegram group** (A30). Tick an item in the same commit as the work that finishes it.

## What "better than Telegram" means
The main problem today: **it's hard to see what's free.** The new system is better when:
- Anyone can see which rooms are free at a given time in **under 10 seconds**.
- **Double bookings can't happen**, not even when two people book at the same moment.
- **Every new, changed or cancelled booking appears in the Telegram group** automatically, like today.
- Booking a room takes **under 1 minute on a phone**.

## Next step
- Done: `POST /api/bookings` (A45–A47); a race caught by the database also gives `ROOM_ALREADY_BOOKED`. `mvn verify` runs 119 tests.
- Next: Phase 5, edit / cancel with ownership rules (A5, A19, A25).
- Open question: where `BookingAccess` lives and how edit reuses the create checks; agree before coding.

## ✅ Phase 0 — Design
- [x] Business flow and rules (docs/assumptions.md)
- [x] Data model (docs/data-model.md)
- [x] API design (docs/api.md)
- [x] Project structure (docs/project-structure.md)
- [x] Maven project, CLAUDE.md

## ✅ Phase 1 — Booking rules (pure Java, TDD)
- [x] INVALID_TIME_RANGE
- [x] INVALID_TIME_STEP
- [x] BOOKING_IN_PAST
- [x] BOOKING_TOO_FAR_AHEAD
- [x] OUTSIDE_OFFICE_HOURS
- [x] BOOKING_TOO_LONG
- [x] OVER_CAPACITY
- [x] All cases in docs/booking-policy-tests.md pass

## ✅ Phase 2 — Database
- [x] docker compose PostgreSQL, .env, .claude/settings.json
- [x] Flyway V1: users, rooms, bookings + the overlap constraint
- [x] JPA entities and repositories
- [x] Testcontainers test: the database refuses an overlapping booking
- [x] README: how to run

## ✅ Phase 3 — Rooms API
- [x] Web layer + GlobalExceptionHandler (ProblemDetail)
- [x] Room create/edit/list, activate/deactivate (A18)
- [x] Available rooms search ("what's free at 14:00?")

## ✅ Phase 4 — Users and login
- [x] Spring Security, BCrypt, JWT login (A12, A24, A38–A41)
- [x] First admin from settings (A23)
- [x] User admin endpoints, roles (A42–A44)

## Phase 5 — Bookings API
- [x] Create booking: policy + overlap check + database error mapping
- [ ] Edit / cancel with ownership rules (A5, A19, A25)
- [ ] Booking lists (A20, A26)
- [ ] Day schedule: all rooms and their bookings for one day *(proposed)*

## Phase 6 — Telegram notifications (A9)
- [ ] `Notifier` interface + Telegram bot implementation
- [ ] Post after the booking is saved; a failed post never blocks a booking
- [ ] Bot token and chat id in .env
- [ ] Morning post: today's schedule for all rooms *(proposed)*

## Phase 7 — Staff client (A30)
- [ ] Choose: simple web page, or booking inside Telegram
- [ ] Find a free room, book, see my bookings, cancel, all on a phone

## Phase 8 — Go live
- [ ] Swagger UI, CORS, README updated
- [ ] Demo: show the "better than Telegram" points above, and confirm what is expected
- [ ] Admin enters the rooms, the users, and the existing future bookings from the Telegram chat
- [ ] Tell the group: book only through the system from now on

## Later (not version 1)
Approval mode MANUAL · repeating bookings · public holidays · usage reports for the Head

## Waiting for a decision
- [x] New error code INVALID_TIME_RANGE: kept (A31)
- [x] Check order: accepted (A31)
- [x] A booking that starts exactly "now" is allowed (A32)
- [ ] Day schedule endpoint (Phase 5)
- [ ] Morning schedule post (Phase 6)
