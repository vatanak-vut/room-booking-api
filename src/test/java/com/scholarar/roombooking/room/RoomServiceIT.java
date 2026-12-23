package com.scholarar.roombooking.room;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.booking.Booking;
import com.scholarar.roombooking.booking.BookingRepository;
import com.scholarar.roombooking.booking.BookingStatus;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.room.dto.CreateRoomRequest;
import com.scholarar.roombooking.room.dto.RoomResponse;
import com.scholarar.roombooking.room.dto.UpdateRoomRequest;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// "Now" is fixed to Mon 28 Dec 2026 10:00 Phnom Penh, so past and future bookings are clear.
@Import({RoomService.class, BookingPolicy.class, RoomServiceIT.FixedClock.class})
@EnableConfigurationProperties(BookingProperties.class)
class RoomServiceIT extends AbstractPostgresIT {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(at(10, 0).toInstant(), PHNOM_PENH);
        }
    }

    @Autowired
    private RoomService service;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private UserRepository users;

    private User member;

    @BeforeEach
    void setUp() {
        member = users.save(new User("Dara", "dara@example.com", "hash", Role.MEMBER));
    }

    @Nested
    @DisplayName("Create, edit, get")
    class CreateEditGet {

        @Test
        @DisplayName("5. Create a room: saved, active, version 0")
        void create() {
            RoomResponse created = service.create(new CreateRoomRequest("Room A", "Floor 1", 10, "Projector"));

            assertThat(created.id()).isNotNull();
            assertThat(created.active()).isTrue();
            assertThat(created.version()).isZero();
            assertThat(rooms.findById(created.id())).get()
                    .extracting(Room::getName, Room::getCapacity)
                    .containsExactly("Room A", 10);
        }

        @Test
        @DisplayName("6. Create with a name already used, other case -> ROOM_NAME_TAKEN")
        void duplicateName() {
            service.create(new CreateRoomRequest("Room A", "Floor 1", 10, null));

            assertError(() -> service.create(new CreateRoomRequest("room a", "Floor 2", 4, null)),
                    ErrorCode.ROOM_NAME_TAKEN);
        }

        @Test
        @DisplayName("7. Update with the right version: changed, and the version goes up")
        void update() {
            RoomResponse created = service.create(new CreateRoomRequest("Room A", "Floor 1", 10, null));

            RoomResponse updated = service.update(created.id(),
                    new UpdateRoomRequest("Room A1", "Floor 3", 12, "Whiteboard", 0L));

            assertThat(updated.name()).isEqualTo("Room A1");
            assertThat(updated.capacity()).isEqualTo(12);
            assertThat(updated.version()).isEqualTo(1);
        }

        @Test
        @DisplayName("8. Update with an old version -> CONCURRENT_UPDATE")
        void oldVersion() {
            RoomResponse created = service.create(new CreateRoomRequest("Room A", "Floor 1", 10, null));
            service.update(created.id(), new UpdateRoomRequest("Room A1", "Floor 1", 10, null, 0L));

            assertError(() -> service.update(created.id(),
                    new UpdateRoomRequest("Room A2", "Floor 1", 10, null, 0L)), ErrorCode.CONCURRENT_UPDATE);
        }

        @Test
        @DisplayName("9. Get an unknown id -> NOT_FOUND")
        void unknownId() {
            assertError(() -> service.get(999_999L), ErrorCode.NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("Deactivate (A18) and activate")
    class DeactivateActivate {

        private Room room;

        @BeforeEach
        void setUp() {
            room = rooms.save(new Room("Room A", "Floor 1", 10, null));
        }

        @Test
        @DisplayName("10. Deactivate a room with no bookings -> inactive")
        void noBookings() {
            RoomResponse result = service.deactivate(room.getId());

            assertThat(result.active()).isFalse();
            assertThat(rooms.findById(room.getId())).get().extracting(Room::isActive).isEqualTo(false);
        }

        @Test
        @DisplayName("11. Deactivate with a future APPROVED booking -> ROOM_HAS_FUTURE_BOOKINGS, room stays active")
        void futureBooking() {
            saveBooking(14, 0, 15, 0, BookingStatus.APPROVED);

            assertThatThrownBy(() -> service.deactivate(room.getId()))
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("14:00")
                    .extracting("code").isEqualTo(ErrorCode.ROOM_HAS_FUTURE_BOOKINGS);
            assertThat(rooms.findById(room.getId())).get().extracting(Room::isActive).isEqualTo(true);
        }

        @Test
        @DisplayName("12. Deactivate with only past or CANCELLED bookings -> inactive")
        void onlyPastOrCancelled() {
            saveBooking(8, 0, 9, 0, BookingStatus.APPROVED);
            saveBooking(14, 0, 15, 0, BookingStatus.CANCELLED);

            assertThat(service.deactivate(room.getId()).active()).isFalse();
        }

        @Test
        @DisplayName("13. Deactivate during a booking in progress now -> refused")
        void inProgress() {
            saveBooking(9, 30, 10, 30, BookingStatus.APPROVED);

            assertError(() -> service.deactivate(room.getId()), ErrorCode.ROOM_HAS_FUTURE_BOOKINGS);
        }

        @Test
        @DisplayName("14. Activate an inactive room -> active")
        void activate() {
            room.setActive(false);
            rooms.saveAndFlush(room);

            assertThat(service.activate(room.getId()).active()).isTrue();
        }

        private void saveBooking(int startHour, int startMinute, int endHour, int endMinute,
                                 BookingStatus status) {
            bookings.saveAndFlush(new Booking(room, member, null, "Meeting", 5,
                    at(startHour, startMinute), at(endHour, endMinute), status));
        }
    }

    // ---------------------------------------------------------------- helpers

    private static void assertError(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }

    // Mon 28 Dec 2026 at the given time, Phnom Penh.
    private static OffsetDateTime at(int hour, int minute) {
        return ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }
}
