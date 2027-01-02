package com.scholarar.roombooking.booking.policy;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

// Checked in A31 order; the first failed rule is thrown.
@Component
public class BookingPolicy {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH);

    private final BookingProperties properties;
    private final Clock clock;

    public BookingPolicy(BookingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void check(OffsetDateTime startAt, OffsetDateTime endAt, int attendees, int roomCapacity) {
        checkTime(startAt, endAt);

        // 7. Enough seats for everyone
        if (attendees > roomCapacity) {
            throw new ApiException(ErrorCode.OVER_CAPACITY,
                    attendees + " people don't fit in a room with " + roomCapacity + " seats.");
        }
    }

    // Rules 1-6; the available rooms search uses them too (A37)
    public void checkTime(OffsetDateTime startAt, OffsetDateTime endAt) {
        // Work in Phnom Penh time, whatever offset the request used (A15)
        ZonedDateTime start = startAt.atZoneSameInstant(properties.zone());
        ZonedDateTime end = endAt.atZoneSameInstant(properties.zone());
        ZonedDateTime now = ZonedDateTime.now(clock).withZoneSameInstant(properties.zone());

        // 1. Also refuses zero-length bookings
        if (!end.isAfter(start)) {
            throw new ApiException(ErrorCode.INVALID_TIME_RANGE, "End time must be after start time.");
        }

        // 2. Both ends on a slot step, with no seconds
        if (!isOnSlot(start, properties.slotMinutes()) || !isOnSlot(end, properties.slotMinutes())) {
            throw new ApiException(ErrorCode.INVALID_TIME_STEP,
                    "Start and end must be on a " + properties.slotMinutes() + "-minute step, e.g. 09:00 or 09:15.");
        }

        // 3. The step that is running now is allowed: at 11:35, 11:30 is fine (A32)
        if (start.isBefore(currentStep(now, properties.slotMinutes()))) {
            throw new ApiException(ErrorCode.BOOKING_IN_PAST, "The start time is in the past.");
        }

        // 4. Counted by calendar date, not hours (A4)
        LocalDate lastBookableDay = now.toLocalDate().plusDays(properties.maxDaysAhead());
        if (start.toLocalDate().isAfter(lastBookableDay)) {
            throw new ApiException(ErrorCode.BOOKING_TOO_FAR_AHEAD,
                    "Rooms can be booked up to " + properties.maxDaysAhead() + " days ahead (until "
                            + lastBookableDay + ").");
        }

        // 5. A holiday has its own message, so people know why (A79)
        properties.holidayOn(start.toLocalDate()).ifPresent(holiday -> {
            throw new ApiException(ErrorCode.OUTSIDE_OFFICE_HOURS,
                    "Rooms are closed on " + DAY.format(holiday.date()) + ": " + holiday.name() + ".");
        });
        // Same date check stops bookings that run overnight
        if (!isInsideOfficeHours(start, end)) {
            throw new ApiException(ErrorCode.OUTSIDE_OFFICE_HOURS,
                    "Rooms can be booked on open days between " + TIME.format(properties.openTime()) + " and "
                            + TIME.format(properties.closeTime()) + ", within one day.");
        }

        // 6. Exactly the max length is allowed, so use > not >=
        if (Duration.between(start, end).compareTo(properties.maxDuration()) > 0) {
            throw new ApiException(ErrorCode.BOOKING_TOO_LONG,
                    "A booking can be at most " + properties.maxDuration().toMinutes() + " minutes.");
        }
    }

    // Booking lists (A51); exactly the max is allowed
    public void checkListRange(OffsetDateTime from, OffsetDateTime to) {
        if (!to.isAfter(from)) {
            throw new ApiException(ErrorCode.INVALID_TIME_RANGE, "'to' must be after 'from'.");
        }
        if (Duration.between(from, to).compareTo(Duration.ofDays(properties.maxListDays())) > 0) {
            throw new ApiException(ErrorCode.DATE_RANGE_TOO_LARGE,
                    "A booking list can cover at most " + properties.maxListDays() + " days.");
        }
    }

    private boolean isInsideOfficeHours(ZonedDateTime start, ZonedDateTime end) {
        return properties.isOpen(start.toLocalDate())
                && start.toLocalDate().equals(end.toLocalDate())
                && !start.toLocalTime().isBefore(properties.openTime())
                && !end.toLocalTime().isAfter(properties.closeTime());
    }

    // 11:35 -> 11:30, and exactly 11:30 stays 11:30; FreeTimes uses it too
    static ZonedDateTime currentStep(ZonedDateTime now, int slotMinutes) {
        int minuteOfDay = now.getHour() * 60 + now.getMinute();
        return now.truncatedTo(ChronoUnit.DAYS).plusMinutes(minuteOfDay / slotMinutes * slotMinutes);
    }

    // True for 09:00 or 09:15 when slotMinutes is 15; BookingAccess uses it too
    static boolean isOnSlot(ZonedDateTime time, int slotMinutes) {
        int minuteOfDay = time.getHour() * 60 + time.getMinute();
        return minuteOfDay % slotMinutes == 0
                && time.getSecond() == 0
                && time.getNano() == 0;
    }
}
