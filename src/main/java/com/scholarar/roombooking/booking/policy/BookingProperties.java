package com.scholarar.roombooking.booking.policy;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Booking rules that may change (A4). Values come from the "booking:" section of
 * application.yml, so changing a limit never needs a code change.
 */
@ConfigurationProperties(prefix = "booking")
public record BookingProperties(
        ZoneId zone,                                              // Asia/Phnom_Penh (A15)
        Set<DayOfWeek> openDays,                                  // MONDAY..SATURDAY
        @DateTimeFormat(pattern = "HH:mm") LocalTime openTime,    // 08:00
        @DateTimeFormat(pattern = "HH:mm") LocalTime closeTime,   // 17:00
        int slotMinutes,                                          // 30
        Duration maxDuration,                                     // 2h
        int maxDaysAhead                                          // 30, by calendar date
) {
}
