package com.scholarar.roombooking.booking.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// The next open day offered in the day view. Today is Mon 28 Dec 2026.
class BookingPropertiesTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 28);

    // Same values as application.yml (A4)
    private final BookingProperties properties = new BookingProperties(ZoneId.of("Asia/Phnom_Penh"),
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), LocalTime.of(8, 0), LocalTime.of(17, 0),
            30, Duration.ofHours(2), 30, 31);

    @Test
    @DisplayName("N1. Monday -> Tuesday")
    void nextDayIsOpen() {
        assertThat(nextOpenDay(MONDAY)).isEqualTo(MONDAY.plusDays(1));
    }

    @Test
    @DisplayName("N2. Saturday -> Monday, Sunday is skipped")
    void skipsClosedDay() {
        assertThat(nextOpenDay(LocalDate.of(2027, 1, 2))).isEqualTo(LocalDate.of(2027, 1, 4));
    }

    @Test
    @DisplayName("N3. Closed Sunday -> Monday")
    void fromClosedDay() {
        assertThat(nextOpenDay(LocalDate.of(2027, 1, 3))).isEqualTo(LocalDate.of(2027, 1, 4));
    }

    @Test
    @DisplayName("N4. A day in the past -> today, never an earlier day")
    void fromPastDay() {
        assertThat(nextOpenDay(LocalDate.of(2026, 12, 27))).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("N5. The last bookable day -> null, later days can't be booked yet")
    void afterLastBookableDay() {
        assertThat(nextOpenDay(LocalDate.of(2027, 1, 27))).isNull();
    }

    private LocalDate nextOpenDay(LocalDate shown) {
        return properties.nextOpenDay(shown, MONDAY);
    }
}
