# Data Model — Room Booking Backend

Based on the decisions in [assumptions.md](assumptions.md) (A1–A17).

## Diagram

```mermaid
erDiagram
    USERS ||--o{ BOOKINGS : "makes (booked_by)"
    USERS ||--o{ BOOKINGS : "cancels (cancelled_by)"
    ROOMS ||--o{ BOOKINGS : "is booked in"

    USERS {
        bigint id PK
        varchar full_name
        varchar email UK
        varchar password_hash
        varchar role "MEMBER | ADMIN | APPROVER"
        boolean active
        boolean pending
        timestamptz created_at
        timestamptz updated_at
    }
    ROOMS {
        bigint id PK
        varchar name UK
        varchar location
        int capacity "> 0"
        text equipment
        boolean active
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }
    BOOKINGS {
        bigint id PK
        bigint room_id FK
        bigint booked_by FK
        varchar booked_for
        varchar purpose
        int attendees "> 0"
        timestamptz start_at
        timestamptz end_at "> start_at"
        varchar status "PENDING | APPROVED | REJECTED | CANCELLED"
        varchar cancel_reason
        bigint cancelled_by FK
        timestamptz cancelled_at
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }
```

## Tables

### users
| Column | Type | Rules |
|--------|------|-------|
| id | bigint | primary key |
| full_name | varchar(100) | required |
| email | varchar(150) | required, unique (store lowercase) |
| password_hash | varchar(100) | BCrypt hash, never the real password |
| role | varchar(20) | `MEMBER`, `ADMIN`, `APPROVER` |
| active | boolean | default true. If false, the user can't log in |
| pending | boolean | default false. True while waiting for an admin's approval (A78); then `active` must be false (database check) |
| created_at / updated_at | timestamptz | set by the app |

### rooms
| Column | Type | Rules |
|--------|------|-------|
| id | bigint | primary key |
| name | varchar(100) | required, unique |
| location | varchar(150) | e.g. "Floor 2" |
| capacity | int | required, > 0 |
| equipment | text | free text, e.g. "Projector, whiteboard" |
| active | boolean | default true. If false, the room can't be booked |
| version | bigint | optimistic locking |
| created_at / updated_at | timestamptz | |

### bookings
| Column | Type | Rules |
|--------|------|-------|
| id | bigint | primary key |
| room_id | bigint | FK → rooms, required |
| booked_by | bigint | FK → users, required (who made it) |
| booked_for | varchar(150) | free text, who it's for (A17) |
| purpose | varchar(255) | required |
| attendees | int | required, > 0, ≤ room capacity (checked by `BookingPolicy`) |
| start_at / end_at | timestamptz | required, `end_at > start_at` |
| status | varchar(20) | `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED` |
| cancel_reason | varchar(255) | filled when cancelled or rejected |
| cancelled_by | bigint | FK → users, nullable |
| cancelled_at | timestamptz | nullable |
| version | bigint | optimistic locking |
| created_at / updated_at | timestamptz | |

**Indexes**
- `bookings(room_id, start_at)`: "which rooms are free?" and the overlap check
- `bookings(booked_by, start_at)`: "my bookings"

## The overlap rule

Two bookings for the same room overlap when:

```
existing.start_at < new.end_at  AND  existing.end_at > new.start_at
```

We only compare against **active** bookings (`PENDING`, `APPROVED`), and when editing we skip the booking itself.

| Existing | New | Overlap? | Why |
|----------|-----|----------|-----|
| 09:00–10:00 | 10:00–11:00 | No | 10:00 < 10:00 is false. Bookings that touch end to end are fine |
| 09:00–10:00 | 09:30–10:30 | Yes | 09:00 < 10:30 and 10:00 > 09:30 |
| 09:00–12:00 | 10:00–11:00 | Yes | the new one is fully inside |
| 09:00–10:00 (CANCELLED) | 09:00–10:00 | No | cancelled bookings don't count |

## Why the database must also check (race condition)

```
Time   Member A                       Member B
t1     check overlap → free
t2                                    check overlap → free
t3     save booking ✓
t4                                    save booking ✓   ← double booking!
```

Both checks ran before either save, so the Java check alone can't stop this.
PostgreSQL can block it with an **exclusion constraint** (A11):

```
EXCLUDE USING gist (room_id WITH =, tstzrange(start_at, end_at) WITH &&)
WHERE (status IN ('PENDING', 'APPROVED'))
```

`&&` means "ranges overlap". `tstzrange` is half-open `[start, end)` by default, which
matches our rule that touching bookings are fine. At t4, PostgreSQL refuses the insert.
The app catches that error and returns the same friendly "room already booked" message.
(This needs the `btree_gist` extension.)
