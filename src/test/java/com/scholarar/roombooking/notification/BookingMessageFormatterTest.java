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
                ✅ <b>New booking</b>

                Meeting Room A
                Mon 28 Dec, 09:00–10:00

                <blockquote>Student consultation</blockquote>

                Booked by <b>Dana</b>, for <b>Mr. Sok</b>""");
    }

    @Test
    @DisplayName("M2. New booking, bookedFor empty -> only the booker")
    void createdForSelf() {
        String message = formatter.format(created(at(9, 0), at(10, 0), null));

        assertThat(message).endsWith("\nBooked by <b>Dana</b>");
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
                ✏️ <b>Booking changed</b>

                Meeting Room A
                Mon 28 Dec

                Time: <s>09:00–10:00</s> → 10:00–11:00

                Changed by <b>Dana</b>""");
    }

    @Test
    @DisplayName("M6. Moved to another day -> new date on top, only a Date line")
    void dateChanged() {
        String message = formatter.format(updated(
                details("Meeting Room A", at(9, 0), at(10, 0)),
                details("Meeting Room A", at(9, 0).plusDays(1), at(10, 0).plusDays(1))));

        assertThat(message).isEqualTo("""
                ✏️ <b>Booking changed</b>

                Meeting Room A
                Tue 29 Dec, 09:00–10:00

                Date: <s>Mon 28 Dec</s> → Tue 29 Dec

                Changed by <b>Dana</b>""");
    }

    @Test
    @DisplayName("M7. Room changed -> new room on top, only a Room line")
    void roomChanged() {
        String message = formatter.format(updated(
                details("Meeting Room A", at(9, 0), at(10, 0)),
                details("Meeting Room B", at(9, 0), at(10, 0))));

        assertThat(message).isEqualTo("""
                ✏️ <b>Booking changed</b>

                Meeting Room B
                Mon 28 Dec, 09:00–10:00

                Room: <s>Meeting Room A</s> → Meeting Room B

                Changed by <b>Dana</b>""");
    }

    @Test
    @DisplayName("M8. Purpose, people and booked for changed -> one line each, empty shows as -, not crossed out")
    void otherDetailsChanged() {
        String message = formatter.format(updated(
                new Details("Meeting Room A", at(9, 0), at(10, 0), "Student consultation", 5, "Dana", null),
                new Details("Meeting Room A", at(9, 0), at(10, 0), "Staff meeting", 8, "Dana", "Mr. Sok")));

        assertThat(message).isEqualTo("""
                ✏️ <b>Booking changed</b>

                Meeting Room A
                Mon 28 Dec, 09:00–10:00

                Purpose: <s>Student consultation</s> → Staff meeting
                People: <s>5</s> → 8
                Booked for: - → <b>Mr. Sok</b>

                Changed by <b>Dana</b>""");
    }

    @Test
    @DisplayName("M9. Cancelled with a reason -> full message")
    void cancelledWithReason() {
        String message = formatter.format(cancelled("Room needed for an exam"));

        assertThat(message).isEqualTo("""
                ❌ <b>Booking cancelled</b>

                Meeting Room A
                <s>Mon 28 Dec, 10:00–11:00</s>

                Reason: Room needed for an exam
                Cancelled by <b>Admin</b>""");
    }

    @Test
    @DisplayName("M10. Cancelled without a reason -> no Reason line")
    void cancelledWithoutReason() {
        String message = formatter.format(cancelled(null));

        assertThat(message).isEqualTo("""
                ❌ <b>Booking cancelled</b>

                Meeting Room A
                <s>Mon 28 Dec, 10:00–11:00</s>

                Cancelled by <b>Admin</b>""");
    }

    @Test
    @DisplayName("M11. <, > or & in what people typed -> made safe for Telegram")
    void specialCharacters() {
        Details details = new Details("R&D <1>", at(9, 0), at(10, 0), "Q&A <new staff>", 5, "Dana <IT>", "A & B");

        String created = formatter.format(new BookingChangedEvent(Type.CREATED, null, details, "Dana <IT>", null));
        String cancelled = formatter.format(
                new BookingChangedEvent(Type.CANCELLED, null, details, "Admin & co", "Exam > meeting"));

        assertThat(created).contains("\nR&amp;D &lt;1&gt;\n", "<blockquote>Q&amp;A &lt;new staff&gt;</blockquote>",
                "Booked by <b>Dana &lt;IT&gt;</b>, for <b>A &amp; B</b>");
        assertThat(cancelled).contains("Reason: Exam &gt; meeting\n", "Cancelled by <b>Admin &amp; co</b>");
    }

    @Test
    @DisplayName("M12. <, > or & in a changed purpose -> both sides made safe")
    void specialCharactersInAChange() {
        String message = formatter.format(updated(
                new Details("Meeting Room A", at(9, 0), at(10, 0), "Q&A", 5, "Dana", null),
                new Details("Meeting Room A", at(9, 0), at(10, 0), "Budget <draft>", 5, "Dana", null)));

        assertThat(message).contains("Purpose: <s>Q&amp;A</s> → Budget &lt;draft&gt;");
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
