package com.scholarar.roombooking.booking.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// Shape only; the time and seat rules are in BookingPolicy (A28)
public record CreateBookingRequest(
        @NotNull Long roomId,
        @NotNull OffsetDateTime startAt,
        @NotNull OffsetDateTime endAt,
        @NotBlank @Size(max = 255) String purpose,
        @Positive int attendees,
        @Size(max = 150) String bookedFor) {
}
