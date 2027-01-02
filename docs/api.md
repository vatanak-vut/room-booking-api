# API Design — Room Booking Backend

REST + JSON. Base path `/api`. Decisions: [assumptions.md](assumptions.md) (A21–A26).
Every endpoint except `POST /api/auth/login` and `POST /api/auth/register` needs `Authorization: Bearer <JWT>`.
Times use ISO 8601 with an offset, e.g. `2026-12-28T09:00:00+07:00`.

## Endpoints

### Auth
| Method | Path | Who | What | Success |
|---|---|---|---|---|
| POST | `/api/auth/login` | anyone | email + password → token | 200 |
| POST | `/api/auth/register` | anyone | ask for an account: `fullName`, `email`, `password`; always a member, waits for an admin (A78) | 202 |
| GET | `/api/auth/me` | logged in | my profile and role | 200 |
| PUT | `/api/auth/me/password` | logged in | change my own password: `currentPassword`, `newPassword` (A60) | 204 |

### Users — ADMIN only
| Method | Path | What | Success |
|---|---|---|---|
| GET | `/api/users?active=&page=&size=` | list users, without the ones waiting for approval | 200 |
| GET | `/api/users/waiting?page=&size=` | list people waiting for approval, oldest first (A78) | 200 |
| POST | `/api/users` | create a user; the admin types the temporary password, min 8 chars (A42) | 201 |
| PATCH | `/api/users/{id}` | change name, role, or active; never email (A44), never the last admin (A43). `active: true` also approves someone waiting (A78) | 200 |
| DELETE | `/api/users/{id}` | reject someone waiting for approval and delete the request (A78) | 204 |
| POST | `/api/users/{id}/reset-password` | the admin types a new temporary password (A42) | 204 |

### Rooms
| Method | Path | Who | What | Success |
|---|---|---|---|---|
| GET | `/api/rooms?active=` | member | list rooms | 200 |
| GET | `/api/rooms/{id}` | member | one room | 200 |
| GET | `/api/rooms/available?start=&end=&attendees=` | member | active rooms that are free and big enough | 200 |
| POST | `/api/rooms` | admin | add a room | 201 |
| PUT | `/api/rooms/{id}` | admin | edit a room (send `version`) | 200 |
| POST | `/api/rooms/{id}/deactivate` | admin | refused if the room has future bookings (A18) | 200 |
| POST | `/api/rooms/{id}/activate` | admin | switch a room back on | 200 |

### Bookings
| Method | Path | Who | What | Success |
|---|---|---|---|---|
| GET | `/api/bookings?from=&to=&roomId=&status=&page=&size=` | member | bookings that overlap a range of at most 31 days; active only unless `status` is sent (A20, A51, A52) | 200 |
| GET | `/api/bookings/mine?upcoming=true&page=&size=` | member | bookings I made, every status (A53) | 200 |
| GET | `/api/bookings/{id}` | member | one booking (A53) | 200 |
| POST | `/api/bookings` | member | create a booking (all checks, A3–A4) | 201 |
| PUT | `/api/bookings/{id}` | owner / admin (A5, A19) | edit (checks run again, send `version`); after the start, only an earlier end (A48) | 200 |
| POST | `/api/bookings/{id}/cancel` | owner until the first 15 minutes are over / admin | cancel, body `{ reason?, version }` (A25, A50) | 200 |
| *later* | `/api/bookings/{id}/approve`, `/reject` | approver | only when `approval.mode = MANUAL` | 200 |

### Schedule
| Method | Path | Who | What | Success |
|---|---|---|---|---|
| GET | `/api/booking-rules` | member | limits for the booking form: `stepMinutes`, `maxMinutes`, `maxDaysAhead` (A62), the public `holidays` with `date` and `name` (A79), and for the Home page `zone`, `openDays`, `officeHours` and `location` (A80) | 200 |
| GET | `/api/schedule?date=2026-12-28` | member | every active room, its active bookings and its free times for one day; `date` defaults to today (A54, A61) | 200 |

Response (a closed day gives `"officeHours": null`; a room with no bookings gives `"bookings": []`).
`freeTimes` has only times that can still be booked, so it is empty on past, closed and too-far-ahead days.
`today` is the server's date. `nextOpenDay` is the first open day after `date`, never before today,
or `null` if that day is too far ahead to book:
```json
{
  "date": "2026-12-28",
  "today": "2026-12-28",
  "nextOpenDay": "2026-12-29",
  "officeHours": { "open": "08:00", "close": "17:00" },
  "rooms": [
    { "id": 3, "name": "Meeting Room A", "capacity": 8,
      "bookings": [ { "id": 41, "startAt": "2026-12-28T09:00:00+07:00", "endAt": "2026-12-28T10:30:00+07:00",
                      "purpose": "Team meeting", "bookedFor": null,
                      "bookedBy": { "id": 2, "fullName": "Dara" } } ],
      "freeTimes": [ { "startAt": "2026-12-28T08:00:00+07:00", "endAt": "2026-12-28T09:00:00+07:00" },
                     { "startAt": "2026-12-28T10:30:00+07:00", "endAt": "2026-12-28T17:00:00+07:00" } ] },
    { "id": 5, "name": "Small Room", "capacity": 4, "bookings": [],
      "freeTimes": [ { "startAt": "2026-12-28T08:00:00+07:00", "endAt": "2026-12-28T17:00:00+07:00" } ] }
  ]
}
```

## Example: create a booking

Request `POST /api/bookings`
```json
{
  "roomId": 3,
  "startAt": "2026-12-28T09:00:00+07:00",
  "endAt": "2026-12-28T10:30:00+07:00",
  "purpose": "Student consultation",
  "attendees": 4,
  "bookedFor": "Sokha (Counselling team)"
}
```
`bookedFor` is optional; leave it out when the booking is for yourself (A47).

Response `201 Created`
```json
{
  "id": 42,
  "room": { "id": 3, "name": "Meeting Room A" },
  "startAt": "2026-12-28T09:00:00+07:00",
  "endAt": "2026-12-28T10:30:00+07:00",
  "purpose": "Student consultation",
  "attendees": 4,
  "bookedFor": "Sokha (Counselling team)",
  "bookedBy": { "id": 7, "fullName": "Dara" },
  "status": "APPROVED",
  "version": 0
}
```

## Errors (A22)

Spring `ProblemDetail` with an extra `code`:
```json
{
  "type": "about:blank",
  "title": "Room already booked",
  "status": 409,
  "detail": "Meeting Room A is booked from 09:30 to 10:30 on 2026-12-28.",
  "code": "ROOM_ALREADY_BOOKED"
}
```
Input errors (`400`) add `"errors": [{ "field": "attendees", "message": "must be greater than 0" }]`.

The seven booking-rule codes are listed in the order `BookingPolicy` checks them (A31).
`GET /api/rooms/available` returns the first six (the time rules) too (A37).
In query strings, encode the offset's `+` as `%2B`, e.g. `start=2026-12-28T09:00:00%2B07:00`.

| HTTP | code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | missing or invalid fields |
| 400 | `INVALID_TIME_RANGE` | end time is not after start time |
| 400 | `INVALID_TIME_STEP` | start or end not on a 15-minute step |
| 400 | `BOOKING_IN_PAST` | the start is before the 15-minute step that is running now (A32) |
| 400 | `BOOKING_TOO_FAR_AHEAD` | more than 30 days ahead |
| 400 | `OUTSIDE_OFFICE_HOURS` | not Mon–Sat 08:00–17:00 (A4), or on a public holiday (A79) |
| 400 | `BOOKING_TOO_LONG` | longer than 2 hours |
| 400 | `OVER_CAPACITY` | more attendees than the room has seats |
| 400 | `ROOM_INACTIVE` | the room is switched off |
| 400 | `CANCEL_REASON_REQUIRED` | an admin cancels someone else's booking without a reason |
| 400 | `DATE_RANGE_TOO_LARGE` | the list range is over 31 days |
| 400 | `WRONG_PASSWORD` | changing my password: the current one is wrong (A60) |
| 400 | `EMAIL_DOMAIN_NOT_ALLOWED` | login, registration or a new user with an email domain that is not in `APP_EMAIL_DOMAINS` (A72) |
| 401 | `UNAUTHORIZED` | no token, or the token is invalid or expired |
| 401 | `INVALID_CREDENTIALS` | wrong email or password (same message for both) |
| 403 | `FORBIDDEN` | the role or owner isn't allowed |
| 403 | `USER_INACTIVE` | the account is switched off |
| 403 | `ACCOUNT_PENDING` | right password, but an admin has not approved the account yet (A78) |
| 403 | `REGISTRATION_CLOSED` | too many people are waiting for approval, or registration is off (A78) |
| 404 | `NOT_FOUND` | the id doesn't exist |
| 409 | `ROOM_ALREADY_BOOKED` | overlap (Java check or the database constraint, A11) |
| 409 | `BOOKING_ALREADY_STARTED` | a member cancels after the first 15 minutes (A19), or an edit after the start does more than move the end earlier (A48) |
| 409 | `BOOKING_NOT_ACTIVE` | the booking is cancelled, rejected, or already finished (A49) |
| 409 | `ROOM_HAS_FUTURE_BOOKINGS` | deactivating a room that is still booked (A18) |
| 409 | `CONCURRENT_UPDATE` | the `version` doesn't match: someone else edited first (A16) |
| 409 | `EMAIL_TAKEN` / `ROOM_NAME_TAKEN` | unique value already used |
| 409 | `USER_NOT_WAITING` | rejecting an account that is not waiting for approval (A78) |
| 409 | `LAST_ADMIN` | the change would leave no active admin (A43) |
| 429 | `TOO_MANY_ATTEMPTS` | 5 wrong passwords for this email; login is blocked for 15 minutes (A71) |

## Security notes
- Passwords are BCrypt hashes. The API never returns `password_hash`.
- Login gives the same error for an unknown email and a wrong password, so nobody can find out which emails exist.
  An unknown email still runs BCrypt (against a dummy hash), so the response time is the same too.
- Registration gives the same answer for an email that already has an account, for the same reason (A78).
- After 5 wrong passwords, login for that email is blocked for 15 minutes, also for emails that don't exist (A71).
- CORS is closed: the web page and the API share one address, so nothing needs it (A21).
- Swagger UI is off unless `APP_SWAGGER_ENABLED=true` (A69).
