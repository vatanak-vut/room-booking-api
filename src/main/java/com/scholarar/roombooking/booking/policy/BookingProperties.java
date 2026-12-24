package com.scholarar.roombooking.booking.policy;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.format.annotation.DateTimeFormat;

// Values live in application.yml (booking.*), so limits change without code changes.
@ConfigurationProperties(prefix = "booking")
public record BookingProperties(
        ZoneId zone,
        Set<DayOfWeek> openDays,
        @DateTimeFormat(pattern = "HH:mm") LocalTime openTime,
        @DateTimeFormat(pattern = "HH:mm") LocalTime closeTime,
        int slotMinutes,
        Duration maxDuration,
        int maxDaysAhead,
        int maxListDays
) {
}
