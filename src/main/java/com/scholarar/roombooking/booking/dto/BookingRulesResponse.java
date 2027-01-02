package com.scholarar.roombooking.booking.dto;

import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

import com.scholarar.roombooking.booking.dto.DayScheduleResponse.OfficeHours;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.booking.policy.Holiday;

public record BookingRulesResponse(int stepMinutes, long maxMinutes, int maxDaysAhead, List<Holiday> holidays,
                                   String zone, Set<DayOfWeek> openDays, OfficeHours officeHours, String location) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public static BookingRulesResponse from(BookingProperties properties, String location) {
        return new BookingRulesResponse(properties.slotMinutes(), properties.maxDuration().toMinutes(),
                properties.maxDaysAhead(), properties.holidays(), properties.zone().getId(), properties.openDays(),
                new OfficeHours(TIME.format(properties.openTime()), TIME.format(properties.closeTime())), location);
    }
}
