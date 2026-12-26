package com.scholarar.roombooking.notification;

import static com.scholarar.roombooking.notification.TelegramHtml.bold;
import static com.scholarar.roombooking.notification.TelegramHtml.crossedOut;
import static com.scholarar.roombooking.notification.TelegramHtml.quote;
import static com.scholarar.roombooking.notification.TelegramHtml.safe;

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

    private static final String EMPTY = "-";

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
        return "✅ " + bold("New booking") + "\n\n"
                + safe(details.roomName()) + "\n"
                + date(details) + ", " + timeRange(details) + "\n\n"
                + quote(details.purpose()) + "\n\n"
                + "Booked by " + bookedBy(details);
    }

    private String updated(Details before, Details after, String changedBy) {
        String oldTime = timeRange(before);
        String newTime = timeRange(after);
        // A changed time gets its own line below, so don't show it twice
        String unchangedTime = oldTime.equals(newTime) ? ", " + newTime : "";

        return "✏️ " + bold("Booking changed") + "\n\n"
                + safe(after.roomName()) + "\n"
                + date(after) + unchangedTime + "\n\n"
                + changeLine("Room", safe(before.roomName()), safe(after.roomName()))
                + changeLine("Date", date(before), date(after))
                + changeLine("Time", oldTime, newTime)
                + changeLine("Purpose", safe(before.purpose()), safe(after.purpose()))
                + changeLine("People", String.valueOf(before.attendees()), String.valueOf(after.attendees()))
                + changeLine("Booked for", nameOrDash(before.bookedFor()), nameOrDash(after.bookedFor()))
                + "\nChanged by " + bold(changedBy);
    }

    private String cancelled(Details details, String cancelledBy, String reason) {
        return "❌ " + bold("Booking cancelled") + "\n\n"
                + safe(details.roomName()) + "\n"
                + crossedOut(date(details) + ", " + timeRange(details)) + "\n\n"
                + (reason == null ? "" : "Reason: " + safe(reason) + "\n")
                + "Cancelled by " + bold(cancelledBy);
    }

    private static String changeLine(String label, String before, String after) {
        if (before.equals(after)) {
            return "";
        }
        String old = before.equals(EMPTY) ? EMPTY : crossedOut(before);
        return label + ": " + old + " → " + after + "\n";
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
                ? bold(details.bookedBy())
                : bold(details.bookedBy()) + ", for " + bold(details.bookedFor());
    }

    private static String nameOrDash(String name) {
        return name == null ? EMPTY : bold(name);
    }
}
