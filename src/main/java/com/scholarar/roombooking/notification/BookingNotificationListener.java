package com.scholarar.roombooking.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.scholarar.roombooking.booking.BookingChangedEvent;

@Component
public class BookingNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(BookingNotificationListener.class);

    private final BookingMessageFormatter formatter;
    private final Notifier notifier;

    public BookingNotificationListener(BookingMessageFormatter formatter, Notifier notifier) {
        this.formatter = formatter;
        this.notifier = notifier;
    }

    // Runs only after the commit, so a refused booking is never posted (A58)
    @Async(NotificationConfig.EXECUTOR)
    @TransactionalEventListener
    public void onBookingChanged(BookingChangedEvent event) {
        try {
            notifier.send(formatter.format(event));
        } catch (RuntimeException ex) {
            // Only the type: the message could contain the bot token (A56)
            log.warn("Could not post a booking message ({})", ex.getClass().getSimpleName());
        }
    }
}
