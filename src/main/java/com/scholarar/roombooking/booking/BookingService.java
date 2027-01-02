package com.scholarar.roombooking.booking;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.scholarar.roombooking.booking.BookingChangedEvent.Details;
import com.scholarar.roombooking.booking.BookingChangedEvent.Type;
import com.scholarar.roombooking.booking.dto.BookingResponse;
import com.scholarar.roombooking.booking.dto.CancelBookingRequest;
import com.scholarar.roombooking.booking.dto.CreateBookingRequest;
import com.scholarar.roombooking.booking.dto.UpdateBookingRequest;
import com.scholarar.roombooking.booking.policy.BookingAccess;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

@Service
@Transactional
public class BookingService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final List<BookingStatus> ACTIVE = List.of(BookingStatus.PENDING, BookingStatus.APPROVED);

    private final BookingRepository bookings;
    private final RoomRepository rooms;
    private final UserRepository users;
    private final BookingPolicy policy;
    private final BookingAccess access;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public BookingService(BookingRepository bookings, RoomRepository rooms, UserRepository users,
                          BookingPolicy policy, BookingAccess access, Clock clock,
                          ApplicationEventPublisher events) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.users = users;
        this.policy = policy;
        this.access = access;
        this.clock = clock;
        this.events = events;
    }

    public BookingResponse create(CreateBookingRequest request, Long userId) {
        Room room = checkRoomAndTime(request.roomId(), request.startAt(), request.endAt(),
                request.attendees(), null);

        User actor = findUser(userId);
        Booking booking = new Booking(room, actor, blankToNull(request.bookedFor()),
                request.purpose().strip(), request.attendees(), request.startAt(), request.endAt(),
                BookingStatus.APPROVED);
        Booking saved = save(booking);
        publish(Type.CREATED, null, details(saved), actor, null);
        return toResponse(saved);
    }

    public BookingResponse update(Long id, UpdateBookingRequest request, Long userId) {
        Booking booking = findBooking(id);
        User actor = findUser(userId);
        access.checkCanEdit(booking, actor, request);
        checkVersion(booking, request.version());

        // A started booking can only be shortened (A48), which can't break a rule or clash
        Room room = access.hasStarted(booking)
                ? booking.getRoom()
                : checkRoomAndTime(request.roomId(), request.startAt(), request.endAt(),
                        request.attendees(), booking.getId());

        // Copy the old values now: update() changes this same object
        Details before = details(booking);
        booking.update(room, blankToNull(request.bookedFor()), request.purpose().strip(),
                request.attendees(), request.startAt(), request.endAt());
        Booking saved = save(booking);
        Details after = details(saved);
        if (!before.equals(after)) {
            publish(Type.UPDATED, before, after, actor, null);
        }
        return toResponse(saved);
    }

    public BookingResponse cancel(Long id, CancelBookingRequest request, Long userId) {
        Booking booking = findBooking(id);
        User actor = findUser(userId);
        access.checkCanCancel(booking, actor, request.reason());
        checkVersion(booking, request.version());

        booking.cancel(actor, blankToNull(request.reason()), OffsetDateTime.now(clock));
        Booking saved = save(booking);
        publish(Type.CANCELLED, null, details(saved), actor, saved.getCancelReason());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> list(OffsetDateTime from, OffsetDateTime to, Long roomId,
                                              BookingStatus status, Pageable pageable) {
        policy.checkListRange(from, to);
        List<BookingStatus> statuses = status == null ? ACTIVE : List.of(status);

        // The query sets the order (A51), so drop any sort the client sent
        Page<Booking> page = bookings.findInRange(from, to, roomId, statuses, pageOnly(pageable));
        return PageResponse.from(page.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> mine(Long userId, boolean upcoming, Pageable pageable) {
        // Upcoming -> soonest first, past -> newest first (A53, tests L13 and L14)
        Sort sort = upcoming ? Sort.by("startAt").ascending() : Sort.by("startAt").descending();

        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Page<Booking> page = upcoming
                ? bookings.findByBookedByIdAndEndAtAfter(userId, now, sorted)
                : bookings.findByBookedByIdAndEndAtLessThanEqual(userId, now, sorted);
        return PageResponse.from(page.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public BookingResponse get(Long id) {
        return toResponse(findBooking(id));
    }

    private void publish(Type type, Details before, Details after, User actor, String reason) {
        events.publishEvent(new BookingChangedEvent(type, before, after, actor.getFullName(), reason));
    }

    private Details details(Booking booking) {
        return Details.from(booking, clock.getZone());
    }

    private BookingResponse toResponse(Booking booking) {
        return BookingResponse.from(booking, clock.getZone());
    }

    private static Pageable pageOnly(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }

    // Shared by create and edit; excludeId stops an edited booking clashing with itself
    private Room checkRoomAndTime(Long roomId, OffsetDateTime startAt, OffsetDateTime endAt,
                                  int attendees, Long excludeId) {
        Room room = rooms.findById(roomId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Room " + roomId + " does not exist."));
        if (!room.isActive()) {
            throw new ApiException(ErrorCode.ROOM_INACTIVE, room.getName() + " is switched off and can't be booked.");
        }

        policy.check(startAt, endAt, attendees, room.getCapacity());

        List<Booking> clashes = bookings.findOverlaps(room.getId(), startAt, endAt, excludeId);
        if (!clashes.isEmpty()) {
            throw new ApiException(ErrorCode.ROOM_ALREADY_BOOKED, clashMessage(room, clashes.getFirst()));
        }
        return room;
    }

    // @Version only catches clashes inside one transaction; the client's copy may already be old (A16)
    private static void checkVersion(Booking booking, long version) {
        if (booking.getVersion() != version) {
            throw new ApiException(ErrorCode.CONCURRENT_UPDATE,
                    "Someone else changed this booking first. Reload and try again.");
        }
    }

    private Booking findBooking(Long id) {
        return bookings.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Booking " + id + " does not exist."));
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

    // "Room A is booked from 2:00 PM to 3:00 PM on 2026-12-28."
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
