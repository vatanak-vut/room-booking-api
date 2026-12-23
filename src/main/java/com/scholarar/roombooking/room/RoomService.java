package com.scholarar.roombooking.room;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.scholarar.roombooking.booking.Booking;
import com.scholarar.roombooking.booking.BookingRepository;
import com.scholarar.roombooking.booking.BookingStatus;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.room.dto.CreateRoomRequest;
import com.scholarar.roombooking.room.dto.RoomResponse;
import com.scholarar.roombooking.room.dto.UpdateRoomRequest;

@Service
@Transactional
public class RoomService {

    // Bookings that still hold the room (same as the overlap rule, A11)
    private static final List<BookingStatus> ACTIVE_STATUSES = List.of(BookingStatus.PENDING, BookingStatus.APPROVED);

    private static final DateTimeFormatter DAY_AND_TIME = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final RoomRepository rooms;
    private final BookingRepository bookings;
    private final BookingPolicy policy;
    private final Clock clock;

    public RoomService(RoomRepository rooms, BookingRepository bookings, BookingPolicy policy, Clock clock) {
        this.rooms = rooms;
        this.bookings = bookings;
        this.policy = policy;
        this.clock = clock;
    }

    // Same time rules as booking, so a free room here can really be booked (A37)
    @Transactional(readOnly = true)
    public List<RoomResponse> findAvailable(OffsetDateTime startAt, OffsetDateTime endAt, int attendees) {
        policy.checkTime(startAt, endAt);
        return rooms.findAvailable(startAt, endAt, attendees).stream().map(RoomResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> list(Boolean active, Pageable pageable) {
        var page = active == null ? rooms.findAll(pageable) : rooms.findByActive(active, pageable);
        return PageResponse.from(page.map(RoomResponse::from));
    }

    @Transactional(readOnly = true)
    public RoomResponse get(Long id) {
        return RoomResponse.from(findRoom(id));
    }

    public RoomResponse create(CreateRoomRequest request) {
        String name = request.name().strip();
        if (rooms.existsByNameIgnoreCase(name)) {
            throw nameTaken(name);
        }
        Room room = new Room(name, request.location(), request.capacity(), request.equipment());
        return RoomResponse.from(rooms.saveAndFlush(room));
    }

    public RoomResponse update(Long id, UpdateRoomRequest request) {
        Room room = findRoom(id);
        // @Version only catches clashes inside one transaction; the client's copy may already be old (A16)
        if (request.version() != room.getVersion()) {
            throw new ApiException(ErrorCode.CONCURRENT_UPDATE,
                    "Someone else changed this room first. Reload and try again.");
        }
        String name = request.name().strip();
        if (rooms.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw nameTaken(name);
        }
        room.setName(name);
        room.setLocation(request.location());
        room.setCapacity(request.capacity());
        room.setEquipment(request.equipment());
        // Flush now so the response carries the new version
        return RoomResponse.from(rooms.saveAndFlush(room));
    }

    public RoomResponse activate(Long id) {
        Room room = findRoom(id);
        room.setActive(true);
        return RoomResponse.from(rooms.saveAndFlush(room));
    }

    // Refused while bookings still hold the room, so none disappear by surprise (A18)
    public RoomResponse deactivate(Long id) {
        Room room = findRoom(id);
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Booking> futureBookings = bookings.findByRoomIdAndStatusInAndEndAtAfterOrderByStartAt(
                room.getId(), ACTIVE_STATUSES, now);
        if (!futureBookings.isEmpty()) {
            throw new ApiException(ErrorCode.ROOM_HAS_FUTURE_BOOKINGS, futureBookingsMessage(room, futureBookings));
        }
        room.setActive(false);
        return RoomResponse.from(rooms.saveAndFlush(room));
    }

    private Room findRoom(Long id) {
        return rooms.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Room " + id + " does not exist."));
    }

    private static ApiException nameTaken(String name) {
        return new ApiException(ErrorCode.ROOM_NAME_TAKEN, "A room called \"" + name + "\" already exists.");
    }

    // "Room A still has 1 future booking: 28 Dec 14:00-15:00. Cancel or move it first."
    private String futureBookingsMessage(Room room, List<Booking> futureBookings) {
        ZoneId zone = clock.getZone();
        String times = futureBookings.stream()
                .map(b -> DAY_AND_TIME.format(b.getStartAt().atZoneSameInstant(zone))
                        + "-" + TIME.format(b.getEndAt().atZoneSameInstant(zone)))
                .collect(Collectors.joining(", "));
        int count = futureBookings.size();
        return room.getName() + " still has " + count + (count == 1 ? " future booking: " : " future bookings: ")
                + times + ". Cancel or move " + (count == 1 ? "it" : "them") + " first.";
    }
}
