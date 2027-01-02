package com.scholarar.roombooking.booking.dto;

import java.util.List;

import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.booking.policy.Holiday;

public record BookingRulesResponse(int stepMinutes, long maxMinutes, int maxDaysAhead, List<Holiday> holidays) {

    public static BookingRulesResponse from(BookingProperties properties) {
        return new BookingRulesResponse(properties.slotMinutes(), properties.maxDuration().toMinutes(),
                properties.maxDaysAhead(), properties.holidays());
    }
}
