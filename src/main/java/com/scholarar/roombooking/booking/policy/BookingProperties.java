package com.scholarar.roombooking.booking.policy;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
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
        int maxListDays,
        List<Holiday> holidays
) {

    public BookingProperties {
        holidays = holidays == null ? List.of() : List.copyOf(holidays);
    }

    public boolean isOpen(LocalDate day) {
        return openDays.contains(day.getDayOfWeek()) && holidayOn(day).isEmpty();
    }

    public Optional<Holiday> holidayOn(LocalDate day) {
        return holidays.stream().filter(holiday -> holiday.date().equals(day)).findFirst();
    }

    // Null when every later open day is still too far ahead to book
    public LocalDate nextOpenDay(LocalDate shown, LocalDate today) {
        LocalDate lastBookableDay = today.plusDays(maxDaysAhead);
        LocalDate day = shown.isBefore(today) ? today : shown.plusDays(1);
        while (!day.isAfter(lastBookableDay)) {
            if (isOpen(day)) {
                return day;
            }
            day = day.plusDays(1);
        }
        return null;
    }
}
