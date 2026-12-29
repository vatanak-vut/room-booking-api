package com.scholarar.roombooking.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.scholarar.roombooking.booking.dto.BookingResponse.UserSummary;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.OfficeHours;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.RoomSchedule;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.ScheduleBooking;

// Morning post text: A57.
class ScheduleMessageFormatterTest {

    private static final Locale ORIGINAL_LOCALE = Locale.getDefault();

    private final ScheduleMessageFormatter formatter = new ScheduleMessageFormatter();

    // Set before the formatter class loads, or S3 could pass by luck on an English computer
    @BeforeAll
    static void useFrenchComputer() {
        Locale.setDefault(Locale.FRANCE);
    }

    @AfterAll
    static void restoreLocale() {
        Locale.setDefault(ORIGINAL_LOCALE);
    }

    @Test
    @DisplayName("S1. One room with bookings, one without -> full message")
    void fullMessage() {
        List<String> messages = formatter.format(schedule(
                room("Meeting Room A",
                        booking(9, 10, "Student consultation", null),
                        booking(14, 15, "Staff meeting", "Mr. Sok")),
                room("Meeting Room B")));

        assertThat(messages).containsExactly("""
                📅 <b>Today's rooms</b>
                Monday, 28 December 2026
                8:00 AM – 5:00 PM

                Meeting Room A
                9:00 AM – 10:00 AM  Student consultation (Dana)
                2:00 PM – 3:00 PM  Staff meeting (Dana, for Mr. Sok)

                Meeting Room B
                🟢 Free all day""");
    }

    @Test
    @DisplayName("S10. <, > or & in a room name, purpose or name -> made safe for Telegram")
    void specialCharacters() {
        List<String> messages = formatter.format(schedule(room("R&D", booking(9, 10, "Budget <draft>", "A & B"))));

        assertThat(messages.getFirst()).endsWith(
                "\nR&amp;D\n9:00 AM – 10:00 AM  Budget &lt;draft&gt; (Dana, for A &amp; B)");
    }

    @Test
    @DisplayName("S2. Booked for someone else -> both names")
    void bookedForSomeoneElse() {
        List<String> messages = formatter.format(schedule(
                room("Meeting Room A", booking(9, 10, "Interview", "Mr. Sok"))));

        assertThat(messages.getFirst()).endsWith("Interview (Dana, for Mr. Sok)");
    }

    @Test
    @DisplayName("S3. Computer language is not English -> date still in English")
    void englishDate() {
        assertThat(formatter.format(schedule(room("Meeting Room A"))).getFirst()).contains("Monday, 28 December 2026");
    }

    @Test
    @DisplayName("S9. Over 4,096 characters -> split between rooms, nothing lost")
    void longMessageIsSplit() {
        ScheduleBooking longBooking = booking(9, 10, "x".repeat(200), null);
        RoomSchedule[] rooms = IntStream.rangeClosed(1, 10)
                .mapToObj(i -> new RoomSchedule((long) i, "Room " + i, 10,
                        Collections.nCopies(9, longBooking), List.of()))
                .toArray(RoomSchedule[]::new);

        List<String> messages = formatter.format(schedule(rooms));

        assertThat(messages).hasSizeGreaterThan(1).allSatisfy(text -> assertThat(text).hasSizeLessThanOrEqualTo(4096));
        assertThat(messages.stream().skip(1)).allSatisfy(text -> assertThat(text).startsWith("Room "));
        String everything = String.join("\n\n", messages);
        assertThat(everything.lines().filter(line -> line.startsWith("Room ")))
                .containsExactlyElementsOf(IntStream.rangeClosed(1, 10).mapToObj(i -> "Room " + i).toList());
        assertThat(everything.lines().filter(line -> line.startsWith("9:00 AM"))).hasSize(90);
    }

    private static DayScheduleResponse schedule(RoomSchedule... rooms) {
        LocalDate monday = LocalDate.of(2026, 12, 28);
        return new DayScheduleResponse(monday, monday, monday.plusDays(1),
                new OfficeHours("08:00", "17:00"), List.of(rooms));
    }

    private static RoomSchedule room(String name, ScheduleBooking... bookings) {
        return new RoomSchedule(1L, name, 10, List.of(bookings), List.of());
    }

    private static ScheduleBooking booking(int startHour, int endHour, String purpose, String bookedFor) {
        return new ScheduleBooking(1L, at(startHour), at(endHour), purpose, bookedFor, new UserSummary(1L, "Dana"));
    }

    private static OffsetDateTime at(int hour) {
        return OffsetDateTime.of(2026, 12, 28, hour, 0, 0, 0, ZoneOffset.ofHours(7));
    }
}
