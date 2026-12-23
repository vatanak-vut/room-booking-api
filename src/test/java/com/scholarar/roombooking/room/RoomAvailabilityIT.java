package com.scholarar.roombooking.room;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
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

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.booking.Booking;
import com.scholarar.roombooking.booking.BookingRepository;
import com.scholarar.roombooking.booking.BookingStatus;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.room.dto.RoomResponse;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// "Now" is Tue 22 Dec 2026 09:00 Phnom Penh; every search is Mon 28 Dec 10:00-11:00.
@Import({RoomService.class, BookingPolicy.class, RoomAvailabilityIT.FixedClock.class})
@EnableConfigurationProperties(BookingProperties.class)
class RoomAvailabilityIT extends AbstractPostgresIT {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, PHNOM_PENH).toInstant(), PHNOM_PENH);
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

    @Test
    @DisplayName("18. Two free rooms -> both returned, sorted by name")
    void twoFreeRooms() {
        rooms.save(new Room("Room B", "Floor 1", 10, null));
        rooms.save(new Room("Room A", "Floor 1", 10, null));

        assertThat(search(5)).extracting(RoomResponse::name).containsExactly("Room A", "Room B");
    }

    @Test
    @DisplayName("19. Overlapping APPROVED booking -> room excluded")
    void approvedOverlap() {
        Room room = rooms.save(new Room("Room A", "Floor 1", 10, null));
        saveBooking(room, 10, 30, 11, 30, BookingStatus.APPROVED);

        assertThat(search(5)).isEmpty();
    }

    @Test
    @DisplayName("20. Overlapping PENDING booking -> room excluded")
    void pendingOverlap() {
        Room room = rooms.save(new Room("Room A", "Floor 1", 10, null));
        saveBooking(room, 9, 30, 10, 30, BookingStatus.PENDING);

        assertThat(search(5)).isEmpty();
    }

    @Test
    @DisplayName("21. Only overlapping booking is CANCELLED -> room included")
    void cancelledOverlap() {
        Room room = rooms.save(new Room("Room A", "Floor 1", 10, null));
        saveBooking(room, 10, 0, 11, 0, BookingStatus.CANCELLED);

        assertThat(search(5)).extracting(RoomResponse::name).containsExactly("Room A");
    }

    @Test
    @DisplayName("22. Bookings that touch end to end -> room included")
    void touchingBookings() {
        Room room = rooms.save(new Room("Room A", "Floor 1", 10, null));
        saveBooking(room, 9, 0, 10, 0, BookingStatus.APPROVED);
        saveBooking(room, 11, 0, 12, 0, BookingStatus.APPROVED);

        assertThat(search(5)).extracting(RoomResponse::name).containsExactly("Room A");
    }

    @Test
    @DisplayName("23. Too small for the attendees -> excluded; exactly full -> included")
    void tooSmall() {
        rooms.save(new Room("Room A", "Floor 1", 4, null));
        rooms.save(new Room("Room B", "Floor 1", 5, null));

        assertThat(search(5)).extracting(RoomResponse::name).containsExactly("Room B");
    }

    @Test
    @DisplayName("24. Inactive room -> excluded")
    void inactiveRoom() {
        Room room = new Room("Room A", "Floor 1", 10, null);
        room.setActive(false);
        rooms.save(room);

        assertThat(search(5)).isEmpty();
    }

    @Test
    @DisplayName("25. Sunday search -> OUTSIDE_OFFICE_HOURS, same rule as booking (A37)")
    void sunday() {
        rooms.save(new Room("Room A", "Floor 1", 10, null));

        assertThatThrownBy(() -> service.findAvailable(sun(10), sun(11), 5))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.OUTSIDE_OFFICE_HOURS);
    }

    // ---------------------------------------------------------------- helpers

    private List<RoomResponse> search(int attendees) {
        return service.findAvailable(mon(10, 0), mon(11, 0), attendees);
    }

    private void saveBooking(Room room, int startHour, int startMinute, int endHour, int endMinute,
                             BookingStatus status) {
        bookings.saveAndFlush(new Booking(room, member, null, "Meeting", 2,
                mon(startHour, startMinute), mon(endHour, endMinute), status));
    }

    // Mon 28 Dec 2026, Phnom Penh.
    private static OffsetDateTime mon(int hour, int minute) {
        return ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }

    // Sun 27 Dec 2026, Phnom Penh.
    private static OffsetDateTime sun(int hour) {
        return ZonedDateTime.of(2026, 12, 27, hour, 0, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }
}
