package com.scholarar.roombooking.booking.policy;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

// Finds the times of one room that can still be booked (A61)
@Component
public class FreeTimes {

    private final BookingProperties properties;
    private final Clock clock;

    public FreeTimes(BookingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    // "booked" must be sorted by start time
    public List<TimeRange> find(LocalDate day, List<TimeRange> booked) {
        LocalDate lastDay = LocalDate.now(clock).plusDays(properties.maxDaysAhead());
        if (!properties.openDays().contains(day.getDayOfWeek()) || day.isAfter(lastDay)) {
            return List.of();
        }
        ZoneId zone = clock.getZone();
        OffsetDateTime close = day.atTime(properties.closeTime()).atZone(zone).toOffsetDateTime();
        OffsetDateTime freeFrom = later(day.atTime(properties.openTime()).atZone(zone).toOffsetDateTime(),
                nextStep(day, zone));

        List<TimeRange> free = new ArrayList<>();
        for (TimeRange booking : booked) {
            addIfNotEmpty(free, freeFrom, booking.startAt());
            freeFrom = later(freeFrom, booking.endAt());
        }
        addIfNotEmpty(free, freeFrom, close);
        return free;
    }

    // First step that has not started yet, e.g. 10:10 -> 10:30, and exactly 10:00 stays 10:00 (A32)
    private OffsetDateTime nextStep(LocalDate day, ZoneId zone) {
        OffsetDateTime midnight = day.atStartOfDay(zone).toOffsetDateTime();
        long step = Duration.ofMinutes(properties.slotMinutes()).toMillis();
        long sinceMidnight = Duration.between(midnight, OffsetDateTime.now(clock)).toMillis();
        return midnight.plus(Duration.ofMillis(Math.ceilDiv(sinceMidnight, step) * step));
    }

    private static void addIfNotEmpty(List<TimeRange> free, OffsetDateTime start, OffsetDateTime end) {
        if (start.isBefore(end)) {
            free.add(new TimeRange(start, end));
        }
    }

    private static OffsetDateTime later(OffsetDateTime a, OffsetDateTime b) {
        return a.isAfter(b) ? a : b;
    }
}
