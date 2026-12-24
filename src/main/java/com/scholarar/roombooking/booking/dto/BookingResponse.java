package com.scholarar.roombooking.booking.dto;

import java.time.OffsetDateTime;
import java.time.ZoneId;

import com.scholarar.roombooking.booking.Booking;
import com.scholarar.roombooking.booking.BookingStatus;

public record BookingResponse(
        Long id,
        RoomSummary room,
        OffsetDateTime startAt,
        OffsetDateTime endAt,
        String purpose,
        int attendees,
        String bookedFor,
        UserSummary bookedBy,
        BookingStatus status,
        long version) {

    public record RoomSummary(Long id, String name) {
    }

    public record UserSummary(Long id, String fullName) {
    }

    // Times always go out in Phnom Penh time, whatever offset came in (A15)
    public static BookingResponse from(Booking booking, ZoneId zone) {
        return new BookingResponse(
                booking.getId(),
                new RoomSummary(booking.getRoom().getId(), booking.getRoom().getName()),
                booking.getStartAt().atZoneSameInstant(zone).toOffsetDateTime(),
                booking.getEndAt().atZoneSameInstant(zone).toOffsetDateTime(),
                booking.getPurpose(),
                booking.getAttendees(),
                booking.getBookedFor(),
                new UserSummary(booking.getBookedBy().getId(), booking.getBookedBy().getFullName()),
                booking.getStatus(),
                booking.getVersion());
    }
}
