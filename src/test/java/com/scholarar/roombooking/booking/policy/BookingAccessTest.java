package com.scholarar.roombooking.booking.policy;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.scholarar.roombooking.booking.Booking;
import com.scholarar.roombooking.booking.BookingStatus;
import com.scholarar.roombooking.booking.dto.UpdateBookingRequest;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;

// "Now" is fixed to Mon 28 Dec 2026 10:00 Phnom Penh.
class BookingAccessTest {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    private static final Clock NOW = Clock.fixed(at(10, 0).toInstant(), PHNOM_PENH);

    private final BookingProperties properties = new BookingProperties(
            PHNOM_PENH,
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY),
            LocalTime.of(8, 0),
            LocalTime.of(17, 0),
            15,
            Duration.ofHours(2),
            30,
            31,
            List.of());

    private final BookingAccess access = new BookingAccess(properties, NOW);

    private final Room roomA = withId(new Room("Room A", "Floor 1", 10, null), 1L);
    private final Room roomB = withId(new Room("Room B", "Floor 2", 10, null), 2L);
    private final User owner = withId(new User("Dara", "dara@example.com", "hash", Role.MEMBER), 7L);
    private final User otherMember = withId(new User("Sokha", "sokha@example.com", "hash", Role.MEMBER), 8L);
    private final User admin = withId(new User("Admin", "admin@example.com", "hash", Role.ADMIN), 9L);

    // ---------------------------------------------------------------- edit

    @Test
    @DisplayName("1. Owner edits before the start -> allowed")
    void ownerEditsBeforeStart() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertThatCode(() -> access.checkCanEdit(booking, owner, edit(booking, 14, 0, 16, 0)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("2. Another member edits someone else's booking -> FORBIDDEN")
    void otherMemberCantEdit() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, otherMember, edit(booking, 14, 0, 16, 0)),
                ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("3. Admin edits someone else's booking before the start -> allowed")
    void adminEditsBeforeStart() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertThatCode(() -> access.checkCanEdit(booking, admin, edit(booking, 14, 0, 16, 0)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("4. Owner edits a CANCELLED booking -> BOOKING_NOT_ACTIVE")
    void cancelledCantBeEdited() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.CANCELLED);

        assertError(() -> access.checkCanEdit(booking, owner, edit(booking, 14, 0, 16, 0)),
                ErrorCode.BOOKING_NOT_ACTIVE);
    }

    @Test
    @DisplayName("5. Owner edits a booking that already finished -> BOOKING_NOT_ACTIVE")
    void finishedCantBeEdited() {
        Booking booking = booking(owner, 8, 0, 9, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, owner, edit(booking, 8, 0, 9, 30)),
                ErrorCode.BOOKING_NOT_ACTIVE);
    }

    @Test
    @DisplayName("6. Owner edits at exactly the start time -> BOOKING_ALREADY_STARTED")
    void ownerEditsAtStart() {
        Booking booking = booking(owner, 10, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, owner, edit(booking, 10, 0, 11, 30)),
                ErrorCode.BOOKING_ALREADY_STARTED);
    }

    @Test
    @DisplayName("7. Owner moves the end later after the start -> BOOKING_ALREADY_STARTED")
    void ownerEditsAfterStart() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, owner, edit(booking, 9, 0, 11, 30)),
                ErrorCode.BOOKING_ALREADY_STARTED);
    }

    // ---------------------------------------------------------------- owner ends a started booking early (A19)

    @Test
    @DisplayName("N1. Owner moves only the end earlier -> allowed")
    void ownerEndsEarly() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertThatCode(() -> access.checkCanEdit(booking, owner, edit(booking, 9, 0, 10, 15)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("N2. Owner also changes the room, start, purpose or people -> BOOKING_ALREADY_STARTED")
    void ownerChangesMoreThanEnd() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);
        List<UpdateBookingRequest> changes = List.of(
                new UpdateBookingRequest(roomB.getId(), at(9, 0), at(10, 30), "Meeting", 5, null, 0L),
                new UpdateBookingRequest(roomA.getId(), at(9, 15), at(10, 30), "Meeting", 5, null, 0L),
                new UpdateBookingRequest(roomA.getId(), at(9, 0), at(10, 30), "Other purpose", 5, null, 0L),
                new UpdateBookingRequest(roomA.getId(), at(9, 0), at(10, 30), "Meeting", 6, null, 0L));

        for (UpdateBookingRequest change : changes) {
            assertError(() -> access.checkCanEdit(booking, owner, change), ErrorCode.BOOKING_ALREADY_STARTED);
        }
    }

    @Test
    @DisplayName("N3. Owner moves the end to before now -> BOOKING_ALREADY_STARTED")
    void ownerEndBeforeNow() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, owner, edit(booking, 9, 0, 9, 45)),
                ErrorCode.BOOKING_ALREADY_STARTED);
    }

    @Test
    @DisplayName("N4. Another member ends it early -> FORBIDDEN")
    void otherMemberCantEndEarly() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, otherMember, edit(booking, 9, 0, 10, 30)),
                ErrorCode.FORBIDDEN);
    }

    // ---------------------------------------------------------------- admin shortens a started booking (A48)

    @Test
    @DisplayName("8. Admin moves only the end earlier, on the step, not before now -> allowed")
    void adminShortensStarted() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertThatCode(() -> access.checkCanEdit(booking, admin, edit(booking, 9, 0, 10, 30)))
                .doesNotThrowAnyException();
        assertThatCode(() -> access.checkCanEdit(booking, admin, edit(booking, 9, 0, 10, 0)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("9. Admin changes the room or start of a started booking -> BOOKING_ALREADY_STARTED")
    void adminChangesMoreThanEnd() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);
        UpdateBookingRequest otherRoom = new UpdateBookingRequest(roomB.getId(), at(9, 0), at(10, 30),
                "Meeting", 5, null, 0L);

        assertError(() -> access.checkCanEdit(booking, admin, otherRoom), ErrorCode.BOOKING_ALREADY_STARTED);
        assertError(() -> access.checkCanEdit(booking, admin, edit(booking, 9, 30, 10, 30)),
                ErrorCode.BOOKING_ALREADY_STARTED);
    }

    @Test
    @DisplayName("10. Admin moves the end to before now -> BOOKING_ALREADY_STARTED")
    void adminEndBeforeNow() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, admin, edit(booking, 9, 0, 9, 30)),
                ErrorCode.BOOKING_ALREADY_STARTED);
    }

    @Test
    @DisplayName("11. Admin moves the end later -> BOOKING_ALREADY_STARTED")
    void adminEndLater() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, admin, edit(booking, 9, 0, 11, 30)),
                ErrorCode.BOOKING_ALREADY_STARTED);
    }

    @Test
    @DisplayName("12. Admin sets the end off the 15-minute step -> INVALID_TIME_STEP")
    void adminEndOffStep() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanEdit(booking, admin, edit(booking, 9, 0, 10, 20)),
                ErrorCode.INVALID_TIME_STEP);
    }

    // ---------------------------------------------------------------- cancel

    @Test
    @DisplayName("13. Owner cancels with no reason -> allowed")
    void ownerCancelsNoReason() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertThatCode(() -> access.checkCanCancel(booking, owner, null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("14. Admin cancels their own booking with no reason -> allowed")
    void adminCancelsOwnNoReason() {
        Booking booking = booking(admin, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertThatCode(() -> access.checkCanCancel(booking, admin, null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("15. Admin cancels someone else's booking with no or a blank reason -> CANCEL_REASON_REQUIRED")
    void adminNeedsReason() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanCancel(booking, admin, null), ErrorCode.CANCEL_REASON_REQUIRED);
        assertError(() -> access.checkCanCancel(booking, admin, "  "), ErrorCode.CANCEL_REASON_REQUIRED);
    }

    @Test
    @DisplayName("16. Admin cancels someone else's booking with a reason -> allowed")
    void adminCancelsWithReason() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertThatCode(() -> access.checkCanCancel(booking, admin, "Room needed for a visit"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("17. A member cancels someone else's booking -> FORBIDDEN")
    void otherMemberCantCancel() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanCancel(booking, otherMember, "Mine now"), ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("18. Owner cancels after the start -> BOOKING_ALREADY_STARTED")
    void ownerCancelsAfterStart() {
        Booking booking = booking(owner, 9, 0, 11, 0, BookingStatus.APPROVED);

        assertError(() -> access.checkCanCancel(booking, owner, null), ErrorCode.BOOKING_ALREADY_STARTED);
    }

    @Test
    @DisplayName("19. Cancelling a booking that is already cancelled -> BOOKING_NOT_ACTIVE")
    void alreadyCancelled() {
        Booking booking = booking(owner, 14, 0, 15, 0, BookingStatus.CANCELLED);

        assertError(() -> access.checkCanCancel(booking, owner, null), ErrorCode.BOOKING_NOT_ACTIVE);
        assertError(() -> access.checkCanCancel(booking, admin, "Duplicate"), ErrorCode.BOOKING_NOT_ACTIVE);
    }

    @Test
    @DisplayName("H6. At 11:35, the owner cancels their 11:30 booking -> allowed (A19)")
    void ownerCancelsInTheFirstStep() {
        Booking booking = booking(owner, 11, 30, 12, 30, BookingStatus.APPROVED);

        assertThatCode(() -> accessAt(11, 35).checkCanCancel(booking, owner, null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("H7. At 12:00, the owner cancels it -> BOOKING_ALREADY_STARTED")
    void ownerCancelsAfterTheFirstStep() {
        Booking booking = booking(owner, 11, 30, 12, 30, BookingStatus.APPROVED);

        assertError(() -> accessAt(12, 0).checkCanCancel(booking, owner, null), ErrorCode.BOOKING_ALREADY_STARTED);
    }

    @Test
    @DisplayName("H10. At 11:44, the owner cancels it -> allowed, at 11:45 -> BOOKING_ALREADY_STARTED")
    void ownerCancelsAroundTheEndOfTheFirstStep() {
        Booking booking = booking(owner, 11, 30, 12, 30, BookingStatus.APPROVED);

        assertThatCode(() -> accessAt(11, 44).checkCanCancel(booking, owner, null)).doesNotThrowAnyException();
        assertError(() -> accessAt(11, 45).checkCanCancel(booking, owner, null), ErrorCode.BOOKING_ALREADY_STARTED);
    }

    // ---------------------------------------------------------------- helpers

    private BookingAccess accessAt(int hour, int minute) {
        return new BookingAccess(properties, Clock.fixed(at(hour, minute).toInstant(), PHNOM_PENH));
    }

    private Booking booking(User bookedBy, int startHour, int startMinute, int endHour, int endMinute,
                            BookingStatus status) {
        return new Booking(roomA, bookedBy, null, "Meeting", 5,
                at(startHour, startMinute), at(endHour, endMinute), status);
    }

    // Same room, purpose, attendees and booked for; only the times change
    private static UpdateBookingRequest edit(Booking booking, int startHour, int startMinute,
                                             int endHour, int endMinute) {
        return new UpdateBookingRequest(booking.getRoom().getId(), at(startHour, startMinute),
                at(endHour, endMinute), booking.getPurpose(), booking.getAttendees(), booking.getBookedFor(),
                booking.getVersion());
    }

    // The entities get their id from the database; set it by hand here
    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    private static void assertError(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }

    // Mon 28 Dec 2026 at the given time, Phnom Penh.
    private static OffsetDateTime at(int hour, int minute) {
        return ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }
}
