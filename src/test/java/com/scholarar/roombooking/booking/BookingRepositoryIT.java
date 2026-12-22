package com.scholarar.roombooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// Runs Flyway V1 on a throwaway PostgreSQL 18; each test is rolled back afterwards.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class BookingRepositoryIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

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
    @DisplayName("existsOverlap query")
    class ExistsOverlap {

        @Test
        @DisplayName("7. True when an active booking overlaps")
        void trueWhenOverlap() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.existsOverlap(roomA.getId(), at(9, 30), at(10, 30), null)).isTrue();
        }

        @Test
        @DisplayName("8. False when the booking only touches end to end")
        void falseWhenTouching() {
            save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.existsOverlap(roomA.getId(), at(10, 0), at(11, 0), null)).isFalse();
        }

        @Test
        @DisplayName("9. False when the only overlapping booking is cancelled")
        void falseWhenCancelled() {
            save(roomA, 9, 0, 10, 0, BookingStatus.CANCELLED);

            assertThat(bookings.existsOverlap(roomA.getId(), at(9, 0), at(10, 0), null)).isFalse();
        }

        @Test
        @DisplayName("10. False when the overlapping booking is in another room")
        void falseForOtherRoom() {
            save(roomB, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.existsOverlap(roomA.getId(), at(9, 0), at(10, 0), null)).isFalse();
        }

        @Test
        @DisplayName("11. Editing: a booking doesn't clash with itself")
        void ignoresItselfWhenEditing() {
            Booking existing = save(roomA, 9, 0, 10, 0, BookingStatus.APPROVED);

            assertThat(bookings.existsOverlap(roomA.getId(), at(9, 0), at(10, 30), existing.getId())).isFalse();
        }
    }

    // ---------------------------------------------------------------- helpers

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
