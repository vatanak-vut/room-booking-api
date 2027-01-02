package com.scholarar.roombooking.booking.policy;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

// Case numbers match docs/booking-policy-tests.md.
class BookingPolicyTest {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    // Fixed "now" for every test: Tue 22 Dec 2026, 09:00 Phnom Penh.
    private static final Clock NOW = Clock.fixed(
            ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, PHNOM_PENH).toInstant(),
            PHNOM_PENH);

    // Same values as application.yml (A4).
    private final BookingProperties properties = new BookingProperties(
            PHNOM_PENH,
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY),
            LocalTime.of(8, 0),
            LocalTime.of(17, 0),
            15,
            Duration.ofHours(2),
            30,
            31,
            List.of());

    private final BookingPolicy policy = new BookingPolicy(properties, NOW);

    // ---------------------------------------------------------------- allowed

    // Columns: name, start, end, attendees, seats.
    static Stream<Arguments> allowedCases() {
        return Stream.of(
                Arguments.of("1. Mon 28 Dec 16:00-17:00, ends exactly at closing",
                        at(2026, 12, 28, 16, 0), at(2026, 12, 28, 17, 0), 5, 10),
                Arguments.of("2. Tue 29 Dec 16:00-16:30, 5 people in 5 seats",
                        at(2026, 12, 29, 16, 0), at(2026, 12, 29, 16, 30), 5, 5),
                Arguments.of("3. Mon 28 Dec 15:00-17:00, exactly 2 hours",
                        at(2026, 12, 28, 15, 0), at(2026, 12, 28, 17, 0), 5, 10),
                Arguments.of("4. Mon 28 Dec 08:00-09:00, starts exactly at opening",
                        at(2026, 12, 28, 8, 0), at(2026, 12, 28, 9, 0), 5, 10),
                Arguments.of("5. Thu 21 Jan 10:00-11:00, exactly 30 days ahead",
                        at(2027, 1, 21, 10, 0), at(2027, 1, 21, 11, 0), 5, 10),
                Arguments.of("15. Sat 26 Dec 10:00-11:00, Saturday is open",
                        at(2026, 12, 26, 10, 0), at(2026, 12, 26, 11, 0), 5, 10),
                Arguments.of("16. Tue 22 Dec 10:00-11:00, later today",
                        at(2026, 12, 22, 10, 0), at(2026, 12, 22, 11, 0), 5, 10),
                Arguments.of("17. Tue 22 Dec 09:00-10:00, starts exactly now (A32)",
                        at(2026, 12, 22, 9, 0), at(2026, 12, 22, 10, 0), 5, 10),
                Arguments.of("21. Thu 21 Jan 16:30-17:00, last slot on day 30",
                        at(2027, 1, 21, 16, 30), at(2027, 1, 21, 17, 0), 5, 10),
                Arguments.of("23. 02:00Z-03:00Z = 09:00-10:00 in Phnom Penh",
                        utc(2026, 12, 28, 2, 0), utc(2026, 12, 28, 3, 0), 5, 10),
                Arguments.of("25. Mon 28 Dec 10:00-10:15, a short scrum",
                        at(2026, 12, 28, 10, 0), at(2026, 12, 28, 10, 15), 5, 10),
                Arguments.of("26. Mon 28 Dec 10:15-10:45, starts and ends on a quarter",
                        at(2026, 12, 28, 10, 15), at(2026, 12, 28, 10, 45), 5, 10));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("allowedCases")
    void allowed(String name, OffsetDateTime start, OffsetDateTime end, int attendees, int seats) {
        assertDoesNotThrow(() -> policy.check(start, end, attendees, seats));
    }

    // ---------------------------------------------------------------- refused

    // Columns: name, start, end, attendees, seats, expected error code.
    static Stream<Arguments> refusedCases() {
        return Stream.of(
                // Rule 1: INVALID_TIME_RANGE
                Arguments.of("14. Mon 28 Dec 11:00-10:00, end before start",
                        at(2026, 12, 28, 11, 0), at(2026, 12, 28, 10, 0), 5, 10, ErrorCode.INVALID_TIME_RANGE),
                Arguments.of("20. Mon 28 Dec 11:00-11:00, zero length",
                        at(2026, 12, 28, 11, 0), at(2026, 12, 28, 11, 0), 5, 10, ErrorCode.INVALID_TIME_RANGE),

                // Rule 2: INVALID_TIME_STEP
                Arguments.of("10. Mon 28 Dec 10:10-11:00, start not on a step",
                        at(2026, 12, 28, 10, 10), at(2026, 12, 28, 11, 0), 5, 10, ErrorCode.INVALID_TIME_STEP),
                Arguments.of("19. Mon 28 Dec 10:00-10:50, end not on a step",
                        at(2026, 12, 28, 10, 0), at(2026, 12, 28, 10, 50), 5, 10, ErrorCode.INVALID_TIME_STEP),
                Arguments.of("24. Mon 28 Dec 10:00:30-11:00, seconds not 0",
                        at(2026, 12, 28, 10, 0).withSecond(30), at(2026, 12, 28, 11, 0), 5, 10, ErrorCode.INVALID_TIME_STEP),

                // Rule 3: BOOKING_IN_PAST
                Arguments.of("12. Mon 21 Dec 10:00-11:00, yesterday",
                        at(2026, 12, 21, 10, 0), at(2026, 12, 21, 11, 0), 5, 10, ErrorCode.BOOKING_IN_PAST),
                Arguments.of("18. Tue 22 Dec 08:30-09:30, already started",
                        at(2026, 12, 22, 8, 30), at(2026, 12, 22, 9, 30), 5, 10, ErrorCode.BOOKING_IN_PAST),

                // Rule 4: BOOKING_TOO_FAR_AHEAD
                Arguments.of("13. Fri 22 Jan 10:00-11:00, 31 days ahead",
                        at(2027, 1, 22, 10, 0), at(2027, 1, 22, 11, 0), 5, 10, ErrorCode.BOOKING_TOO_FAR_AHEAD),

                // Rule 5: OUTSIDE_OFFICE_HOURS
                Arguments.of("7. Wed 23 Dec 16:30-17:30, ends after closing",
                        at(2026, 12, 23, 16, 30), at(2026, 12, 23, 17, 30), 5, 10, ErrorCode.OUTSIDE_OFFICE_HOURS),
                Arguments.of("8. Thu 24 Dec 07:30-08:30, starts before opening",
                        at(2026, 12, 24, 7, 30), at(2026, 12, 24, 8, 30), 5, 10, ErrorCode.OUTSIDE_OFFICE_HOURS),
                Arguments.of("9. Sun 27 Dec 10:00-11:00, Sunday",
                        at(2026, 12, 27, 10, 0), at(2026, 12, 27, 11, 0), 5, 10, ErrorCode.OUTSIDE_OFFICE_HOURS),
                Arguments.of("22. Mon 28 Dec 16:00 - Tue 29 Dec 09:00, crosses days",
                        at(2026, 12, 28, 16, 0), at(2026, 12, 29, 9, 0), 5, 10, ErrorCode.OUTSIDE_OFFICE_HOURS),

                // Rule 6: BOOKING_TOO_LONG
                Arguments.of("11. Mon 28 Dec 10:00-12:30, 2.5 hours",
                        at(2026, 12, 28, 10, 0), at(2026, 12, 28, 12, 30), 5, 10, ErrorCode.BOOKING_TOO_LONG),

                // Rule 7: OVER_CAPACITY
                Arguments.of("6. Mon 28 Dec 16:00-17:00, 5 people but 4 seats",
                        at(2026, 12, 28, 16, 0), at(2026, 12, 28, 17, 0), 5, 4, ErrorCode.OVER_CAPACITY));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refusedCases")
    void refused(String name, OffsetDateTime start, OffsetDateTime end, int attendees, int seats,
                 ErrorCode expected) {
        ApiException error = assertThrows(ApiException.class,
                () -> policy.check(start, end, attendees, seats));

        assertEquals(expected, error.getCode());
    }

    // ---------------------------------------------------------------- list range (A51)

    @Test
    @DisplayName("L8. Range of exactly 31 days is allowed")
    void listRangeExactly31Days() {
        OffsetDateTime from = at(2026, 12, 1, 0, 0);

        assertDoesNotThrow(() -> policy.checkListRange(from, from.plusDays(31)));
    }

    // Columns: name, from, to, expected error code.
    static Stream<Arguments> refusedListRanges() {
        OffsetDateTime from = at(2026, 12, 1, 0, 0);
        return Stream.of(
                Arguments.of("L8. 31 days and 30 minutes", from, from.plusDays(31).plusMinutes(30),
                        ErrorCode.DATE_RANGE_TOO_LARGE),
                Arguments.of("L9. 'to' equal to 'from'", from, from, ErrorCode.INVALID_TIME_RANGE),
                Arguments.of("L9. 'to' before 'from'", from, from.minusHours(1), ErrorCode.INVALID_TIME_RANGE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refusedListRanges")
    void refusedListRange(String name, OffsetDateTime from, OffsetDateTime to, ErrorCode expected) {
        ApiException error = assertThrows(ApiException.class, () -> policy.checkListRange(from, to));

        assertEquals(expected, error.getCode());
    }

    // ---------------------------------------------------------------- the running step (A32)

    @Test
    @DisplayName("H1. At 11:35, book 11:30-12:30 -> allowed")
    void runningStepIsAllowed() {
        assertDoesNotThrow(() -> policyAt(11, 35).check(
                at(2026, 12, 22, 11, 30), at(2026, 12, 22, 12, 30), 5, 10));
    }

    @Test
    @DisplayName("H2. At 12:00 exactly, book 11:30 -> BOOKING_IN_PAST")
    void finishedStepIsPast() {
        ApiException error = assertThrows(ApiException.class, () -> policyAt(12, 0).check(
                at(2026, 12, 22, 11, 30), at(2026, 12, 22, 12, 30), 5, 10));

        assertEquals(ErrorCode.BOOKING_IN_PAST, error.getCode());
    }

    @Test
    @DisplayName("H3. At 11:35, book 11:00 -> BOOKING_IN_PAST")
    void earlierStepIsPast() {
        ApiException error = assertThrows(ApiException.class, () -> policyAt(11, 35).check(
                at(2026, 12, 22, 11, 0), at(2026, 12, 22, 12, 0), 5, 10));

        assertEquals(ErrorCode.BOOKING_IN_PAST, error.getCode());
    }

    @Test
    @DisplayName("H8. At 11:50, book 11:45 -> allowed")
    void runningQuarterIsAllowed() {
        assertDoesNotThrow(() -> policyAt(11, 50).check(
                at(2026, 12, 22, 11, 45), at(2026, 12, 22, 12, 0), 5, 10));
    }

    @Test
    @DisplayName("H9. At 11:50, book 11:30 -> BOOKING_IN_PAST")
    void finishedQuarterIsPast() {
        ApiException error = assertThrows(ApiException.class, () -> policyAt(11, 50).check(
                at(2026, 12, 22, 11, 30), at(2026, 12, 22, 12, 30), 5, 10));

        assertEquals(ErrorCode.BOOKING_IN_PAST, error.getCode());
    }

    // ---------------------------------------------------------------- holidays (A79)

    @Test
    @DisplayName("P1. Thu 7 Jan 10:00-11:00, a public holiday -> OUTSIDE_OFFICE_HOURS, and the message names it")
    void holidayIsClosed() {
        ApiException error = assertThrows(ApiException.class, () -> policyWithHoliday().check(
                at(2027, 1, 7, 10, 0), at(2027, 1, 7, 11, 0), 5, 10));

        assertEquals(ErrorCode.OUTSIDE_OFFICE_HOURS, error.getCode());
        assertEquals("Rooms are closed on Thursday 7 January: Victory over Genocide Day.", error.getMessage());
    }

    @Test
    @DisplayName("P2. Fri 8 Jan 10:00-11:00, the day after the holiday -> allowed")
    void dayAfterHolidayIsOpen() {
        assertDoesNotThrow(() -> policyWithHoliday().check(
                at(2027, 1, 8, 10, 0), at(2027, 1, 8, 11, 0), 5, 10));
    }

    // ---------------------------------------------------------------- helpers

    private static BookingPolicy policyWithHoliday() {
        return new BookingPolicy(new BookingProperties(PHNOM_PENH,
                EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), LocalTime.of(8, 0), LocalTime.of(17, 0),
                15, Duration.ofHours(2), 30, 31,
                List.of(new Holiday(LocalDate.of(2027, 1, 7), "Victory over Genocide Day"))), NOW);
    }

    private BookingPolicy policyAt(int hour, int minute) {
        return new BookingPolicy(properties, Clock.fixed(at(2026, 12, 22, hour, minute).toInstant(), PHNOM_PENH));
    }

    /** A time in Phnom Penh. Example: at(2026, 12, 28, 9, 30) = Mon 28 Dec 09:30. */
    private static OffsetDateTime at(int year, int month, int day, int hour, int minute) {
        return ZonedDateTime.of(year, month, day, hour, minute, 0, 0, PHNOM_PENH)
                .toOffsetDateTime();
    }

    /** A time in UTC, to prove the policy converts to Phnom Penh time first. */
    private static OffsetDateTime utc(int year, int month, int day, int hour, int minute) {
        return OffsetDateTime.of(year, month, day, hour, minute, 0, 0, ZoneOffset.UTC);
    }
}
