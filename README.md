# Room Booking API — Scholarar

Spring Boot backend for booking meeting rooms at Scholarar, built to replace booking
rooms in a Telegram group chat.

**Status:** the API and Telegram posts are done; the staff web page is in progress (see [docs/roadmap.md](docs/roadmap.md)).

## Requirements

- Java 21
- Maven 3.9+
- Docker Desktop (for the local database and the integration tests)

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
| `APP_ADMIN_EMAIL` | First admin's email. Used only when there are no users yet. | `admin@scholarar.com` |
| `APP_ADMIN_PASSWORD` | First admin's password; at least 8 characters. | choose your own |
| `APP_ADMIN_NAME` | *(optional)* First admin's name, default `Admin` | |
| `APP_TELEGRAM_BOT_TOKEN` | *(optional)* Bot token from `@BotFather`. If this or the chat id is empty, messages only go to the log. | |
| `APP_TELEGRAM_CHAT_ID` | *(optional)* The Telegram group's id, with the minus sign. Use a test group on your own computer. | `-1001234567890` |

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

> ⚠️ **Local use only for now.** Going online needs HTTPS, because the page sends passwords and login tokens.

## 4. Run the tests

| Command | Runs | Needs Docker |
|---|---|---|
| `mvn test` | Unit tests (booking rules) | No |
| `mvn verify` | Unit tests + integration tests (`*IT`) on a throwaway PostgreSQL | Yes |

## Troubleshooting

| Problem | Fix |
|---|---|
| `connection refused` on port 5432 | The database isn't running. Open Docker Desktop and run `docker compose ps`; Docker Desktop may pause containers when idle. |
| `no configuration file provided` | Run docker compose from the project root, where `compose.yml` is. |
| Flyway `checksum mismatch` | An applied migration was edited. Never change an applied `V*.sql` file; add a new `V2__...sql` instead. |

## Documentation

- [docs/roadmap.md](docs/roadmap.md): progress and next step
- [docs/assumptions.md](docs/assumptions.md): every business rule (A1, A2, ...)
- [docs/data-model.md](docs/data-model.md): tables and the double-booking rule
- [docs/api.md](docs/api.md): planned endpoints and error codes
- [docs/project-structure.md](docs/project-structure.md): packages and layers
- [docs/booking-policy-tests.md](docs/booking-policy-tests.md): booking rule test cases
