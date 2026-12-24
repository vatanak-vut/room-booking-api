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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.booking.dto.BookingResponse;
import com.scholarar.roombooking.booking.dto.CreateBookingRequest;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// "Now" is fixed to Mon 28 Dec 2026 10:00 Phnom Penh.
@Import({BookingService.class, BookingPolicy.class, BookingServiceIT.FixedClock.class})
@EnableConfigurationProperties(BookingProperties.class)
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
                .hasMessage("Room A is booked from 14:00 to 15:00 on 2026-12-28.")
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

    // ---------------------------------------------------------------- helpers

    private void saveBooking(int startHour, int startMinute, int endHour, int endMinute, BookingStatus status) {
        bookings.saveAndFlush(new Booking(roomA, member, null, "Meeting", 5,
                at(startHour, startMinute), at(endHour, endMinute), status));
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
