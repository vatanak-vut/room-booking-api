package com.scholarar.roombooking.notification;

import static com.scholarar.roombooking.notification.TelegramHtml.bold;
import static com.scholarar.roombooking.notification.TelegramHtml.safe;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.scholarar.roombooking.booking.dto.DayScheduleResponse;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.RoomSchedule;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.ScheduleBooking;

// Builds the morning post (A57)
@Component
public class ScheduleMessageFormatter {

    // Telegram refuses longer messages
    private static final int MAX_LENGTH = 4096;
    private static final String BLANK_LINE = "\n\n";

    // Usually one message; more only when the text is too long
    public List<String> format(DayScheduleResponse schedule) {
        List<String> messages = new ArrayList<>();
        StringBuilder current = new StringBuilder(title(schedule));
        for (RoomSchedule room : schedule.rooms()) {
            String text = roomText(room);
            if (current.length() + BLANK_LINE.length() + text.length() > MAX_LENGTH) {
                messages.add(current.toString());
                current = new StringBuilder(text);
            } else {
                current.append(BLANK_LINE).append(text);
            }
        }
        messages.add(current.toString());
        return messages;
    }

    private static String title(DayScheduleResponse schedule) {
        LocalTime open = LocalTime.parse(schedule.officeHours().open());
        LocalTime close = LocalTime.parse(schedule.officeHours().close());
        return "📅 " + bold("Today's rooms") + "\n"
                + MessageTime.date(schedule.date()) + "\n"
                + MessageTime.timeRange(open, close);
    }

    private static String roomText(RoomSchedule room) {
        String bookings = room.bookings().isEmpty()
                ? "🟢 Free all day"
                : room.bookings().stream()
                        .map(ScheduleMessageFormatter::bookingLine)
                        .collect(Collectors.joining("\n"));
        return safe(room.name()) + "\n" + bookings;
    }

    // ScheduleService already changed the times to Phnom Penh time
    private static String bookingLine(ScheduleBooking booking) {
        String bookedFor = booking.bookedFor() == null ? "" : ", for " + booking.bookedFor();
        return MessageTime.timeRange(booking.startAt(), booking.endAt()) + "  "
                + safe(booking.purpose() + " (" + booking.bookedBy().fullName() + bookedFor + ")");
    }
}
