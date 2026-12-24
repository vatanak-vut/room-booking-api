package com.scholarar.roombooking.booking;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.scholarar.roombooking.booking.dto.BookingResponse;
import com.scholarar.roombooking.booking.dto.CreateBookingRequest;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

@Service
@Transactional
public class BookingService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final BookingRepository bookings;
    private final RoomRepository rooms;
    private final UserRepository users;
    private final BookingPolicy policy;
    private final Clock clock;

    public BookingService(BookingRepository bookings, RoomRepository rooms, UserRepository users,
                          BookingPolicy policy, Clock clock) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.users = users;
        this.policy = policy;
        this.clock = clock;
    }

    public BookingResponse create(CreateBookingRequest request, Long userId) {
        Room room = rooms.findById(request.roomId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Room " + request.roomId() + " does not exist."));
        if (!room.isActive()) {
            throw new ApiException(ErrorCode.ROOM_INACTIVE, room.getName() + " is switched off and can't be booked.");
        }

        policy.check(request.startAt(), request.endAt(), request.attendees(), room.getCapacity());

        List<Booking> clashes = bookings.findOverlaps(room.getId(), request.startAt(), request.endAt(), null);
        if (!clashes.isEmpty()) {
            throw new ApiException(ErrorCode.ROOM_ALREADY_BOOKED, clashMessage(room, clashes.getFirst()));
        }

        Booking booking = new Booking(room, findUser(userId), blankToNull(request.bookedFor()),
                request.purpose().strip(), request.attendees(), request.startAt(), request.endAt(),
                BookingStatus.APPROVED);
        return BookingResponse.from(save(booking), clock.getZone());
    }

    // Map the database overlap error to ROOM_ALREADY_BOOKED (A11, A46)
    private Booking save(Booking booking) {
        try {
            return bookings.saveAndFlush(booking);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause().getMessage().contains("bookings_no_overlap")) {
                throw new ApiException(ErrorCode.ROOM_ALREADY_BOOKED, "Someone just booked " + booking.getRoom().getName() + " for this time. Pick another time or room.");
            }
            throw ex;
        }
    }

    // The token was already checked, so a missing user means it was deleted meanwhile
    private User findUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Your account was not found."));
    }

    // "Room A is booked from 14:00 to 15:00 on 2026-12-28."
    private String clashMessage(Room room, Booking clash) {
        ZoneId zone = clock.getZone();
        ZonedDateTime start = clash.getStartAt().atZoneSameInstant(zone);
        ZonedDateTime end = clash.getEndAt().atZoneSameInstant(zone);
        return room.getName() + " is booked from " + TIME.format(start) + " to " + TIME.format(end)
                + " on " + start.toLocalDate() + ".";
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
