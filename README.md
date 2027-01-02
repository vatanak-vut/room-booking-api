# Room Booking API — Scholarar

Spring Boot backend for booking meeting rooms at Scholarar, built to replace booking
rooms in a Telegram group chat.

- **See what's free:** a web page for phones and computers shows every room's free and booked times. Search by time, length and number of people. On a computer, click or drag on a room's bar to book.
- **Your day on one page:** Home shows a clock, how many rooms are free now, your bookings today and the next 7 days.
- **No double bookings:** the app checks every booking, and the database checks it again.
- **Closed days:** rooms can't be booked on Sundays or on Cambodia's public holidays. A calendar shows the holidays and your bookings.
- **Accounts:** people ask for an account on the login page, and an admin approves them. Admins can also edit or cancel any booking.
- **Privacy:** a short page says what is saved and who sees it. It opens without a login.
- **Telegram stays up to date:** a bot posts each new, changed or cancelled booking, and the day's schedule at 8:00 AM on open days.

**Status:** the API, the Telegram posts and the web page work, and a test server is running; the demo is next (see [docs/roadmap.md](docs/roadmap.md)).

<p>
  <img src="docs/images/home.png" alt="Home on a phone: clock, rooms free now and today's bookings" width="250">
  <img src="docs/images/day-view.png" alt="Rooms: each room's free and booked times" width="250">
  <img src="docs/images/booking-form.png" alt="Booking form for a free time" width="250">
</p>

On a computer, the menu is on the left. The last picture is the login page:

<p>
  <img src="docs/images/rooms-computer.png" alt="Rooms on a computer: dragging on a room's bar to book 11:00 AM to 12:30 PM" width="760">
  <img src="docs/images/home-computer.png" alt="Home on a computer: clock, today's bookings and the next 7 days" width="760">
  <img src="docs/images/calendar.png" alt="Calendar with public holidays and my bookings" width="760">
  <img src="docs/images/login-computer.png" alt="Login page on a computer: a big title, the robot with a key, and the form" width="760">
</p>

The names and bookings in these pictures are made up.

## Requirements

- Java 21
- Maven 3.9+, or use the included wrapper: `./mvnw` (`mvnw.cmd` on Windows) instead of `mvn`
- Docker Desktop (for the local database and the integration tests)
- Node 22.7 or newer (only for the web page tests)

## 1. Create `.env`

Create a file named `.env` in the project root with these variables:

| Variable | Meaning | Example |
|---|---|---|
| `DB_NAME` | Database name | `room_booking` |
| `DB_USERNAME` | Database user | `room_booking` |
| `DB_PASSWORD` | Database password | choose your own |
| `DB_HOST` | *(optional)* Database host, default `localhost` | |
| `DB_PORT` | *(optional)* Database port, default `5432` | |
| `APP_JWT_SECRET` | Signs login tokens; at least 32 characters. The app won't start without it. | a long random string |
| `APP_ADMIN_EMAIL` | First admin's email. Used only when there are no users yet. | `admin@example.com` |
| `APP_ADMIN_PASSWORD` | First admin's password; at least 8 characters. | choose your own |
| `APP_ADMIN_NAME` | *(optional)* First admin's name, default `Admin` | |
| `APP_EMAIL_DOMAINS` | *(optional)* Email domains that may log in or ask for an account, separated by commas. Empty means any domain. People with another domain can't log in, even if they already have an account. | `gmail.com,example.com` |
| `APP_REGISTRATION_MAX_WAITING` | *(optional)* How many people can wait for an admin's approval at once, default `20`. `0` turns registration off. | `20` |
| `APP_TELEGRAM_BOT_TOKEN` | *(optional)* Bot token from `@BotFather`. If this or the chat id is empty, messages only go to the log. | |
| `APP_TELEGRAM_CHAT_ID` | *(optional)* The Telegram group's id, with the minus sign. Use a test group on your own computer. | `-1001234567890` |
| `APP_SWAGGER_ENABLED` | *(optional)* `true` turns on Swagger UI. Never set it on a real server. Default `false`. | `true` |

Both Spring and docker compose read this file. **Never commit `.env`** (it is in `.gitignore`).
Write values **without quotes** (`APP_ADMIN_EMAIL=admin@example.com`): Spring keeps quotes as part of the value.

## 2. Start the database

```bash
docker compose up -d        # start PostgreSQL 18
docker compose ps           # wait until it says (healthy)
```

Stop it with `docker compose down`. Your data stays in the `pgdata` volume (Docker shows it as `roombooking_pgdata`).
`docker compose down -v` also **deletes all data**.

## 3. Run the app

```bash
mvn spring-boot:run
```

On start, Flyway applies the migrations in `src/main/resources/db/migration`.
Open the web page at http://localhost:8080. The API runs there too, until you press Ctrl+C.

Log in with the admin email and password from `.env`.

> ⚠️ **This address is only for your own computer.** A real server needs HTTPS, because the page sends passwords and login tokens.

### Add people

- They tap **create one** on the login page. An admin then opens **Users** and taps **Approve** or **Reject**.
- On a computer, **Users** is in the menu. On a phone, open **Profile** first.
- New accounts are always members. To add another admin, change the role with `PATCH /api/users/{id}` in Swagger UI (step 4).

### Change the booking rules

Office hours, open days, the longest booking and the public holidays are in `src/main/resources/application.yml`, under `booking`.
**Every autumn, add the next year's public holidays there.** Restart the app after a change.

## 4. Add rooms and try the API

There is no page for rooms yet, so admins add them in Swagger UI.

1. Put `APP_SWAGGER_ENABLED=true` in `.env` and restart the app.
2. Open http://localhost:8080/swagger-ui.html.
3. Open `POST /api/auth/login`, press **Try it out**, and send your admin email and password.
4. Copy the `token` from the answer (without the quotes), press **Authorize** at the top, and paste it.
5. Open `POST /api/rooms`, press **Try it out**, and send the room:

```json
{ "name": "Meeting Room", "capacity": 8, "location": "2nd floor", "equipment": "TV, whiteboard" }
```

> ⚠️ Swagger uses your **real local database**. Bookings made there are also posted to Telegram if `.env` has a bot token.

## 5. Run the tests

| Command | Runs | Needs Docker |
|---|---|---|
| `mvn test` | Unit tests (booking rules, web layer, security) | No |
| `mvn verify` | Unit tests + integration tests (`*IT`) on a throwaway PostgreSQL | Yes |
| `node --test "src/test/js/*.test.mjs"` | Web page tests (times, search, calendar) | No |

## Troubleshooting

| Problem | Fix |
|---|---|
| `connection refused` on port 5432 | The database isn't running. Open Docker Desktop and run `docker compose ps`; Docker Desktop may pause containers when idle. |
| `no configuration file provided` | Run docker compose from the project root, where `compose.yml` is. |
| Bookings are saved but not posted to Telegram | Look for `Telegram` in the app's log. `upgraded to a supergroup` means the group has a new id: copy `migrate_to_chat_id` from that line into `APP_TELEGRAM_CHAT_ID` and restart the app. |
| Flyway `checksum mismatch` | An applied migration was edited. Never change an applied `V*.sql` file; add a new file with the next number instead, such as `V3__...sql`. |

## Documentation

- [docs/roadmap.md](docs/roadmap.md): progress and next step
- [docs/assumptions.md](docs/assumptions.md): every business rule (A1, A2, ...)
- [docs/data-model.md](docs/data-model.md): tables and the double-booking rule
- [docs/api.md](docs/api.md): endpoints and error codes
- [docs/project-structure.md](docs/project-structure.md): packages and layers
- [docs/booking-policy-tests.md](docs/booking-policy-tests.md): booking rule test cases

## License

[MIT](LICENSE). The font has its own license: [OFL](src/main/resources/static/fonts/OFL.txt).
