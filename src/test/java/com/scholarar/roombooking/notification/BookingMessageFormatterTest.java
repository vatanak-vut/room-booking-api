package com.scholarar.roombooking.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Locale;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.scholarar.roombooking.booking.BookingChangedEvent;
import com.scholarar.roombooking.booking.BookingChangedEvent.Details;
import com.scholarar.roombooking.booking.BookingChangedEvent.Type;

// Message formats: A55.
class BookingMessageFormatterTest {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");
    private static final Locale ORIGINAL_LOCALE = Locale.getDefault();

    private final BookingMessageFormatter formatter = new BookingMessageFormatter(Clock.system(PHNOM_PENH));

    // Set before the formatter class loads, or M4 could pass by luck on an English computer
    @BeforeAll
    static void useFrenchComputer() {
        Locale.setDefault(Locale.FRANCE);
    }

    @AfterAll
    static void restoreLocale() {
        Locale.setDefault(ORIGINAL_LOCALE);
    }

    @Test
    @DisplayName("M1. New booking for someone else -> full message")
    void createdForSomeoneElse() {
        String message = formatter.format(created(at(9, 0), at(10, 0), "Mr. Sok"));

        assertThat(message).isEqualTo("""
                ✅ New booking
                Meeting Room A · Mon 28 Dec, 09:00–10:00
                Purpose: Student consultation
                Booked by: Dana (for Mr. Sok)""");
    }

    @Test
    @DisplayName("M2. New booking, bookedFor empty -> no brackets")
    void createdForSelf() {
        String message = formatter.format(created(at(9, 0), at(10, 0), null));

        assertThat(message).endsWith("Booked by: Dana");
    }

    @Test
    @DisplayName("M3. Times in UTC -> shown in Phnom Penh time")
    void utcTimes() {
        OffsetDateTime startUtc = at(9, 0).withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime endUtc = at(10, 0).withOffsetSameInstant(ZoneOffset.UTC);

        String message = formatter.format(created(startUtc, endUtc, null));

        assertThat(message).contains("09:00–10:00");
    }

    @Test
    @DisplayName("M4. Computer language is not English -> date still in English")
    void englishDates() {
        String message = formatter.format(created(at(9, 0), at(10, 0), null));

        assertThat(message).contains("Mon 28 Dec");
    }

    @Test
    @DisplayName("M5. Only the time changed -> only a Time line")
    void timeChanged() {
        String message = formatter.format(updated(
                details("Meeting Room A", at(9, 0), at(10, 0)),
                details("Meeting Room A", at(10, 0), at(11, 0))));

        assertThat(message).isEqualTo("""
                ✏️ Booking changed (by Dana)
                Meeting Room A · Mon 28 Dec
                Time: 09:00–10:00 → 10:00–11:00""");
    }

    @Test
    @DisplayName("M6. Moved to another day -> new date on top, only a Date line")
    void dateChanged() {
        String message = formatter.format(updated(
                details("Meeting Room A", at(9, 0), at(10, 0)),
                details("Meeting Room A", at(9, 0).plusDays(1), at(10, 0).plusDays(1))));

        assertThat(message).isEqualTo("""
                ✏️ Booking changed (by Dana)
                Meeting Room A · Tue 29 Dec, 09:00–10:00
                Date: Mon 28 Dec → Tue 29 Dec""");
    }

    @Test
    @DisplayName("M7. Room changed -> new room on top, only a Room line")
    void roomChanged() {
        String message = formatter.format(updated(
                details("Meeting Room A", at(9, 0), at(10, 0)),
                details("Meeting Room B", at(9, 0), at(10, 0))));

        assertThat(message).isEqualTo("""
                ✏️ Booking changed (by Dana)
                Meeting Room B · Mon 28 Dec, 09:00–10:00
                Room: Meeting Room A → Meeting Room B""");
    }

    @Test
    @DisplayName("M8. Purpose, people and booked for changed -> one line each, empty shows as -")
    void otherDetailsChanged() {
        String message = formatter.format(updated(
                new Details("Meeting Room A", at(9, 0), at(10, 0), "Student consultation", 5, "Dana", null),
                new Details("Meeting Room A", at(9, 0), at(10, 0), "Staff meeting", 8, "Dana", "Mr. Sok")));

        assertThat(message).isEqualTo("""
                ✏️ Booking changed (by Dana)
                Meeting Room A · Mon 28 Dec, 09:00–10:00
                Purpose: Student consultation → Staff meeting
                People: 5 → 8
                Booked for: - → Mr. Sok""");
    }

    @Test
    @DisplayName("M9. Cancelled with a reason -> full message")
    void cancelledWithReason() {
        String message = formatter.format(cancelled("Room needed for an exam"));

        assertThat(message).isEqualTo("""
                ❌ Booking cancelled (by Admin)
                Meeting Room A · Mon 28 Dec, 10:00–11:00
                Reason: Room needed for an exam""");
    }

    @Test
    @DisplayName("M10. Cancelled without a reason -> no Reason line")
    void cancelledWithoutReason() {
        String message = formatter.format(cancelled(null));

        assertThat(message).isEqualTo("""
                ❌ Booking cancelled (by Admin)
                Meeting Room A · Mon 28 Dec, 10:00–11:00""");
    }

    private static BookingChangedEvent updated(Details before, Details after) {
        return new BookingChangedEvent(Type.UPDATED, before, after, "Dana", null);
    }

    private static BookingChangedEvent cancelled(String reason) {
        Details details = details("Meeting Room A", at(10, 0), at(11, 0));
        return new BookingChangedEvent(Type.CANCELLED, null, details, "Admin", reason);
    }

    private static Details details(String roomName, OffsetDateTime startAt, OffsetDateTime endAt) {
        return new Details(roomName, startAt, endAt, "Student consultation", 5, "Dana", null);
    }

    private static BookingChangedEvent created(OffsetDateTime startAt, OffsetDateTime endAt, String bookedFor) {
        Details details = new Details("Meeting Room A", startAt, endAt, "Student consultation", 5, "Dana", bookedFor);
        return new BookingChangedEvent(Type.CREATED, null, details, "Dana", null);
    }

    // Mon 28 Dec 2026, Phnom Penh time
    private static OffsetDateTime at(int hour, int minute) {
        return ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }
}
