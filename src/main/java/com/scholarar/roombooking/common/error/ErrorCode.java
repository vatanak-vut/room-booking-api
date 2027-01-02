package com.scholarar.roombooking.common.error;

// Must match docs/api.md: the frontend relies on these names.
public enum ErrorCode {

    // 400 — the request breaks a rule
    VALIDATION_FAILED(400),
    INVALID_TIME_RANGE(400),
    INVALID_TIME_STEP(400),
    BOOKING_IN_PAST(400),
    BOOKING_TOO_FAR_AHEAD(400),
    OUTSIDE_OFFICE_HOURS(400),
    BOOKING_TOO_LONG(400),
    OVER_CAPACITY(400),
    ROOM_INACTIVE(400),
    CANCEL_REASON_REQUIRED(400),
    DATE_RANGE_TOO_LARGE(400),
    WRONG_PASSWORD(400),
    EMAIL_DOMAIN_NOT_ALLOWED(400),

    // 401 / 403 — who you are, and what you may do
    UNAUTHORIZED(401),
    INVALID_CREDENTIALS(401),
    FORBIDDEN(403),
    USER_INACTIVE(403),
    ACCOUNT_PENDING(403),
    REGISTRATION_CLOSED(403),

    // 404
    NOT_FOUND(404),

    // 409 — clashes with data that already exists
    ROOM_ALREADY_BOOKED(409),
    BOOKING_ALREADY_STARTED(409),
    BOOKING_NOT_ACTIVE(409),
    ROOM_HAS_FUTURE_BOOKINGS(409),
    CONCURRENT_UPDATE(409),
    EMAIL_TAKEN(409),
    ROOM_NAME_TAKEN(409),
    LAST_ADMIN(409),
    USER_NOT_WAITING(409),

    // 429 — slow down
    TOO_MANY_ATTEMPTS(429);

    private final int httpStatus;

    ErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
