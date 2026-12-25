package com.scholarar.roombooking.booking;

import java.time.OffsetDateTime;

// Plain values, not entities: the listener runs after the transaction has ended (A58)
public record BookingChangedEvent(Type type, Details before, Details after, String changedBy, String reason) {

    public enum Type {
        CREATED, UPDATED, CANCELLED
    }

    public record Details(String roomName, OffsetDateTime startAt, OffsetDateTime endAt, String purpose,
                          int attendees, String bookedBy, String bookedFor) {
    }
}
