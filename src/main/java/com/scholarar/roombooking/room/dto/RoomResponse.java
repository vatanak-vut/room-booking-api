package com.scholarar.roombooking.room.dto;

import com.scholarar.roombooking.room.Room;

public record RoomResponse(
        Long id,
        String name,
        String location,
        int capacity,
        String equipment,
        boolean active,
        long version) {

    public static RoomResponse from(Room room) {
        return new RoomResponse(room.getId(), room.getName(), room.getLocation(), room.getCapacity(),
                room.getEquipment(), room.isActive(), room.getVersion());
    }
}
