package com.scholarar.roombooking.booking.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

/**
 * Test cases: docs/booking-policy-tests.md
 * Plain unit test: no Spring, no database, so it runs in milliseconds.
 */
class BookingPolicyTest {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    /** "Now" for every test: Tuesday 22 December 2026, 09:00 in Phnom Penh. */
    private static final Clock NOW = Clock.fixed(
            ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, PHNOM_PENH).toInstant(),
            PHNOM_PENH);

    /** Same values as application.yml (A4). */
    private final BookingProperties properties = new BookingProperties(
            PHNOM_PENH,
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY),
            LocalTime.of(8, 0),
            LocalTime.of(17, 0),
            30,
            Duration.ofHours(2),
            30);

    private final BookingPolicy policy = new BookingPolicy(properties, NOW);

    // ---------------------------------------------------------------- refused

    @Test
    @DisplayName("14. Mon 28 Dec 11:00-10:00 (end before start) -> INVALID_TIME_RANGE")
    void refusesEndBeforeStart() {
        // Arrange: build the input
        OffsetDateTime start = at(2026, 12, 28, 11, 0);
        OffsetDateTime end = at(2026, 12, 28, 10, 0);

        // Act + Assert: calling check(...) must throw, with the right code
        ApiException error = assertThrows(ApiException.class,
                () -> policy.check(start, end, 5, 10));

        assertEquals(ErrorCode.INVALID_TIME_RANGE, error.getCode());
    }

    // ---------------------------------------------------------------- helpers

    /** A time in Phnom Penh. Example: at(2026, 12, 28, 9, 30) = Mon 28 Dec 09:30. */
    private static OffsetDateTime at(int year, int month, int day, int hour, int minute) {
        return ZonedDateTime.of(year, month, day, hour, minute, 0, 0, PHNOM_PENH)
                .toOffsetDateTime();
    }
}
