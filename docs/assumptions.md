# Assumptions — Room Booking Backend

Business rules we agreed on while designing. Where no one told us the real rule,
we picked a simple, common default. Check these with the people who will use it before release.

Status: **Accepted** = default kept · **Changed** = user picked something else · **Open** = not decided yet

| # | Rule | Decision | Why | Status |
|---|------|----------|-----|--------|
| A1 | Who can book | Only members of the Room Booking group (a small team). Other staff ask a member to book for them, like they do today. A booking stores who made it and, as text, who it is for. | Same as the current Telegram process. Small, controlled user list. | Changed (default was "all staff") |
| A2 | Approval | Auto-approve: if the room is free and the rules pass, the booking is `APPROVED` straight away. | Simple and fast for a small, trusted group. A setting (`booking.approval.mode = AUTO \| MANUAL`) can switch on Head approval later without rewriting code. | Accepted |
| A3 | Same room, same time | First come, first served. Any active booking (`PENDING` or `APPROVED`) blocks that time. | Easy to understand and stops double bookings. Still works if approval is turned on later. | Accepted |
| A4 | Booking time limits | Mon–Sat, 08:00–17:00 (Scholarar's office hours; Saturday has the same hours). Bookings use 30-minute steps, last at most 2 hours, and can be made up to 30 days ahead, counted by calendar date in Phnom Penh time (today 22 Dec → the last bookable day is 21 Jan, at any time that day). Bookings can't start in the past. | 2 hours fits meetings and student consultations and keeps shared rooms free for others. Every value is a setting. (A longer stay can still be booked as back-to-back slots; the limit stops accidents, not someone determined.) | Changed (defaults were 17:30 close, 4 hours max) |
| A5 | Changing a booking | Members can edit or cancel their own bookings before the start time. An edit runs all the checks again (A3, A4). Admins can edit or cancel any booking. | Clear ownership, and you don't lose the slot while you re-book. Admins can fix mistakes. | Accepted |
| A6 | Roles | The people who run the rooms get `ADMIN` (they manage rooms, users and any booking). Everyone else in the group gets `MEMBER`. `APPROVER` is kept for when approval mode is `MANUAL`. | Matches the group description (a small team). Roles are data, so it's easy to move someone between roles. | Accepted |
| A7 | Bookings per person | No limit. The setting `booking.max-active-per-user` exists; empty means unlimited. | Members often book for other staff (A1), so a cap would get in the way. Easy to turn on later. | Accepted |
| A8 | Repeating bookings | Not in version 1. Book each date one at a time. | Repeats raise hard questions (what if one week clashes?). Better to add them after the basics work. | Accepted |
| A9 | Notifications | A Telegram bot posts every new, changed or cancelled booking to the existing Room Booking group. It posts only after the booking is saved, and a failed post never blocks or undoes a booking. Built behind a `Notifier` interface; the bot token and chat id go in `.env`. | In Telegram today, everyone sees every booking straight away. Without this, the new system would be *less* visible than the chat. Staff keep their habit, and the system becomes the one source of truth. | Changed (default was "no notifications in v1") |
| A10 | Database | PostgreSQL. Flyway manages the schema changes (versioned SQL files). | Free and widely used. Flyway keeps the schema in git and the same on every machine. | Accepted |
| A11 | Stopping double booking | Two layers: (1) the service checks for overlap and returns a clear message; (2) a PostgreSQL exclusion constraint on `(room_id, tstzrange(start_at, end_at))` for active bookings only (`btree_gist` extension). | The Java check gives friendly errors. The database constraint also catches two requests at the same moment, which Java code alone can't. | Accepted |
| A12 | Login | Email + password (hashed with BCrypt) and a JWT token. An admin creates accounts; there's no self sign-up. | Standard Spring Security pattern, and enough for a small team. | Accepted |
| A13 | Equipment | One text field on the room (e.g. "Projector, whiteboard"). | Enough for a few rooms. Can become a table later. | Accepted |
| A14 | Deleting | Never hard-delete users or rooms. Set `active = false`. Inactive users can't log in; inactive rooms can't be booked. | Old bookings still point to real rows, so history stays correct. | Accepted |
| A15 | Time | Store `timestamptz`. Business rules use the `Asia/Phnom_Penh` time zone (a setting). | "Inside office hours" checks stay correct whatever time zone the server uses. | Accepted |
| A16 | Same edit at once | A `version` column on bookings and rooms (JPA `@Version`, optimistic locking). | If two people edit at once, the second gets a clear error instead of silently overwriting the first. | Accepted |
| A17 | Booked for | `booked_for` is free text, not a user link. | The person may not be a system user (A1). | Accepted |
| A18 | Deactivating a room | Refused while the room has future active bookings. The error lists them, and the admin cancels or moves them first. | No booking disappears by surprise. A group post alone (A9) is easy to miss. | Accepted |
| A19 | Booking already started | Members can't edit or cancel it. Admins can shorten or cancel it to free the room. | Keeps history honest but still allows fixes. | Accepted |
| A20 | Who sees what | All logged-in members see every booking: room, time, booked by, booked for, purpose. | Small internal team, same as the Telegram group today. | Accepted |
| A21 | API client | A REST JSON API, built and tested on its own (Swagger UI / Postman). The staff client (web page or Telegram) comes in a later phase (A30). CORS allows only the frontend URL in settings. | Lets you finish and test the backend first. CORS stays locked down. | Accepted |
| A22 | Error format | Spring `ProblemDetail` (RFC 7807) plus a `code` field, e.g. `ROOM_ALREADY_BOOKED`. Field errors are listed in `errors`. | A real standard. The frontend switches on `code`, not on message text. | Accepted |
| A23 | First admin | On startup, if the users table is empty, create an admin from environment variables (`APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`). If they're missing, log a warning and create no one. Optional `APP_ADMIN_NAME`, default `Admin`. A password shorter than 8 characters stops the app with a clear error. | No password in git, and it works on any machine. A weak admin password is too risky to allow. | Accepted |
| A24 | Token | The JWT lasts 8 hours. No refresh token in v1. An inactive user's requests are refused even if their token is still valid. | One work day per login. Simple to build. Switched-off users lose access straight away. | Accepted |
| A25 | Cancel reason | Optional when you cancel your own booking. Required when an admin cancels someone else's. | The owner knows why it was cancelled; the person it belonged to may not. | Accepted |
| A26 | Lists and dates | Lists are paged (`page`, `size`, max 100). Times are ISO 8601 with an offset (`2026-12-28T09:00:00+07:00`). A booking list covers at most 31 days per request. | Keeps responses small and time zones clear. | Accepted |
| A27 | Current time | Inject `java.time.Clock` (a bean using the `booking.zone` setting). Never call `now()` without it. | Tests can fix the time, e.g. "it is Sunday 07:00", and check that the booking is refused. | Accepted |
| A28 | Code layout | Package by feature (`booking`, `room`, `user`, `auth`, `common`). The DTO checks the input's shape; `BookingPolicy` checks the business rules; the service runs the flow; the database is the final safety net. | One feature, one folder. The rules stay out of the DTO because they need data, settings and the current user. | Accepted |
| A29 | Tech setup | Maven, Java 21 LTS, the current stable Spring Boot. PostgreSQL runs in Docker (`docker-compose.yml`) for development. Tests use Testcontainers. | Maven and Java 21 are the most common in Spring jobs and on servers. Docker gives everyone the same PostgreSQL, and the database tests prove the double-booking constraint. | Accepted |
| A30 | Scope | A real-world product that is better than booking through the Telegram group: the backend, Telegram notifications (A9), and a simple client staff can book with on their phones. The main problem to solve is "hard to see what's free". The exact expectation isn't confirmed; check at the first demo. | Staff judge "better" by how easy it is to use, not by the API. If it's harder than Telegram, people keep using Telegram. | Accepted |
| A31 | Rule check order | `BookingPolicy` checks in this order and reports only the first rule that fails: 1 `INVALID_TIME_RANGE` (end not after start) → 2 `INVALID_TIME_STEP` → 3 `BOOKING_IN_PAST` → 4 `BOOKING_TOO_FAR_AHEAD` → 5 `OUTSIDE_OFFICE_HOURS` → 6 `BOOKING_TOO_LONG` → 7 `OVER_CAPACITY`. | The most basic mistakes come first. Each test expects exactly one error code, which keeps tests simple. | Accepted |
| A32 | "In the past" | Only a start time *before* now is in the past. A booking that starts exactly now is allowed. | Someone can grab a free room for a meeting that is starting right now. | Accepted |
| A33 | Secrets | Secrets (database password, later the JWT secret and bot token) go in `.env`, which is never committed. Spring reads it with `spring.config.import: optional:file:.env[.properties]`, and docker compose reads the same file. No `.env.example`: the README lists the variable names (no values). | One file for both tools. "optional" means no error on a server that uses real environment variables. | Changed (default had a committed `.env.example`) |
| A34 | First migration | Flyway `V1` creates `users`, `rooms`, `bookings`, the `btree_gist` extension and the overlap exclusion constraint, as in `docs/data-model.md`. | The design is agreed, and the database test needs all three tables to prove double booking is blocked. | Accepted |
| A35 | PostgreSQL version | PostgreSQL 18 (`postgres:18` image) for docker compose and Testcontainers. | Has the `btree_gist` extension that A11 needs. Works with Spring Boot 4.2.1's Flyway 12.11 and JDBC driver 42.7.15. | Accepted |
| A36 | Admin endpoints before login | In Phase 3, admin-only room endpoints (create, edit, activate, deactivate) have no access check. Phase 4 adds Spring Security and locks them by role (A6). The app is local only until then. | Lets the Rooms API be built and tested now, with no throwaway security code. | Accepted |
| A37 | Available rooms search | `GET /api/rooms/available` checks the same time rules as booking (rules 1–6, A31) before it searches, so a Sunday search gives 400 `OUTSIDE_OFFICE_HOURS`. It returns active rooms with enough seats and no overlapping `PENDING` or `APPROVED` booking, sorted by name. | A room shown as free can really be booked; staff never pick a time the booking will refuse. | Accepted |
| A38 | JWT library | Spring's `oauth2-resource-server` checks the token (signature, expiry). Tokens are signed with HS256 using `APP_JWT_SECRET` from `.env` (at least 32 characters). The token holds the user id and role; lifetime is `auth.token-lifetime` (8h, A24). | Spring does the risky checks for us, so we write less security code. | Accepted |
| A39 | Temporary passwords | No forced password change after an admin creates a user or resets a password. Users change it themselves with `PUT /api/auth/me/password`. | No extra column or check on every request. Can be added later. | Accepted |
| A41 | Role on each request | Every request loads the user by the token's `sub`. The role comes from the database, not the token. Unknown user → 401 `UNAUTHORIZED`; inactive user → 403 `USER_INACTIVE`. | A role change or switch-off works straight away, not after the token expires. | Accepted |
| A40 | Email case | Emails are changed to lowercase before saving and before login. | `Dana@x.com` and `dana@x.com` are one account; no database change needed. | Accepted |
| A42 | Who sets a temporary password | The admin types it when creating a user or resetting a password. At least 8 characters (same as A23). The API never returns it; the admin sends it to the person privately. | Simple, and no password ever appears in a response or a log. | Accepted |
| A43 | Last admin | Refuse a change that would leave no active `ADMIN` (removing the role from, or deactivating, the last one): 409 `LAST_ADMIN`. Admins may change themselves while another active admin exists. | With no admin, nobody can manage users or rooms, and A23 only helps when the users table is empty. | Accepted |
| A44 | Changing an email | Not possible in v1. `PATCH /api/users/{id}` changes only name, role and active. A wrong email: deactivate the user and create a new one. A duplicate email gives 409 `EMAIL_TAKEN`. | The email is the login ID; keeping it fixed means fewer edge cases. | Accepted |
| A45 | Approval in v1 | A new booking is saved as `APPROVED`. No `ApprovalRule` classes and no `booking.approval.mode` setting yet; they come with MANUAL mode (A2, "Later"). | Less code to write and test now; nothing uses MANUAL yet. | Accepted |
| A46 | Overlap messages | The Java check names the clashing booking: "Meeting Room A is booked from 09:30 to 10:30 on 2026-12-28." If the database constraint catches it instead (two requests at once), the message is general: "Someone just booked Meeting Room A for this time. Pick another time or room." Both use 409 `ROOM_ALREADY_BOOKED`. | After the database error the transaction has failed, so we can't look up the other booking. | Accepted |
| A47 | Booked for | `bookedFor` is optional (max 150 characters). Empty means the booking is for the person who made it. | Members often book for others (A1), but not always. | Accepted |

## Business flow (version 1)
1. An admin adds rooms (name, capacity, location, equipment, active yes/no) and users (with a role).
2. A member picks a date and time and sees which rooms are free.
3. The member books: room, date, start, end, purpose, number of people, and who it's for.
4. The system checks the booking: not in the past, inside working hours, in 30-minute steps,
   at most 2 hours, at most 30 days ahead, the room is active, the room has enough seats,
   and there's no overlap with another active booking.
5. If it passes, the booking becomes `APPROVED` (auto mode). If it fails, the member sees a clear reason.
6. The bot posts the new booking to the Telegram group (A9).
7. Before the start time, the member can edit (all checks run again) or cancel their own booking.
   An admin can do this for any booking. Each change is posted to the group too.
8. After the end time, the booking counts as finished. This is worked out from the time, not stored.

Statuses: `PENDING` (only used in MANUAL mode), `APPROVED`, `REJECTED`, `CANCELLED`.

## Rules that may change (keep them configurable)
- Approval mode, working hours, maximum booking length, how far ahead people can book,
  and how many open bookings one person can have all live in settings
  (`application.yml`, read by `BookingProperties`), not in the code. `BookingPolicy` uses them.
- Roles are stored on each user (`MEMBER`, `ADMIN`, `APPROVER`).
