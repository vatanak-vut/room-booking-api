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
- Done: a test server on Render, a Profile page (A77), registration with a Users page for admins (A78), public holidays with a Calendar page (A79), and a Home page (A80).
- Done: faster booking on Rooms: "Free until", "You" on my bookings, a clearer bar and length buttons.
- Done: an easier Rooms page: book from the bar, a shorter search, the next free time, and "Today" beside the date.
- Done: a privacy page, and a clearer Log in and Create account.
- Done: light and dark buttons on the login pages and Profile.
- Done: the 2027 holiday dates match the government's signed list.
- Next: the demo.
- Open question: how admins manage rooms, and which server the app will run on.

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

## ✅ Phase 5 — Bookings API
- [x] Create booking: policy + overlap check + database error mapping
- [x] Edit / cancel with ownership rules (A5, A19, A25, A48–A50)
- [x] Booking lists (A20, A26, A51–A53)
- [x] Day schedule `GET /api/schedule` (A54)

## ✅ Phase 6 — Telegram notifications (A9)
- [x] `Notifier` interface + Telegram bot implementation
- [x] Post after the booking is saved; a failed post never blocks a booking
- [x] Bot token and chat id in .env
- [x] Morning post: today's schedule for all rooms (A57)
- [x] Full dates and AM/PM times in every message (A55, A57)
- [x] Number of people in the new booking message (A55)

## ✅ Phase 7 — Staff client (A30)
- [x] Choose: simple web page, or booking inside Telegram → web page (A59)
- [x] `GET /api/auth/me` and change my password (A60; in the API design since Phase 4, but not built then)
- [x] Login screen and day view (A61); page files load without a token
- [x] Booking rules endpoint and booking form (A62)
- [x] My bookings with cancel, and a change password screen (A63)
- [x] Try the whole page on a real phone

## Phase 8 — Go live
- [x] Day view: free rooms first, "Free at" choice, date picker, Today button, finished bookings folded, correct "Tomorrow" (A64, A65)
- [x] Day view: keep the schedule when a refresh fails, keep typed text, keyboard focus (A66)
- [x] Booking form shows the free range, seats and 2-hour limit (A67)
- [x] Logo and final design check (A68)
- [x] Swagger UI, CORS, README updated (A21, A69)
- [x] Edit a booking from My bookings: time, purpose, people, who it's for (A70)
- [x] Ready to be public: own robot logo (A68), internal details removed, Maven wrapper, tests on GitHub Actions, screenshots
- [x] Long Khmer passwords and an unknown `sort` give 400, not 500
- [x] Limit wrong logins: 5 tries, then 15 minutes blocked (A71)
- [x] Allowed email domains, and hints on the login page (A72)
- [x] Permission to publish, and an MIT LICENSE
- [x] Room search: choose time, length and people, and see the rooms that fit (A73)
- [x] Bottom bar and cards: switch between Rooms and My bookings with a thumb (A74)
- [x] 15-minute steps instead of 30, for short scrums (A4)
- [x] Edit form says why a booking can't be longer (A70)
- [x] Time just taken: the user picks the new start, not the form (A67)
- [x] Search results: show only the matching times, fold the others (A73)
- [x] After a booking, the booked room stays on the screen (A64)
- [x] "See other rooms" when nothing is left, and rooms with enough seats first when nothing fits (A67, A73)
- [x] Login page: "Show password" and who to ask for help; clearer labels on the booking form (A72)
- [x] End my running booking early, so others can use the room (A19, A48)
- [x] New look: light and dark, blue buttons, and a sidebar on computers (A68, A74)
- [x] All bookings page, where admins can cancel any booking with a reason (A75)
- [x] A solid blue Book button on every free time, so people see where to tap (A68)
- [x] Booking form shows the room's booked times and who booked them (A76)
- [x] Admins can edit any booking from All bookings (A70, A75)
- [x] Profile page: name, email, role, Change password and Log out (A77)
- [x] Registration: people ask for an account, and an admin approves it on the Users page (A78)
- [x] Public holidays: rooms are closed, and a Calendar page shows them with my bookings (A79)
- [x] Home page: clock, office hours, today and the next 7 days; AM/PM times on the web page (A80)
- [x] Rooms: a free room says how long it is free, such as "Free until 1:00 PM" (A64)
- [x] "You" on the right of my own bookings, on Rooms and in the booking form (A76)
- [x] Clearer bar: booked times are thinner than free times, and darker in dark mode (A68)
- [x] Quick length buttons in the booking form: 15m, 30m, 1h, 2h (A62)
- [x] Hours right above each room's bar, with hour lines; on phones a list with wide Book buttons (A61, A68, A80)
- [x] Book from the bar: click a time, or drag a range (A61)
- [x] Simpler search: a shorter "Free at" list, length buttons, "People" only when rooms differ (A64, A73)
- [x] Book button shows the whole time, and busy rooms show their next free time (A73)
- [x] "Today" beside the date, and a "Next open day" note (A65)
- [x] An eye inside every password box, instead of "Show password" (A72)
- [x] Log in and Create account fit tablets and computers (A68, A72)
- [x] A short privacy and terms page (A81)
- [x] Log in and Create account: example rooms in the blue panel, a small header on phones, clearer loading and errors (A72)
- [x] Login pages with a soft blue background, a big title and the robot with a key, instead of the blue panel (A68, A72)
- [x] Light and dark buttons on the login pages and Profile; the browser remembers the choice (A68, A72, A77)
- [ ] Demo: show the "better than Telegram" points above, and confirm what is expected
- [ ] Admin enters the rooms, the users, and the existing future bookings from the Telegram chat
- [ ] Tell the group: book only through the system from now on

## Later (not version 1)
Approval mode MANUAL · repeating bookings · usage reports

## Waiting for a decision
- [x] New error code INVALID_TIME_RANGE: kept (A31)
- [x] Check order: accepted (A31)
- [x] A booking that starts exactly "now" is allowed (A32)
- [x] Day schedule endpoint: build it (A54)
- [x] Morning schedule post: yes, 08:00 on open days (A57)
