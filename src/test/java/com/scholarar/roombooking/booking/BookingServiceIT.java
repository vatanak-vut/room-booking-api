package com.scholarar.roombooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.booking.BookingChangedEvent.Details;
import com.scholarar.roombooking.booking.BookingChangedEvent.Type;
import com.scholarar.roombooking.booking.dto.BookingResponse;
import com.scholarar.roombooking.booking.dto.CancelBookingRequest;
import com.scholarar.roombooking.booking.dto.CreateBookingRequest;
import com.scholarar.roombooking.booking.dto.UpdateBookingRequest;
import com.scholarar.roombooking.booking.policy.BookingAccess;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// "Now" is fixed to Mon 28 Dec 2026 10:00 Phnom Penh.
@Import({BookingService.class, BookingPolicy.class, BookingAccess.class, BookingServiceIT.FixedClock.class})
@EnableConfigurationProperties(BookingProperties.class)
@RecordApplicationEvents
class BookingServiceIT extends AbstractPostgresIT {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(at(10, 0).toInstant(), PHNOM_PENH);
        }
    }

    @Autowired
    private BookingService service;

    // A spy runs the real repository; test 10 overrides one method to fake a race
    @MockitoSpyBean
    private BookingRepository bookings;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private UserRepository users;

    @Autowired
    private ApplicationEvents events;

    private User member;
    private Room roomA;

    @BeforeEach
    void setUp() {
        member = users.save(new User("Dara", "dara@example.com", "hash", Role.MEMBER));
        roomA = rooms.save(new Room("Room A", "Floor 1", 10, null));
    }

    @Test
    @DisplayName("1. Valid booking -> saved as APPROVED, booked by me, version 0")
    void createValid() {
        BookingResponse created = service.create(request(roomA, at(14, 0), at(15, 0), 5, "Sokha"), member.getId());

        assertThat(created.status()).isEqualTo(BookingStatus.APPROVED);
        assertThat(created.version()).isZero();
        assertThat(created.room().name()).isEqualTo("Room A");
        assertThat(created.bookedBy().id()).isEqualTo(member.getId());
        assertThat(created.bookedBy().fullName()).isEqualTo("Dara");
        assertThat(bookings.findById(created.id())).get()
                .extracting(Booking::getStatus, Booking::getBookedFor)
                .containsExactly(BookingStatus.APPROVED, "Sokha");
    }

    @Test
    @DisplayName("2. Times sent as 07:00Z come back as 14:00+07:00")
    void timesInPhnomPenh() {
        OffsetDateTime startUtc = at(14, 0).withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime endUtc = at(15, 0).withOffsetSameInstant(ZoneOffset.UTC);

        BookingResponse created = service.create(request(roomA, startUtc, endUtc, 5, null), member.getId());

        assertThat(created.startAt()).isEqualTo(at(14, 0));
        assertThat(created.startAt().getOffset()).isEqualTo(ZoneOffset.ofHours(7));
        assertThat(created.endAt()).isEqualTo(at(15, 0));
    }

    @Test
    @DisplayName("3. No bookedFor -> saved with bookedFor empty (A47)")
    void noBookedFor() {
        BookingResponse created = service.create(request(roomA, at(14, 0), at(15, 0), 5, null), member.getId());

        assertThat(created.bookedFor()).isNull();
        assertThat(bookings.findById(created.id())).get().extracting(Booking::getBookedFor).isNull();
    }

    @Test
    @DisplayName("4. Unknown room -> NOT_FOUND")
    void unknownRoom() {
        var request = new CreateBookingRequest(999_999L, at(14, 0), at(15, 0), "Meeting", 5, null);

        assertError(() -> service.create(request, member.getId()), ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("5. Inactive room on a Sunday -> ROOM_INACTIVE (room is checked before time rules)")
    void inactiveRoomFirst() {
        roomA.setActive(false);
        rooms.saveAndFlush(roomA);
        OffsetDateTime sunday = ZonedDateTime.of(2027, 1, 3, 14, 0, 0, 0, PHNOM_PENH).toOffsetDateTime();

        assertError(() -> service.create(request(roomA, sunday, sunday.plusHours(1), 5, null), member.getId()),
                ErrorCode.ROOM_INACTIVE);
    }

    @Test
    @DisplayName("6. 12 people in a 10-seat room -> OVER_CAPACITY, nothing saved")
    void overCapacity() {
        assertError(() -> service.create(request(roomA, at(14, 0), at(15, 0), 12, null), member.getId()),
                ErrorCode.OVER_CAPACITY);
        assertThat(bookings.count()).isZero();
    }

    @Test
    @DisplayName("7. Overlaps an approved 14:00-15:00 -> ROOM_ALREADY_BOOKED naming that booking (A46)")
    void overlapNamesClash() {
        saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        assertThatThrownBy(() -> service.create(request(roomA, at(14, 30), at(15, 30), 5, null), member.getId()))
                .isInstanceOf(ApiException.class)
                .hasMessage("Room A is booked from 2:00 PM to 3:00 PM on 2026-12-28.")
                .extracting("code").isEqualTo(ErrorCode.ROOM_ALREADY_BOOKED);
    }

    @Test
    @DisplayName("8. Touching booking 15:00-16:00 after 14:00-15:00 -> saved")
    void touchingIsSaved() {
        saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        BookingResponse created = service.create(request(roomA, at(15, 0), at(16, 0), 5, null), member.getId());

        assertThat(created.id()).isNotNull();
    }

    @Test
    @DisplayName("9. Overlaps only a CANCELLED booking -> saved")
    void cancelledDoesNotBlock() {
        saveBooking(14, 0, 15, 0, BookingStatus.CANCELLED);

        BookingResponse created = service.create(request(roomA, at(14, 0), at(15, 0), 5, null), member.getId());

        assertThat(created.id()).isNotNull();
    }

    @Test
    @DisplayName("10. Two requests at once: database constraint -> ROOM_ALREADY_BOOKED, general message (A11, A46)")
    void databaseCatchesRace() {
        saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);
        // Pretend the other booking was saved just after our Java check ran
        doReturn(List.of()).when(bookings).findOverlaps(any(), any(), any(), any());

        assertThatThrownBy(() -> service.create(request(roomA, at(14, 0), at(15, 0), 5, null), member.getId()))
                .isInstanceOf(ApiException.class)
                .hasMessage("Someone just booked Room A for this time. Pick another time or room.")
                .extracting("code").isEqualTo(ErrorCode.ROOM_ALREADY_BOOKED);
    }

    // ---------------------------------------------------------------- edit

    @Test
    @DisplayName("20. Valid edit -> 200, new times saved, version goes up")
    void editValid() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);
        // Read it now: the service changes this same object
        long oldVersion = booking.getVersion();

        BookingResponse edited = service.update(booking.getId(),
                update(roomA, at(15, 0), at(16, 30), "Planning", oldVersion), member.getId());

        assertThat(edited.startAt()).isEqualTo(at(15, 0));
        assertThat(edited.endAt()).isEqualTo(at(16, 30));
        assertThat(edited.purpose()).isEqualTo("Planning");
        assertThat(edited.version()).isEqualTo(oldVersion + 1);
        Booking saved = bookings.findById(booking.getId()).orElseThrow();
        assertThat(saved.getStartAt()).isAtSameInstantAs(at(15, 0));
        assertThat(saved.getEndAt()).isAtSameInstantAs(at(16, 30));
    }

    @Test
    @DisplayName("21. Same slot, only purpose changes -> saved, the booking doesn't clash with itself")
    void editSameSlot() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        BookingResponse edited = service.update(booking.getId(),
                update(roomA, at(14, 0), at(15, 0), "New purpose", booking.getVersion()), member.getId());

        assertThat(edited.purpose()).isEqualTo("New purpose");
    }

    @Test
    @DisplayName("22. Edit into another booking's slot -> ROOM_ALREADY_BOOKED naming that booking")
    void editIntoClash() {
        saveBooking(15, 0, 16, 0, BookingStatus.APPROVED);
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        assertThatThrownBy(() -> service.update(booking.getId(),
                update(roomA, at(14, 30), at(15, 30), "Meeting", booking.getVersion()), member.getId()))
                .isInstanceOf(ApiException.class)
                .hasMessage("Room A is booked from 3:00 PM to 4:00 PM on 2026-12-28.")
                .extracting("code").isEqualTo(ErrorCode.ROOM_ALREADY_BOOKED);
    }

    @Test
    @DisplayName("23. Edit to 3 hours long -> BOOKING_TOO_LONG")
    void editBreaksPolicy() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        assertError(() -> service.update(booking.getId(),
                        update(roomA, at(13, 0), at(16, 0), "Meeting", booking.getVersion()), member.getId()),
                ErrorCode.BOOKING_TOO_LONG);
    }

    @Test
    @DisplayName("24. Edit with an old version -> CONCURRENT_UPDATE")
    void editOldVersion() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        assertError(() -> service.update(booking.getId(),
                        update(roomA, at(15, 0), at(16, 0), "Meeting", booking.getVersion() - 1), member.getId()),
                ErrorCode.CONCURRENT_UPDATE);
    }

    @Test
    @DisplayName("25. Edit or cancel an id that doesn't exist -> NOT_FOUND")
    void unknownBooking() {
        assertError(() -> service.update(999_999L,
                update(roomA, at(15, 0), at(16, 0), "Meeting", 0L), member.getId()), ErrorCode.NOT_FOUND);
        assertError(() -> service.cancel(999_999L, new CancelBookingRequest(null, 0L), member.getId()),
                ErrorCode.NOT_FOUND);
    }

    // ---------------------------------------------------------------- cancel

    @Test
    @DisplayName("N5. Owner ends a running booking early -> someone else can book the rest (A19)")
    void endEarlyFreesTheRoom() {
        User other = users.save(new User("Sokha", "sokha@example.com", "hash", Role.MEMBER));
        Booking running = saveBooking(9, 0, 11, 0, BookingStatus.APPROVED);

        service.update(running.getId(), update(roomA, at(9, 0), at(10, 0), "Meeting", running.getVersion()),
                member.getId());
        BookingResponse next = service.create(request(roomA, at(10, 0), at(11, 0), 5, null), other.getId());

        assertThat(next.status()).isEqualTo(BookingStatus.APPROVED);
        assertThat(bookings.findById(running.getId())).get().extracting(Booking::getStatus)
                .isEqualTo(BookingStatus.APPROVED);
    }

    @Test
    @DisplayName("27. Cancel -> CANCELLED; cancelled by, cancelled at and reason are saved")
    void cancelValid() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        BookingResponse cancelled = service.cancel(booking.getId(),
                new CancelBookingRequest(" Plans changed ", booking.getVersion()), member.getId());

        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);
        Booking saved = bookings.findById(booking.getId()).orElseThrow();
        assertThat(saved.getCancelReason()).isEqualTo("Plans changed");
        assertThat(saved.getCancelledBy().getId()).isEqualTo(member.getId());
        assertThat(saved.getCancelledAt()).isAtSameInstantAs(at(10, 0));
    }

    @Test
    @DisplayName("30. A booking already made on a public holiday can still be cancelled (A79)")
    void cancelOnHoliday() {
        OffsetDateTime start = ZonedDateTime.of(2027, 1, 7, 14, 0, 0, 0, PHNOM_PENH).toOffsetDateTime();
        Booking booking = bookings.saveAndFlush(new Booking(roomA, member, null, "Meeting", 5,
                start, start.plusHours(1), BookingStatus.APPROVED));

        BookingResponse cancelled = service.cancel(booking.getId(),
                new CancelBookingRequest(null, booking.getVersion()), member.getId());

        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    @DisplayName("28. After a cancel, a new booking for the same slot is saved")
    void cancelFreesSlot() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);
        service.cancel(booking.getId(), new CancelBookingRequest(null, booking.getVersion()), member.getId());

        BookingResponse created = service.create(request(roomA, at(14, 0), at(15, 0), 5, null), member.getId());

        assertThat(created.id()).isNotNull();
    }

    @Test
    @DisplayName("29. Cancel with an old version -> CONCURRENT_UPDATE")
    void cancelOldVersion() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        assertError(() -> service.cancel(booking.getId(),
                        new CancelBookingRequest(null, booking.getVersion() - 1), member.getId()),
                ErrorCode.CONCURRENT_UPDATE);
    }

    // ---------------------------------------------------------------- events (A58)

    @Test
    @DisplayName("E1. Create -> one CREATED event with the booking's details")
    void createPublishesEvent() {
        service.create(request(roomA, at(14, 0), at(15, 0), 5, "Sokha"), member.getId());

        assertThat(publishedEvents()).containsExactly(new BookingChangedEvent(Type.CREATED, null,
                new Details("Room A", at(14, 0), at(15, 0), "Meeting", 5, "Dara", "Sokha"), "Dara", null));
    }

    @Test
    @DisplayName("E2. Edit -> one UPDATED event with the old and new values")
    void editPublishesEvent() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        service.update(booking.getId(),
                update(roomA, at(15, 0), at(16, 0), "Planning", booking.getVersion()), member.getId());

        assertThat(publishedEvents()).containsExactly(new BookingChangedEvent(Type.UPDATED,
                new Details("Room A", at(14, 0), at(15, 0), "Meeting", 5, "Dara", null),
                new Details("Room A", at(15, 0), at(16, 0), "Planning", 5, "Dara", null), "Dara", null));
    }

    @Test
    @DisplayName("E3. Edit that changes nothing, same times sent in UTC -> no event (A55)")
    void editWithoutChangePublishesNothing() {
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);
        OffsetDateTime startUtc = at(14, 0).withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime endUtc = at(15, 0).withOffsetSameInstant(ZoneOffset.UTC);

        service.update(booking.getId(),
                update(roomA, startUtc, endUtc, "Meeting", booking.getVersion()), member.getId());

        assertThat(publishedEvents()).isEmpty();
    }

    @Test
    @DisplayName("E4. Admin cancels a member's booking -> one CANCELLED event with the admin's name and reason")
    void cancelPublishesEvent() {
        User admin = users.save(new User("Admin", "admin@example.com", "hash", Role.ADMIN));
        Booking booking = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        service.cancel(booking.getId(),
                new CancelBookingRequest("Room needed for an exam", booking.getVersion()), admin.getId());

        assertThat(publishedEvents()).containsExactly(new BookingChangedEvent(Type.CANCELLED, null,
                new Details("Room A", at(14, 0), at(15, 0), "Meeting", 5, "Dara", null),
                "Admin", "Room needed for an exam"));
    }

    @Test
    @DisplayName("E5. Booking refused because of a clash -> no event")
    void refusedBookingPublishesNothing() {
        saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

        assertError(() -> service.create(request(roomA, at(14, 0), at(15, 0), 5, null), member.getId()),
                ErrorCode.ROOM_ALREADY_BOOKED);
        assertThat(publishedEvents()).isEmpty();
    }

    // ---------------------------------------------------------------- lists (A51-A53)

    @Test
    @DisplayName("L4. List with no status -> only active bookings (A52)")
    void listDefaultsToActive() {
        Booking approved = saveBooking(11, 0, 12, 0, BookingStatus.APPROVED);
        saveBooking(14, 0, 15, 0, BookingStatus.CANCELLED);

        PageResponse<BookingResponse> page = service.list(at(8, 0), at(17, 0), null, null, PageRequest.of(0, 20));

        assertThat(page.content()).extracting(BookingResponse::id).containsExactly(approved.getId());
    }

    @Test
    @DisplayName("L8. List over 31 days -> DATE_RANGE_TOO_LARGE")
    void listRangeTooLarge() {
        assertError(() -> service.list(at(8, 0), at(8, 0).plusDays(32), null, null, PageRequest.of(0, 20)),
                ErrorCode.DATE_RANGE_TOO_LARGE);
    }

    @Test
    @DisplayName("L13. Mine upcoming -> running now first, then soonest")
    void mineUpcomingSoonestFirst() {
        Booking later = saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);
        Booking soon = saveBooking(11, 0, 12, 0, BookingStatus.APPROVED);
        Booking running = saveBooking(9, 30, 10, 30, BookingStatus.APPROVED);

        PageResponse<BookingResponse> page = service.mine(member.getId(), true, PageRequest.of(0, 20));

        assertThat(page.content()).extracting(BookingResponse::id)
                .containsExactly(running.getId(), soon.getId(), later.getId());
    }

    @Test
    @DisplayName("L14. Mine past -> newest first")
    void minePastNewestFirst() {
        Booking older = saveBooking(8, 0, 9, 0, BookingStatus.APPROVED);
        Booking newer = saveBooking(9, 0, 10, 0, BookingStatus.APPROVED);

        PageResponse<BookingResponse> page = service.mine(member.getId(), false, PageRequest.of(0, 20));

        assertThat(page.content()).extracting(BookingResponse::id).containsExactly(newer.getId(), older.getId());
    }

    @Test
    @DisplayName("L16. A member can see another person's booking (A20)")
    void getOthersBooking() {
        User other = users.save(new User("Sokha", "sokha@example.com", "hash", Role.MEMBER));
        Booking theirs = bookings.saveAndFlush(new Booking(roomA, other, null, "Meeting", 5,
                at(14, 0), at(15, 0), BookingStatus.APPROVED));

        BookingResponse found = service.get(theirs.getId());

        assertThat(found.bookedBy().fullName()).isEqualTo("Sokha");
    }

    @Test
    @DisplayName("L17. Get an id that doesn't exist -> NOT_FOUND")
    void getUnknown() {
        assertError(() -> service.get(999_999L), ErrorCode.NOT_FOUND);
    }

    // ---------------------------------------------------------------- helpers

    private List<BookingChangedEvent> publishedEvents() {
        return events.stream(BookingChangedEvent.class).toList();
    }

    private Booking saveBooking(int startHour, int startMinute, int endHour, int endMinute, BookingStatus status) {
        return bookings.saveAndFlush(new Booking(roomA, member, null, "Meeting", 5,
                at(startHour, startMinute), at(endHour, endMinute), status));
    }

    private static UpdateBookingRequest update(Room room, OffsetDateTime startAt, OffsetDateTime endAt,
                                               String purpose, long version) {
        return new UpdateBookingRequest(room.getId(), startAt, endAt, purpose, 5, null, version);
    }

    private static CreateBookingRequest request(Room room, OffsetDateTime startAt, OffsetDateTime endAt,
                                                int attendees, String bookedFor) {
        return new CreateBookingRequest(room.getId(), startAt, endAt, "Meeting", attendees, bookedFor);
    }

    private static void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }

    // Mon 28 Dec 2026 at the given time, Phnom Penh.
    private static OffsetDateTime at(int hour, int minute) {
        return ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }
}
