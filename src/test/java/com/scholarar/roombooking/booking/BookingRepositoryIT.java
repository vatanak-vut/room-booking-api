package com.scholarar.roombooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// Runs Flyway V1 on a throwaway PostgreSQL 18; each test is rolled back afterwards.
class BookingRepositoryIT extends AbstractPostgresIT {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private UserRepository users;

    private User member;
    private Room roomA;
    private Room roomB;

    @BeforeEach
    void setUp() {
        member = users.save(new User("Dara", "dara@example.com", "hash", Role.MEMBER));
        roomA = rooms.save(new Room("Room A", "Floor 1", 10, null));
        roomB = rooms.save(new Room("Room B", "Floor 1", 10, null));
    }

    @Nested
    @DisplayName("Database constraint (A11)")
    class Constraint {

        @Test
        @DisplayName("1. Overlapping approved booking in the same room is refused")
        void refusesOverlap() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertRefusedByConstraint(roomA, 9, 30, 10, 30, BookingStatus.APPROVED);
        }

        @Test
        @DisplayName("2. Touching bookings (09-10 and 10-11) are both saved")
        void allowsTouching() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);
            save(roomA, 10, 0, 11, 0, BookingStatus.APPROVED);

            assertThat(bookings.count()).isEqualTo(2);
        }

        @Test
        @DisplayName("3. Same time in different rooms is saved")
        void allowsOtherRoom() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);
            save(roomB, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.count()).isEqualTo(2);
        }

        @Test
        @DisplayName("4. Pending booking also blocks the slot (A3)")
        void pendingBlocks() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertRefusedByConstraint(roomA, 9, 0, 10, 0, BookingStatus.PENDING);
        }

        @Test
        @DisplayName("5. Cancelled booking frees the slot")
        void cancelledFreesSlot() {
            save(roomA, 9, 0, 10, 0, BookingStatus.CANCELLED);
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.count()).isEqualTo(2);
        }

        @Test
        @DisplayName("6. Rejected booking frees the slot")
        void rejectedFreesSlot() {
            save(roomA, 9, 0, 10, 0, BookingStatus.REJECTED);
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.count()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("findOverlaps query")
    class FindOverlaps {

        @Test
        @DisplayName("7. Finds the active booking that overlaps")
        void findsOverlap() {
            Booking existing = save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.findOverlaps(roomA.getId(), at(9, 30), at(10, 30), null))
                    .extracting(Booking::getId).containsExactly(existing.getId());
        }

        @Test
        @DisplayName("8. Empty when the booking only touches end to end")
        void emptyWhenTouching() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.findOverlaps(roomA.getId(), at(10, 0), at(11, 0), null)).isEmpty();
        }

        @Test
        @DisplayName("9. Empty when the only overlapping booking is cancelled")
        void emptyWhenCancelled() {
            save(roomA, 9, 0, 10, 0, BookingStatus.CANCELLED);

            assertThat(bookings.findOverlaps(roomA.getId(), at(9, 0), at(10, 0), null)).isEmpty();
        }

        @Test
        @DisplayName("10. Empty when the overlapping booking is in another room")
        void emptyForOtherRoom() {
            save(roomB, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.findOverlaps(roomA.getId(), at(9, 0), at(10, 0), null)).isEmpty();
        }

        @Test
        @DisplayName("11. Editing: a booking doesn't clash with itself")
        void ignoresItselfWhenEditing() {
            Booking existing = save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.findOverlaps(roomA.getId(), at(9, 0), at(10, 30), existing.getId())).isEmpty();
        }
    }

    @Nested
    @DisplayName("findInRange query (A51, A52)")
    class FindInRange {

        private static final List<BookingStatus> ACTIVE = List.of(BookingStatus.PENDING, BookingStatus.APPROVED);

        @Test
        @DisplayName("L1. A booking fully inside the range is listed")
        void listsBookingInside() {
            Booking inside = save(roomA, 10, 0, 11, 0, BookingStatus.APPROVED);

            assertThat(ids(findInRange(at(9, 0), at(12, 0), null, ACTIVE))).containsExactly(inside.getId());
        }

        @Test
        @DisplayName("L2. A booking that started before 'from' but ends after it is listed")
        void listsBookingRunningAtFrom() {
            Booking running = save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(ids(findInRange(at(9, 30), at(12, 0), null, ACTIVE))).containsExactly(running.getId());
        }

        @Test
        @DisplayName("L3. Bookings that only touch the range (end at 'from', start at 'to') are not listed")
        void skipsTouchingBookings() {
            save(roomA, 8, 0, 9, 0, BookingStatus.APPROVED);
            save(roomA, 12, 0, 13, 0, BookingStatus.APPROVED);

            assertThat(findInRange(at(9, 0), at(12, 0), null, ACTIVE)).isEmpty();
        }

        @Test
        @DisplayName("L4. Active statuses only -> cancelled booking is hidden")
        void hidesCancelledWhenActiveOnly() {
            Booking approved = save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);
            save(roomB, 9, 0, 10, 0, BookingStatus.CANCELLED);

            assertThat(ids(findInRange(at(8, 0), at(17, 0), null, ACTIVE))).containsExactly(approved.getId());
        }

        @Test
        @DisplayName("L5. CANCELLED only -> just the cancelled booking")
        void cancelledOnly() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);
            Booking cancelled = save(roomB, 9, 0, 10, 0, BookingStatus.CANCELLED);

            assertThat(ids(findInRange(at(8, 0), at(17, 0), null, List.of(BookingStatus.CANCELLED))))
                    .containsExactly(cancelled.getId());
        }

        @Test
        @DisplayName("L6. roomId -> only that room's bookings")
        void filtersByRoom() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);
            Booking inB = save(roomB, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(ids(findInRange(at(8, 0), at(17, 0), roomB.getId(), ACTIVE))).containsExactly(inB.getId());
        }

        @Test
        @DisplayName("L7. Sorted by start time, then room name")
        void sortedByStartThenRoomName() {
            Booking bLate = save(roomB, 11, 0, 12, 0, BookingStatus.APPROVED);
            Booking bEarly = save(roomB, 9, 0, 10, 0, BookingStatus.APPROVED);
            Booking aEarly = save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(ids(findInRange(at(8, 0), at(17, 0), null, ACTIVE)))
                    .containsExactly(aEarly.getId(), bEarly.getId(), bLate.getId());
        }

        private Page<Booking> findInRange(OffsetDateTime from, OffsetDateTime to, Long roomId,
                                          List<BookingStatus> statuses) {
            return bookings.findInRange(from, to, roomId, statuses, PageRequest.of(0, 20));
        }
    }

    @Nested
    @DisplayName("My bookings queries (A53); 'now' is 10:00")
    class Mine {

        private final OffsetDateTime now = at(10, 0);

        @Test
        @DisplayName("L12. Only bookings I made, not other people's")
        void onlyMine() {
            User other = users.save(new User("Sokha", "sokha@example.com", "hash", Role.MEMBER));
            Booking mine = save(roomA, 11, 0, 12, 0, BookingStatus.APPROVED);
            saveBy(other, roomB, 11, 0, 12, 0);

            assertThat(ids(bookings.findByBookedByIdAndEndAtAfter(member.getId(), now, PageRequest.of(0, 20))))
                    .containsExactly(mine.getId());
        }

        @Test
        @DisplayName("L13. Upcoming includes a booking running now, leaves out ended ones")
        void upcomingIncludesRunning() {
            save(roomA, 8, 0, 9, 0, BookingStatus.APPROVED);
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);
            Booking running = save(roomB, 9, 30, 10, 30, BookingStatus.APPROVED);

            assertThat(ids(bookings.findByBookedByIdAndEndAtAfter(member.getId(), now, PageRequest.of(0, 20))))
                    .containsExactly(running.getId());
        }

        @Test
        @DisplayName("L14. Past shows only ended bookings (ending exactly now counts as ended)")
        void pastOnlyEnded() {
            Booking endedEarlier = save(roomA, 8, 0, 9, 0, BookingStatus.APPROVED);
            Booking endedNow = save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);
            save(roomB, 9, 30, 10, 30, BookingStatus.APPROVED);

            assertThat(ids(bookings.findByBookedByIdAndEndAtLessThanEqual(member.getId(), now, PageRequest.of(0, 20))))
                    .containsExactlyInAnyOrder(endedEarlier.getId(), endedNow.getId());
        }

        @Test
        @DisplayName("L15. My cancelled booking is included")
        void includesCancelled() {
            Booking cancelled = save(roomA, 11, 0, 12, 0, BookingStatus.CANCELLED);

            assertThat(bookings.findByBookedByIdAndEndAtAfter(member.getId(), now, PageRequest.of(0, 20)))
                    .extracting(Booking::getId, Booking::getStatus)
                    .containsExactly(tuple(cancelled.getId(), BookingStatus.CANCELLED));
        }
    }

    // ---------------------------------------------------------------- helpers

    private Booking saveBy(User bookedBy, Room room, int startHour, int startMinute, int endHour, int endMinute) {
        return bookings.saveAndFlush(new Booking(room, bookedBy, null, "Meeting", 5,
                at(startHour, startMinute), at(endHour, endMinute), BookingStatus.APPROVED));
    }

    private static List<Long> ids(Page<Booking> page) {
        return page.map(Booking::getId).getContent();
    }

    private Booking save(Room room, int startHour, int startMinute, int endHour, int endMinute,
                         BookingStatus status) {
        return bookings.saveAndFlush(new Booking(room, member, null, "Meeting", 5,
                at(startHour, startMinute), at(endHour, endMinute), status));
    }

    // Checks the constraint name, so a different database error can't make the test pass.
    private void assertRefusedByConstraint(Room room, int startHour, int startMinute, int endHour,
                                           int endMinute, BookingStatus status) {
        assertThatThrownBy(() -> save(room, startHour, startMinute, endHour, endMinute, status))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("bookings_no_overlap");
    }

    // Mon 28 Dec 2026 at the given time, Phnom Penh.
    private static OffsetDateTime at(int hour, int minute) {
        return ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }
}
