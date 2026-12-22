package com.scholarar.roombooking.booking.policy;

import java.time.Clock;
import java.time.OffsetDateTime;

import org.springframework.stereotype.Component;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

/**
 * Checks whether a booking's time and size are allowed (A4).
 * Pure rules: no database, no HTTP. Values come from BookingProperties, "now" from Clock.
 *
 * Rules are checked in a fixed order and the first failure is thrown
 * (see docs/booking-policy-tests.md).
 */
@Component
public class BookingPolicy {

    private final BookingProperties properties;
    private final Clock clock;

    public BookingPolicy(BookingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void check(OffsetDateTime startAt, OffsetDateTime endAt, int attendees, int roomCapacity) {
        // 1. End must be after start (this also refuses zero-length bookings)
        if (!endAt.isAfter(startAt)) {
            throw new ApiException(ErrorCode.INVALID_TIME_RANGE, "End time must be after start time.");
        }

        // 2. INVALID_TIME_STEP — next rule, driven by your next test
    }
}
