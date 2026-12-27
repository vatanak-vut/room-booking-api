package com.scholarar.roombooking.booking;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.scholarar.roombooking.booking.dto.DayScheduleResponse;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.OfficeHours;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.RoomSchedule;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.ScheduleBooking;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.booking.policy.FreeTimes;
import com.scholarar.roombooking.booking.policy.TimeRange;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;

@Service
@Transactional(readOnly = true)
public class ScheduleService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final List<BookingStatus> ACTIVE = List.of(BookingStatus.PENDING, BookingStatus.APPROVED);

    private final BookingRepository bookings;
    private final RoomRepository rooms;
    private final BookingProperties properties;
    private final FreeTimes freeTimes;
    private final Clock clock;

    public ScheduleService(BookingRepository bookings, RoomRepository rooms, BookingProperties properties,
                           FreeTimes freeTimes, Clock clock) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.properties = properties;
        this.freeTimes = freeTimes;
        this.clock = clock;
    }

    public DayScheduleResponse forDay(LocalDate date) {
        ZoneId zone = clock.getZone();
        LocalDate today = LocalDate.now(clock);
        LocalDate day = date != null ? date : today;
        // Midnight to midnight in Phnom Penh, not UTC (A15)
        OffsetDateTime from = day.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime to = day.plusDays(1).atStartOfDay(zone).toOffsetDateTime();

        List<Room> activeRooms = rooms.findByActiveTrueOrderByName();
        // Two queries in total, however many rooms there are
        List<Booking> dayBookings = bookings.findInRange(from, to, null, ACTIVE, Pageable.unpaged()).getContent();

        return new DayScheduleResponse(day, today, properties.nextOpenDay(day, today), officeHours(day),
                groupByRoom(day, activeRooms, dayBookings, zone));
    }

    private OfficeHours officeHours(LocalDate day) {
        if (!properties.openDays().contains(day.getDayOfWeek())) {
            return null;
        }
        return new OfficeHours(properties.openTime().format(TIME), properties.closeTime().format(TIME));
    }

    // Loop over rooms, not the map, so rooms with no bookings still appear
    private List<RoomSchedule> groupByRoom(LocalDate day, List<Room> activeRooms, List<Booking> dayBookings,
                                           ZoneId zone) {
        Map<Long, List<ScheduleBooking>> byRoomId = dayBookings.stream()
                .collect(Collectors.groupingBy(booking -> booking.getRoom().getId(),
                        Collectors.mapping(booking -> ScheduleBooking.from(booking, zone), Collectors.toList())));

        return activeRooms.stream()
                .map(room -> roomSchedule(day, room, byRoomId.getOrDefault(room.getId(), List.of())))
                .toList();
    }

    private RoomSchedule roomSchedule(LocalDate day, Room room, List<ScheduleBooking> roomBookings) {
        List<TimeRange> booked = roomBookings.stream()
                .map(booking -> new TimeRange(booking.startAt(), booking.endAt()))
                .toList();
        return RoomSchedule.of(room, roomBookings, freeTimes.find(day, booked));
    }
}
