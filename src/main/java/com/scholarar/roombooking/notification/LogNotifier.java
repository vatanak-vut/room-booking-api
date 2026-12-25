package com.scholarar.roombooking.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Used when there is no bot token or chat id (A58)
class LogNotifier implements Notifier {

    private static final Logger log = LoggerFactory.getLogger(LogNotifier.class);

    @Override
    public void send(String text) {
        log.info("Telegram is off. Message:\n{}", text);
    }
}
