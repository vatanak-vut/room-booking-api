package com.scholarar.roombooking.room.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// version: the room version the client last saw (A16)
public record UpdateRoomRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 150) String location,
        @Positive int capacity,
        String equipment,
        @NotNull Long version) {
}
