package com.scholarar.roombooking.booking.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// Free times in the day view (A61).
class FreeTimesTest {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 28);
    private static final LocalDate TUESDAY = MONDAY.plusDays(1);

    // Same values as application.yml (A4)
    private final BookingProperties properties = new BookingProperties(PHNOM_PENH,
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), LocalTime.of(8, 0), LocalTime.of(17, 0),
            15, Duration.ofHours(2), 30, 31,
            List.of(new Holiday(LocalDate.of(2027, 1, 7), "Victory over Genocide Day")));

    @Test
    @DisplayName("F1. No bookings -> free all day")
    void noBookings() {
        assertThat(tuesday()).containsExactly(range(TUESDAY, "08:00", "17:00"));
    }

    @Test
    @DisplayName("F2. Booked 09:00-10:00 -> free before and after")
    void oneBooking() {
        assertThat(tuesday(range(TUESDAY, "09:00", "10:00")))
                .containsExactly(range(TUESDAY, "08:00", "09:00"), range(TUESDAY, "10:00", "17:00"));
    }

    @Test
    @DisplayName("F3. Two bookings back to back -> no free time between them")
    void backToBack() {
        assertThat(tuesday(range(TUESDAY, "09:00", "10:00"), range(TUESDAY, "10:00", "11:30")))
                .containsExactly(range(TUESDAY, "08:00", "09:00"), range(TUESDAY, "11:30", "17:00"));
    }

    @Test
    @DisplayName("F4. Booked at opening and at closing -> no empty free time at the edges")
    void bookedAtTheEdges() {
        assertThat(tuesday(range(TUESDAY, "08:00", "09:00"), range(TUESDAY, "16:00", "17:00")))
                .containsExactly(range(TUESDAY, "09:00", "16:00"));
    }

    @Test
    @DisplayName("F5, H4. Today at 11:35 -> free from 11:30; at exactly 10:00 -> free from 10:00 (A32)")
    void todayStartsAtTheRunningStep() {
        assertThat(at("11:35").find(MONDAY, List.of())).containsExactly(range(MONDAY, "11:30", "17:00"));
        assertThat(at("10:00").find(MONDAY, List.of())).containsExactly(range(MONDAY, "10:00", "17:00"));
    }

    @Test
    @DisplayName("F5b. Today at 10:10, booked 09:30-11:00 -> free from 11:00")
    void todayWithARunningBooking() {
        assertThat(at("10:10").find(MONDAY, List.of(range(MONDAY, "09:30", "11:00"))))
                .containsExactly(range(MONDAY, "11:00", "17:00"));
    }

    @Test
    @DisplayName("F6, H5. A past day, or today after closing -> nothing free; at 16:45 the last step is still free")
    void past() {
        assertThat(at("10:00").find(MONDAY.minusDays(2), List.of())).isEmpty();
        assertThat(at("16:45").find(MONDAY, List.of())).containsExactly(range(MONDAY, "16:45", "17:00"));
        assertThat(at("17:00").find(MONDAY, List.of())).isEmpty();
    }

    @Test
    @DisplayName("F7. Closed day -> nothing free")
    void closedDay() {
        assertThat(at("10:00").find(LocalDate.of(2027, 1, 3), List.of())).isEmpty();
    }

    @Test
    @DisplayName("F10. Public holiday -> nothing free (A79)")
    void holiday() {
        assertThat(at("10:00").find(LocalDate.of(2027, 1, 7), List.of())).isEmpty();
    }

    @Test
    @DisplayName("F8. Day 30 is free, day 31 is too far ahead -> nothing free (A4)")
    void tooFarAhead() {
        assertThat(at("10:00").find(MONDAY.plusDays(30), List.of())).hasSize(1);
        assertThat(at("10:00").find(MONDAY.plusDays(31), List.of())).isEmpty();
    }

    // "Now" is Monday 10:00, so all of Tuesday is still ahead
    private List<TimeRange> tuesday(TimeRange... booked) {
        return at("10:00").find(TUESDAY, List.of(booked));
    }

    private FreeTimes at(String mondayTime) {
        Clock clock = Clock.fixed(MONDAY.atTime(LocalTime.parse(mondayTime)).atZone(PHNOM_PENH).toInstant(), PHNOM_PENH);
        return new FreeTimes(properties, clock);
    }

    private static TimeRange range(LocalDate day, String start, String end) {
        return new TimeRange(day.atTime(LocalTime.parse(start)).atZone(PHNOM_PENH).toOffsetDateTime(),
                day.atTime(LocalTime.parse(end)).atZone(PHNOM_PENH).toOffsetDateTime());
    }
}
