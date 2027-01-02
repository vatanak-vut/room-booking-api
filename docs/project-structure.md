# Project Structure — Room Booking Backend

Decisions: [assumptions.md](assumptions.md) (A27–A28). See also [data-model.md](data-model.md) and [api.md](api.md).

## Package by feature (A28)

```
src/main/java/com/scholarar/roombooking/
  RoomBookingApplication.java
  common/
    error/      ErrorCode, ApiException, GlobalExceptionHandler (→ ProblemDetail, A22)
    config/     ClockConfig (A27), OpenApiConfig (A69)
  auth/         AuthController, AuthService, LoginLimiter (A71), JwtService, JwtUserConverter, SecurityErrorHandler, SecurityConfig, dto/
  user/         User, Role, UserRepository, UserService, UserController, MeController (A60), FirstAdminCreator (A23), EmailProperties (A72),
                RegistrationController, RegistrationService, RegistrationProperties (A78), PasswordRules (A42), dto/
  room/         Room, RoomRepository, RoomService, RoomController, dto/
  booking/      Booking, BookingStatus, BookingRepository, BookingService, BookingController,
                ScheduleService, ScheduleController (A54), BookingChangedEvent (A58),
                BookingRulesController (A62), dto/
    policy/     BookingProperties  (@ConfigurationProperties "booking.*")
                Holiday            (a day when rooms are closed: A79)
                BookingPolicy      (time rules + capacity, no database)
                BookingAccess      (who can edit / cancel: A5, A19, A25)
                FreeTimes          (what can still be booked in a room: A61)
    approval/   later, with MANUAL mode: ApprovalRule, AutoApprovalRule, ManualApprovalRule (A2, A45)
  notification/ BookingNotificationListener (runs after the booking is saved, A58), BookingMessageFormatter (A55), MessageTime, TelegramHtml,
                Notifier (interface), TelegramNotifier, LogNotifier (no bot token),
                NotificationConfig (picks the notifier, one background thread), TelegramProperties,
                MorningPostJob (@Scheduled), ScheduleMessageFormatter (A57)

src/main/resources/
  application.yml
  db/migration/V1__init.sql        (Flyway, A10)
  db/migration/V2__registration.sql (A78)
  static/                          the staff web page (A59): index.html, privacy.html, css/, img/, fonts/
    js/   app.js (login, which screen shows), day.js (day view), booking-form.js, my-bookings.js,
          change-password.js, room-order.js and free-at.js (A64), room-search.js (A73),
          edit-times.js (A70), booked-times.js (A76), all-bookings.js and access.js (A75),
          booking-list.js, edit-booking.js and cancel-booking.js (shared by both lists),
          profile.js (A77), register.js and users.js (A78),
          calendar.js and month.js (A79), home.js and office.js (A80), api.js (requests, token), dom.js, text.js, time.js

src/test/js/                       tests for the page's plain functions, run with Node (A73)

src/test/java/com/scholarar/roombooking/
  booking/policy/BookingPolicyTest     plain unit test, no Spring, fixed Clock
  booking/BookingServiceIT             Testcontainers PostgreSQL, checks the flow and error mapping
  booking/BookingRepositoryIT          Testcontainers PostgreSQL, proves the exclusion constraint
```

**Why package by feature?** Everything about bookings sits in one folder. When a rule changes,
you open one package, not five. Classes can stay package-private, so other features can't
call booking internals by accident.

## Who owns what

| Layer | Job | Never does |
|---|---|---|
| **Controller** | HTTP in/out. `@Valid` on the DTO for the *shape* of the input. Gets the current user | business rules, repository calls |
| **DTO** | "Is the input well-formed?": `@NotNull`, `@Positive`, `@Size` | rules that need data, settings, or the user |
| **Service** | Runs the use case in one transaction: load → check → save. Translates errors | HTTP details |
| **BookingPolicy / BookingAccess** | "Is this booking allowed?": pure rules using `BookingProperties` + `Clock` | database access |
| **Repository** | Asks questions: `findOverlaps(roomId, start, end, excludeId)` | decisions |
| **Database** | Final safety net: exclusion constraint (A11), foreign keys, checks | — |

## Create booking flow

```
BookingController.create(@Valid CreateBookingRequest, currentUser)
  └─ BookingService.create(...)                          @Transactional
       1. room = roomRepository.findById(roomId)        → 404 NOT_FOUND
          room inactive?                                → 400 ROOM_INACTIVE
       2. bookingPolicy.check(start, end, attendees, room.getCapacity())
                                                        → 400 first failed rule, in A31 order
       3. bookingRepository.findOverlaps(...)           → 409 ROOM_ALREADY_BOOKED (names the clash, A46)
       4. save as APPROVED                              (A45)
       5. database exclusion constraint fails?          → 409 ROOM_ALREADY_BOOKED (general message, A46)
```

Edit is the same flow plus `bookingAccess.checkCanEdit(booking, user, request)` and `excludeId = booking.id`.
A started booking skips steps 1–3: it can only be shortened (A48).

## What changes when a rule changes

| Change | Where |
|---|---|
| Office hours become 07:30–18:00 | `application.yml` only |
| Max length becomes 3 hours | `application.yml` only |
| Bookings need approval | not built yet: add `booking.approval.mode` and the `approval/` classes (A2, A45) |
| A per-user limit (A7) | not built yet: add `booking.max-active-per-user` + one check |
| A new kind of rule | one method in `BookingPolicy` + its test |
| Who can cancel | `BookingAccess` only |

## Booking settings (`application.yml`)

```yaml
booking:
  zone: Asia/Phnom_Penh
  location: Scholarar Office        # shown on Home (A80)
  open-days: [MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY]
  open-time: "08:00"
  close-time: "17:00"
  slot-minutes: 15
  max-duration: 2h
  max-days-ahead: 30
  max-list-days: 31
  holidays:                         # one line for each day (A79)
    - { date: "2027-01-07", name: "Victory over Genocide Day" }
```
