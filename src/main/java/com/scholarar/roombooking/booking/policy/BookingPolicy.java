package com.scholarar.roombooking.booking.policy;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;

import org.springframework.stereotype.Component;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

/**
 * Checks whether a booking's time and size are allowed (A4).
 * Pure rules: no database, no HTTP. Values come from BookingProperties, "now" from Clock.
 *
 * Rules are checked in a fixed order and the first failure is thrown (A31).
 * Test cases: docs/booking-policy-tests.md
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
        // Work in Phnom Penh time, whatever offset the request used (A15)
        ZonedDateTime start = startAt.atZoneSameInstant(properties.zone());
        ZonedDateTime end = endAt.atZoneSameInstant(properties.zone());
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(properties.zone());

        // 1. End must be after start (this also refuses zero-length bookings)
        if (!end.isAfter(start)) {
            throw new ApiException(ErrorCode.INVALID_TIME_RANGE, "End time must be after start time.");
        }

        // 2. Start and end on a slot step, e.g. 09:00 or 09:30, with no seconds
        if (!isOnSlot(start) || !isOnSlot(end)) {
            throw new ApiException(ErrorCode.INVALID_TIME_STEP,
                    "Start and end must be on a " + properties.slotMinutes() + "-minute step, e.g. 09:00 or 09:30.");
        }

        // 3. Can't start in the past. Starting exactly now is allowed (A32)
        if (start.isBefore(now)) {
            throw new ApiException(ErrorCode.BOOKING_IN_PAST, "The start time is in the past.");
        }

        // 4. Not too far ahead, counted by calendar date: today 22 Dec + 30 days = 21 Jan (A4)
        LocalDate lastBookableDay = now.toLocalDate().plusDays(properties.maxDaysAhead());
        if (start.toLocalDate().isAfter(lastBookableDay)) {
            throw new ApiException(ErrorCode.BOOKING_TOO_FAR_AHEAD,
                    "Rooms can be booked up to " + properties.maxDaysAhead() + " days ahead (until "
                            + lastBookableDay + ").");
        }

        // 5. Inside office hours: an open day, one day only, between open and close time
        if (!isInsideOfficeHours(start, end)) {
            throw new ApiException(ErrorCode.OUTSIDE_OFFICE_HOURS,
                    "Rooms can be booked on open days between " + properties.openTime() + " and "
                            + properties.closeTime() + ", within one day.");
        }

        // 6. BOOKING_TOO_LONG: YOUR PIECE. Refuse bookings longer than properties.maxDuration().
        //    Test first: add case 11 to refusedCases() in BookingPolicyTest.

        // 7. Enough seats for everyone
        if (attendees > roomCapacity) {
            throw new ApiException(ErrorCode.OVER_CAPACITY,
                    attendees + " people don't fit in a room with " + roomCapacity + " seats.");
        }
    }

    /** Open day, same date for start and end, start >= open time, end <= close time. */
    private boolean isInsideOfficeHours(ZonedDateTime start, ZonedDateTime end) {
        return properties.openDays().contains(start.getDayOfWeek())
                && start.toLocalDate().equals(end.toLocalDate())
                && !start.toLocalTime().isBefore(properties.openTime())
                && !end.toLocalTime().isAfter(properties.closeTime());
    }

    /** True for times like 09:00:00 or 09:30:00 when slotMinutes is 30. */
    private boolean isOnSlot(ZonedDateTime time) {
        int minuteOfDay = time.getHour() * 60 + time.getMinute();
        return minuteOfDay % properties.slotMinutes() == 0
                && time.getSecond() == 0
                && time.getNano() == 0;
    }
}
