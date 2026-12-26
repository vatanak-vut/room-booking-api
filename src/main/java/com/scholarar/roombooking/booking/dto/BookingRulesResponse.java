package com.scholarar.roombooking.booking.dto;

import com.scholarar.roombooking.booking.policy.BookingProperties;

public record BookingRulesResponse(int stepMinutes, long maxMinutes, int maxDaysAhead) {

    public static BookingRulesResponse from(BookingProperties properties) {
        return new BookingRulesResponse(properties.slotMinutes(), properties.maxDuration().toMinutes(),
                properties.maxDaysAhead());
    }
}
