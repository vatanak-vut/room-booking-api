# Room Booking API — Scholarar

Spring Boot backend for room booking at Scholarar, meant to replace booking rooms
in a Telegram group chat.
Built by a Year 3 CS student who is learning while building it.

## Source of truth

- `docs/assumptions.md`: every business rule (A1, A2, ...). Never change a rule in
  code without updating it, and ask first.
- `docs/data-model.md`: tables, overlap rule, why the database also checks
- `docs/api.md`: endpoints, error codes, error format
- `docs/project-structure.md`: packages and which layer owns which job
- `docs/booking-policy-tests.md`: BookingPolicy test cases and check order

## How to work with me

- Simple English. Ask at most 2-3 questions at a time.
- Unknown business rule → suggest a simple, common default and why. I accept or
  change it. Only approved rules go into `assumptions.md`.
- Teach, don't just write: explain new code, then let me write the next piece.
  Review my code instead of rewriting it.
- Agree on the design for each step before writing code.

## Tech

Java 21, Maven, Spring Boot 4.2.1, PostgreSQL (Docker), Flyway, JUnit + Testcontainers.
Package by feature: `com.scholarar.roombooking.{booking, room, user, auth, common}`

## Commands

- `mvn test`: unit tests (no Docker)
- `mvn verify`: unit + integration tests (needs Docker)
- `node --test "src/test/js/*.test.mjs"`: web page tests (Node 22.7 or newer)
- `mvn spring-boot:run`: start the app

## Code rules

- Rule values live in `application.yml` (`booking.*`), never hard-coded.
- Business rules go in `BookingPolicy` (pure Java). DTOs only check the input's shape.
- All booking times are Cambodia time (`Asia/Phnom_Penh`, setting `booking.zone`).
  Never call `now()` directly. Inject `Clock`, which uses that zone.
- Errors: throw `ApiException(ErrorCode, message)`. Codes must match `docs/api.md`.
- TDD: write a failing test first, then the smallest code that passes.

## Comments

- At most 1 short line per comment, in simple English.
- Only comment on why, when the code isn't obvious. No long blocks
  or Javadoc paragraphs.
- Shorten any long comments already in the code.

## Progress tracking

- After a feature is implemented and `mvn test` passes, tick it in
  docs/roadmap.md automatically. Then show me the changed files and
  a suggested commit message, and wait for my OK. Never push.
- Never tick work that is unfinished or has failing tests.
- After completing a feature, update HANDOFF.md (local only, not in git; current state, decisions,
  known problems, next step). Keep it under 50 lines and never include secrets.
- Under "## Next step" in docs/roadmap.md, keep 2-3 lines: what was
  done, what is next, and any open question.
- When I say "continue": read docs/roadmap.md, run git status and
  git log --oneline -10, tell me where we are in 2-3 lines, then
  carry on with the next unticked item. If the next item needs a
  design decision, ask me first.

## Git

- Work on `main` (solo project). Commit only when I ask.
- One idea per commit, Conventional Commits (`docs:`, `build:`, `feat(scope):`, `fix:`, `test:`).
  Code and its test go in the same commit, and every commit must pass `mvn test`.
- Never commit `.env` or secrets.

## Tests

- Before writing tests, list the cases in plain English and wait for my OK.
- Test business rules and risky behaviour, not getters or simple DTOs.
- Never change or delete a test just to make it pass. Ask me first.
