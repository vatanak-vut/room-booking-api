package com.scholarar.roombooking.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.scholarar.roombooking.booking.ScheduleService;
import com.scholarar.roombooking.booking.dto.DayScheduleResponse;

@Component
public class MorningPostJob {

    private static final Logger log = LoggerFactory.getLogger(MorningPostJob.class);

    private final ScheduleService schedule;
    private final ScheduleMessageFormatter formatter;
    private final Notifier notifier;

    public MorningPostJob(ScheduleService schedule, ScheduleMessageFormatter formatter, Notifier notifier) {
        this.schedule = schedule;
        this.formatter = formatter;
        this.notifier = notifier;
    }

    @Scheduled(cron = "${notification.morning-post.cron}", zone = "${booking.zone}")
    public void postToday() {
        try {
            DayScheduleResponse today = schedule.forDay(null);
            // No office hours means a closed day (A54)
            if (today.officeHours() == null || today.rooms().isEmpty()) {
                return;
            }
            formatter.format(today).forEach(notifier::send);
        } catch (RuntimeException ex) {
            // Only the type: the message could contain the bot token (A56)
            log.warn("Could not send the morning post ({})", ex.getClass().getSimpleName());
        }
    }
}
