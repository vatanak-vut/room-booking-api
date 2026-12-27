package com.scholarar.roombooking.booking.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import com.scholarar.roombooking.booking.Booking;
import com.scholarar.roombooking.booking.dto.BookingResponse.UserSummary;
import com.scholarar.roombooking.booking.policy.TimeRange;
import com.scholarar.roombooking.room.Room;

// officeHours is null on a closed day (A54)
public record DayScheduleResponse(LocalDate date, LocalDate today, LocalDate nextOpenDay, OfficeHours officeHours,
                                  List<RoomSchedule> rooms) {

    public record OfficeHours(String open, String close) {
    }

    public record RoomSchedule(Long id, String name, int capacity, List<ScheduleBooking> bookings,
                               List<TimeRange> freeTimes) {

        public static RoomSchedule of(Room room, List<ScheduleBooking> bookings, List<TimeRange> freeTimes) {
            return new RoomSchedule(room.getId(), room.getName(), room.getCapacity(), bookings, freeTimes);
        }
    }

    public record ScheduleBooking(Long id, OffsetDateTime startAt, OffsetDateTime endAt, String purpose,
                                  String bookedFor, UserSummary bookedBy) {

        public static ScheduleBooking from(Booking booking, ZoneId zone) {
            return new ScheduleBooking(booking.getId(),
                    booking.getStartAt().atZoneSameInstant(zone).toOffsetDateTime(),
                    booking.getEndAt().atZoneSameInstant(zone).toOffsetDateTime(),
                    booking.getPurpose(), booking.getBookedFor(),
                    new UserSummary(booking.getBookedBy().getId(), booking.getBookedBy().getFullName()));
        }
    }
}
