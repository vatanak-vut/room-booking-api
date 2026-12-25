package com.scholarar.roombooking.notification;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.scholarar.roombooking.booking.BookingChangedEvent;
import com.scholarar.roombooking.booking.BookingChangedEvent.Details;

// Builds the Telegram text for a booking change (A55)
@Component
public class BookingMessageFormatter {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);

    private final ZoneId zone;

    public BookingMessageFormatter(Clock clock) {
        this.zone = clock.getZone();
    }

    public String format(BookingChangedEvent event) {
        return switch (event.type()) {
            case CREATED -> created(event.after());
            case UPDATED -> updated(event.before(), event.after(), event.changedBy());
            case CANCELLED -> cancelled(event.after(), event.changedBy(), event.reason());
        };
    }

    private String created(Details details) {
        return "✅ New booking\n"
                + roomAndDate(details) + ", " + timeRange(details) + "\n"
                + "Purpose: " + details.purpose() + "\n"
                + "Booked by: " + bookedBy(details);
    }

    private String updated(Details before, Details after, String changedBy) {
        String oldTime = timeRange(before);
        String newTime = timeRange(after);
        // A changed time gets its own line below, so don't show it twice
        String unchangedTime = oldTime.equals(newTime) ? ", " + newTime : "";

        return "✏️ Booking changed (by " + changedBy + ")\n"
                + roomAndDate(after) + unchangedTime
                + changeLine("Room", before.roomName(), after.roomName())
                + changeLine("Date", date(before), date(after))
                + changeLine("Time", oldTime, newTime)
                + changeLine("Purpose", before.purpose(), after.purpose())
                + changeLine("People", String.valueOf(before.attendees()), String.valueOf(after.attendees()))
                + changeLine("Booked for", dashIfEmpty(before.bookedFor()), dashIfEmpty(after.bookedFor()));
    }

    private String cancelled(Details details, String cancelledBy, String reason) {
        return "❌ Booking cancelled (by " + cancelledBy + ")\n"
                + roomAndDate(details) + ", " + timeRange(details)
                + (reason == null ? "" : "\nReason: " + reason);
    }

    private static String changeLine(String label, String before, String after) {
        return before.equals(after) ? "" : "\n" + label + ": " + before + " → " + after;
    }

    private String roomAndDate(Details details) {
        return details.roomName() + " · " + date(details);
    }

    private String date(Details details) {
        return format(details.startAt(), DATE);
    }

    private String timeRange(Details details) {
        return format(details.startAt(), TIME) + "–" + format(details.endAt(), TIME);
    }

    private String format(OffsetDateTime time, DateTimeFormatter formatter) {
        return formatter.format(time.atZoneSameInstant(zone));
    }

    private static String bookedBy(Details details) {
        return details.bookedFor() == null
                ? details.bookedBy()
                : details.bookedBy() + " (for " + details.bookedFor() + ")";
    }

    private static String dashIfEmpty(String text) {
        return text == null ? "-" : text;
    }
}
