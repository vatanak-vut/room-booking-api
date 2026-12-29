package com.scholarar.roombooking.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.booking.BookingRepository;
import com.scholarar.roombooking.booking.BookingService;
import com.scholarar.roombooking.booking.dto.BookingResponse;
import com.scholarar.roombooking.booking.dto.CreateBookingRequest;
import com.scholarar.roombooking.booking.policy.BookingAccess;
import com.scholarar.roombooking.booking.policy.BookingPolicy;
import com.scholarar.roombooking.booking.policy.BookingProperties;
import com.scholarar.roombooking.room.Room;
import com.scholarar.roombooking.room.RoomRepository;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// No test transaction: the listener only runs after a real commit.
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({BookingService.class, BookingPolicy.class, BookingAccess.class, NotificationConfig.class,
        BookingNotificationListener.class, BookingMessageFormatter.class, BookingNotificationIT.FixedClock.class})
@EnableConfigurationProperties({BookingProperties.class, TelegramProperties.class})
// Never use the real bot from .env, even if the mock below is removed
@TestPropertySource(properties = {"notification.telegram.bot-token=", "notification.telegram.chat-id="})
@ExtendWith(OutputCaptureExtension.class)
class BookingNotificationIT extends AbstractPostgresIT {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(at(10).toInstant(), PHNOM_PENH);
        }
    }

    @MockitoBean
    private Notifier notifier;

    @Autowired
    private BookingService service;

    @Autowired
    private ThreadPoolTaskExecutor notificationExecutor;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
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

    // Nothing rolls back here, so remove the rows other tests would see
    @AfterEach
    void cleanUp() {
        bookings.deleteAll();
        rooms.deleteAll();
        users.deleteAll();
    }

    @Test
    @DisplayName("N1. Booking is saved -> one message with the formatted text")
    void savedBookingIsPosted() throws Exception {
        createBooking();

        waitForNotifications();
        verify(notifier).send("""
                ✅ <b>New booking</b>

                Room A
                Monday, 28 December 2026
                2:00 PM – 3:00 PM
                5 people

                <blockquote>Meeting</blockquote>

                Booked by <b>Dara</b>""");
    }

    @Test
    @DisplayName("N2. Transaction is rolled back -> nothing is sent")
    void rolledBackBookingIsNotPosted() throws Exception {
        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            createBooking();
            transaction.setRollbackOnly();
        });

        waitForNotifications();
        assertThat(bookings.count()).isZero();
        verify(notifier, never()).send(anyString());
    }

    @Test
    @DisplayName("N3. Sending fails -> booking stays saved, and a warning is logged")
    void failedPostKeepsBooking(CapturedOutput output) throws Exception {
        doThrow(new IllegalStateException("secret-in-message")).when(notifier).send(anyString());

        BookingResponse created = createBooking();

        waitForNotifications();
        assertThat(bookings.findById(created.id())).isPresent();
        assertThat(output).contains("WARN", "Could not post a booking message").doesNotContain("secret-in-message");
    }

    private BookingResponse createBooking() {
        return service.create(new CreateBookingRequest(roomA.getId(), at(14), at(15), "Meeting", 5, null),
                member.getId());
    }

    // One thread runs jobs in order, so when this empty job is done, earlier ones are too
    private void waitForNotifications() throws Exception {
        notificationExecutor.submit(() -> { }).get(10, TimeUnit.SECONDS);
    }

    // Mon 28 Dec 2026, Phnom Penh time
    private static OffsetDateTime at(int hour) {
        return ZonedDateTime.of(2026, 12, 28, hour, 0, 0, 0, PHNOM_PENH).toOffsetDateTime();
    }
}
