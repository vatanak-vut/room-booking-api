package com.scholarar.roombooking.booking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// When the reason is required is decided in BookingAccess (A25, A50)
public record CancelBookingRequest(
        @Size(max = 255) String reason,
        @NotNull Long version) {
}
