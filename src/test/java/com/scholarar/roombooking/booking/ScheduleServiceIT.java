package com.scholarar.roombooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.RoomSchedule;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.ScheduleBooking;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.booking.policy.FreeTimes;
import com.scholarar.roombooking.booking.policy.TimeRange;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// "Now" is fixed to Mon 28 Dec 2026 10:00 Phnom Penh.
@Import({ScheduleService.class, FreeTimes.class, ScheduleServiceIT.FixedClock.class})
@EnableConfigurationProperties(BookingProperties.class)
class ScheduleServiceIT extends AbstractPostgresIT {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 28);

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(at(MONDAY, 10, 0).toInstant(), PHNOM_PENH);
        }
    }

    @Autowired
    private ScheduleService service;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private RoomRepository rooms;

    @Autowired
    private UserRepository users;

    private User member;
    private Room roomB;
    private Room roomA;

    @BeforeEach
    void setUp() {
        member = users.save(new User("Dara", "dara@example.com", "hash", Role.MEMBER));
        // Saved B first, so a sorted result can't pass by luck
        roomB = rooms.save(new Room("Room B", "Floor 2", 4, null));
        roomA = rooms.save(new Room("Room A", "Floor 1", 10, null));
    }

    @Test
    @DisplayName("S1. All active rooms, sorted by name; a room with no bookings has an empty list")
    void allActiveRoomsSorted() {
        save(roomA, MONDAY, 9, 10, BookingStatus.APPROVED);

        DayScheduleResponse schedule = service.forDay(MONDAY);

        assertThat(schedule.rooms()).extracting(RoomSchedule::name).containsExactly("Room A", "Room B");
        assertThat(schedule.rooms().get(0).capacity()).isEqualTo(10);
        assertThat(schedule.rooms().get(0).bookings()).hasSize(1);
        assertThat(schedule.rooms().get(1).bookings()).isEmpty();
    }

    @Test
    @DisplayName("S2. An inactive room is left out")
    void inactiveRoomLeftOut() {
        roomB.setActive(false);
        rooms.saveAndFlush(roomB);

        DayScheduleResponse schedule = service.forDay(MONDAY);

        assertThat(schedule.rooms()).extracting(RoomSchedule::name).containsExactly("Room A");
    }

    @Test
    @DisplayName("S3. Each room lists only its own bookings, sorted by start time")
    void bookingsPerRoomSorted() {
        Booking a14 = save(roomA, MONDAY, 14, 15, BookingStatus.APPROVED);
        Booking b11 = save(roomB, MONDAY, 11, 12, BookingStatus.APPROVED);
        Booking a9 = save(roomA, MONDAY, 9, 10, BookingStatus.APPROVED);

        DayScheduleResponse schedule = service.forDay(MONDAY);

        assertThat(schedule.rooms().get(0).bookings()).extracting(ScheduleBooking::id)
                .containsExactly(a9.getId(), a14.getId());
        assertThat(schedule.rooms().get(1).bookings()).extracting(ScheduleBooking::id)
                .containsExactly(b11.getId());
    }

    @Test
    @DisplayName("S4. Bookings on the day before and the day after are left out")
    void otherDaysLeftOut() {
        save(roomA, MONDAY.minusDays(2), 9, 10, BookingStatus.APPROVED);
        Booking today = save(roomA, MONDAY.plusDays(1), 9, 10, BookingStatus.APPROVED);
        save(roomA, MONDAY.plusDays(2), 9, 10, BookingStatus.APPROVED);

        DayScheduleResponse schedule = service.forDay(MONDAY.plusDays(1));

        assertThat(schedule.rooms().get(0).bookings()).extracting(ScheduleBooking::id)
                .containsExactly(today.getId());
    }

    @Test
    @DisplayName("S5. A cancelled booking is left out (active only, A52)")
    void cancelledLeftOut() {
        save(roomA, MONDAY, 9, 10, BookingStatus.CANCELLED);
        Booking active = save(roomA, MONDAY, 11, 12, BookingStatus.APPROVED);

        DayScheduleResponse schedule = service.forDay(MONDAY);

        assertThat(schedule.rooms().get(0).bookings()).extracting(ScheduleBooking::id)
                .containsExactly(active.getId());
    }

    @Test
    @DisplayName("S6. The day is cut in Phnom Penh time: 06:30 on Tue is 23:30 UTC on Mon, but still Tuesday")
    void dayInPhnomPenhTime() {
        // Outside office hours on purpose: only such times fall on another UTC date
        Booking early = bookings.saveAndFlush(new Booking(roomA, member, null, "Meeting", 5,
                at(MONDAY.plusDays(1), 6, 30), at(MONDAY.plusDays(1), 7, 0), BookingStatus.APPROVED));

        DayScheduleResponse tuesday = service.forDay(MONDAY.plusDays(1));
        DayScheduleResponse monday = service.forDay(MONDAY);

        assertThat(tuesday.rooms().get(0).bookings()).extracting(ScheduleBooking::id)
                .containsExactly(early.getId());
        assertThat(tuesday.rooms().get(0).bookings().get(0).startAt()).isEqualTo(at(MONDAY.plusDays(1), 6, 30));
        assertThat(monday.rooms().get(0).bookings()).isEmpty();
    }

    @Test
    @DisplayName("S7. No date -> today in Phnom Penh time")
    void noDateMeansToday() {
        DayScheduleResponse schedule = service.forDay(null);

        assertThat(schedule.date()).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("S8. Open day -> office hours from settings")
    void openDayHasOfficeHours() {
        DayScheduleResponse schedule = service.forDay(MONDAY);

        assertThat(schedule.officeHours().open()).isEqualTo("08:00");
        assertThat(schedule.officeHours().close()).isEqualTo("17:00");
    }

    @Test
    @DisplayName("S9. Sunday -> officeHours null, rooms still listed")
    void sundayHasNoOfficeHours() {
        DayScheduleResponse schedule = service.forDay(LocalDate.of(2027, 1, 3));

        assertThat(schedule.officeHours()).isNull();
        assertThat(schedule.rooms()).extracting(RoomSchedule::name).containsExactly("Room A", "Room B");
    }

    @Test
    @DisplayName("S15. Public holiday in application.yml -> officeHours null, rooms still listed (A79)")
    void holidayHasNoOfficeHours() {
        DayScheduleResponse schedule = service.forDay(LocalDate.of(2027, 1, 7));

        assertThat(schedule.officeHours()).isNull();
        assertThat(schedule.nextOpenDay()).isEqualTo(LocalDate.of(2027, 1, 8));
        assertThat(schedule.rooms()).extracting(RoomSchedule::name).containsExactly("Room A", "Room B");
    }

    @Test
    @DisplayName("F9. Each room gets its own free times (A61)")
    void freeTimesPerRoom() {
        save(roomA, MONDAY, 14, 15, BookingStatus.APPROVED);

        DayScheduleResponse schedule = service.forDay(MONDAY);

        assertThat(schedule.rooms().get(0).freeTimes()).containsExactly(
                new TimeRange(at(MONDAY, 10, 0), at(MONDAY, 14, 0)),
                new TimeRange(at(MONDAY, 15, 0), at(MONDAY, 17, 0)));
        assertThat(schedule.rooms().get(1).freeTimes()).containsExactly(
                new TimeRange(at(MONDAY, 10, 0), at(MONDAY, 17, 0)));
    }

    @Test
    @DisplayName("S12. Another day -> date is that day, today is still today")
    void anotherDayStillHasToday() {
        DayScheduleResponse schedule = service.forDay(MONDAY.plusDays(1));

        assertThat(schedule.date()).isEqualTo(MONDAY.plusDays(1));
        assertThat(schedule.today()).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("S13. No date -> date and today are the same day")
    void noDateHasToday() {
        DayScheduleResponse schedule = service.forDay(null);

        assertThat(schedule.date()).isEqualTo(MONDAY);
        assertThat(schedule.today()).isEqualTo(MONDAY);
    }

    @Test
    @DisplayName("S14. Closed Sunday -> the next open day is Monday")
    void closedDayHasNextOpenDay() {
        DayScheduleResponse schedule = service.forDay(LocalDate.of(2027, 1, 3));

        assertThat(schedule.nextOpenDay()).isEqualTo(LocalDate.of(2027, 1, 4));
    }

    private Booking save(Room room, LocalDate day, int startHour, int endHour, BookingStatus status) {
        return bookings.saveAndFlush(new Booking(room, member, null, "Meeting", 5,
                at(day, startHour, 0), at(day, endHour, 0), status));
    }

    private static OffsetDateTime at(LocalDate day, int hour, int minute) {
        return ZonedDateTime.of(day.atTime(hour, minute), PHNOM_PENH).toOffsetDateTime();
    }
}
