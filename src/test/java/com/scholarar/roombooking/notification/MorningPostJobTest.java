package com.scholarar.roombooking.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.support.SimpleTriggerContext;

import com.scholarar.roombooking.booking.ScheduleService;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.OfficeHours;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse.RoomSchedule;

@ExtendWith(OutputCaptureExtension.class)
class MorningPostJobTest {

    private static final OfficeHours OPEN = new OfficeHours("08:00", "17:00");
    private static final RoomSchedule ROOM_A = new RoomSchedule(1L, "Room A", 10, List.of(), List.of());

    private final ScheduleService schedule = mock(ScheduleService.class);
    private final Notifier notifier = mock(Notifier.class);
    private final MorningPostJob job = new MorningPostJob(schedule, new ScheduleMessageFormatter(), notifier);

    @Test
    @DisplayName("S4. Open day -> one post with today's schedule")
    void openDay() {
        when(schedule.forDay(null)).thenReturn(day(OPEN, ROOM_A));

        job.postToday();

        verify(notifier, times(1)).send(contains("Room A\n🟢 Free all day"));
    }

    @Test
    @DisplayName("S5. Closed day -> no post")
    void closedDay() {
        when(schedule.forDay(null)).thenReturn(day(null, ROOM_A));

        job.postToday();

        verifyNoInteractions(notifier);
    }

    @Test
    @DisplayName("S6. No active rooms -> no post")
    void noRooms() {
        when(schedule.forDay(null)).thenReturn(day(OPEN));

        job.postToday();

        verifyNoInteractions(notifier);
    }

    @Test
    @DisplayName("S7. Loading or sending fails -> warning without the error text, next run still posts")
    void failureDoesNotStopTheJob(CapturedOutput output) {
        when(schedule.forDay(null))
                .thenThrow(new IllegalStateException("secret-in-message"))
                .thenReturn(day(OPEN, ROOM_A));
        doThrow(new IllegalArgumentException("secret-in-message")).doNothing().when(notifier).send(anyString());

        job.postToday(); // loading fails
        job.postToday(); // sending fails
        job.postToday();

        verify(notifier, times(2)).send(anyString());
        assertThat(output).contains("WARN", "IllegalStateException", "IllegalArgumentException")
                .doesNotContain("secret-in-message");
    }

    @Test
    @DisplayName("S8. Real settings -> next run is 07:30 in Phnom Penh (00:30 UTC)")
    void runsAtHalfPastSeven() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                // Never use the real bot from .env
                .withPropertyValues("notification.telegram.bot-token=", "notification.telegram.chat-id=")
                .withUserConfiguration(NotificationConfig.class, Properties.class)
                .withBean(ScheduleService.class, () -> schedule)
                .withBean(ScheduleMessageFormatter.class)
                .withBean(MorningPostJob.class)
                .run(context -> {
                    var tasks = context.getBean(ScheduledTaskHolder.class).getScheduledTasks();
                    assertThat(tasks).hasSize(1);
                    CronTask task = (CronTask) tasks.iterator().next().getTask();
                    // Mon 28 Dec 03:00 in Phnom Penh
                    Instant night = Instant.parse("2026-12-27T20:00:00Z");

                    Instant next = task.getTrigger().nextExecution(new SimpleTriggerContext(night, night, night));

                    assertThat(next).isEqualTo(Instant.parse("2026-12-28T00:30:00Z"));
                });
    }

    @EnableConfigurationProperties(TelegramProperties.class)
    static class Properties {
    }

    private static DayScheduleResponse day(OfficeHours hours, RoomSchedule... rooms) {
        LocalDate monday = LocalDate.of(2026, 12, 28);
        return new DayScheduleResponse(monday, monday, monday.plusDays(1), hours, List.of(rooms));
    }
}
