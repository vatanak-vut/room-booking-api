package com.scholarar.roombooking.booking;

import java.time.OffsetDateTime;
import java.time.ZoneId;

// Plain values, not entities: the listener runs after the transaction has ended (A58)
public record BookingChangedEvent(Type type, Details before, Details after, String changedBy, String reason) {

    public enum Type {
        CREATED, UPDATED, CANCELLED
    }

    public record Details(String roomName, OffsetDateTime startAt, OffsetDateTime endAt, String purpose,
                          int attendees, String bookedBy, String bookedFor) {

        // Same zone for all times, so equals() can tell if an edit changed anything
        static Details from(Booking booking, ZoneId zone) {
            return new Details(booking.getRoom().getName(),
                    booking.getStartAt().atZoneSameInstant(zone).toOffsetDateTime(),
                    booking.getEndAt().atZoneSameInstant(zone).toOffsetDateTime(),
                    booking.getPurpose(), booking.getAttendees(),
                    booking.getBookedBy().getFullName(), booking.getBookedFor());
        }
    }
}
