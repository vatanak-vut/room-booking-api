package com.scholarar.roombooking.notification;

import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;

// One place for dates and times, so every Telegram message looks the same (A55)
final class MessageTime {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private MessageTime() {
    }

    static String date(TemporalAccessor day) {
        return DATE.format(day);
    }

    static String timeRange(TemporalAccessor start, TemporalAccessor end) {
        return TIME.format(start) + " – " + TIME.format(end);
    }
}
